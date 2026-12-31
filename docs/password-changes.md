# 口令相关改动清单（未推送，本地 main 领先 origin 3 个提交）

> 范围：`db79685..HEAD`，口令部分 26 个文件、+1781 / −55，限速部分另加 10 个文件。全部只落在本地仓库，未 push、未部署，60020 交付实例未被改动。

## 1. 提交一览

| 提交 | 做了什么 | 影响面 |
| --- | --- | --- |
| `41c39d3` | 改密码加强度校验并只收英文字符：12 位起、四类占三类，拦键盘连排/连续数字字母/重复块/弱口令、拦中文与空格；登录侧只判字符不判强度 | 策略引擎 + 前端镜像 + 改密弹窗/「我的」页 + 登录页 |
| `68c66fa` | 首登必须改密：初始口令改为部署时随机生成，改完才放行 | 建表/升级 SQL + 拦截器 + 强制改密页 + 用户管理 |
| 最新一条 | 登录失败限速：账号 5 次锁 3/10/30 分钟、设备 10 次锁 10 分钟、全站递增延迟 1/2/4/8/16 秒（超档转 429），三层都不看 IP | 限速计数器 + 登录入口 + 前端设备标识 + 配置/单测/文档（见 `docs/login-rate-limit.md`） |

## 2. 规则口径（设置新密码时生效）

| 项目 | 口径 |
| --- | --- |
| 长度 | 12–64 位 |
| 合法字符 | 仅 `0x21–0x7E` 可见英文字符；中文、全角、emoji、空格、制表符全拒 |
| 字节上限 | UTF-8 不超过 72 字节（BCrypt 只认前 72 字节，限制英文字符后仅作兜底） |
| 字符类别 | 大写 / 小写 / 数字 / 符号，至少占三类 |
| 键盘路线 | 横、竖、斜（含小键盘、八方向）3 连起即拒，最长识别 8 位 |
| 连续数字 | 步长 ±1 与 ±2 等差，3 连起即拒（`123`、`321`、`135`） |
| 连续字母 | 步长 ±1，3 连起即拒（`abc`、`zyx`） |
| 重复 | 同字符 3 连；整串由 ≤4 位片段重复而成 |
| 弱口令 | 常见弱口令字典；尾部数字/符号会先剥掉再查（`qwertyuiop12` 命中） |
| 日期/手机号 | 整串**完全等于** 8 位日期或 11 位手机号才拦 |
| 账号/姓名 | 整串等于账号名（忽略大小写）或姓名时拦 |
| 报错 | 只回「规则码 + 起止位置」，不回密码片段与明文；前端按位置标红、不合规时保存置灰 |

## 3. 登录侧与设置侧的差异

| 环节 | 判定 |
| --- | --- |
| 登录 | 只判字符（同 `0x21–0x7E`），命中即 400「密码只能用英文字母、数字和英文符号，不能有中文、空格、全角字符或表情」，并记一条失败日志 |
| 登录 | **不判强度**：长度、连排、弱口令一律不管，老口令照常能登 |
| 改密码 / 重置 / 新建 | 字符 + 完整强度策略 |

## 4. 首登改密机制

- 新字段 `sys_user.must_change_pwd`（`1` 必须改 / `0` 正常）。
- 置 1 的三个入口：首次部署生成的管理员、管理员新建账号、管理员重置他人密码。
- 置 1 期间拦截器只放行 `GET /api/auth/me`、`GET /api/auth/keepalive`、`PUT /api/users/me/password`，其余接口返回 `403 首次登录请先修改密码`。
- 前端：登录响应带 `mustChangePwd`，直接跳独立页 `/first-change`；路由守卫把其它路径弹回该页；改完清标记 + 密码版本号 +1，其它设备会话立即失效。
- 初始管理员不再用 `admin123`：部署时 `PasswordGenerator` 现生成 16 位随机口令（字符集去掉 `0O1lI`，自身必须过策略），只在启动日志打印一次（`docker compose logs backend | grep 初始密码`）。

