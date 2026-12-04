# 性能与质量优化报告

日期：2026-11-26。范围：前端首屏与构建产物、后端查询次数与错误处理、回归验证。业务规则与既有接口契约保持不变，未修改数据库表结构与已冻结业务口径。

## 1. 结论摘要

| 维度 | 优化前 | 优化后 | 变化 |
|---|---|---|---|
| 登录页首屏 JS（raw / gzip） | 1,132.82 kB / 364.34 kB | 311.56 kB / 115.12 kB | -72.5% / -68.4% |
| 全量 JS（raw / gzip） | 1,132.82 kB / 364.34 kB | 577.20 kB / 203.26 kB | -49.0% / -44.2% |
| 构建大文件警告（>500 kB） | 有 | 无 | 消除 |
| 教师任务列表 SQL（20 个任务） | 22 条 | 3 条 | -86% |
| 统计接口 SQL（50 名已提交学生） | 55 条 | 6 条 | -89% |
| 学生提交情况 SQL（每页 20 人） | 25 条 | 6 条 | -76% |
| 复练历史 SQL（每页 20 条） | 23 条 | 4 条 | -83% |
| 未知接口响应 | HTTP 500 + 完整异常堆栈日志 | HTTP 404 + 统一 JSON，无堆栈 | 修正语义、降低日志噪声 |
| 后端自动化测试 | 74 项通过 | 74 项通过 | 无回归 |

