# 人情账本项目｜技术选型与部署文档

> 版本：v1.1
> 版本管理：Git 本地仓库管理；源码、配置、文档纳入版本控制，运行时数据、证书、打包产物不提交。

## 一、项目概述

- 项目名称：人情账本（gift-ledger）
- 用途：人情往来登记与统计，最多 5 人内部共享使用。
- 业务要点：登录鉴权、联系人管理、人情记录登记、组合筛选、分组统计、Excel 导出、乐观锁防止多人同时修改覆盖。

## 二、技术栈选型

### 2.1 后端

| 类别 | 选型 | 说明 |
|---|---|---|
| 框架 | Spring Boot 3.x | 可执行 jar 包 |
| ORM | MyBatis-Plus 3.5.x | 原生支持乐观锁、分页、条件构造 |
| 数据库 | MySQL 8.0 | InnoDB，字符集 utf8mb4 |
| 连接池 | HikariCP | Spring Boot 内置 |
| 认证 | JWT（jjwt 0.11.5） | 无状态登录 |
| 密码加密 | Spring Security BCrypt | 不存明文密码 |
| 参数校验 | spring-boot-starter-validation | |
| 工具 | Lombok | |
| 日志 | Logback | Spring Boot 默认 |
| Excel 导出 | EasyExcel | |

明确排除：Redis、消息队列、复杂权限框架、接口文档组件（Swagger / Knife4j 等）。

### 2.2 前端

| 类别 | 选型 | 说明 |
|---|---|---|
| 框架 | Vue3 | |
| UI 组件库 | Element Plus | |
| 构建工具 | Vite | 产物为 `dist` 静态资源包，交由 Nginx 托管 |

### 2.3 部署与容器

- 编排：Docker Compose
- 容器清单（共 3 个）：
  1. `gift-mysql`：MySQL 8.0，独立数据持久化，仅容器内网访问，不对外暴露 3306。
  2. `gift-backend`：Spring Boot 后端，基于 `openjdk:17-jdk-slim` 自建镜像，额外安装 `mysql-client` 以提供 `mysqldump` 用于网页备份；只读挂载证书目录与配置文件，只接收 Nginx 转发请求。
  3. `gift-nginx`：自定义构建镜像（`nginx:alpine` + acme.sh），负责静态资源托管、HTTPS、反向代理、证书自动签发与续期。
- 对外端口：仅 `60020`（HTTPS），无 HTTP 对外入口。
- 访问地址：`https://付费域名:60020`。

### 2.4 证书方案

- 证书来源：Let's Encrypt 免费可信证书。
- 签发方式：acme.sh + DNS 验证，不依赖 80 端口。
- 运行位置：acme.sh 运行在 nginx 容器内部。
- 证书落盘位置：项目当前目录 `./nginx/cert/`（宿主机目录，可直接查看、备份、手动替换）。
- 自动续期：续期成功后执行 `nginx -s reload` 热加载证书。
- 证书文件：`fullchain.pem`、`privkey.pem`。
- 说明：当前无对外 HTTP 端口，证书签发与续期只能走 DNS 验证；DNS 服务商 API 密钥通过容器环境变量注入，不写进代码提交仓库。

## 三、项目目录结构

```
gift-ledger/
├── .gitignore
├── docker-compose.yml
├── docs/
│   └── selection.md          # 本选型与部署文档
├── mysql/
│   └── data/                 # MySQL 数据（不提交）
├── backend/                  # 后端 Spring Boot 源码与打包产物
├── nginx/
│   ├── Dockerfile
│   ├── start.sh
│   ├── conf/
│   │   └── nginx.conf
│   ├── cert/                # 证书目录（不提交）
│   └── html/                # 前端 dist 静态文件
└── frontend/                 # 前端 Vue3 源码
```

## 四、Git 管理约定

