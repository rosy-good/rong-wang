# 题库后端模块验收

日期：2026-11-21。范围：教师题库接口；依据 [PRD](PRD.md) 的课程归属、题型与分值规则。未新增删除、归档或停用策略（Q8 待确认）。
2026-12-03 补充：粘贴文本批量导入（解析预览 + 批量保存），依据 [PRD](PRD.md) 题库章节批量导入规则；格式规范、错误码与上限见 [API 设计](API_DESIGN.md)。
2026-12-03 补充：题库 AI 智能出题（AI 生成题目文本 → 复用导入解析预览 → 教师确认后走既有批量保存），依据 [PRD](PRD.md) 题库章节 AI 出题变更；配置与错误码见 [API 设计](API_DESIGN.md)。

## 实现清单

| 接口（省略 /api/v1） | 功能 |
|---|---|
| POST /teacher/courses/{id}/questions | 新增单选、多选、判断题，201 |
| GET /teacher/courses/{id}/questions | 分页、题型与题干关键词检索 |
| GET /teacher/questions/{id} | 所属教师读取原题详情 |
| PATCH /teacher/questions/{id} | 部分编辑，合并后校验整个题目 |

- 新增 `question` 模块，分为 Controller、Service、Mapper、DTO、实体；复用 Session、CSRF、课程归属检查与统一响应。
- 仅读写 `rw_question`；原题允许编辑，课程归属不可转移，不更新 `rw_task_question`。沿用现有表结构，无需执行迁移 SQL。
- Java BigDecimal 与 MySQL DECIMAL(8,2) 对齐，响应分值为十进制字符串；三位小数拒绝，不自动舍入。
- 多选至少两个正确答案，重复/未知选项拒绝；单选、判断仅一个答案。输入边界、判断题编码和请求示例见 [API 设计](API_DESIGN.md)。
- 同步了 API、数据库、页面对接、开发计划、后端 README 与 AGENTS 自动检查表。业务基线未改变。

## 自动验证

环境：Java 17、MySQL 8.0.43；独立测试实例 127.0.0.1:13361，数据库 `rongwang_test`。使用已有 001、002 脚本建立的完整表结构，未操作 3306 开发库。测试通过 MockMvc 调用实际 Controller、Service、MyBatis 和 MySQL，不替换业务服务或数据库。

配置方法见 [后端 README](../backend/README.md)。设置 `COURSE_TEST_DB_URL`、`COURSE_TEST_DB_USERNAME`、`COURSE_TEST_DB_PASSWORD` 后在后端运行 `mvn test`。题库测试沿用课程测试变量；未设置 URL 时显式跳过集成测试，不能据此认定通过。

| 检查 | 结果与证据 |
|---|---|
| 原有认证及课程回归 | PASS：25 项 |
| 题库集成测试 | PASS：35 项（7 个场景测试、28 个非法输入案例） |
| 三种题型新增、详情与数据库分值 | PASS：包含 0.01、2.50、999999.99 与答案顺序规范化 |
| 课程隔离、题型/关键词组合、分页与空结果 | PASS：只返回当前课程，关键词按字面检索 |
| 未登录、学生、其他教师读取与写入 | PASS：401/403/404，不能取得答案或修改原题 |
| CSRF 保护 | PASS：新增、编辑缺少令牌均拒绝 |
| 非法题型、空题干、非法分值、未知/重复答案、非法选项 | PASS：400，数据库不插入 |
| 部分编辑合并校验 | PASS：保留未提供字段；非法组合不保存；不能转移课程 |
| 已发布任务快照隔离 | PASS：通过 SQL 准备发布任务及快照，编辑原题全部内容后逐字段比较快照未变 |
| 故障注入验证测试有效性 | PASS：临时去掉“多选至少两个正确选项”校验，出现预期失败（应为 400，实际 201）；已恢复校验 |

## 批量导入实现清单（2026-12-03）

