# SlimAdmin Docker 部署说明（本地打包 + 外部 PostgreSQL）

本目录采用 **本地编译打包 + 极简运行态瘦镜像** 方案（类似若依 / 芋道主流实践）：
- 服务器无需安装 JDK、Maven、Node.js 或 pnpm，也不在服务器消耗内存编译代码；
- 直连外部已有的 PostgreSQL 16+ 数据库，Compose 仅编排 `slim-server`（后端）与 `slim-web`（Nginx + 前端静态产物）；
- 镜像构建仅执行文件 `COPY`，数秒即可完成，且支持按 `IMAGE_TAG` 留存版本并快速回滚。

---

## 目录说明

```text
docker/
├── docker-compose.yml      # 服务编排（slim-server + slim-web）
├── .env.example            # 环境变量模板（部署时复制为 .env）
├── pack.ps1 / pack.sh      # 本地一键打包并将产物归集到 docker/ 的脚本
├── nginx/
│   └── default.conf        # Nginx 反代配置（含 SSE 推流、25MB 上传、version.json 防缓存）
├── server/
│   ├── Dockerfile          # 后端瘦镜像（Temurin 17 JRE + 非 root + 健康检查 + 优雅停机）
│   └── app.jar             # [构建产物，已忽略入库] pack 脚本自动拷贝至此
└── web/
    ├── Dockerfile          # 前端瘦镜像（Nginx 1.27 Alpine）
    └── dist/               # [构建产物，已忽略入库] pack 脚本自动拷贝至此
```

---

## 一、前置准备（仅首次）

1. **初始化外部 PostgreSQL 数据库**：
   - 创建目标库（如 `slim_admin`）；
   - 导入仓库中的 `server/sql/init.sql`（幂等，自动创建 `slim_admin` Schema 与基础数据）；
   - 如需演示数据，可再增量导入 `server/sql/demo.sql`。
2. **确认网络可达**：
   - 若外部 PG 与 Docker 在**同一台宿主机**，`.env` 中 `DB_URL` 的主机名写 `host.docker.internal`，同时确认宿主机 PG 的 `postgresql.conf` 监听 Docker 网桥（如 `listen_addresses = '*'`）且 `pg_hba.conf` 放行 Docker 子网（如 `172.16.0.0/12`）；
   - 若外部 PG 为独立服务器或云 RDS，直接填写内网 IP / 域名，确保防火墙/安全组放行宿主机访问 `5432`。

---

## 二、首次部署步骤

### 1. 本地打包并归集产物

在项目根目录执行（Windows PowerShell）：

```powershell
.\docker\pack.ps1
```

macOS / Linux 可执行：

```bash
./docker/pack.sh
```

执行完成后，产物会自动归集到 `docker/server/app.jar` 和 `docker/web/dist/`。

### 2. 上传到服务器并配置 `.env`

将整个 `docker/` 目录上传至服务器（例如 `/opt/slim-admin`），然后：

```bash
cd /opt/slim-admin
cp .env.example .env
vim .env
```

务必修改 `.env` 中的以下必填项：
- `DB_URL`（切记保留 `?currentSchema=slim_admin&stringtype=unspecified`）
- `DB_USER` / `DB_PASSWORD`
- `SLIMADMIN_SECRET_KEY`（至少 16 位强随机密钥，可用 `openssl rand -base64 32` 生成）
- `WEB_PORT`（对外访问端口，默认 `80`）

### 3. 构建镜像并启动

```bash
docker compose up -d --build
```

查看启动状态与日志：

```bash
docker compose ps
docker compose logs -f slim-server
```

当 `slim-admin-server` 和 `slim-admin-web` 均显示 `healthy` 时即可通过浏览器访问 `http://<服务器IP>:<WEB_PORT>`（初始超管账号 `admin`，默认密码 `1`，登录后请及时修改密码）。

---

## 三、日常更新与版本回滚

### 1. 仅更新后端

```powershell
# 本地打包后端
.\docker\pack.ps1 -OnlyServer
```

将新的 `docker/server/app.jar` 上传覆盖至服务器 `/opt/slim-admin/server/app.jar`，然后执行：

```bash
docker compose up -d --build slim-server
```

> Nginx 已通过 Docker 内置 DNS 动态解析 `slim-server`，仅重建后端时无需重启前端容器。

### 2. 仅更新前端

```powershell
# 本地打包前端
.\docker\pack.ps1 -OnlyWeb
```

将新的 `docker/web/dist/` 同步至服务器 `/opt/slim-admin/web/dist/`（建议先清空旧目录再上传），然后执行：

```bash
docker compose up -d --build slim-web
```

> Nginx 已对 `/index.html` 与 `/version.json` 禁用缓存，发版后在线用户会自动收到右下角刷新提示。

### 3. 按版本号留存与一键回滚

每次正式发版前，可在服务器 `.env` 中将 `IMAGE_TAG` 改为具体版本号（如 `IMAGE_TAG=1.0.2`）再执行 `docker compose up -d --build`。如需回滚，只需将 `.env` 中的 `IMAGE_TAG` 改回旧版本（如 `1.0.1`）并执行：

```bash
docker compose up -d --no-build
```

---

## 四、持久化数据与运行约束

- **附件与 CDC 位点**：默认通过 Docker 命名卷 `slim-uploads`（`/app/uploads`）和 `slim-cdc`（`/app/data/cdc`）持久化，升级重建容器不会丢失数据。若需改用宿主机目录挂载，请按 `docker-compose.yml` 中的注释提前设置目录属主 `1001:1001`。
- **单实例说明**：当前认证会话（Sa-Token 内存模式）、数据监督嵌入式 Debezium CDC 与实时预警 SSE 均为单机有状态组件，请保持 `slim-server` 单实例运行。
- **HTTPS 支持**：`nginx/default.conf` 与 `docker-compose.yml` 均已预留 443 端口及证书挂载配置注释，按需取消注释并放入证书即可启用。