注：首屏与全量 JS 数字是 2026-11-26 的测量值；此后新增功能（自助注册页、语言包等）抬高了首屏 JS，现值与归因见 [§14](#14-2026-12-04-复核首屏产物体量现状修正-1-与-4-的过期数字)。

## 2. 扫描维度与识别结果

| 维度 | 发现的问题 | 优先级 |
|---|---|---|
| 运行性能 | Element Plus 全量注册，首屏包 1.13 MB；路由同步加载两大视图 | P0 |
| 运行性能 | 教师任务列表、统计、学生提交情况、复练历史存在 N+1 查询 | P0 |
| 资源占用 | 构建/开发服务器在低内存环境易被 OOM 终止（环境因素） | P1 |
| 架构合理性 | 统计模块使用 JdbcTemplate，其余模块用 MyBatis-Plus，风格不统一 | P2（已于 §13 完成） |
| 可维护性 | TeacherView/StudentView 单文件超大、模板单行过长；两视图重复 formatTime 等工具 | P2（暂缓） |
| 可维护性 | 两视图的题型文案不同（“单选”与“单选题”），不能直接抽公共函数 | 说明项 |
| 可观测性 | 未知路径被当服务器异常，输出完整堆栈并污染错误日志 | P1 |
| 用户体验 | 教师发布前缺少完整预览（原 PPT 承诺项，属功能缺口） | 后续功能 |
| 数据访问 | 错题列表使用 `(? IS NULL OR ...)` 写法，索引利用不稳定 | P2（暂缓） |
| 交付质量 | 前端无自动化测试，仅构建 + 手工浏览器回归 | 后续建议 |

## 3. 已实施优化

### 3.1 前端按需注册与路由懒加载（P0）

- 变更：[vite.config.ts](../frontend/vite.config.ts) 引入 `unplugin-vue-components` + `ElementPlusResolver`，按模板实际使用注册组件与指令；[main.ts](../frontend/src/main.ts) 移除 `app.use(ElementPlus)`，保留 `v-loading` 指令显式注册；[router/index.ts](../frontend/src/router/index.ts) 将 `TeacherView`、`StudentView` 改为动态导入。
- 原因：全量注册会把整库打进首屏包；登录页并不需要教师/学生工作区代码。
- 收益：首屏 JS 减少约 72%，构建警告消失；登录页只加载公共运行时、请求层与登录组件。
- 风险控制：保留 `element-plus/dist/index.css` 全局样式，视觉不变；`ElMessage`/`ElMessageBox` 仍由各组件显式导入；项目内不存在 `:is` 动态组件，按需解析无遗漏；已用浏览器逐页回归表格、弹窗、表单、指令。

### 3.2 后端批量查询替代 N+1（P0）

| 位置 | 原实现 | 现实现 |
|---|---|---|
| [TaskService](../backend/src/main/java/com/rongwang/task/service/TaskService.java) 教师任务列表 | 每个任务查一次 `rw_task_question` | [TaskMapper](../backend/src/main/java/com/rongwang/task/mapper/TaskMapper.java) 新增 `questionsByTaskIds`，整页一次查询后按 `taskId` 分组 |
| [StatisticsService](../backend/src/main/java/com/rongwang/statistics/service/StatisticsService.java) 统计 | 每份代表答卷查一次逐题记录 | 代表答卷 ID 集合一次 `IN` 查询 |
| 同上 学生提交情况 | 每名学生查一次 `COUNT(*)` | 按任务一次 `GROUP BY student_id` 汇总 |
| [MistakeService](../backend/src/main/java/com/rongwang/mistake/service/MistakeService.java) 复练历史 | 每条记录一次关联查询 | 整页一次 `IN` 查询，行映射复用 |

- 预期收益：查询次数由随人数/条数线性增长变为与页大小无关的常数；统计接口在 50 人班级由 55 条降至 6 条。
- 风险点：`IN` 列表长度受分页上限约束（`size ≤ 100`，任务每页最多 100 条），当前规模安全；若未来取消分页需改为分批查询。
- 正确性：74 项后端测试全部通过，统计数值与优化前完全一致（提交率 100.00%、平均分 7.00、正确率 100.00%）。

### 3.3 未知路径返回 404 且不打印堆栈（P1）

- 变更：[GlobalExceptionHandler](../backend/src/main/java/com/rongwang/common/exception/GlobalExceptionHandler.java) 新增 `NoResourceFoundException` 处理，返回 `{"code":"RESOURCE_NOT_FOUND",...}` 与 HTTP 404。
- 原因：此前未知接口进入兜底分支，返回 500 并输出完整堆栈，误导排障方向、放大日志量。
- 验证：登录后请求不存在路径得到 404；重启后的日志中不再出现 `Unhandled request exception` 与 `NoResourceFoundException`。

## 4. 构建产物前后对比

优化前：

```text
dist/assets/index-DgkxHTpm.js   1,132.82 kB │ gzip: 364.34 kB
dist/assets/index-CBEQ2dQ5.css    367.77 kB │ gzip:  49.88 kB
(!) Some chunks are larger than 500 kB after minification.
```

优化后：

```text
dist/assets/index.html                          0.63 kB │ gzip:   0.37 kB
dist/assets/index-CBEQ2dQ5.css                367.77 kB │ gzip:  49.88 kB
dist/assets/index-Gg18VYqZ.js                  56.15 kB │ gzip:  19.76 kB
dist/assets/runtime-core.esm-bundler-*.js      67.31 kB │ gzip:  26.29 kB
dist/assets/http-*.js                         188.10 kB │ gzip:  69.07 kB
dist/assets/pagination-*.js                   103.61 kB │ gzip:  34.16 kB
dist/assets/message-box-*.js                  107.79 kB │ gzip:  36.38 kB
dist/assets/TeacherView-*.js                   26.12 kB │ gzip:   7.60 kB
dist/assets/StudentView-*.js                   24.27 kB │ gzip:   7.85 kB
dist/assets/TeacherGradesView-*.js              3.35 kB │ gzip:   1.73 kB
dist/assets/NotFoundView-*.js                   0.50 kB │ gzip:   0.42 kB
```

说明：`pagination`、`message-box` 等分块仅在进入对应页面时加载；登录页实际首屏为 `index + runtime-core + http` 三个分块。

## 5. 回归验证

| 验证 | 方式 | 结果 |
|---|---|---|
| 后端单元与集成测试 | `mvn test`，环境变量指向隔离库 `rongwang_test` | 74 项通过，0 失败 0 错误（AuthService 4、SessionAuthInterceptor 2、AuthControllerWeb 5、CourseMysql 14、QuestionMysql 35、SubmissionMysql 8、TaskMysql 6） |
| 前端类型检查与构建 | `npm run build`（含 `vue-tsc -b`） | 通过，无大文件警告 |
| 教师端浏览器回归 | 登录 → 课程 → 任务列表 → 成绩统计 → 新建题目 | 通过，表格、指标卡、下拉框、复选框、文本域样式正常 |
| 学生端浏览器回归 | 登录 → 错题本 → 错题详情 → 复练 → 历史成绩 → 答卷详情 | 通过，表格、状态标签、可点选项正常 |
| 接口数值回归 | 对比优化前后统计、任务列表、错题详情的响应 | 字段与数值一致 |
| 404 语义 | 登录后访问不存在接口 | 404 + `RESOURCE_NOT_FOUND`，日志无堆栈 |

测试库说明：本机 MySQL 8.0 中新建隔离库 `rongwang_test` 并导入 [001_auth_schema.sql](../backend/sql/001_auth_schema.sql)、[002_learning_schema.sql](../backend/sql/002_learning_schema.sql)，测试未触碰 `rongwang_dev` 开发库。

## 6. 注意事项

1. 新增 Element Plus 组件时，模板中直接写 `el-*` 即可被解析；以字符串或动态方式渲染组件不会自动注册，项目当前不存在此类写法。
2. `v-loading` 指令不属于模板组件，已在 [main.ts](../frontend/src/main.ts) 显式注册；后续新增指令需同样处理。
3. `ElMessage`、`ElMessageBox` 为程序化调用，仍需从 `element-plus` 显式导入（现有代码已如此）。
4. 样式仍使用全量 `element-plus/dist/index.css`（367.77 kB / 49.88 kB gzip），本次未改，避免按需样式遗漏导致视觉异常。
5. 批量查询依赖分页上限（`size ≤ 100`），新增接口若放宽上限需同步改为分批查询。
6. 后端测试必须在 `COURSE_TEST_DB_URL` 指向 `rongwang_test` 时才会执行 MySQL 用例；未设置时相关测试会跳过。
7. 本次未改动业务规则、数据库表结构、接口路径与响应字段，前端与旧版后端兼容。

## 7. 后续建议（按投入产出排序）

| 优先级 | 方向 | 预期收益 | 风险 |
|---|---|---|---|
| 高 | 启用 Element Plus 样式按需（`importStyle: 'css'` 并移除全局 CSS） | 再减少约 50 kB gzip 的 CSS | 需逐页确认 `ElMessage`/`ElMessageBox` 样式被引入 |
| 高 | 教师发布前补完整预览（题干、选项、答案、解析、总分） | 兑现设计承诺，降低误发布风险 | 属新增功能，需回归发布流程 |
| 中 | 拆分 `TeacherView`/`StudentView` 为子组件并抽公共格式化工具（保留双端题型文案差异） | 提升可读性与可维护性，减小单次改动影响面 | 大文件重构，需完整浏览器回归 |
| 中 | 错题列表改动态 SQL，避免 `(? IS NULL OR ...)` 影响索引 | 数据量增长后查询更稳定 | SQL 拼接需严格参数化 |
| 中 | 引入 Playwright 冒烟用例覆盖登录、入课、作答、统计 | 前端回归可自动化 | 需新增依赖与脚本 |
| 低 | 统计模块统一到 MyBatis-Plus 或统一到 JdbcTemplate | 降低风格分裂 | 改动面大、收益有限（已于 §13 完成） |
| 低 | 统一版本号（`package.json` 仍为 0.0.0，Git 标注 v0.1.0） | 发布可追溯 | 无 |

## 8. 变更文件

- [frontend/vite.config.ts](../frontend/vite.config.ts)
- [frontend/src/main.ts](../frontend/src/main.ts)
- [frontend/src/router/index.ts](../frontend/src/router/index.ts)
- [frontend/package.json](../frontend/package.json)（新增开发依赖 `unplugin-vue-components`）
- [backend/.../TaskMapper.java](../backend/src/main/java/com/rongwang/task/mapper/TaskMapper.java)
- [backend/.../TaskService.java](../backend/src/main/java/com/rongwang/task/service/TaskService.java)
- [backend/.../StatisticsService.java](../backend/src/main/java/com/rongwang/statistics/service/StatisticsService.java)
- [backend/.../MistakeService.java](../backend/src/main/java/com/rongwang/mistake/service/MistakeService.java)
- [backend/.../GlobalExceptionHandler.java](../backend/src/main/java/com/rongwang/common/exception/GlobalExceptionHandler.java)

## 9. 2026-12-04 追加优化：Element Plus 样式按需（关闭 §7 第 1 项）

### 9.1 变更

- [vite.config.ts](../frontend/vite.config.ts)：`ElementPlusResolver({ importStyle: false })` 改为 `importStyle: 'css'`，让每个被模板解析到的组件同时引入自身样式（各自已包含 `base/style/css` 与依赖组件样式）。
- [main.ts](../frontend/src/main.ts)：移除全量 `element-plus/dist/index.css`；改为显式引入程序化调用所需的三份样式：
  `element-plus/es/components/loading/style/css`（`v-loading` 指令）、`message/style/css`（`ElMessage`）、`message-box/style/css`（`ElMessageBox`）。

原因：程序化调用（`ElMessage`/`ElMessageBox`/`ElLoading.directive`）不经模板解析，`importStyle: 'css'` 不会为它们注入样式，必须显式引入，否则弹层会无样式。

### 9.2 产物对比

| 维度 | 优化前 | 优化后 | 变化 |
|---|---|---|---|
| 首屏 CSS（raw / gzip） | 379.44 kB / 52.46 kB（单个 index.css） | 94.40 kB / 15.92 kB（`css-*.css` 63.58 kB + `index-*.css` 33.08 kB） | -75.1% / -69.7% |
| 全量 CSS（raw / gzip） | 379.44 kB / 52.46 kB | 141.65 kB / 21.48 kB（按路由分块懒加载） | -62.7% / -59.0% |

登录页首屏只加载入口 HTML 链接的两份样式；`StudentView`/`TeacherView`/分页等样式随路由分块按需加载。

### 9.3 验证

| 验证 | 方式 | 结果 |
|---|---|---|
| 类型检查与构建 | `npm run build`（`vue-tsc -b` + `vite build`） | 通过 |
| 样式覆盖（静态） | 提取模板中全部 `el-*` 标签（20 个），在 `dist/assets/*.css` 中核对选择器 | 19 个命中；`el-option` 无自身样式（由 `.el-select-dropdown__item` 承载，已命中）。`.el-message`、`.el-message-box`、`.el-loading-mask`、`.el-popper`、`.el-overlay-dialog`、`.el-select-dropdown__item` 均命中 |
| 登录页（浏览器实测） | 构建产物 `vite preview` + 真实浏览器读取计算样式 | `.el-button--primary` 背景 `rgb(18,161,130)`、圆角 10px；`.el-input__wrapper` 内阴影描边与内边距正常；表单标签字号 14px |
| 教师工作台与课程页 | 同上 | `.el-table` 表头底色/字重/下边框、`.el-table__empty-text` 颜色、`.el-button` 圆角均与优化前一致 |
| 题库页 | 同上 | 表格 3 行数据、题型下拉、搜索框、分页渲染正常 |
| `ElMessage`（程序化） | 空文本点击「解析预览」触发 `ElMessage.warning` | 元素存在且样式生效：背景 `rgb(253,246,236)`、内边距 11px 15px、`position: fixed`、圆角 10px |
| `ElMessageBox`（程序化） | 点击「重置邀请码」触发确认框后取消 | 宽度 420px、白底、阴影、标题 18px、遮罩 `rgba(0,0,0,0.5)`、按钮齐全 |

未覆盖：学生作答页（`el-radio-group`/`el-checkbox-group`）本次未做浏览器实测，仅由静态样式覆盖确认其 CSS 已随 `StudentView` 分块产出。

### 9.4 注意事项

1. 新增程序化调用的 Element Plus 组件（如 `ElNotification`、`ElDrawer` 的服务式用法）时，必须在 `main.ts` 显式引入对应 `element-plus/es/components/<name>/style/css`，否则无样式。
2. 模板中直接写 `el-*` 的组件由解析器自动带样式，无需额外处理。
3. 确认框按钮文案当时为 Element Plus 默认英文（Cancel / OK），属既有行为（项目未配置中文语言包），与本次样式改动无关；已在 §12 补上中文语言包。
4. 本次未改动业务规则、接口契约与页面结构；后端未改动。

## 10. 2026-12-04 追加优化：错题与提交列表改动态 SQL（关闭 §7 第 4 项）

### 10.1 变更

- [MistakeService.list](../backend/src/main/java/com/rongwang/mistake/service/MistakeService.java)：`courseId`、`status` 两个可选条件由 `(? IS NULL OR col=?)` 改为「参数非空才追加 `AND col=?`」。
- [SubmissionService.studentHistory](../backend/src/main/java/com/rongwang/submission/service/SubmissionService.java)：`courseId`、`taskId` 同样改为动态追加。

拼接内容只有固定 SQL 片段（`FROM … WHERE student_id=?` 与 `AND col=?`），真实值一律经 `?` 占位符绑定，未引入字符串拼接注入面。查询次数、返回字段、排序与分页上限（`size ≤ 100`）均未改变。

### 10.2 验证

| 验证 | 方式 | 结果 |
|---|---|---|
| 编译与自动化测试 | `mvn test` | 101 项通过、0 失败、43 项跳过，与基线一致 |
| 错题列表结果等价 | 在 `rongwang_dev` 真实数据上分别执行旧/新 SQL，对比 `COUNT(*)` 与按 `last_wrong_at DESC, id DESC` 排序后的 id 列表 | 4 组参数组合（courseId×status：全空 / 仅 courseId / 仅 status / 两者）全部一致：7=7、2=2、6=6、1=1，id 顺序一致 |
| 提交历史结果等价 | 同上，排序 `id DESC` | 4 组组合全部一致：3=3、2=2、2=2、2=2，id 顺序一致 |
| 执行计划 | `EXPLAIN`，参数用会话变量传入（避免常量折叠失真） | **当前数据量下新旧计划相同**：均走 `idx_rw_mistake_student_status` / `uk_rw_submission_attempt`；旧写法在提交查询上多一步 `Using where` 过滤。未观察到计划改善 |

结论：本次改动在本机当前数据量（错题 7 行、提交 3 行）下**没有可测量的性能收益**，属于结构性修正——去掉非 sargable 谓词后，可选列（`course_id`/`task_id`/`mastery_status`）在数据量增长时具备被索引利用的条件。收益需在数据量增长后复测确认。

### 10.3 注意事项

1. MySQL 集成测试（Course 14、Question 8、QuestionImport 7、Task 6、Submission 8，共 43 项）因本机 `rongwang` 账号没有 `rongwang_test` 访问权限而跳过，本次未执行；等价性由真实开发库手工对比验证。
2. 新增可选过滤条件时沿用同一写法：固定片段拼接 + 占位符绑定，不要回退到 `(? IS NULL OR …)`。
3. 未改动接口路径、请求参数与响应字段，前端无需调整。

## 11. 2026-12-04 追加优化：教师发布前完整预览（关闭 §7 第 2 项）

### 11.1 变更

全部改动集中在 [TeacherView.vue](../frontend/src/views/TeacherView.vue)，未新增后端接口：

- 任务编辑页新增「发布前预览」按钮与预览对话框，内容为**服务端已保存的草稿**（`GET /teacher/tasks/{id}`，教师接口自带标准答案与解析）：任务名称、说明、题目数量、任务总分、截止时间，以及逐题的题干、题型、分值、选项、标准答案、解析。
- 对话框底部为「返回修改」「确认发布」；未选题目时显示告警「当前任务未选择题目，发布前至少需要一道题。」并禁用「确认发布」。
- 新增 `dirty` 未保存标记：`watch([taskForm, selected], …, { deep: true, flush: 'sync' })` 记录用户改动，`hydrating` 屏蔽加载/回填期间的写入；编辑页在有未保存修改时显示「有未保存的修改」。
- 「发布任务」在 `dirty` 为真时拦截并提示「有未保存的修改，请先保存草稿再发布」。
- 「发布前预览」在 `dirty` 为真时先弹确认框，确认后先保存草稿，再重新读取服务端草稿用于展示，保证预览内容与即将发布的内容一致。

### 11.2 顺带修复的既有缺陷

发布动作发布的是服务端已保存的草稿，而编辑页展示的是未保存的表单内容。此前教师改动题目或标题后直接点「发布任务」，会把**旧内容**发布出去且界面无任何提示。`dirty` 拦截与「先保存再预览」把这条路径闭合。

### 11.3 验证

| 验证 | 方式 | 结果 |
|---|---|---|
| 类型检查与构建 | `npm run build`（`vue-tsc -b` + `vite build`） | 通过 |
| 干净加载不误报 | 打开已保存草稿的编辑页 | 不显示「有未保存的修改」（修复前会误报，见下） |
| 预览内容 | 草稿含 2 题（单选 5.00 分、多选 4.00 分）时点「发布前预览」 | 标题、说明、题目数量 2、任务总分 9.00、截止时间、逐题选项/标准答案/解析全部正确 |
| 未保存拦截 | 修改任务名称后点「发布任务」 | 提示「有未保存的修改，请先保存草稿再发布」，未弹确认框、未发布 |
| 先保存再预览 | 同上状态下点「发布前预览」并确认 | 草稿自动保存，预览显示新标题，页面不再显示未保存提示 |
| 空任务 | 新建草稿未选题时预览 | 显示告警，题目数量 0、任务总分 0，「确认发布」禁用 |
| 发布闭环 | 预览对话框点「确认发布」 | 任务变为「已发布 · 只读」，内容与预览一致，跳转只读任务页 |
| 新建草稿 | 通过界面新建草稿并保存 | 保存后不误报未保存修改 |

验证中发现并修复：初版 `watch` 使用默认 `flush: 'pre'`，回填表单的同步代码结束后回调才排队执行，此时 `hydrating` 已复位，导致**刚打开编辑页就误报「有未保存的修改」**；改为 `flush: 'sync'` 后回填期间的写入被正确屏蔽。

### 11.4 注意事项

1. `dirty` 覆盖任务名称、说明、截止时间、选题与顺序、任务内题目副本内容；未覆盖的编辑入口若后续新增，需要纳入同一 `watch`。
2. `hydrating` 只在 `task-edit` 模式的加载分支内置位，其他模式不改动表单，不会影响 `dirty`。
3. 预览与发布均不改动业务规则：发布后锁定、不可撤回、纠错需复制新任务等约束未变（见 [PRD](PRD.md)）。
4. 本次未改动数据库与接口契约。

## 12. 2026-12-04 追加优化：Element Plus 中文语言包（关闭 §9.4 第 3 项遗留）

### 12.1 变更

[main.ts](../frontend/src/main.ts) 引入 `element-plus/es/locale/lang/zh-cn`，并调用 `provideGlobalConfig({ locale: zhCn }, app, true)`：

- 第三个参数 `true` 把配置写入模块级全局配置，程序化调用的 `ElMessageBox`/`ElMessage` 才会取到中文；仅在模板里包 `el-config-provider` 对它们无效（Element Plus 的 `useGlobalConfig` 在没有当前实例时回退到全局配置）。
- 同时通过 `app.provide` 注入，模板组件（分页、日期选择、空状态等）一并生效，不引入全量 `app.use(ElementPlus)`，不影响 §9 的按需产物。

### 12.2 验证

| 验证 | 方式 | 结果 |
|---|---|---|
| 类型检查与构建 | `npm run build` | 通过 |
| 确认框文案 | 任务编辑页点「发布任务」弹出确认框 | 按钮由 `Cancel / OK` 变为 `取消 / 确定`，标题与正文不变 |
| 入口包体 | 对比构建产物 `index-*.js` | 65.81 kB → 69.72 kB（gzip 22.47 kB → 24.35 kB），增加约 3.9 kB / 1.9 kB gzip（语言包） |

### 12.3 注意事项

1. 新增程序化调用的 Element Plus 组件时，除显式引入样式（§9.4 第 1 条）外无需再做语言配置，全局配置已覆盖。
2. 未改动业务文案；页面自有中文文案不受影响。

## 13. 2026-12-04 追加优化：统一数据访问风格（关闭 §7 第 5 项）

### 13.1 变更

错题、提交、统计三个模块原先用 `JdbcTemplate` + `RowMapper` 手工拼 SQL，与课程、题库、任务模块的 MyBatis-Plus 风格并存。本次全部改为 MyBatis-Plus Mapper：

| 模块 | 新增 Mapper | 新增实体/行对象 |
|---|---|---|
| 错题 | [MistakeMapper](../backend/src/main/java/com/rongwang/mistake/mapper/MistakeMapper.java)（`extends BaseMapper<Mistake>`） | `Mistake`、`PracticeRecord`、`MistakeRow`、`PracticeRow` |
| 提交 | [SubmissionMapper](../backend/src/main/java/com/rongwang/submission/mapper/SubmissionMapper.java)（`extends BaseMapper<Submission>`） | `Submission`、`SubmissionSummaryRow`、`SubmissionAnswerRow` |
| 统计 | [StatisticsMapper](../backend/src/main/java/com/rongwang/statistics/mapper/StatisticsMapper.java) | `StudentRow`、`RepresentativeRow`、`SubmissionCountRow`、`AnswerFlagRow` |

- 服务层（[MistakeService](../backend/src/main/java/com/rongwang/mistake/service/MistakeService.java)、[SubmissionService](../backend/src/main/java/com/rongwang/submission/service/SubmissionService.java)、[StatisticsService](../backend/src/main/java/com/rongwang/statistics/service/StatisticsService.java)）改为只注入 Mapper + `ObjectMapper` + `AnswerGrader`，不再持有 `JdbcTemplate`；SQL 全部为注解式（`@Select`/`@Insert`/`@Update`），可选条件沿用 §10 的 `<if>` 动态拼接，批量 `IN` 沿用 `<foreach>`。
- [TaskMapper](../backend/src/main/java/com/rongwang/task/mapper/TaskMapper.java) 补 `questionById`：错题详情与复练读取任务快照原先走 `JdbcTemplate`，现统一到任务模块 Mapper。
- 排序、分页上限（`size ≤ 100`）、`FOR UPDATE` 行锁、`ON DUPLICATE KEY UPDATE` 错题累加、幂等键查询、代表答卷选取（`total_score DESC, attempt_no DESC`）等语义逐条照搬，未改动表结构、接口路径、请求参数与响应字段。

### 13.2 验证

验证方式：保持用户原有的 8080 实例（旧代码）不动，另起 8081 实例运行重构后代码，两者连同一个 `rongwang_dev`，分别登录后抓取响应逐字节对比。

| 验证 | 方式 | 结果 |
|---|---|---|
| 编译 | `mvn -o -DskipTests compile` | 通过 |
| 自动化测试 | `mvn -o test` | 101 通过、0 失败、43 跳过，与优化前一致（MySQL 集成用例仍因测试库权限跳过） |
| 只读接口等价（基线数据） | 8080 与 8081 各抓 18 个只读接口（错题列表 4 种过滤组合、错题详情、复练题目、复练历史、提交历史 4 种组合、答卷详情、学生任务、学生课程、任务统计、学生提交情况、任务提交列表、教师答卷详情） | 18/18 逐字节一致 |
| 只读接口等价（写入后数据） | 写入冒烟产生新数据后，再抓 23 个接口（含各列表第 2 页、代表答卷、统计、复练历史） | 23/23 逐字节一致 |
| 写入路径 | 在 8081 上执行提交 3 次（全对 / 全错 / 与最高分并列）、幂等重放、同 key 改内容冲突、复练答对与答错、复练幂等与冲突、手动设置掌握状态、参数校验、跨角色越权 | 61 项断言通过；另有 1 项断言失败经核对为脚本预期写错（该错题的复练记录本应为 2 条，基线那 1 条属于另一错题），实际值正确 |

写入路径覆盖到的关键规则：截止前不限次提交并取最高分、并列取最后一次最高分作为代表答卷、幂等键重放返回原答卷且 `created=false`、同键不同内容返回 409、错题按 `ON DUPLICATE KEY` 累加错误次数、复练答对置 `MASTERED` 且不改错误次数、答错回退 `UNMASTERED` 并 +1、`page=0`/`size=101` 返回 400、错题与答卷跨学生访问返回 404、学生访问教师统计与教师访问学生错题返回 403。

收尾：8081 临时实例已关闭；验证期间在 `rongwang_dev` 创建的临时数据（用户 3 个、课程 1 个、任务 2 个、题目 2 道及其提交、错题、复练记录）已按外键顺序删除，库恢复到验证前状态（用户 3、课程 3、题目 13、任务 3、提交 3、错题 7、复练记录 1）。

### 13.3 注意事项

1. 新增 Mapper 沿用现有约定：`@Mapper` + `BaseMapper<T>`，实体标 `@TableName`，列名靠 `map-underscore-to-camel-case` 映射，未改表结构。
2. 行对象用 `SELECT *` 映射，新增列必须同步实体字段，否则该字段静默为 `null`。
3. `findByIdempotency`、`findPractice` 只查必要列（`id`、`task_id`、`request_hash`），返回实体的其余字段为 `null`；服务层只用这三列，后续若要读其他字段需先补列。
4. 未改动业务规则与接口契约，前端无需调整。
5. MySQL 集成测试仍需 `COURSE_TEST_DB_URL` 指向隔离库 `rongwang_test`；本次未执行（当前数据库账号无该库权限），等价性由上面的双实例对比与写入冒烟覆盖。

## 14. 2026-12-04 复核：首屏产物体量现状（修正 §1 与 §4 的过期数字）

### 14.1 现状测量

在当前提交状态上重新执行 `npm run build`（`vue-tsc -b` + `vite build` 通过），入口 HTML 静态加载的分块为：

| 分块 | raw | gzip |
|---|---|---|
| `index-*.js`（入口） | 69.72 kB | 24.35 kB |
| `runtime-core.esm-bundler-*.js` | 67.42 kB | 26.32 kB |
| 共享分块（axios + 登录/注册页用到的 Element Plus 组件） | 276.08 kB | 98.10 kB |
| **首屏 JS 合计** | **413.22 kB** | **148.77 kB** |
| 首屏 CSS（`css-*.css` 63.57 kB + `index-*.css` 33.08 kB） | 96.65 kB | 16.31 kB |
| **首屏 JS + CSS 合计** | **509.87 kB** | **165.08 kB** |

全量 CSS 现为 145.02 kB raw / 24.46 kB gzip（按路由分块），比 §9.2 的 141.65 kB / 21.48 kB 略增，增量来自此后新增的 `CountUp` 等组件样式。

### 14.2 与旧数字的差异及归因

§1 摘要与 §4 产物对比里的「登录页首屏 JS 311.56 kB / 115.12 kB」是 2026-11-26 的测量值，现在已过期：共享分块由 188.10 kB 增至 276.08 kB、入口分块由 56.15 kB 增至 69.72 kB。增量来自报告撰写之后新增的功能，不是 §9 样式按需造成的：

- 自助注册页 [RegisterView.vue](../frontend/src/views/RegisterView.vue)（2026-12-03 开放注册）引入 `el-select`/`el-option`/`el-alert`，与登录页共用同一共享分块；
- §12 的中文语言包（入口 +3.9 kB）；
- 其他入口代码与 `CountUp` 等新组件。

### 14.3 复核：样式按需未增加 JS

把 `ElementPlusResolver` 的 `importStyle` 临时改回 `false` 构建到 `dist-test` 对比：共享分块大小完全一致（276.08 kB raw / 98.10 kB gzip），仅分块名由 `css-*` 变回 `http-*`。说明 §9 的样式按需只减少 CSS，不增加首屏 JS。复核后已还原 [vite.config.ts](../frontend/vite.config.ts) 并删除 `dist-test`，仓库无残留改动。

### 14.4 结论与后续方向

首屏总体积当前为 509.87 kB raw / 165.08 kB gzip；对比 §9 之前的 691.00 kB raw / 167.58 kB gzip，raw 减少约 26%，gzip 基本持平（-1.5%）——原因是后续功能把首屏 JS 抬高了约 100 kB raw。若要继续压首屏，方向是把注册页改为路由懒加载（与登录页拆分 Element Plus 依赖），而不是回退样式按需。





