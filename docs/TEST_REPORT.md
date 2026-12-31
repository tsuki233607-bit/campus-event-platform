# 初版自动化测试与界面走查报告

- 执行日期：2026-12-31（Asia/Shanghai，账号管理、站内通知、检索筛选分页、活动地点/联系方式、活动阶段与统计时间范围完成后重跑）
- 版本：v0.1.0 初版
- 后端：Spring Boot 3.5.16，JDK 17.0.12（Oracle JDK）
- 数据库：真实 MySQL 8.0.45，InnoDB，独立测试库 `campus_event_test`
- 前端构建：Node.js 24.18.0，Vite 6.4.6，vue-tsc 类型检查通过
- 负载工具：JUnit Jupiter 5 / Java `HttpClient`，真实 HTTP 与真实 MySQL；未使用 H2 或内存数据库模拟锁

## 1. 执行结果

执行命令（测试环境变量见 README）：

```powershell
cd backend
.\mvnw.cmd test
```

最终结果：**Tests run: 22, Failures: 0, Errors: 0, Skipped: 0；BUILD SUCCESS。**

| 测试类 | 用例数 | 失败 | 错误 | 耗时（Surefire 口径） |
| --- | ---: | ---: | ---: | ---: |
| `RecommendationCalculatorTest` | 5 | 0 | 0 | 0.004 s |
| `CampusEventIntegrationTest` | 17 | 0 | 0 | 40.56 s |
| 合计 | 22 | 0 | 0 | — |

## 2. 单元测试：可解释评分规则

`RecommendationCalculatorTest` 不启动 Spring，不访问数据库和系统时钟。

| 用例 | 断言重点 | 结果 |
| --- | --- | --- |
| `reproducesTheDocumentedSixtySevenPointFiveExample` | 2 标签中命中 1 个得 25；同校区 20；60 分钟活动覆盖 45 分钟得 22.5；总分 67.50；理由含 `1/2` 与 `45/60` | 通过 |
| `overlappingAvailabilityIsUnitedBeforeOverlapIsMeasured` | 重叠空闲时段先去重合并；09:30–10:45 的并集只覆盖 45 分钟，不把两段重叠时长累加成 60 分钟 | 通过 |
| `adjacentOrOutOfBoundsAvailabilityCannotExceedFullTimeScore` | 相邻/超出活动范围的空闲区间不会让时间分超过 30 | 通过 |
| `noTagsOrNoCommonInterestsScoreZeroForInterest` | 活动无标签或没有共同兴趣时兴趣分为 0，同校区仍得 20 | 通过 |
| `fractionalInterestScoreIsRoundedToTwoDecimals` | 3 标签命中 1 个为 16.67，四舍五入保留两位 | 通过 |

## 3. 集成测试：真实 HTTP、会话与 MySQL

`CampusEventIntegrationTest` 使用随机端口启动完整 Spring Boot 应用，每个业务请求经 Spring Security、CSRF、Controller、Service、JdbcTemplate 到真实 MySQL。测试把 `Clock` 固定为 **2026-12-27 10:00 Asia/Shanghai**；`@BeforeEach` 只在测试库清空并重建夹具：2 个校区、4 个标签、4 个主办/管理账号、5 个学生。

固定测试配置中 `TEST_LOCK_DELAY_MS=45`，在事务取得活动行锁后短暂休眠，用于扩大临界区竞争窗口。生产环境 `app.lock-delay-ms` 默认为 `0`，不启用该延迟。

### 3.1 功能、权限与规则

