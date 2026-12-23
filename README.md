# 人情账本（gift-ledger）

家庭内部共享的人情往来登记与统计系统，最多 5 人使用。支持登录鉴权、三类角色权限、联系人管理、人情记录登记与筛选、分组统计、Excel 导出、管理员一键备份下载。

## 技术栈

- 后端：Java 17 + Spring Boot 3.2.7 + MyBatis-Plus 3.5.7 + MySQL 8.0 + JWT + EasyExcel
- 前端：Vue 3 + Element Plus + Vite 5
- 部署基线：Docker Compose 三容器（mysql / backend / nginx），对外仅 HTTPS 60020

详细选型、权限模型、备份与安全约定见 [`docs/selection.md`](docs/selection.md)。

## 目录说明

| 路径 | 说明 |
|---|---|
| `backend/` | Spring Boot 后端源码 |
| `frontend/` | Vue3 前端源码，构建产物输出到 `nginx/html` |
| `nginx/` | 静态托管、HTTPS、证书与反代配置 |
| `sql/init.sql` | 建表脚本 |
| `docker-compose.yml` | 生产编排基线 |
| `.env.example` | 环境变量模板 |

## 默认账号

首次启动自动创建管理员：`admin` / `admin123`，上线后请立即在「用户管理」中修改密码。

角色：

- `admin` 管理员：全部权限，含用户管理、备份下载
- `normal` 录入：可增删改查业务数据
- `viewer` 只读：仅查看，不可增删改，不可访问用户管理与备份

## 本地验证（裸跑）

1. 启动 MySQL 8.0，导入 `sql/init.sql`，创建应用账号与库。
2. 后端：在 `backend/` 目录用环境变量指定数据库连接后 `mvn package`，运行 jar：

   ```bash
   SERVER_PORT=8088 \
   MYSQL_HOST=127.0.0.1 MYSQL_PORT=3306 \
   MYSQL_USER=gift_user MYSQL_ROOT_PASSWORD=<密码> \
   MYSQL_DATABASE=gift_ledger \
   java -jar target/gift-ledger-backend-1.0.0.jar
   ```

3. 前端：`frontend/` 目录 `npm install` 后 `npm run build`，产物落到 `nginx/html`。
4. nginx 托管 `nginx/html`，并将 `/api/` 反向代理到后端 8088。

## 生产部署（Compose 基线）

1. 复制 `.env.example` 为 `.env`，填入付费域名、数据库密码、DNS 服务商 API 密钥。
2. `docker compose build` 构建自定义 nginx 镜像。
3. `docker compose up -d` 启动三容器。
4. 防火墙仅放行 `60020`（HTTPS），无 HTTP 对外入口；证书由 acme.sh 走 DNS 验证签发并自动续期。

## 备份说明

- 管理员在网页点击「一键备份下载」，后端即时打包 zip（数据库 SQL + 配置 + 清单），浏览器下载后临时文件即删，服务器不留存。
- 备份包含证书私钥与敏感配置，仅管理员可下载，下载后须离线妥善保管。
