# SlimAdmin

> 基于 **Java 17 + Spring Boot 3.4 + PostgreSQL** 与 **Vue 3 + Vite 6 + TypeScript + Element Plus** 构建的模块化通用后台管理平台。

## 模块说明

- `server/slim-framework`：公共基础底座
- `server/slim-module-auth`：认证与会话中心
- `server/slim-module-system`：组织、用户、角色与菜单权限
- `server/slim-bootstrap`：启动入口
- `web/`：前端管理台

## 本地启动

1. 执行 `server/sql/init-pg16.sql` 初始化 PostgreSQL Schema `slim_admin`
2. 启动后端：`cd server && mvn -pl slim-bootstrap spring-boot:run`
3. 启动前端：`cd web && pnpm install && pnpm dev`