| 用例（方法名） | 覆盖行为 | 结果 |
| --- | --- | --- |
| `authenticationRoleBoundariesAndLogout` | 未登录 401；错误口令 401 `INVALID_CREDENTIALS`；三角色跨端接口 403；注销后会话失效 401 | 通过 |
| `activityLifecycleReviewAndCrossCampusScope` | 主办方创建草稿→提交待审→通过；草稿不出现在学生推荐；待审/通过不可改；他人不可读/改活动；东校区管理员不能审核主校区活动；通过后学生可见并出现 `SUBMIT`/`APPROVE` 轨迹；统计按本校区隔离 | 通过 |
| `rejectionRequiresReasonAndRejectedActivityCanBeEditedAndResubmitted` | 驳回原因为空 400；驳回后保留原因与轨迹；修改回到草稿并清空当前驳回提示但保留历史；重提、通过后轨迹为 `SUBMIT→REJECT→SUBMIT→APPROVE` 共 4 条 | 通过 |
| `recommendationIsExplainableAndKeepsEligibilitySeparate` | 推荐示例 67.5 通过 HTTP 返回；年级不符活动仍以 67.5 分参与排序但标 `INELIGIBLE`，报名 409 `GRADE_MISMATCH`；跨校区不得报仅主校区活动；修改偏好后分数从 67.5 变 20、理由随变化；无空闲仍可报名；非法时段/不存在标签被拒 | 通过 |
| `registrationRulesWaitlistSkipPromotionAndIdempotency` | 容量 1 主剧情：甲确认、乙候补号 1、丙候补号 2；乙可同时报冲突活动；甲取消后乙 `SKIPPED/TIME_CONFLICT` 且日志写明冲突活动，丙 `PROMOTE` 且保留候补号 2；重复报名/重复取消/重复退出幂等；跳过者不自动恢复，冲突解除后重新入队号 3；无人合格时空位保留不递补已退出的学生 | 通过 |
| `timeIntervalsAreHalfOpenAndRegistrationWindowClosesAllWrites` | 12:00–13:00 与 13:00–14:00 可同时报名；重叠 30 分钟被 409 `TIME_CONFLICT` 拒绝并指出冲突活动；报名截止后新报名与取消均 409 `WINDOW_CLOSED`，原确认记录保持不变 | 通过 |
| `campusAdminManagesOnlyOwnCampusAccounts` | 学生/主办方无权访问用户管理；主校区管理员只看到本校区学生和主办方（不含管理员）；按角色、关键词、启用状态筛选；跨校区修改与管理员账号管理被 403 拒绝；新建学生/主办方时校验账号唯一性（大小写不敏感）、口令长度、学生年级、主办方年级和禁止创建管理员；改名、改年级后新账号名可登录、旧账号名失效；响应不暴露口令哈希。 | 通过 |
| `passwordResetDisableAndSelfServiceChangeInvalidateSessions` | 自助改密校验当前口令、新口令长度和“新旧不同”；改密成功后当前会话保留、另一会话 401、旧口令不能登录；管理员重置口令后该账号已有会话 401、旧口令失效、新口令可登录；停用后已有会话 401、登录返回 403 `ACCOUNT_DISABLED`，可按启用状态筛选；重新启用后可再次登录。 | 通过 |
| `activityLocationContactNotificationsAndStatisticsRange` | 新建活动缺少地点返回 400；地点/咨询方式写入并在活动、推荐和参与记录中返回；`phase` 对未开始/进行中/已结束活动分别返回 `UPCOMING/ONGOING/ENDED`；审核通过写入主办方通知，支持分页、未读筛选、单条已读、全部已读、他人消息 404；统计按 `from/to` 活动开始日期过滤，非法日期范围 400。 | 通过 |
| `waitlistSkipAndPromotionCreateNotifications` | 容量 1 主剧情中，队首学生因时间冲突被跳过时收到 `WAITLIST_SKIPPED`（正文包含冲突活动与原因），下一位合格候补收到 `WAITLIST_PROMOTED`；未参与的其他学生没有通知。 | 通过 |
| `recommendationSearchSortPageAndListFiltersWork` | 推荐接口按关键词、校区、标签、活动日期、范围和 `sort=start` 过滤/排序/分页，返回全局计数；参与记录分页返回确认记录与地点；主办方与管理员活动分页按关键词、状态和角色隔离生效，学生访问对应端点 403。 | 通过 |
| `reminderScanIsIdempotentAndTargetsConfirmedAndWaitlistedStudents` | 对 24 小时内即将开始的活动，确认学生收到一次 `ACTIVITY_STARTING_SOON`，候补学生收到一次 `REGISTRATION_CLOSING_SOON`；连续执行两次提醒扫描，`dedupe_key` 仍只有一条记录。 | 通过 |

### 3.2 真实并发

每个并发用例均用多个独立会话登录、`CyclicBarrier` 让请求同时起跑，然后同时核对 **HTTP 结果、数据库参与记录、确认人数与日志条数**。测试结束无超时、无死锁失败、无断言失败。

