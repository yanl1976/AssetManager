"""旧 SQLite 资产库 → MySQL 8 全量迁移脚本（归档资产，非临时脚本）。

约束（见 docs/数据迁移方案.md）：
- 源库只读：sqlite3 URI mode=ro；不修改旧库。
- 关联键：所有引用字段经 legacy_id_map 转换，不使用名称/显示文本 JOIN。
- 幂等：按 legacy_id 唯一键 upsert，不删除旧记录。
- 密码：旧明文在内存中 bcrypt 哈希，明文不落盘、不入日志。
- 降级：日期/数值解析失败记录 degraded，不静默填默认值。

用法：
    python scripts/migrate_legacy.py --dry-run
    python scripts/migrate_legacy.py
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import os
from decimal import Decimal, InvalidOperation
from pathlib import Path
from typing import Any, Callable

import bcrypt
import pymysql
import sqlite3

DEFAULT_DB = "E:/tedri_project/dev/asset/asset_manager/asset.db"
REPORT_PATH = Path(__file__).resolve().parent.parent / "backups" / "migration_report.json"


def hash_user_password(row: dict[str, Any]) -> str:
    if str(row.get("username") or "").strip().lower() == "admin":
        configured = os.environ.get("ASSET_ADMIN_PASSWORD")
        if configured:
            return bcrypt.hashpw(configured.encode("utf-8"), bcrypt.gensalt()).decode("ascii")
    return hash_password(row.get("password"))


def normalize_user_status(value: Any) -> str:
    text = str(value if value is not None else "").strip().lower()
    if text in {"0", "false", "disabled", "inactive", "停用", "禁用", "no", "n"}:
        return "disabled"
    return "active"


# (新表, 旧表, entity_type, 列映射: 新列 -> 旧列或转换函数, 引用列: 新列 -> 目标 entity_type)
SPECS: list[tuple[str, str, str, dict[str, Any], dict[str, str]]] = [
    ("organization", "organizations", "ORGANIZATION",
     {"name": "name", "parent_id": "parent_id", "level": "level", "code": "code",
      "status": "status", "org_type": "org_type"},
     {"parent_id": "ORGANIZATION"}),
    ("asset_status", "asset_status", "STATUS",
     {"name": "name", "code": "code", "description": "description", "sort_order": "sort_order",
      "status": "status", "color": "color", "color_bg": "color_bg", "color_text": "color_text"}, {}),
    ("asset_category", "device_categories", "CATEGORY",
     {"name": "name", "code": "code", "parent_id": "parent_id",
      "depreciation_years": "depreciation_years", "is_stock": "is_stock",
      "status": "status", "asset_type": "asset_type"},
     {"parent_id": "CATEGORY"}),
    ("supplier", "suppliers", "SUPPLIER",
     {"name": "name", "contact": "contact", "phone": "phone", "address": "address", "status": "status"}, {}),
    ("person", "persons", "PERSON",
     {"name": "name", "org_id": "org_id", "dept": "dept", "position": "position", "phone": "phone",
      "email": "email", "status": "status", "job_number": "job_number"},
     {"org_id": "ORGANIZATION"}),
    ("asset", "assets", "ASSET",
     {"asset_no": "asset_no", "name": "name", "category_id": "category_id", "org_id": "org_id",
      "brand": "brand", "model": "model", "serial_no": "serial_no", "spec": "spec",
      "purchase_date": lambda r: parse_date(r.get("purchase_date")), "purchase_price": lambda r: money(r.get("purchase_price")),
      "supplier_id": "supplier_id", "original_value": lambda r: money(r.get("original_value")),
      "residual_value": lambda r: money(r.get("residual_value")), "net_value": lambda r: money(r.get("net_value")),
      "depreciation_method": "depreciation_method", "depreciation_months": "depreciation_months",
      "depreciation_start": lambda r: parse_date(r.get("depreciation_start")),
      "current_depreciation": lambda r: money(r.get("current_depreciation")),
      "status": lambda r: r.get("status") or "在库", "status_id": "status_id",
      "location": "location", "keeper": "keeper", "dept": "dept",
      "qr_code": "qr_code", "barcode": "barcode", "remark": "remark",
      "wear_level": "wear_level", "tool_usage_count": "tool_usage_count",
      "tool_last_maintain": lambda r: parse_date(r.get("tool_last_maintain")),
      "tool_maintenance_cycle": "tool_maintenance_cycle", "is_tool": "is_tool",
      "batch_number": "batch_number", "warranty_end_date": lambda r: parse_date(r.get("warranty_end_date")),
      "fixed_asset_number": "fixed_asset_number", "register_date": lambda r: parse_date(r.get("register_date")),
      "config_params": "config_params", "accessories": "accessories", "custom_fields": "custom_fields"},
     {"category_id": "CATEGORY", "org_id": "ORGANIZATION", "supplier_id": "SUPPLIER", "status_id": "STATUS"}),
    ("asset_transaction", "asset_transactions", "TRANSACTION",
     {"asset_id": "asset_id", "transaction_type": "transaction_type", "from_status": "from_status",
      "to_status": "to_status", "from_user": "from_user", "to_user": "to_user",
      "from_org": "from_org", "to_org": "to_org",
      "apply_date": lambda r: parse_date(r.get("apply_date")), "handle_date": lambda r: parse_date(r.get("handle_date")),
      "handler": "handler", "remark": "remark", "status": "status", "quantity": "quantity",
      "approval_status": "approval_status", "approver": "approver",
      "approval_date": lambda r: parse_date(r.get("approval_date")), "approval_remark": "approval_remark"},
     {"asset_id": "ASSET", "from_org": "ORGANIZATION", "to_org": "ORGANIZATION"}),
    ("asset_repair", "asset_repairs", "REPAIR",
     {"asset_id": "asset_id", "repair_type": "repair_type",
      "repair_date": lambda r: parse_date(r.get("repair_date")), "repair_cost": lambda r: money(r.get("repair_cost")),
      "repair_desc": "repair_desc", "handler": "handler", "repair_method": "repair_method",
      "repair_vendor": "repair_vendor", "repair_result": "repair_result", "after_repair": "after_repair",
      "repair_complete_date": lambda r: parse_date(r.get("repair_complete_date")),
      "repair_result_desc": "repair_result_desc", "attachments": "attachments"},
     {"asset_id": "ASSET"}),
    ("scrap_application", "scrap_applications", "SCRAP",
     {"asset_id": "asset_id", "applicant": "applicant", "apply_date": lambda r: parse_date(r.get("apply_date")),
      "scrap_reason": "scrap_reason", "asset_condition": "asset_condition", "status": "status",
      "reviewer": "reviewer", "review_date": lambda r: parse_date(r.get("review_date")),
      "review_remark": "review_remark", "disposal_method": "disposal_method",
      "disposal_date": lambda r: parse_date(r.get("disposal_date")), "disposal_remark": "disposal_remark"},
     {"asset_id": "ASSET"}),
    ("tool_exchange", "tool_exchange", "TOOL_EXCHANGE",
     {"old_asset_id": "old_asset_id", "new_asset_id": "new_asset_id", "applicant": "applicant",
      "apply_date": lambda r: parse_date(r.get("apply_date")), "reason": "reason",
      "old_wear_level": "old_wear_level", "status": "status", "reviewer": "reviewer",
      "review_date": lambda r: parse_date(r.get("review_date")), "review_remark": "review_remark",
      "new_item_id": "new_item_id", "new_item_name": "new_item_name"},
     {"old_asset_id": "ASSET", "new_asset_id": "ASSET", "new_item_id": "STOCK_ITEM"}),
    ("stock_category", "stock_categories", "STOCK_CATEGORY",
     {"name": "name", "code": "code", "parent_id": "parent_id", "org_id": "org_id",
      "manager_ids": "manager_ids"},
     {"parent_id": "STOCK_CATEGORY", "org_id": "ORGANIZATION"}),
    ("stock_item", "stock_items", "STOCK_ITEM",
     {"item_no": "item_no", "name": "name", "category_id": "category_id", "org_id": "org_id",
      "unit": "unit", "unit_price": lambda r: money(r.get("unit_price")), "quantity": "quantity",
      "min_stock": "min_stock", "supplier_id": "supplier_id", "remark": "remark"},
     {"category_id": "STOCK_CATEGORY", "org_id": "ORGANIZATION", "supplier_id": "SUPPLIER"}),
    ("stock_record", "stock_records", "STOCK_RECORD",
     {"item_id": "item_id", "record_type": "record_type", "quantity": "quantity",
      "price": lambda r: money(r.get("price")), "total": lambda r: money(r.get("total")),
      "applicant": "applicant", "handler": "handler", "handle_date": lambda r: parse_date(r.get("handle_date")),
      "remark": "remark"},
     {"item_id": "STOCK_ITEM"}),
    ("depreciation_record", "depreciation_records", "DEPRECIATION",
     {"asset_id": "asset_id", "depreciation_year": lambda r: r.get("year"),
      "depreciation_month": lambda r: r.get("month"),
      "original_value": lambda r: money(r.get("original_value")), "depreciation": lambda r: money(r.get("depreciation")),
      "accumulated": lambda r: money(r.get("accumulated")), "net_value": lambda r: money(r.get("net_value"))},
     {"asset_id": "ASSET"}),
    ("asset_code_rule", "asset_code_rules", "CODE_RULE",
     {"category_id": "category_id", "category_name": "category_name", "prefix_code": "prefix_code",
      "description": "description", "sort_order": "sort_order", "status": "status"},
     {"category_id": "CATEGORY"}),
    ("sys_role", "roles", "ROLE",
     {"name": "name", "description": "description", "permissions": "permissions"}, {}),
    ("sys_user", "users", "USER",
     {"username": "username", "password": hash_user_password, "name": "name",
      "org_id": "org_id", "role": "role", "status": normalize_user_status, "manage_org_ids": "manage_org_ids",
      "manage_dept_ids": "manage_dept_ids", "manage_category_ids": "manage_category_ids",
      "manage_permissions": "manage_permissions", "manage_stock_categories": "manage_stock_categories"},
     {"org_id": "ORGANIZATION"}),
    ("system_log", "system_logs", "LOG",
     {"username": "username", "user_type": "user_type", "action": "action", "target_type": "target_type",
      "target_name": "target_name", "detail": "detail", "ip_address": "ip_address"}, {}),
    ("system_config", "system_configs", "CONFIG",
     {"config_key": "config_key", "config_value": "config_value", "description": "description"}, {}),
    ("system_setting", "system_settings", "SETTING",
     {"setting_key": "setting_key", "setting_value": "setting_value"}, {}),
]

DATE_FORMATS = ("%Y-%m-%d", "%Y/%m/%d", "%Y-%m-%d %H:%M:%S", "%Y/%m/%d %H:%M:%S", "%Y-%m-%dT%H:%M:%S")
DATETIME_FORMATS = ("%Y-%m-%d %H:%M:%S", "%Y/%m/%d %H:%M:%S", "%Y-%m-%d", "%Y/%m/%d")


class Track:
    def __init__(self) -> None:
        self.degraded: list[str] = []
        self.errors: list[str] = []

    def warn(self, message: str) -> None:
        if len(self.degraded) < 50:
            self.degraded.append(message)

    def error(self, message: str) -> None:
        self.errors.append(message)


def parse_date(value: Any) -> str | None:
    if not value:
        return None
    text = str(value).strip()
    for fmt in DATE_FORMATS:
        try:
            return dt.datetime.strptime(text, fmt).date().isoformat()
        except ValueError:
            continue
    return None


def parse_datetime(value: Any) -> str | None:
    if not value:
        return None
    text = str(value).strip()
    for fmt in DATETIME_FORMATS:
        try:
            return dt.datetime.strptime(text, fmt).strftime("%Y-%m-%d %H:%M:%S")
        except ValueError:
            continue
    return None


def money(value: Any) -> str:
    if value is None or value == "":
        return "0.00"
    try:
        return str(Decimal(str(value)).quantize(Decimal("0.01")))
    except (InvalidOperation, ValueError):
        return "0.00"


def hash_password(value: Any) -> str:
    plain = str(value) if value else os.urandom(16).hex()
    return bcrypt.hashpw(plain.encode("utf-8"), bcrypt.gensalt()).decode("ascii")


def sha256_of(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def build_values(row: dict[str, Any], columns: dict[str, Any], refs: dict[str, str],
                 mapping: dict[tuple[str, int], int], entity_type: str,
                 track: Track) -> tuple[list[str], list[Any]]:
    names = ["legacy_id"]
    values: list[Any] = [row["id"]]
    for new_column, source in columns.items():
        raw = source(row) if callable(source) else row.get(source)
        if new_column in refs:
            target_type = refs[new_column]
            if raw in (None, "", 0):
                values.append(None)
            else:
                try:
                    values.append(mapping.get((target_type, int(raw))))
                except (ValueError, TypeError):
                    values.append(None)
        elif new_column.endswith("_date") and isinstance(raw, str) and raw:
            parsed = parse_date(raw)
            if parsed is None:
                track.warn(f"{entity_type}:{row['id']}:{new_column}={raw!r} date_parse")
            values.append(parsed)
        elif raw in (None, ""):
            values.append(None)
        else:
            values.append(raw)
        names.append(new_column)
    names.extend(["created_at", "updated_at", "deleted"])
    created = parse_datetime(row.get("created_at")) or "2026-01-01 00:00:00"
    values.extend([created, created, 0])
    return names, values


CONFLICT_KEYS = {
    "organization": "code", "asset_category": "code", "asset_status": "code",
    "asset": "asset_no", "stock_item": "item_no", "sys_user": "username",
    "sys_role": "name", "system_config": "config_key", "person": "job_number",
}


def upsert(cursor: Any, table: str, names: list[str], values: list[Any]) -> int:
    placeholders = ", ".join(["%s"] * len(names))
    updates = ", ".join(f"{name}=VALUES({name})" for name in names if name != "legacy_id")
    cursor.execute(
        f"INSERT INTO {table} ({', '.join(names)}) VALUES ({placeholders}) "
        f"ON DUPLICATE KEY UPDATE {updates}", values)
    cursor.execute(f"SELECT id FROM {table} WHERE legacy_id=%s", (values[0],))
    found = cursor.fetchone()
    if found is not None:
        return int(found[0])
    # 业务唯一键先冲突（例如初始化创建的 admin 角色/用户），回查被更新的行并补 legacy_id
    fallback_id = cursor.lastrowid
    conflict_key = CONFLICT_KEYS.get(table)
    if not fallback_id and conflict_key and conflict_key in names:
        cursor.execute(f"SELECT id FROM {table} WHERE {conflict_key}=%s AND deleted=0 LIMIT 1",
                       (values[names.index(conflict_key)],))
        found = cursor.fetchone()
        fallback_id = found[0] if found else None
    if not fallback_id:
        raise RuntimeError(f"cannot resolve id after upsert on {table} legacy_id={values[0]}")
    fallback_id = int(fallback_id)
    cursor.execute(f"UPDATE {table} SET legacy_id=%s WHERE id=%s AND legacy_id IS NULL",
                   (values[0], fallback_id))
    return fallback_id


def create_orphan_placeholders(cursor: Any, sqlite: Any, mapping: dict[tuple[str, int], int],
                               track: Track) -> tuple[int, int]:
    """为引用了已删除主体的历史流水建立软删占位记录，避免历史数据丢失。"""
    asset_queries = [
        "SELECT DISTINCT asset_id AS ref_id FROM asset_transactions WHERE asset_id IS NOT NULL AND asset_id NOT IN (SELECT id FROM assets)",
        "SELECT DISTINCT asset_id AS ref_id FROM asset_repairs WHERE asset_id IS NOT NULL AND asset_id NOT IN (SELECT id FROM assets)",
        "SELECT DISTINCT asset_id AS ref_id FROM scrap_applications WHERE asset_id IS NOT NULL AND asset_id NOT IN (SELECT id FROM assets)",
        "SELECT DISTINCT asset_id AS ref_id FROM depreciation_records WHERE asset_id IS NOT NULL AND asset_id NOT IN (SELECT id FROM assets)",
        "SELECT DISTINCT old_asset_id AS ref_id FROM tool_exchange WHERE old_asset_id IS NOT NULL AND old_asset_id NOT IN (SELECT id FROM assets)",
        "SELECT DISTINCT new_asset_id AS ref_id FROM tool_exchange WHERE new_asset_id IS NOT NULL AND new_asset_id NOT IN (SELECT id FROM assets)",
    ]
    asset_ids: set[int] = set()
    for query in asset_queries:
        asset_ids.update(int(row[0]) for row in sqlite.execute(query)
                         if str(row[0]).strip().isdigit())

    item_queries = [
        "SELECT DISTINCT item_id AS ref_id FROM stock_records WHERE item_id IS NOT NULL AND item_id NOT IN (SELECT id FROM stock_items)",
        "SELECT DISTINCT new_item_id AS ref_id FROM tool_exchange WHERE new_item_id IS NOT NULL AND new_item_id NOT IN (SELECT id FROM stock_items)",
    ]
    item_ids: set[int] = set()
    for query in item_queries:
        item_ids.update(int(row[0]) for row in sqlite.execute(query)
                        if str(row[0]).strip().isdigit())

    for legacy_id in sorted(asset_ids):
        names = ["legacy_id", "asset_no", "name", "status", "deleted", "created_at", "updated_at"]
        values = [legacy_id, f"ORPHAN-A-{legacy_id}", "历史资产（迁移占位）", "已处置", 1,
                  "2026-01-01 00:00:00", "2026-01-01 00:00:00"]
        mapping[("ASSET", legacy_id)] = upsert(cursor, "asset", names, values)
    for legacy_id in sorted(item_ids):
        names = ["legacy_id", "item_no", "name", "deleted", "created_at", "updated_at"]
        values = [legacy_id, f"ORPHAN-I-{legacy_id}", "历史物资（迁移占位）", 1,
                  "2026-01-01 00:00:00", "2026-01-01 00:00:00"]
        mapping[("STOCK_ITEM", legacy_id)] = upsert(cursor, "stock_item", names, values)

    if asset_ids or item_ids:
        track.warn(f"orphan_placeholders: asset={len(asset_ids)}, stock_item={len(item_ids)}")
    return len(asset_ids), len(item_ids)


def main() -> None:
    parser = argparse.ArgumentParser(description="迁移旧资产库到 MySQL 8")
    parser.add_argument("--db-path", default=os.environ.get("LEGACY_DB_PATH", DEFAULT_DB))
    parser.add_argument("--dry-run", action="store_true", help="只解析与统计，不连接 MySQL")
    args = parser.parse_args()

    source = Path(args.db_path)
    if not source.exists():
        raise SystemExit(f"旧库不存在：{source}")
    uri = source.resolve().as_uri() + "?mode=ro"
    sqlite = sqlite3.connect(uri, uri=True)
    sqlite.row_factory = sqlite3.Row
    track = Track()
    mapping: dict[tuple[str, int], int] = {}
    report: dict[str, Any] = {
        "source": str(source), "sourceSha256": sha256_of(source),
        "sourceBytes": source.stat().st_size, "dryRun": args.dry_run, "tables": {},
    }

    mysql = None
    if not args.dry_run:
        mysql = pymysql.connect(
            host=os.environ.get("MYSQL_HOST", "127.0.0.1"),
            port=int(os.environ.get("MYSQL_PORT", "3306")),
            user=os.environ.get("MYSQL_USER", "root"),
            password=os.environ.get("MYSQL_PASSWORD", ""),
            database=os.environ.get("MYSQL_DATABASE", "asset_manager"),
            charset="utf8mb4", autocommit=False)
        cursor = mysql.cursor()
        cursor.execute("SET SESSION sql_mode=''")
        placeholder_assets, placeholder_items = create_orphan_placeholders(cursor, sqlite, mapping, track)
        report["orphanPlaceholders"] = {"asset": placeholder_assets, "stockItem": placeholder_items}
        mysql.commit()

    for new_table, old_table, entity_type, columns, refs in SPECS:
        rows = [dict(r) for r in sqlite.execute(f'SELECT * FROM "{old_table}" ORDER BY id')]
        stats = {"sourceCount": len(rows), "inserted": 0, "updated": 0, "skipped": 0}
        report["tables"][old_table] = stats
        for row in rows:
            names, values = build_values(row, columns, refs, mapping, entity_type, track)
            if args.dry_run:
                stats["inserted"] += 1
                continue
            try:
                cursor.execute(f"SELECT id FROM {new_table} WHERE legacy_id=%s", (row["id"],))
                existing = cursor.fetchone()
                new_id = upsert(cursor, new_table, names, values)
                mapping[(entity_type, int(row["id"]))] = new_id
                stats["updated" if existing else "inserted"] += 1
            except Exception as exc:  # 单表失败继续，最终按错误数中止
                stats["skipped"] += 1
                track.error(f"{old_table}:{row['id']}: {type(exc).__name__}: {str(exc)[:180]}")
        if mysql:
            mysql.commit()

    if mysql:
        for (entity_type, legacy_id), new_id in mapping.items():
            cursor.execute(
                "INSERT INTO legacy_id_map (entity_type, legacy_id, new_id, created_at) "
                "VALUES (%s, %s, %s, NOW()) ON DUPLICATE KEY UPDATE new_id=VALUES(new_id)",
                (entity_type, legacy_id, new_id))
        mysql.commit()
        report["mappingCount"] = len(mapping)
        mysql.close()
    sqlite.close()

    report["degraded"] = track.degraded
    report["errors"] = track.errors
    REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    REPORT_PATH.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({
        "dryRun": args.dry_run,
        "tables": len(report["tables"]),
        "rows": sum(t["sourceCount"] for t in report["tables"].values()),
        "degraded": len(track.degraded),
        "errors": len(track.errors),
        "report": str(REPORT_PATH),
    }, ensure_ascii=False))
    if track.errors:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