| 接口（省略 /api/v1） | 功能 |
|---|---|
| POST /teacher/courses/{id}/questions/import/preview | 粘贴文本解析与校验，不写库，返回逐题结果与全局警告 |
| POST /teacher/courses/{id}/questions/import | 批量保存，任一失败整批不保存（400 IMPORT_INVALID_ITEMS + 逐项错误），成功 201 返回 created |

- 新增纯解析器 `QuestionTextParser`（无 Spring 依赖）：标记行【单选/多选/判断】及 单选题/多选题/判断题 别名、序号前缀、选项分隔符 . 、 ． : ： ) ）、答案 AC 紧凑式与 A、C 分隔式、判断答案 正确/错误/√/×/A/B 归一化、判断题自动选项、默认分值 2/2/4、题干续行、单次 100 题截断与警告。
- 新增通用 `BatchValidationException` + `ItemError`，错误结构融入统一响应；预览复用 `normalizedDraft` 无副作用校验，保存复用 `apply`，逐行 INSERT 在同一事务完成，DECIMAL(8,2) 精度沿用。
- 权限与 CSRF 复用既有链路：学生 403、他师课程 404、无令牌 403；文本上限 100000 字符、保存列表上限 100 道由 `@Size` 兜底。

## 批量导入自动验证（2026-12-03）

环境：同前（真实 MySQL 8，隔离库 `rongwang_test`；`QuestionImportMysqlTests` 与题库测试共用同一套 COURSE_TEST_DB_URL 门禁，未设置时显式跳过）。

| 检查 | 结果与证据 |
|---|---|
| 解析器单元测试 | PASS：14 项（三种题型全字段、四种答案写法、判断归一、默认分值、续行、序号前缀、重复行、未知行、标记前警告、101 题截断、非法答案与分值、空文本） |
| 全量后端测试 | PASS：76 项，0 失败（43 项 MySQL 集成测试按环境变量门禁） |
| 导入集成测试 | PASS：7 项，在 rongwang_test 实际执行 |
| 预览解析归一且不落库 | PASS：3 题解析、判断自动选项、默认分值正确，`rw_question` 计数为 0 |
| 逐项错误与全局警告 | PASS：错误按 index（1 起）逐题返回，标记前文本进入 warnings，不写库 |
| 批量保存与精度 | PASS：201、created 计数、DECIMAL 分值、多选答案按选项顺序归一 |
| 任一非法整批不保存 | PASS：400 `IMPORT_INVALID_ITEMS`，data[0].index 指向出错题，计数仍为 0 |
| CSRF 与越权 | PASS：无令牌 403；学生 403；其他教师课程 404 |
| 上限与空正文 | PASS：101 条、空列表、空文本均 400 `VALIDATION_ERROR` |

## AI 智能出题实现清单（2026-12-03）

| 接口（省略 /api/v1） | 功能 |
|---|---|
| POST /teacher/courses/{id}/questions/ai-generate | 按主题/题型/数量/难度/分值调大模型生成题目文本，复用导入解析与校验，返回 ImportPreview 不写库 |

