# 融网学习平台

融网学习平台采用前后端分离单体架构。需求与 UI 原型已经完成，正式工程骨架于 2026-11-13 初始化。

## 目录

- `frontend/`：Vue 3 + TypeScript + Vite 前端。
- `backend/`：Java 17 + Spring Boot + MyBatis-Plus 后端。
- `prototype/`：HTML/CSS/JavaScript UI 原型。
- `docs/`：需求、数据库、API、开发计划与验收文档。

## 本地运行

前端：

```text
cd frontend
npm install
npm run dev
```

后端：

```text
cd backend
mvn spring-boot:run
```

后端已配置 MySQL 数据源，连接信息通过环境变量 `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` 提供，或写入已 gitignore 的 `config/application-local.properties`（不要把真实密码提交进仓库）。MySQL 集成测试需先建立隔离库并把 `COURSE_TEST_DB_URL` 指向它，否则相关用例会跳过。
