# A 模块验收讲稿：认证与公共基座

负责人：A（组长）。预计讲述 8–10 分钟 + 现场演示 3 分钟。
规则依据：[PRD](../PRD.md)、[功能清单](../FUNCTION_LIST.md)、[接口设计](../API_DESIGN.md)、[数据库设计](../DATABASE_DESIGN.md)。
分工背景见 [TEAM_ASSIGNMENT](../TEAM_ASSIGNMENT.md)。

> 使用说明：正文按讲述顺序写成，可直接照读；【】内是操作提示不念出来。演示命令中的账号密码使用初始化 SQL 预创建的演示账号，现场替换，不在任何文档写真实凭据。

---

## 一、功能概述（约 1 分钟）

我负责的是整个平台的认证与公共基座，一句话概括：**用户如何安全地登录，以及每一个请求如何被统一地拦截、校验和返回**。

具体覆盖四块：

1. 账号登录、退出与自助注册。账号可由平台维护者通过初始化 SQL 预创建，也可自助注册（演示版起开放）；注册时选定教师或学生单角色且不可更改，默认启用；支持启用/禁用，不做管理员界面。
2. 会话与请求安全。基于 Session 的登录态管理，全站登录拦截，业务写请求的 CSRF 防护。
3. 公共约定。全站统一的响应结构、分页结构和错误处理，B、C、D 三个业务模块的所有接口都复用这套约定。
4. 前端基座。Axios 封装、Pinia 用户状态、路由守卫、登录页和应用外壳。

这一层的特点是：代码量不大，但它是其他三个模块的地基——他们的每一次权限校验、每一个错误返回、每一次提交幂等，都建立在我这层的机制上。

## 二、现场演示路径（约 3 分钟）

【先启动后端 `mvn spring-boot:run`、前端 `npm run dev`，浏览器开 DevTools】

1. **正确登录**：用预创建的教师账号登录 → 进入教师课程页。【指 DevTools → Application → Cookies：出现 `JSESSIONID`，HttpOnly 打勾】
2. **自助注册**：退出后在登录页点「立即注册」→ 填账号、显示名、选学生、密码与确认密码 → 注册并登录 → 自动进入学生课程页，右上角显示新账号。【注册成功即已登录，Network 可见 `POST /auth/register` 后跟随 `GET /auth/me`】
3. **重复注册与校验拦截**：再注册同一账号 → 提示「该账号已被注册，请更换账号」；密码填 5 位 → 提示「密码至少需要 6 位」；两次密码不一致 → 提示不一致。
4. **错误密码 / 未知账号**：退出后分别用错误密码、不存在的账号登录 → 都提示「账号或密码不正确」，两种情况报错完全一样。
5. **禁用账号**：用已禁用的演示账号登录 → 提示「该账号已禁用，请联系平台维护者」。【禁用由维护者执行 `UPDATE rw_user SET status='DISABLED'` 预先准备】
6. **刷新恢复身份**：登录后按 F5 刷新页面 → 不掉登录态。【Network 里可见 `GET /auth/me`】
7. **退出失效**：点退出 → 回登录页；再手动访问业务地址 → 被守卫弹回登录页。

【切终端，演示服务端防线——证明安全不依赖前端】

```bash
# ① 未登录直接调受保护接口 → 401 UNAUTHENTICATED
curl -i http://localhost:8080/api/v1/auth/me

# ② 登录请求空用户名 → 400 VALIDATION_ERROR「请输入账号」
curl -i -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" -d '{"username":"","password":"x"}'

# ③ 坏 JSON → 400 INVALID_REQUEST_BODY
curl -i -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" -d '{'

# ⑤ 注册重复账号 → 409 USERNAME_TAKEN
curl -i -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"teacher001","displayName":"x","password":"secret123","role":"TEACHER"}'

# ⑥ 注册弱密码 / 非法角色 → 400
curl -i -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"x","displayName":"x","password":"12345","role":"ADMIN"}'

# ④ 登录后不带 CSRF 令牌发业务写请求 → 403 CSRF_INVALID
# （先用 curl -c cookies.txt 登录保存 Cookie，再不带 X-CSRF-Token 调任一 /v1/teacher/ 写接口）
```