- 新增 `rongwang.ai` 配置（base-url、model、api-key 均可环境变量覆盖，默认硅基流动 OpenAI 兼容端点与 Qwen2.5-7B-Instruct；密钥只经 `RONGWANG_AI_API_KEY` 注入，不进代码库与数据库）；新增 `AiProperties`、`AiChatClient` 接口与 `OpenAiCompatibleChatClient`（JDK HttpClient，POST {base-url}/chat/completions，Bearer 鉴权，120s 超时）。
- 新增 `AiQuestionService`：密钥为空先返回 503 `AI_NOT_CONFIGURED`；system prompt 约束大模型严格按导入格式输出（【单选/多选/判断】、选项、答案、解析、分值；判断题固定 A.正确 B.错误；只输出题目不加说明）；返回文本直接送既有 `questions.preview(user, courseId, new PreviewRequest(text))`，归属检查、解析、校验、截断警告全部复用，AI 输出非法答案时错误逐题浮现，不写库。
- 错误映射统一 ApiException + 中文提示：401/403→`AI_KEY_INVALID`、402/429→`AI_QUOTA_EXCEEDED`、超时→`AI_TIMEOUT`、网络/非法地址→`AI_UNAVAILABLE`/`AI_BASE_URL_INVALID`、5xx→`AI_SERVICE_ERROR`、空回复→`AI_EMPTY_RESPONSE`、非 JSON→`AI_RESPONSE_PARSE_FAILED`。
- 请求体 `AiGenerateRequest`：topic 1–500 字必填、type 题型白名单、count 1–20、difficulty EASY/MEDIUM/HARD 可选、score 可选两位小数；权限与 CSRF 复用既有链路。AI 生成内容正确性由教师预览把关，与批量导入职责一致。

## AI 智能出题自动验证（2026-12-03）

环境：`AiQuestionWebTests` 为 MockMvc + mock 客户端（无外部网络）；`AiQuestionServiceTests` 用真实 QuestionService 与解析器；`OpenAiCompatibleChatClientTests` 用 JDK 内置 HttpServer（127.0.0.1 随机端口）真实验证请求构造与状态码映射，全程无外部网络依赖。

| 检查 | 结果与证据 |
|---|---|
| 客户端请求构造与状态码映射 | PASS：7 项——路径 /chat/completions、Bearer 头、body 含 model/messages；401/429/500/400、空 choices、非 JSON 各自映射正确 |
| 服务层解析复用与提示词 | PASS：6 项——样例文本三题解析（单选 2.50 分、多选默认 4.00、判断自动选项与默认 2.00）；密钥缺失 503 且不触达客户端；prompt 含主题/题型/数量 10 道/难度中等/分值 3.5；count 缺省 5 道；AI 输出「答案：Z」逐题浮现错误；空回复 502 |
| 接口鉴权、CSRF 与参数校验 | PASS：12 项——未登录 401；缺/错 CSRF 403 `CSRF_INVALID`；空主题、非法题型、数量 0 与 21、非法难度、分值三位小数均 400 `VALIDATION_ERROR`；无密钥 503 且客户端零调用；成功 200 返回预览；客户端异常 502 |
| 全量后端测试 | PASS：101 项，0 失败（43 项 MySQL 集成测试按环境变量门禁跳过） |
| 前端与浏览器 | PASS：`npm run build`（vue-tsc + Vite）通过；题库页「AI 出题」入口、导入页 AI 面板渲染与 `source=ai` 自动定位聚焦、空主题前端校验、无密钥提交显示「未配置 AI 密钥（RONGWANG_AI_API_KEY）」友好提示、粘贴导入示例解析回归均实测通过；未产生数据变更 |

## 未验证范围与下一步

- NOT TESTED：任务创建、发布、自动判分、错题与统计链路由对应模块报告覆盖；快照隔离测试不等于任务发布功能已验收。
- NOT TESTED：大规模数据与性能目标，待 Q11 明确。
- 批量导入前端页面（粘贴、示例、解析预览、分值编辑、移除行、批量保存、逐项错误回显）已于 2026-12-03 完成，`npm run build` 通过；浏览器端到端演示已完成（示例解析 3 行、逐项错误回显等），验证证据见 [审查报告](REVIEW_REPORT.md)。
- AI 出题真实生成效果（大模型实际返回题目）依赖 `RONGWANG_AI_API_KEY` 配置，用户提供硅基流动密钥后可实测；当前已验证配置门禁、解析复用与全部错误映射，未调用真实大模型。

本模块后端验收 PASS。IDEA 重启 `RongwangApplication` 后加载新接口，数据库无需重建。下一阶段是任务草稿、同课程选题、独立快照、发布锁定与复制纠错。
