# 人情账本（gift-ledger）

家庭内部共享的人情往来登记与统计系统，家里人几个人一起用。支持登录鉴权、三类角色权限、联系人管理、人情记录登记与筛选、分组统计、条目区间核对（和纸质账本对账）、Excel 导出、管理员一键备份下载。

## 技术栈

- 后端：Java 17 + Spring Boot 3.2.7 + MyBatis-Plus 3.5.7 + MySQL 8.0 + JWT + EasyExcel
- 前端：Vue 3 + Element Plus + Vite 5
- 部署基线：Docker Compose 三容器（mysql / backend / nginx），对外仅 HTTPS 60020

详细选型、权限模型、备份与安全约定见 [`docs/selection.md`](docs/selection.md)；口令规则的逐条口径与升级步骤见 [`docs/password-changes.md`](docs/password-changes.md)。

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

首次启动自动创建管理员：账号 `admin`，**密码是部署时现生成的 16 位随机口令，不再固定为 `admin123`**。它只在后端启动日志里出现一次：

```bash
docker compose logs backend | grep 初始密码
```

第一次用这串口令登录后，**必须先把密码改成自己的**才能进账本（改之前除改密码外的接口一律拒绝）。旧库升级时先跑 `sql/upgrade_2026_12_user_must_change_pwd.sql`，存量账号也会被要求改一次密码。

角色：

- `admin` 管理员：全部权限，含用户管理、备份下载
- 账号只停用不删除：停用后立即登录不了，之前记的往来记录仍留在库里，随时可以恢复启用
- 自己的密码自己改：在「我的 → 登录密码」里填原密码再设新密码；管理员那侧的「重置密码」只对别人生效，对自己那行是灰的（系统随机生成 16 位，显示一次）
- 密码有强度要求：12–64 位，只能用英文字母、数字和英文符号（中文、全角符号、空格、表情都不行），大写/小写/数字/符号至少占三类，且不能是键盘上连着的一串（`qwe`、`147258369`）、连续数字字母（`123`、`abc`）、重复字符或重复小段、常见弱口令、生日手机号、账号名。不合规时会指出是第几位有问题，密码本身不会显示出来
- 登录时也限制字符：密码框打不进中文、空格、全角符号和表情，后端同样拒；登录**不查强度**，所以老账号的短口令照样能登
- 首登必须改密：初始口令、管理员重置的口令只能用来登录，登录后只能停在「先改一下密码」这一页，改完才进得了账本；改完其它设备上的会话因密码版本号变化立即失效
- 自己的姓名与头像也能自己改：「我的」里点头像可选 8 个预置配色，或上传一张照片（前端压到 192×192 后存库，备份时一起带走）
- 所有写操作、登录（含失败）、导出与备份下载都写进操作日志：只有管理员能在「操作日志」里查，日志只增不删，没有清空入口
- 记录只作废不删除：作废后不计入统计、不进导出，列表默认隐藏，可随时恢复
- 记录页「区间核对」：按「第几条到第几条」汇总一段往来，用来和纸质账本逐段对账，可复制成文本
- 记一笔是连续录入：保存后不关窗，日期和方向留着，事由、金额、对象、明细、备注清空，底栏显示「本次已录 N 条」；照纸本一条条敲时不用反复开窗，录完点「完成」。手机上下拉抽屉的底栏钉在底部，点保存不用滑到底
- 借还是独立的一页：左上「借还」标签进去，专记借出/收回/借入/偿还四类流水，不掺在人情往来里。余额不落库，按对象实时轧：他欠我＝借出−收回，我欠他＝借入−偿还，两者相减是净债权；只记账不配对、不计利息，谁还了多少按笔记一笔就行。借还不进「人情概览」的收支统计
- 往来对象也只停用不删除：日志里引用了对象姓名与地址，删掉就悬空；停用后记账选不到它，历史记录照常显示，可随时恢复启用
- `normal` 录入：可增删改查业务数据
- `viewer` 只读：仅查看，不可增删改，不可访问用户管理与备份；顶部「记一笔」和手机底栏中间的记账按钮都不出现（手机底栏退回四个标签平分）

## 本地验证（裸跑）

