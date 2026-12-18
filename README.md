# SlimAdmin

> 基于 **Java 17 + Spring Boot 3.4 + PostgreSQL** 与 **Vue 3 + Vite 6 + TypeScript + Element Plus** 构建的模块化通用后台管理平台。

## 项目概览

- **模块化单体后端**：按领域拆分核心底座与业务模块，支持按需裁剪装配与后续平滑拆分。
- **开箱即用的基础能力**：内置认证鉴权（Sa-Token）、RBAC 权限与多菜单模块、组织架构、系统配置、审批工作流、数据监督等常见中后台能力。
- **多主题与多布局前端**：提供 4 套预设视觉主题、3 种菜单布局（左侧 / 顶部 / 混合）及三档界面密度，支持实时热切换。

## 目录结构

```text
slim-admin/
├── server/          # Java 17 + Spring Boot 3.4 Maven 多模块后端（默认端口 2929）
│   ├── slim-framework/         # 公共底座（响应模型、异常处理、安全与存储封装）
│   ├── slim-module-auth/       # 认证与会话管理
│   ├── slim-module-system/     # 组织权限、菜单、字典、日志与系统配置
│   ├── slim-module-cmpt/       # 低代码组件（数据源、表资源、代码生成、选择弹窗、动态列表）
│   ├── slim-module-flow/       # 审批工作流模块
│   ├── slim-module-supervise/  # 数据监督模块
│   ├── slim-app-demo/          # 业务应用扩展模块示例
│   ├── slim-bootstrap/         # 启动聚合入口
│   └── sql/                    # PostgreSQL 初始化与增量脚本
├── web/             # Vue 3 + Vite 6 + TypeScript + Element Plus 前端工程（默认端口 5173）
├── docker/          # Docker 生产部署配置（本地打包产物 + 瘦镜像 + 外部 PostgreSQL）
├── doc/             # 架构与开发参考文档
└── LICENSE          # Apache-2.0 开源协议
```

## 快速开始

### 环境要求

- JDK 17+ & Maven 3.9+
- PostgreSQL 16+
- Node.js 22+ & pnpm

### 本地启动

1. **初始化数据库**：在 PostgreSQL 中创建数据库（默认 `slim_admin`），导入 `server/sql/init.sql` 完成建表与基础数据初始化（如需演示数据，可增量导入 `server/sql/demo.sql`）；如需自定义本地连接，可将 `server/slim-bootstrap/src/main/resources/application-local.yml.example` 复制为 `application-local.yml`。
2. **启动后端**：
   ```bash
   cd server
   mvn install -DskipTests
   mvn -pl slim-bootstrap spring-boot:run
   ```
3. **启动前端**：
   ```bash
   cd web
   pnpm install
   pnpm dev
   ```

> **生产部署提示**：生产环境请使用 `SPRING_PROFILES_ACTIVE=prod`，通过环境变量配置数据库连接与强随机密钥 `SLIMADMIN_SECRET_KEY`，并及时修改初始默认账号密码。Docker 部署流程详见 [docker/README.md](./docker/README.md)。

## 开源协议

本项目基于 [Apache License 2.0](./LICENSE) 开源。
