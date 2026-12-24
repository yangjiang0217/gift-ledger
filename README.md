# 人情账本（gift-ledger）

家庭内部共享的人情往来登记与统计系统，家里人几个人一起用。支持登录鉴权、三类角色权限、联系人管理、人情记录登记与筛选、分组统计、条目区间核对（和纸质账本对账）、Excel 导出、管理员一键备份下载。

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
- 账号只停用不删除：停用后立即登录不了，之前记的往来记录仍留在库里，随时可以恢复启用
- 自己的密码自己改：在「我的 → 登录密码」里填原密码再设新密码；管理员那侧的「重置密码」只对别人生效，对自己那行是灰的（系统随机生成 12 位，显示一次）
- 自己的姓名与头像也能自己改：「我的」里点头像可选 8 个预置配色，或上传一张照片（前端压到 192×192 后存库，备份时一起带走）
- 所有写操作、登录（含失败）、导出与备份下载都写进操作日志：只有管理员能在「操作日志」里查，日志只增不删，没有清空入口
- 记录只作废不删除：作废后不计入统计、不进导出，列表默认隐藏，可随时恢复
- 记录页「区间核对」：按「第几条到第几条」汇总一段往来，用来和纸质账本逐段对账，可复制成文本
- 记一笔是连续录入：保存后不关窗，日期和方向留着，事由、金额、对象、明细、备注清空，底栏显示「本次已录 N 条」；照纸本一条条敲时不用反复开窗，录完点「完成」。手机上下拉抽屉的底栏钉在底部，点保存不用滑到底
- 往来对象也只停用不删除：日志里引用了对象姓名与地址，删掉就悬空；停用后记账选不到它，历史记录照常显示，可随时恢复启用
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

1. 复制 `.env.example` 为 `.env`，填入数据库密码、JWT 密钥、证书标识（`DOMAIN` / `SERVER_IP`）。
2. 构建前端：`cd frontend && npm install && npm run build`，产物落到 `nginx/html`（不构建则页面为空白）。
3. `docker compose build` 构建后端与 nginx 镜像（后端为多阶段构建，无需本机装 Maven）。
4. `docker compose up -d` 启动三容器，浏览器访问 `https://<服务器IP>:60020`。
5. 防火墙只放行 `60020`（HTTPS），不开放任何 HTTP 端口。
6. 证书为自签名：`nginx` 容器启动时若 `./nginx/cert` 为空，会自动生成带 `subjectAltName` 的自签名证书并写入该目录（宿主机可直接查看、替换、单独备份）。也可在宿主机执行 `./nginx/gen-cert.sh <域名> [IP]` 预先生成。

自签名证书的必然现象：浏览器首次访问会提示「证书无效 / 不是私密连接」，点「高级 → 继续访问」即可；这是自签名方案的成本，换取的是不依赖任何域名与 DNS 密钥。若后续拿到域名与 DNS 权限，把 `nginx/start.sh` 的签发方式替换为 ACME 即可，其余配置不变。

## 演示实例（无后端）

`VITE_DEMO=1 VITE_SINGLE_FILE=1 npm run build` 会产出一个把示例数据内置在浏览器里的单文件 `index.html`，可在没有后端和数据库时完整展示界面与操作（数据存浏览器 localStorage）。该构建仅供演示，正式使用请用默认构建。

## 备份说明

- 管理员在网页点击「一键备份下载」，后端即时打包 zip（数据库 SQL + 配置 + 清单），浏览器下载后临时文件即删，服务器不留存。
- 备份包含证书私钥与敏感配置，仅管理员可下载，下载后须离线妥善保管。
