# AssetManager 企业资产管理系统（重构版）

旧系统 `../_asset_manager` 的现代化重构版本。保留其全部业务能力与真实数据，改用 Spring Boot 3 + Vue 3 + MySQL 8 技术栈，私有化 Docker Compose 部署。

## 技术栈

| 层 | 选型 |
|---|---|
| 后端 | Java 17 / Spring Boot 3 / MyBatis-Plus / Spring Security + JWT |
| 数据库 | MySQL 8.0（全量迁移旧 SQLite 20 张业务表，保留 legacy_id 映射） |
| 前端 | Vue 3 / Vite / Element Plus / Pinia / Vue Router |
| 部署 | Docker Compose（mysql + backend + 前端内置 nginx 容器），宿主机端口按 `docs/生产机端口分配表.md` 分配，不部署独立 nginx |
| 版本 | 根目录 `VERSION` 为唯一版本来源 |

## 全局规范

本项目开发遵守全局规范：`../dev-standards/开发准则.md`。项目特有约定见 `docs/项目约定.md`，由 `../dev-standards/项目约定模板.md` 初始化。全局准则版本：`1.2.0`。

## 目录结构

```text
AssetManager/
  backend/                 Spring Boot 工程
    src/main/java/...      -controller / service / mapper / entity / security / common
    src/main/resources/    -application.yml、db/schema.sql
  frontend/                Vue 3 工程
  scripts/                 旧库迁移脚本（归档资产，非临时脚本）
  docs/                    项目约定、现状分析、探查记录、迁移方案、实施计划、部署排障
  docker-compose.yml       mysql + backend + nginx
  .env.example             配置模板（不含真实密钥）
  VERSION                  版本号唯一来源
```

## 快速开始

```bash
# 1. 复制配置模板并填写本机密码/JWT 密钥
cp .env.example .env

# 2. 启动 MySQL，执行 schema.sql 建表
docker compose up -d mysql
docker compose exec -T mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" asset_manager < backend/src/main/resources/db/schema.sql

# 3. 迁移旧数据（只读旧 SQLite，幂等 upsert）
python scripts/migrate_legacy.py --dry-run
python scripts/migrate_legacy.py

# 4. 启动后端与前端
mvn -f backend/pom.xml spring-boot:run
npm --prefix frontend install && npm --prefix frontend run dev
```

完整部署与回滚步骤见 `DEPLOY.md`，排障见 `DEBUG.md`。

## 生产机容器启动

生产机路径 `/opt/asset-manager`，远端分支为 **`master`**（无 `main`）。SSH 连接参数见 `.env`（`SSH_HOST` / `SSH_PORT` / `SSH_USER` / `SSH_PASSWORD`）。

```bash
cd /opt/asset-manager

# 拉取最新代码（远端分支是 master，不是 main）
git pull origin master

# 重新构建并启动全部容器；VERSION 由根目录 VERSION 文件注入镜像版本
ASSET_VERSION=$(cat VERSION) docker compose up -d --build

# 查看容器状态
docker compose ps

# 查看后端日志
docker compose logs -f backend
```

### 分服务启动 / 重启

```bash
cd /opt/asset-manager

# 仅数据库
docker compose up -d mysql

# 仅后端（代码有改动时加 --build 重新打镜像）
docker compose up -d backend
docker compose up -d --build backend

# 仅前端（前端代码有改动时加 --build 重新打镜像）
docker compose up -d frontend
docker compose up -d --build frontend

# 重启单个服务（不重建镜像）
docker compose restart backend
docker compose restart frontend
docker compose restart mysql
# 重启三个服务（不重建镜像）
docker compose restart backend frontend mysql

# 停止 / 启动全部
docker compose down
docker compose up -d
```

### 数据库初始化与连接

```bash
cd /opt/asset-manager

# 首次建表（schema.sql 为 CREATE TABLE IF NOT EXISTS，可重复执行补缺失表）
docker compose exec -T mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" asset_manager < backend/src/main/resources/db/schema.sql

# 进入 MySQL 命令行（容器外本机操作）
docker compose exec mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" asset_manager

# 执行任意 SQL（不进入交互）
docker compose exec -T mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" asset_manager -e "SELECT COUNT(*) FROM asset;"

# 迁移旧数据（只读旧 SQLite，幂等 upsert）
python scripts/migrate_legacy.py --dry-run
python scripts/migrate_legacy.py
```

服务端口：前端 `9100`、后端 `9200`、MySQL 仅本机 `9300`（详见 `docs/生产机端口分配表.md`）。

## 文档索引

- `docs/项目约定.md`：项目特有规则（数据库、接口、权限、前端、提交规范）
- `docs/现状分析报告.md`：旧系统静态事实与能力清单
- `docs/探查记录.md`：证据与查询过程（EXP 编号，只增不删）
- `docs/数据迁移方案.md`：表映射、关联键、校验 SQL、回滚方式
- `docs/导入导出模板.md`：资产台账 CSV 列契约（冻结版本 1.0.0）
- `docs/实施计划.md`：阶段划分、验收标准与已验证事实
- `docs/UI设计方案.md`：定制企业风格预览与确认记录
- `DEPLOY.md` / `DEBUG.md`：部署与排障

## 当前状态

代码与部署资产已完成并通过本地编译/构建/接口验证；MySQL 实库迁移、Docker Compose 启动与浏览器交互验收需在目标机执行，详见 `docs/实施计划.md`。未完成项不得视为已交付，生产部署需用户单独下达指令。