1. 启动 MySQL 8.0，导入 `sql/init.sql`，创建应用账号与库。
   导入时建议显式带 --default-character-set=utf8mb4（脚本开头已 SET NAMES utf8mb4 兜底）；漏掉这一步时，客户端会按自身默认字符集执行，表与字段的中文注释会被写成乱码。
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

## 测试与自查（临时栈）

交付实例（部署在 `/data/gift-ledger` 的那套）保持空壳：库里只有首次启动自动创建的 `admin`，不留任何往来对象、记录、借还流水等测试数据。要验证功能不要往交付库灌数据，另起一套临时栈，测完删掉。

```bash
# 起临时栈：独立项目名、独立容器名、库落在 /tmp、对外换 60021
docker compose -p gltest \
  -f docker-compose.yml -f docker-compose.local.yml -f docker-compose.test.yml \
  up -d --build

# 用完清理：摘掉容器与网络，再删临时库目录与临时证书
docker compose -p gltest \
  -f docker-compose.yml -f docker-compose.local.yml -f docker-compose.test.yml \
  down
sudo rm -rf /tmp/gift-test-mysql /tmp/gift-test-cert
```

`docker-compose.test.yml` 只覆盖容器名、MySQL 数据目录（`/tmp/gift-test-mysql`）、证书目录（`/tmp/gift-test-cert`）与对外端口（`60021`），其余与服务基线一致，因此临时栈跑的是同一份镜像与同一份前端产物。

判断交付实例是否干净，看这四个数就够：

```bash
docker exec gift-mysql mysql -uroot -p"<.env 里的 MYSQL_ROOT_PASSWORD>" -N -e "
select 'gift_record',count(*) from gift_ledger.gift_record
union all select 'contact',count(*) from gift_ledger.contact
union all select 'op_log',count(*) from gift_ledger.op_log
union all select 'sys_user',count(*) from gift_ledger.sys_user;"
```

期望只有 `sys_user 1`，其余三张表都是 0。

## 演示实例（无后端）

`VITE_DEMO=1 VITE_SINGLE_FILE=1 npm run build` 会产出一个把示例数据内置在浏览器里的单文件 `index.html`，可在没有后端和数据库时完整展示界面与操作（数据存浏览器 localStorage）。该构建仅供演示，正式使用请用默认构建。

## 导入与导出 Excel

「往来记录」页右上角就是一对出入口：`导出 Excel` 与 `导入 Excel`。

- **导出**：按当前筛选条件导出，只含未作废的记录，按日期升序；11 列依次为「日期、往来对象、对象地址、记录类型、借还类型、方向、事由、类型、金额、明细、备注」。
- **导入**：认的就是上面这套列序（表头文字不参与匹配，按列号对齐），也接受自己按这个顺序填的表格（把自己导出的文件再导回去，账已经在库里，会被判成重复）。
- 导入不是批量写库，而是**逐行按手工录入的方式建账**：对象按「姓名 + 地址」定位，已有就复用、没有就先建档，记录走与页面「记一笔」同一个服务，所以权限、字段归一、对象唯一性校验和操作日志（每条一笔 `新增往来`、新建对象记 `新增对象`，整批记一条 `导入`）都与人一条条录进去完全一致。
- 导入分两步走：**先整张表校验一遍**，只要有一行不合格、或者跟已有账重复，就整批不导，返回不合格的行号与原因，库里一行不写、也不建对象；全部合格才开始落库。落库阶段若仍有异常，会单独列出（明细最多 500 条，失败行数是真实值）。
- 导入**会判重**：对象、日期、事由三样都一样就算同一笔（方向不同不算重复，同一天给同一个人一送一收两笔都保留；借还记录按借还类型区分）。既跟库里已入账的记录比，也和本表其他行比，撞上一笔就整批不导，并逐行报出来跟哪一行、哪一笔重了。已作废的记录不算账，不参与判重。
- 校验在建对象之前就做完，失败的行不会在库里留下孤立对象。
- 单个文件上限 10MB；只支持 `.xlsx` / `.xls`，只读账号不能导入。

## 备份说明

- 管理员在网页点击「一键备份下载」，后端即时打包 zip（数据库 SQL + 配置 + 清单），浏览器下载后临时文件即删，服务器不留存。
- 备份包含证书私钥与敏感配置，仅管理员可下载，下载后须离线妥善保管。