讲述要点：前端页面挡住的，curl 一样能打到后端；真正拦住它们的是服务端的拦截器和统一异常处理，这就是「前端守卫不能替代后端鉴权」。

## 三、设计说明（约 2 分钟）

### 3.1 数据表：rw_user（backend/sql/001_auth_schema.sql）

| 字段 | 说明 |
|---|---|
| username | 唯一键，登录账号 |
| password_hash | BCrypt 哈希，VARCHAR(100)，禁止明文 |
| role | CHECK 约束只允许 TEACHER/STUDENT |
| status | CHECK 约束只允许 ACTIVE/DISABLED，默认 ACTIVE |
| student_no | 学号，唯一键，教师为空 |

设计要点：**「固定单角色」「启用禁用」这两条业务规则直接写进数据库 CHECK 约束**，不依赖代码自觉；密码哈希由维护者用 `tools/PasswordHashTool` 离线生成后写入 INSERT，自助注册则在服务层用同一 `PasswordEncoder` Bean 生成哈希。注册写入的 `student_no` 为 NULL（仅统计展示用），`username` 唯一键承担查重并兜底并发重复注册。

### 3.2 接口清单（AuthController，前缀 /v1/auth）

| 方法/路径 | 作用 | 鉴权要求 |
|---|---|---|
| POST /login | 登录，创建 Session，返回本人身份 | 无需登录 |
| POST /register | 自助注册，校验账号唯一、角色白名单、密码 6-100 位；成功建账号并直接创建 Session 返回本人身份 | 无需登录 |
| GET /me | 返回当前登录用户，前端刷新恢复用 | 需登录 |
| GET /csrf | 领取当前 Session 的 CSRF 令牌 | 需登录 |
| POST /logout | 销毁 Session | 需登录 |

响应统一为 `{code, message, data}`；本人身份的 id 以**字符串**返回——Java Long 是 64 位，JS Number 只有 53 位安全整数，传数字会精度丢失。

### 3.3 一次请求的生命周期

```
浏览器 → Vite 代理(/api → 8080) → context-path=/api
  → SessionAuthInterceptor：/v1/** 全部需登录，仅豁免 /v1/auth/login、/v1/auth/register
  → CsrfProtection：/v1/teacher/**、/v1/student/** 的写请求校验 X-CSRF-Token
  → Controller → Service → Repository → Mapper → MySQL
  → 成功：ApiResponse{code:"OK"}
  → 任何异常：GlobalExceptionHandler 统一转成 {code, message} 错误 JSON
```

Session 配置：超时 2 小时；Cookie `HttpOnly`（JS 读不到，防 XSS 窃取）+ `SameSite=Lax`（跨站不带 Cookie，CSRF 第一道防线）。

## 四、关键实现（约 3 分钟，挑三段讲）

### 片段 1：登录逻辑与 Session 固定攻击防护

`AuthService.login()` 三步：

```java
UserAccount account = userAccountRepository.findByUsername(username.trim())
        .orElseThrow(() -> invalidCredentials());          // 查不到 → INVALID_CREDENTIALS
if (account.getStatus() == UserStatus.DISABLED) { ... }    // 禁用 → 403 ACCOUNT_DISABLED
if (!passwordEncoder.matches(rawPassword, account.getPasswordHash())) {
    throw invalidCredentials();                            // 密码错 → 同一个 INVALID_CREDENTIALS
}
```

两个设计决策：

- **未知账号和错误密码返回同一个错误**，防止攻击者靠不同报错枚举出有效账号。
- BCrypt 是单向加盐哈希，每次加密结果不同，所以验证必须用 `matches` 而不是「加密后比对」。强度 12（2^12 轮迭代），故意慢，抬高暴力破解成本。

`AuthController.login()` 里最关键的四行：

```java
HttpSession oldSession = servletRequest.getSession(false);
if (oldSession != null) oldSession.invalidate();   // 先销毁旧 Session
HttpSession session = servletRequest.getSession(true);  // 再创建全新 Session
session.setAttribute(SessionKeys.LOGIN_USER, loginUser);
```

