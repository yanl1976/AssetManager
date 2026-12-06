# 排障手册

文档分工：README 讲功能，DEPLOY 讲部署，本文件讲“怎么查到、踩了什么坑、根因是什么”。

## 1. 本地免依赖启动

```powershell
$env:PATH += ';C:\devtools\jdk17\bin;C:\devtools\maven\apache-maven-3.9.9\bin'
mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=local
```

local profile 使用 H2 内存库，数据与种子账号重启即清空；不得当作生产模式。账号 `admin / local-dev-password`。

注意：启动参数必须是 `-Dspring-boot.run.profiles=local`，`-Dspring.profiles.active=local` 对 spring-boot:run 无效。

## 2. 常见问题排查

| 现象 | 排查顺序 | 处理 |
|---|---|---|
| 登录返回 401 | ① 账号密码是否正确 ② 后端日志是否有 LOGIN_FAIL ③ `system_log` 表 | 密码错误/账号停用会写日志，不记录明文 |
| 页面接口 401 跳登录 | ① localStorage `am_token` ② token 是否过期 ③ 401 拦截 | 重新登录；JWT 过期时间由 `JWT_EXPIRE_MINUTES` 控制 |
| 接口 200 但数据为空 | ① 用户角色与 `manage_*` 数据域 ② 是否执行迁移 ③ `/reports/overview` | 非管理员且数据域为空时按设计返回空集，不是接口故障 |
| 迁移后关联字段为空 | ① `legacy_id_map` 对应记录 ② 旧库该字段是否为 0/空 ③ 报告 degraded | 名称/文本不作为关联键；无稳定 ID 的引用置空并记降级 |
| 备份/上传路径在界面显示容器路径 | ① `UPLOAD_HOST_DIR` / `BACKUP_HOST_DIR` 是否配置 ② `/system/info` | 容器内部路径由 `APP_*_DIR` 配置，展示路径由 `*_HOST_DIR` 配置 |
| 前端页面变了行为没变 | ① 镜像是否带 `--build` 重建 ② 浏览器缓存 | 源码进镜像，发布必须 `--build`；index.html 已禁缓存 |

## 3. 数据库验证 SQL

```sql
SELECT status, COUNT(*) FROM asset GROUP BY status;
SELECT entity_type, COUNT(*) FROM legacy_id_map GROUP BY entity_type;
SELECT COUNT(*) FROM asset_transaction;
SELECT COUNT(*) FROM asset WHERE legacy_id IS NULL;
```

金额与数量均为易变数据：任何报表数字都必须当场查询，禁止引用历史会话数值。

## 4. 探查证据

迁移前的旧系统取证记录见 `docs/探查记录.md`；字段契约见 `docs/数据迁移方案.md` 与 `docs/导入导出模板.md`。结论被推翻时新增条目并标注旧条目失效，不静默删除。