## 5. 文件分类

**后端（`backend/src/main/java/com/giftledger/`）**

- `common/PasswordPolicy.java`（策略引擎，503 行）、`common/PasswordPolicyException.java`、`common/PasswordGenerator.java`
- `common/GlobalExceptionHandler.java`（策略异常 → 违规列表）
- `dto/ChangePasswordRequest.java`（`@Size(max=200)` 兜底，长度交策略）、`dto/LoginResponse.java`（`mustChangePwd`）
- `entity/SysUser.java`（`mustChangePwd`）、`config/DataInitializer.java`（随机初始口令 + 待改密）
- `security/JwtInterceptor.java`（待改密白名单）、`service/SysUserService.java`（校验、16 位随机口令、标记流转）、`service/impl/AuthServiceImpl.java`（登录字符拦截 + 标记返回）
- 单测：`common/PasswordPolicyTest.java`（17 条）

**前端（`frontend/src/`）**

- `utils/passwordPolicy.js`（策略镜像 + 中文文案 + 位置计算）
- `components/ChangePasswordDialog.vue`、`views/MobileMe.vue`（边输边校验、位置标红、保存置灰）
- `views/FirstChangePassword.vue`（新增强制改密页）、`router/index.js`（守卫）、`api/request.js`（403 自动送回）
- `views/Login.vue`（剔非法字符 + 跳转）、`views/Users.vue`（重置/新建提示）、`mock/demoAdapter.js`（演示适配）

**SQL / 文档**

- `sql/init.sql`（`must_change_pwd` 列）、`sql/upgrade_2026_12_user_must_change_pwd.sql`（幂等，自带 `USE gift_ledger`）
- `README.md`、`docs/selection.md`（默认账号、登录侧口径、改密与重置口径）

## 6. 升级 / 上线步骤（60020）

1. 先跑 `sql/upgrade_2026_12_user_must_change_pwd.sql`（幂等，重复执行不报错）——补列，并把存量账号全部标为待改密。
2. 只替换 jar 与前端产物，不清库、不动 `mysql/data`。
3. 上线后每人首次登录都会停在改密码页：先把 `admin123` 这类口令换成自己的合规口令，再进账本。
4. 回滚：换回旧 jar 与旧前端即可；新增列旧版本不读，不影响运行。

## 7. 测试证据

- 单测 17 条全绿（长度/类别/键盘/序列/重复/弱口令/日期手机号/账号名/字节上限/字符合法性/登录侧判定）。
- Java↔JS 差分：3883 条常规样本 + 2047 条中英混排样本，签名零差异。
- 临时栈 60021 端到端：改密链路 20 项、字符拦截 9 项、登录侧 6 项全过；首登改密链路初次 14 项 + 重置复核 3 项全过（含旧 token 401、初始口令作废、重置后再次强制）。
- 界面实测：强制改密页弱口令第 6–8 位标红且按钮置灰；合规后跳 `/stats`；直接敲 `/records` 被守卫弹回。
- SQL：升级脚本连跑两遍幂等；全新库只跑 `init.sql` 能建出带 `must_change_pwd` 的 `sys_user`。

## 8. 已知取舍（不是缺陷，是有意为之）

- 12 位下限成立后，`DATE_LIKE` / `PHONE_LIKE` 永远无法单独触发（8 位或 11 位整串必然先撞长度规则），保留为兜底死规则。
- 「等于姓名拼音」未实现：无拼音库，只比账号名（忽略大小写）与姓名原文。
- 登录侧收紧后，存量口令含中文、空格、全角的老账号会登不进去，出路是管理员在「用户管理」重置密码（生成 16 位英文口令，本人再改）。
- 升级脚本把**所有**存量账号标为待改密，即使原口令已经合规，相当于全家人各改一次密码。
