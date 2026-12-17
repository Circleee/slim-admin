# SlimAdmin 项目开发规范（AGENTS.md）

本文件记录 `slim-admin` 仓库已确认的架构边界、UI 交互规范与工程约束，所有后续开发与修改均须严格遵守。

---

## 1. 项目范围与目录约定

- **根目录结构**：
  - `server/`：Java 17 + Spring Boot 3.4 Maven 多模块模块化单体后端（`slim-framework` 公共底座、`slim-module-auth` 认证、`slim-module-system` 系统管理、`slim-module-cmpt` 低代码组件、`slim-module-flow` 审批流、`slim-module-supervise` 数据监督、`slim-app-demo` 业务应用示例、`slim-bootstrap` 启动聚合），采用模式 A（单后端多模块，统一暴露 `2929` 端口，详见 `doc/后端多应用模块化开发指南.md`）
  - `web/`：Vue 3 + Vite 6 + TypeScript + Element Plus + Pinia + Sass + Vitest 前端工程
  - `doc/`：需求与架构文档（含 `后端多应用模块化开发指南.md`）
  - `start-all.ps1`：极简一键启动脚本（在当前终端窗口新建后端与前端两个标签页，不堆砌多余检测逻辑）
- **平台范围**：
  - 统一后台管理平台（首页、组织与权限、多菜单模块、系统配置、日志监控、个人中心），并内置低代码组件、审批流与数据监督三类通用引擎；通过「菜单权限」中的多菜单模块统一支撑管理后台与多个独立前台应用，**不保留**旧应用管理中心与子应用工作台外壳。
- **认证与数据库**：
  - 数据库使用 PostgreSQL 16+ 独立 Schema `slim_admin`（开发环境默认连接 `127.0.0.1:5432/slim_admin`，支持通过环境变量或 `application-local.yml` 覆盖）。
  - 暂不接入 Redis 与 RabbitMQ，Sa-Token 使用内置内存会话。
  - **仅使用普通账号 + BCrypt 密码加密存储**，不要引入 SM3、PKI 证书等登录方式；初始账号与重置密码默认密码统一为 `1`。
- **后端分层与工程约束**：
  - 模块依赖保持单向：`framework` ← `auth` ← `system` ← `cmpt` / `flow` / `supervise` / 业务应用，**`system` 不得反向依赖上层模块**，需要联动时通过 Spring 事件解耦（如删除角色发布 `RoleDeletedEvent`）。
  - 新增或重构业务模块时，**Controller 层仅负责参数校验、鉴权注解与响应封装，严禁在 Controller 中直接注入 `*Mapper`、挂 `@Transactional` 或跨 Controller 互相注入**，所有业务规则、数据权限 `@DataScope` 与事务均下沉至 Service 层。
  - 环境配置严格按 `dev` / `test` / `prod` profile 隔离，生产环境必须通过环境变量提供数据库连接与高强度 `SLIMADMIN_SECRET_KEY`，并收紧 Swagger、Actuator 与 CORS 白名单。

---

## 2. UI 与交互强制规范

### 2.1 表单、抽屉与弹窗按钮文案（强制）
- **所有表单页面、侧滑抽屉（`el-drawer`）和模态弹窗（`el-dialog`）的主提交按钮，统一直接写 `保存`**（次按钮写 `取消`）。
- **禁止**写成「保存权限配置」「保存角色」「保存至数据库」「保存个人资料」「更新密码」「保存提交」等冗长变体。

### 2.2 字体、字号与表格尺寸
- **全局字体**：全站（含 Element Plus 组件、输入框、按钮、表格）统一使用 **微软雅黑**（`'Microsoft YaHei', '微软雅黑', sans-serif`）。
- **字号与密度**：默认标准密度对齐 Element Plus 原生比例（字号 `14px`、表格单元格 `8px 0`、控件高 `32px`）；支持在主题抽屉实时切换三档密度：**紧致**（`13px` / `6px 0` / `30px`）、**标准**（`14px` / `8px 0` / `32px`）、**舒适**（`14.5px` / `11px 0` / `36px`）。
- **Element Plus 表格与控件**：列表页面保持 Element Plus 原生默认舒展尺寸，**不要**给表格内的 `<el-tag>`、行内操作 `<el-button>` 或查询栏控件强行加 `size="small"`，也不要强行压窄表格单元格 `padding`。