1. 仓库管理：整套业务源码、配置文件、文档纳入 Git 版本控制。
2. 不提交内容：MySQL 数据、证书、jar 包、前端 `dist` 与 `node_modules`、环境密钥与本地临时配置。
3. 提交规范：提交描述按实际代码变更概括，区分功能、文档、配置变更。
4. 分支策略（简单版）：
   - `main`：稳定可部署版本。
   - 功能分支：按功能开发，合并到 `main` 后再部署。
5. 部署原则：Git 只管理源码与配置模板；运行时数据、证书、打包产物不提交仓库。
6. 未明确要求时不推送远端。

## 五、部署流程简述

1. 拉取仓库代码到服务器。
2. 按需填入环境变量：域名、DNS 服务商 API 密钥、数据库密码。
3. `docker compose build` 构建自定义 nginx 镜像。
4. `docker compose up -d` 启动整套服务。
5. 容器首次启动自动通过 DNS 校验签发证书，后续自动续期。
6. 防火墙仅放行 `60020` 端口。

## 六、备份策略

### 6.1 服务器定时备份（自动）

- 版本：Git 保留代码与文档版本。
- 运行数据：定时 `mysqldump` 导出数据库。
- 证书：宿主机 `./nginx/cert` 目录单独复制备份。
- 配置：compose 文件、nginx 配置、启动脚本由 Git 托管。

### 6.2 网页一键备份下载（手动）

**功能定位**：管理员在网页上点击按钮，后端即时生成备份压缩包并通过浏览器下载，作为定时备份之外的按需手动导出；备份包不在服务器长期留存。

**备份包内容**（zip）：
1. 数据库全量导出：`mysqldump` 导出的表结构 + 数据 SQL 文件，文件名带时间戳。
2. 配置文件：`docker-compose.yml`、nginx 配置、Dockerfile、启动脚本，以及真实 `.env`（数据库密码、DNS 密钥，如存在）。
3. 证书：`./nginx/cert/` 下的 `fullchain.pem`、`privkey.pem`。
4. 备份信息文件：备份时间、数据库名、应用版本、文件清单。

**后端流程**：
1. 校验登录身份，仅 `admin` 角色可触发。
2. 在后端容器临时目录执行 `mysqldump`，经容器内网连接 `mysql:3306` 导出 `gift_ledger` 库。
3. 汇总数据库 SQL、配置文件、证书，打包为 zip。
4. 以 `attachment` 附件流形式返回浏览器下载，文件名形如 `backup_yyyyMMdd_HHmmss.zip`。
5. 下载完成后清理临时文件，服务器不保留备份包。

**接口约定**：

| 项 | 内容 |
|---|---|
| 接口 | `GET /api/backup/download` |
| 鉴权 | JWT 校验，角色必须为 `admin` |
| 响应 | `application/zip`，`Content-Disposition: attachment` |
| 临时文件 | 下载后即删，不在服务器堆积 |

**前端交互**：
- 「备份下载」按钮仅管理员角色可见，点击后进入 loading，防止重复提交。
- 以 `blob` 方式接收响应，按时间戳生成文件名保存到本地，成功/失败用提示条反馈。

**安全要求**：
- 备份包同时包含证书私钥、`.env` 密码与密钥，属高敏感压缩包，仅管理员可下载。
- 下载链路走 `60020` HTTPS；敏感信息不得写入日志或返回给前端。
- 后端容器对证书目录、配置文件为只读挂载。

## 七、风险备注

- DNS 密钥、数据库密码通过环境变量注入，不得硬编码进配置并提交 Git。
- DNS 验证依赖域名服务商 API 可用性，API 异常会导致证书续期失败。
- 仅开放 `60020`，无 HTTP 入口，访问必须使用 HTTPS。
- 网页备份包含证书私钥与 `.env` 敏感信息，下载后须妥善离线保管；该压缩包不得通过非安全渠道转发。
- 后端镜像需额外安装 `mysql-client`，部署基线中 backend 由官方镜像改为自建镜像。