| 用例（方法名） | 并发方式 | 轮次 | 每轮断言 | 结果 |
| --- | --- | ---: | --- | --- |
| `concurrentLastSeatHasExactlyOneWinnerEveryRound` | 两名合格学生、各自会话，同时抢容量 1 活动 | 50 | 恰好 1 个 200 `REGISTERED`、1 个 409 `FULL`；`CONFIRMED`=1；`REGISTER` 成功日志=1 | 通过 |
| `concurrentDuplicateRegistrationNeverDoubleBooksSeat` | 同一学生 4 个独立登录会话，同时提交同一活动 | 20 | 1 个 `REGISTERED`、3 个 `ALREADY_REGISTERED`；该活动仅 1 行参与记录；仅 1 条报名日志 | 通过 |
| `concurrentRegistrationsForOverlappingActivitiesCannotBothSucceed` | 同一学生两个会话同时报两场重叠活动，偶数/奇数轮交换请求方向 | 25 | 恰好 1 个 200 `REGISTERED`、1 个 409 `TIME_CONFLICT`；该生确认记录=1；两场确认总数=1 | 通过 |
| `concurrentDuplicateCancelDispatchesOnlyOnce` | 同一确认者的两个会话同时提交取消；另有合格候补 | 20 | 1 个 `CANCELLED`、1 个 `ALREADY_CANCELLED`；`CANCEL` 日志=1、`PROMOTE`=1；候补者变 `CONFIRMED`；确认人数=1 | 通过 |
| `concurrentCancelAndNewEnrollmentCannotLetNewcomerJumpAheadOfEligibleWaitlist` | 确认者取消与新生直接报名同时发生；队列中有合格候补 | 20 | 取消成功；新生始终 409 `FULL`；候补者递补为 `CONFIRMED`；新生 `NOT_REGISTERED`；`REGISTER` 日志=0；确认人数=1 | 通过 |

这些测试证明本初版在这些受控并发场景下保持规则；不等同于生产容量压测或对任意规模/硬件性能的承诺。

## 4. 前端类型检查与生产构建

`frontend` 执行 `npm run build`，即 `vue-tsc --noEmit && vite build`：类型检查与生产构建均成功（2026-12-31），生成的后端静态资源（含 hash 文件名）包含新增的 `NotificationsView`、`AdminUsersView` 路由分块。`backend` 重新打包 WAR 成功（`backend/target/campus-event-platform.war`，32,850,490 字节，约 31.3 MB）。Vite 提示主供应商包超过 500 kB，这是体积优化提示，不是构建错误；当前功能验证不受影响，后续可按路由拆分 Element Plus。

## 5. 一次性无头 Chrome 界面走查

工具：本机 Chrome，通过临时安装的 Playwright Core 驱动；脚本未加入仓库依赖。操作真实运行的 `http://127.0.0.1:8080` 初版 JAR（环境变量指定演示口令）。

| 走查步骤 | 实际观察 |
| --- | --- |
| 打开登录页 | 页面标题为“登录 · CampusFlow”；登录表单正常渲染 |
| `student1` 登录 | 跳转 `/#/student/recommend`；6 张推荐卡片；首张为“AI 应用实践讲座” |
| 点击首张“立即报名” | 收到真实 `POST /api/student/activities/{id}/register` 200；刷新后按钮变“取消报名”，说明列表读取到已确认状态 |
| 打开推荐理由 | 分数圆环、分项条和理由面板正常展开，无未捕获异常 |
| 进入“我的参与” | 出现 1 条参与记录 |
| 进入“偏好设置” | 渲染 8 个兴趣标签、11 个已有空闲时段 |
| `organizer_zhou` 登录 | 8 张自己的活动卡片（含草稿、待审核、已驳回、已通过）；新建编辑页表单可渲染 |
| 打开 AI 讲座“名单与记录” | 抽屉中可见 `student1`；切到“操作日志”见到“学生报名成功” |
| `admin_main` 登录 | 待审核卡片 1 张（创业项目路演）；点击驳回打开原因对话框，取消关闭正常 |
| 进入数据统计 | 5 行已通过活动统计表格正常渲染 |
| 390×844 手机视口登录学生页 | 卡片与导航渲染，`document.documentElement.scrollWidth` 未超过视口宽度 |
| 控制台 | 未捕获页面异常 `PAGE ERRORS: []`；无失败请求导致页面崩溃（未登录时 `/auth/me` 的预期 401 不计） |

截图源文件在仓库 `docs/screenshots/`：登录、推荐、展开理由、参与记录、偏好、主办方活动、编辑页、名单、审计日志、审核页、统计页、手机推荐。

### 5.1 账号与用户管理页面的无头 Chrome 复查（2026-12-31）

使用打包后的 `campus-event-platform.war` 在本机 `http://127.0.0.1:8080` 运行（数据库为本地测试库 `campus_event_test`），用 Chrome 无头模式通过临时安装的 Playwright Core 驱动检查：