### 2.3 布局、菜单与主题
- **页面满宽**：系统首页、个人中心及所有业务管理页默认 **100% 宽度**，禁止人为加 `max-width` 导致大屏右侧留白。
- **导航菜单**：
  - 必须使用 `<el-menu>` + `<el-sub-menu>` 实现真实的**二级可折叠菜单**（支持左侧垂直、顶部水平、顶+左混合 3 种布局）。
  - **不要**在侧边菜单顶部内嵌搜索框；菜单检索统一使用顶栏的**快捷搜索菜单**入口（`MenuSearchModal`，支持 `⌘K` / `Ctrl+K` 唤起，按菜单名称、拼音首字母或路径匹配），不要再额外新增其他全局搜索面板。
- **顶栏右上角**：
  - 保持清爽，从左到右仅放置：**快捷搜索菜单入口**、**消息通知铃铛**（`NotificationBell`，展示未读数并可跳转我的消息）、**个人头像区域**，不要再堆叠其他按钮；
  - 直接点击头像/姓名跳转个人资料编辑页（`/profile`）；
  - 悬停下拉菜单内放置：个人资料编辑、**主题布局**（抽屉标题为 `主题配置`）、退出登录（不提供暗色模式切换）。
- **视觉主题预设**：
  - 仅保留 4 套风格：**精密工业灰**（默认）、**东方温润纸**、**琉璃轻拟态**、**翡翠敏捷云**，**不要**在界面或配置中展示数字编号（如 `02 / STYLE 02`）。

### 2.4 界面文案与通用平台定位（强制）
- **通用管理平台定位（禁止行业话术）**：`slim-admin` 是**通用后台管理平台**，所有页面字段、表格列、表单标签、示例占位符与初始化种子数据，一律使用通用企业/组织管理术语（如 `机构类型`、`机构简称`、`集团总部`、`研发中心`、`协同办公`），**严禁**出现特定垂直行业或定制客户的专属术语。
- **自然中文业务文案**：所有面向用户的列表标题、副标题、表单标签与提示语统一使用简洁中文，列表记录总数统一写 `共 N 条`（如 `共 {{ total }} 条`）。
- **禁止暴露表名与调试信息**：严禁在前端界面出现数据库 Schema / 表名（如 `slim_admin.sys_user`、`slim_admin.sys_role`、`slim_admin.sys_org`）、英文开发调试计数（如 `2 users`、`records`、`PG real-time`）以及底层实现术语（如 `PostgreSQL`、`BCrypt`、`permCode`、`Element Plus Icon`、`实时入库` 等）。

---

## 3. 构建与验证命令

- **后端全量编译、静态规范检查（Checkstyle）、测试并安装子模块**：
  ```powershell
  cd server
  mvn clean install
  ```
  *(如需一键整理 Java 导入顺序与基础格式，可运行 `mvn spotless:apply`；本机个性化开发配置可复制 `server/slim-bootstrap/src/main/resources/application-local.yml.example` 为 `application-local.yml`。)*
- **前端提交前必过校验（ESLint + Prettier 格式检查 + Vitest 单元测试 + TypeScript + Vite SFC 模板编译构建）**：
  ```powershell
  cd web
  pnpm check
  ```
  *(修改任何 `.vue` 模板或执行 `pnpm format` 后，严禁只跑 `pnpm typecheck`，必须通过 `pnpm build` / `pnpm check` 验证 Vite SFC 编译零报错。)*

---

## 4. 协作与运行约束（强制）

- **全新项目原则（禁止兼容性与兜底代码）**：当前项目是**全新项目**，没有历史老库与旧版本包袱。开发与重构时**严禁**编写历史兼容代码、旧字段/旧编码/旧路由重定向兼容、启动时自迁移 `CREATE TABLE` / `ALTER TABLE` / 覆写种子数据的 `ApplicationRunner`、以及掩盖真实错误的无意义兜底逻辑（如 `catch (Exception ignored)` 吞错或把接口失败伪装成 `0`/空数据）；表结构与初始数据统一由 `server/sql/init.sql` 和 `server/sql/demo.sql` 维护，改动直接一步到位。
- **不要主动启动后台服务**：除非用户明确要求，否则不要自行启动后端服务（如 `mvn spring-boot:run`）或前端开发服务（如 `pnpm dev`）；开发与修改后仅运行编译、测试及静态校验命令，服务启停由用户自行管理。
- **不要主动询问 Git 操作**：任务完成后直接汇报改动与校验结果，不要主动询问是否需要 `git commit`、`git push`、查看 `git status/diff` 或切分支等 Git 操作；仅在用户明确要求时再执行相关操作。