这是防 **Session 固定攻击**：攻击者若预先诱导浏览器持有一个已知 ID 的 Session，登录后不换 ID 就能冒认身份。登录成功即换新 ID，旧 ID 作废。存进 Session 的 `LoginUser` 是只含 id/用户名/显示名/角色的 record，**不含密码哈希**。

### 片段 2：CSRF 校验（CsrfProtection.preHandle）

```java
if (SAFE_METHODS.contains(request.getMethod())) return true;  // GET/HEAD/OPTIONS 放行
String expected = session == null ? null : (String) session.getAttribute(KEY);
String supplied = request.getHeader("X-CSRF-Token");
if (expected == null || supplied == null || !MessageDigest.isEqual(
        expected.getBytes(UTF_8), supplied.getBytes(UTF_8))) {
    throw new ApiException(FORBIDDEN, "CSRF_INVALID", "请刷新登录状态后重试");
}
```

三个细节：令牌是**每 Session 一个 UUID**，懒生成时用 `synchronized(session)` 防并发下产生两个令牌；比对用 `MessageDigest.isEqual` 做**常数时间比较**，防止靠响应时间差逐字符猜令牌（时序攻击）；令牌绑定 Session，所以前端换 Session 必须重新领令牌。

### 片段 3：前端基座如何与后端精确镜像（api/http.ts + router/index.ts）

```ts
export const http = axios.create({ baseURL: '/api/v1', timeout: 15_000, withCredentials: true })
// 写请求且路径是 /teacher/ 或 /student/ 开头才附加 X-CSRF-Token
if (method !== 'GET' && (url.startsWith('/teacher/') || url.startsWith('/student/')))
  headers['X-CSRF-Token'] = await csrf()   // 首次 GET /auth/csrf 领取，之后内存缓存
```

- `withCredentials: true` 让请求携带 Session Cookie；CSRF 令牌懒加载并缓存，`clearCsrf()` 在登录、退出、恢复身份失败时清空——因为令牌跟 Session 走。
- 附加令牌的路径范围**与后端 CsrfProtection 的拦截范围一一对应**，前后端两层约定互为镜像。
- 路由守卫 `beforeEach`：内存无用户先调 `/auth/me` 恢复（刷新不掉线的原因）→ 未登录重定向 `/login?redirect=原路径` → 角色与路径前缀不符互相弹回。登录页跳回 redirect 前**校验其必须以本人角色前缀开头**，防开放重定向。
- 强调：守卫只是体验优化，安全边界在服务端拦截器。

## 五、测试与验证（约 1 分钟）

三个测试类，分层递进，**均不依赖 MySQL**：

| 测试类 | 层次 | 手法 |
|---|---|---|
| AuthServiceTests | 纯单元测试 | lambda 伪造 Repository（接口分离的收益）；BCrypt 强度降为 4 提速 |
| SessionAuthInterceptorTests | 单元 + Mock 请求 | 构造有/无 Session 两种请求 |
| AuthControllerWebTests | @WebMvcTest 切片 | 注入假 Repository/PasswordEncoder，走真实 MVC 全链路 |

规则与测试的对应（AGENTS.md 自动检查表前三行）：

| 规则 | 拦截它的测试方法 |
|---|---|
| 正确密码可登录，错误密码、未知账号、禁用账号必须拒绝 | AuthServiceTests 全部 4 个登录用例 |
| 自助注册成功建账号并哈希密码，重复账号、非法角色必须拒绝 | AuthServiceTests.registerCreatesActiveAccountWithTrimmedFieldsAndHashedPassword / registerWithTakenUsernameIsRejected / registerWithInvalidRoleIsRejected |
| 登录创建 Session，退出使 Session 失效 | AuthControllerWebTests.loginCreatesSessionAndCurrentUserCanReadIt / logoutInvalidatesSession |
| 注册自动建立 Session，重复注册、弱密码、空/非法角色返回统一错误结构 | AuthControllerWebTests.registerCreatesAccountAndSession / duplicateRegisterIsRejected / registerWithWeakPasswordIsRejected / registerWithBlankRoleIsRejected / registerWithInvalidRoleIsRejected |
| 受保护接口拒绝未登录请求 | SessionAuthInterceptorTests.unauthenticatedRequestIsRejected + AuthControllerWebTests.unauthenticatedRequestUsesUnifiedErrorResponse |
| 参数校验与错误 JSON 统一结构 | AuthControllerWebTests.validationErrorUsesUnifiedErrorResponse / malformedJsonUsesUnifiedErrorResponse |

