# 部署手册（Docker Compose 私有化）

## 1. 前置条件

- 目标机已安装 Docker 24+ 与 compose 插件。
- 宿主机已创建两个数据目录（示例）：`/opt/asset-manager/uploads`、`/opt/asset-manager/backups`。
- `.env` 已按 `.env.example` 填写；生产必须替换 `MYSQL_ROOT_PASSWORD`、`MYSQL_PASSWORD`、`JWT_SECRET`（≥32 字节随机串）、`ASSET_ADMIN_PASSWORD`。
- 版本号来源：仓库根 `VERSION`，发布时写入 `.env` 的 `ASSET_VERSION`。
- 端口必须先查 `docs/生产机端口分配表.md`，禁止占用 `80`；生产机不安装独立 nginx，前端容器自带 nginx。

## 2. 首次部署

```bash
cp .env.example .env
# 编辑 .env：改密码/密钥、设置 UPLOAD_HOST_DIR / BACKUP_HOST_DIR 为宿主机路径
ASSET_VERSION=$(cat VERSION) docker compose up -d --build
docker compose ps
curl -I http://localhost:${FRONTEND_HOST_PORT:-9100}/login
```

MySQL 首次启动时自动执行 `backend/src/main/resources/db/schema.sql` 建表。已创建数据卷后再次 `up` 不会重复执行初始化 SQL；新增表需按 `DEBUG.md` 补脚本。

## 3. 数据迁移（在宿主机执行，不进容器）

```bash
python -m pip install bcrypt pymysql
python scripts/migrate_legacy.py --dry-run
# MySQL 仅绑定 127.0.0.1:9300 供宿主机迁移，不对外暴露
MYSQL_HOST=127.0.0.1 MYSQL_PORT=${MYSQL_HOST_PORT:-9300} MYSQL_USER=asset_app \
MYSQL_PASSWORD=<密码> MYSQL_DATABASE=asset_manager \
python scripts/migrate_legacy.py
```

迁移脚本只读旧库，按 `legacy_id` 幂等 upsert，写 `legacy_id_map`。报告落在 `backups/migration_report.json`（含行数、降级与错误明细）。重复执行不会删除已有记录。

## 4. 发布后验证

1. `cat VERSION` 与 `GET /api/v1/system/version` 一致。
2. `docker compose ps` 三容器均 Up，mysql healthy。
3. 浏览器打开 `http://<宿主机>:${FRONTEND_HOST_PORT:-9100}/login`，用管理员账号登录。
4. `GET /api/v1/reports/overview` 返回资产数量与原值合计。
5. 附件上传后检查宿主机 upload 目录；备份后检查宿主机 backup 目录。
6. 异常项如实记录到发布报告。

## 5. 回滚

```bash
docker compose down
# 需要保留数据时不要删除 mysql_data 卷；如需回退代码，checkout 旧提交后
ASSET_VERSION=$(cat VERSION) docker compose up -d --build
```

## 6. 重要说明

- 源码进入镜像，发布必须使用 `--build`，否则会出现“页面变了行为没变”。
- 容器内部路径 `/app/uploads`、`/app/backups` 只用于读写；界面展示的是 `.env` 中配置的宿主机路径。
- 默认管理员口令来自 `ASSET_ADMIN_PASSWORD`，上线前必须改密；禁止在源码或日志中记录口令。