| 走查步骤 | 实际观察 |
| --- | --- |
| `admin_main` 登录并打开「用户管理」 | 进入 `/#/admin/users`，列表渲染本校区 5 个可管理账号（4 名学生 + 1 名主办方），管理员账号不出现 |
| 新建账号对话框 | 填写学生账号 `ui_student_643880`、口令并选择年级后提交成功，列表刷新后出现该账号 |
| 点击右上角「修改密码」 | 弹出修改登录密码对话框，当前密码、新密码、确认新密码三个输入框正常渲染 |
| 390×844 视口 | 用户管理页 `document.documentElement.scrollWidth - window.innerWidth = 0`，无横向溢出 |
| 页面错误 | 仅初始未登录访问 `/api/auth/me` 的预期 401；无未捕获页面异常 |

新增截图：`docs/screenshots/15-admin-users.png`（用户管理列表）、`16-admin-users-created.png`（新建账号后）、`17-change-password.png`（自助改密对话框）、`18-admin-users-mobile.png`（手机宽度）。

### 5.2 站内通知、检索分页、活动地点/联系方式与统计日期筛选的无头 Chrome 复查（2026-12-31）

使用重新打包的 WAR 在本机 `http://127.0.0.1:8080` 运行，数据库为本次新建并执行 Flyway V1/V2 的独立验收库（启动后确认 `flyway_schema_history` 两条记录成功，9 场演示活动均有地点与咨询方式）；Chrome 无头模式使用隔离临时用户目录与 DevTools Protocol 驱动：

| 走查步骤 | 实际观察 |
| --- | --- |
| `student1` 登录并打开推荐页 | 卡片显示“活动地点”和“咨询方式”；搜索栏、筛选选择器与分页正常渲染 |
| 在推荐页搜索 `AI` | 列表只剩“AI 应用实践讲座”，不再显示“校园音乐夜”；页面无异常 |
| 页面顶栏 | 消息铃铛与未读角标正常显示 |
| `student3` 登录并打开消息中心 | 能看到“候补递补成功”消息；点击“全部标为已读”后角标消失 |
| `organizer_zhou` 打开我的活动 | 搜索框、关键词结果、状态标签与分页正常渲染；卡片显示地点/咨询方式 |
| 进入发布新活动页 | 出现“活动地点”“咨询方式”输入框及填写提示 |
| `admin_main` 打开活动审核 | 审核搜索框正常渲染 |
| 打开数据统计 | 出现活动开始日期范围选择器；每行显示“未开始/进行中/已结束”阶段 |
| 用户管理页 | 仍可正常渲染与操作 |
| 390×844 手机视口 | 推荐页 `scrollWidth - innerWidth = 0`，无横向溢出，仍显示地点信息 |
| 浏览器控制台 | 除首次未登录访问 `/api/auth/me` 的预期 401 外，无未捕获页面异常或错误日志 |

同一轮还通过真实 HTTP 联调脚本验证了：独立新库的 Flyway 迁移与演示数据初始化、活动地点/联系方式校验、报名/候补/取消主剧情、候补跳过与递补通知、审核通过通知、未读/已读/全部已读、推荐与活动列表搜索分页、统计日期范围，以及原有用户管理接口。

新增截图：`docs/screenshots/19-student-recommend-search.png`、`20-notifications.png`、`21-organizer-activities-search.png`、`22-organizer-editor-location.png`、`23-admin-review-search.png`、`24-admin-stats-date-range.png`、`25-mobile-recommend-search.png`。

## 6. 复现说明

- 需要真实 MySQL 测试库，账号需要有建表、迁移（`ALTER`、`INDEX`）和测试表增删权限；首次连接旧测试库时 Flyway 会自动基线并执行 V1/V2。
- 测试会清空 `campus_event_test` 中由应用建的全部业务表，不应指向开发库以外的任何库。
- 若所在运行环境阻止 JVM 自附加进程，Mockito 仅用于 Spring Boot 测试监听器的清理钩子；本仓库测试本身不使用 mock 替代数据库。在受控桌面/CI 中运行即可；本机执行时使用了允许本机子进程的模式。
- 本次在受限运行环境中通过 Surefire 配置中的 `-XX:+EnableDynamicAgentLoading -Djdk.attach.allowAttachSelf=true` 运行测试；这些参数已写入 `backend/pom.xml`，普通桌面环境可直接按 README 的命令运行。
- 截图是固定演示数据在本次运行状态快照，非静态占位图；重新运行演示数据后日期会相对当前日期生成。