**实际运行记录（2026-12-03）**：

```
mvn test -Dtest="AuthServiceTests,SessionAuthInterceptorTests,AuthControllerWebTests"
AuthServiceTests            Tests run: 7, Failures: 0, Errors: 0
SessionAuthInterceptorTests Tests run: 2, Failures: 0, Errors: 0
AuthControllerWebTests      Tests run: 10, Failures: 0, Errors: 0
合计 19 个用例全部通过；全量 mvn test 亦通过（MySQL 集成测试因未设置测试库环境变量按设计跳过）
```

如实说明：本模块测试不连数据库；账号表的真实读写由维护者初始化 SQL 与集成环境验证，不在此宣称「数据库集成通过」。

## 六、跨模块协作点（约 1 分钟）

- **CurrentUser.require(request)**：B/C/D 所有 Controller 取当前用户的统一入口，他们的角色与资源归属校验从这里出发。
- **ApiResponse / PageResponse / ApiException / GlobalExceptionHandler**：全站所有接口的响应与错误出口，业务模块只管 throw ApiException。
- **http.ts 的 newKey()**：生成 UUID 幂等键，D 模块「同键重试不重复建答卷」的前端来源。
- **前端共享文件所有权**：router、http.ts、types.ts、stores、App.vue 由我统一维护；视图组件化拆分由我牵头，保证守卫与 mode 分发行为不变。

## 七、遗留与展望（约 1 分钟，如实说明）

1. **注册接口无验证码与频率限制**：演示版取舍，用户名查重信息可被探测；生产环境需补限流/验证码（已记录于 REVIEW_REPORT 未决项）。
2. **logout 不在 CSRF 拦截范围**（拦截器只覆盖 teacher/student 路径）：存在理论上的登出 CSRF，属骚扰性质、无数据危害，是当前范围的取舍，后续可把 logout 纳入校验。
3. **Session 存于容器内存**：服务重启全员掉线，多实例部署需要共享 Session 存储。是否引入、如何部署属于 P1 的 Q11，未定案，不擅自实现。
4. **禁用检查先于密码验证**：未认证者可探测账号禁用状态，换取明确的禁用提示文案，属已知的安全/体验权衡。
5. 删除/归档（Q8）、自动保存（Q12）均不涉及本模块实现，保持未决。

---

## 附录：追问预案（不念，备查）

| 可能的追问 | 回答要点 |
|---|---|
| 为什么 Session 不用 JWT？ | Q1 已确认：单体同域，Session 服务端可控、退出即失效；JWT 需额外解决吊销；不引入 Redis 用内存 Session，代价见遗留 2 |
| 为什么 BCrypt 不用 MD5/SHA？ | 单向加盐 + 可调工作因子，故意慢抗暴力破解；MD5/SHA 太快且无盐易彩虹表 |
| SameSite=Lax 够了为什么还要 CSRF 令牌？ | 纵深防御：lax 有覆盖不到的场景且依赖浏览器行为，令牌校验成本低 |
| 前端守卫能不能替代后端拦截？ | 不能，curl 绕过一切前端；演示环节④就是证据 |
| Repository 为什么拆接口和实现？ | 依赖倒置换可测试性：单元测试用 lambda 伪造实现，不连库 |
| id 为什么返回字符串？ | JS Number 53 位安全整数 vs Java Long 64 位，防精度丢失 |
| 测试里 BCrypt 强度为什么是 4？ | 只为测试提速；生产 Bean 是 12，两者分离 |
| 拦截器抛异常为什么能变成统一 JSON？ | 拦截器在 DispatcherServlet 处理链内，ApiException 被 @RestControllerAdvice 捕获 |