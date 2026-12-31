# CampusFlow · 多校区校园活动推荐与名额分配系统

Web 开发课程期末项目（第七题）初版实现。面向多校区讲座、竞赛和社团活动，已完成活动发布与审核、可解释推荐、报名与取消、候补与复核递补、主办方名单及校区统计的完整 P0 闭环，并补充了账号管理、活动地点与咨询方式、站内通知、检索筛选分页、活动结束展示状态及统计时间范围筛选。

> 当前版本：`v0.1.0`，初版可运行实现。后端采用 Spring Boot 3.5.16（与计划书的 4.x 选型有差异，见文末“初版边界”）。界面为无构建主题插件的 Vue 3 单页应用；前端构建产物随 WAR 发布，课程部署时由外部 Tomcat 10.1 同源提供页面和接口。

![学生推荐页](docs/screenshots/02-student-recommend.png)

## 已实现的功能

| 角色 | 已实现能力 |
| --- | --- |
| 学生 | 登录/注销；按兴趣、校区、空闲时间查看可解释推荐，并按关键词、校区、标签、活动日期筛选、按匹配分/报名截止/开始时间排序和分页；报名、取消；满额加入候补、退出候补；查看候补号、报名状态及被跳过原因；查看活动地点与咨询方式；查看候补递补/跳过及活动提醒等站内消息与未读角标；维护兴趣标签与具体空闲时段；搜索和分页查看参与记录；修改本人登录密码。 |
| 活动主办方 | 查看自己的活动与流转状态，按关键词、状态搜索并分页；新建、编辑草稿或已驳回活动（含活动地点、咨询方式）；提交审核/重新提交；查看报名与候补名单、跳过说明及完整操作日志；接收审核通过/驳回站内通知；修改本人登录密码。 |
| 校区管理员 | 仅查看本校区活动，按关键词、状态搜索并分页；审核通过或填写原因驳回并通知主办方；查看审核轨迹；查看本校区已通过活动的容量、有效报名、候补、取消/退出/跳过及名额使用率，可按活动开始日期范围筛选并查看“未开始/进行中/已结束”阶段；维护本校区学生与活动主办方账号（新建、编辑、启停用、重置口令）；查看本人站内消息与未读角标；修改本人登录密码。 |

核心规则：

- **推荐与资格分离**：候选为已通过且尚未开始的活动。先按固定权重计算匹配分并展示理由，再独立标注可报名、已满可候补、年级/校区不符、时间冲突等状态。高分但不合格仍可排在前面，提交报名时由后端拒绝。
- **固定、可复现的评分**：兴趣 50 + 校区 20 + 空闲时间 30。同分按活动开始时间升序，再按活动编号升序。推荐计算不访问时钟或数据库，便于单元测试。
- **并发安全**：所有影响名额的状态写入先锁活动行、再锁学生行；使用 `READ COMMITTED`、真实 `CONFIRMED` 记录计数和 `(activity_id, student_id)` 唯一约束，不维护易失步的可写占用计数。
- **取消与递补同事务**：取消已确认报名后，在同一事务内按排队号逐个锁学生并复核窗口、账号、年级、允许校区、时间冲突；不合格写 `SKIPPED` 与原因码，首位合格者转为 `CONFIRMED`，全部完成才提交。
- **幂等与可追溯**：重复报名/加入候补返回已有结果；重复取消、重复退出候补不会再次触发递补；所有状态变化写入 `operation_log`，包含动作、前后状态、原因码、说明及请求号。
- **站内通知**：审核通过/驳回在同一事务内通知主办方；候补递补成功/被跳过在同一事务内通知学生；定时任务对 24 小时内即将开始的活动提醒已确认学生、对即将截止的候补学生提醒报名截止，使用 `(user_id, dedupe_key)` 唯一约束保证重复扫描不重复发送。

## 页面预览

| 登录页 | 运营配置（主办方） |
| --- | --- |
| ![登录页](docs/screenshots/01-login.png) | ![主办方活动](docs/screenshots/07-organizer-activities.png) |
| ![消息中心](docs/screenshots/20-notifications.png) | ![学生推荐检索](docs/screenshots/19-student-recommend-search.png) |

更多截图见 [docs/screenshots](docs/screenshots)。界面截图由无头 Chrome 在真实运行的本初版上完成登录和交互后截取，覆盖学生、主办方、管理员三个角色及手机宽度布局。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 前端 | Vue 3.5.48、TypeScript、Vite 6.4.6、Vue Router 4.6.5（hash 路由）、Element Plus 2.14.10、Axios、dayjs |
| 后端 | Java 17、Spring Boot 3.5.16、Spring Security 6（标准会话 + CSRF）、Spring MVC、Spring JDBC、Bean Validation |
| 数据库 | MySQL 8.0，InnoDB，`utf8mb4`；Flyway 版本化迁移（V1 基线、V2 通知与活动地点/联系方式）；真实 MySQL 做测试，不用 H2 替代 |
| 打包与交付 | Maven Wrapper；前端产物写入后端静态资源目录；打成 WAR 并部署到外部 Tomcat 10.1；Nginx 反代样例和 Tomcat systemd 样例 |

请求链路：浏览器 → 同源 `/api`（开发时 Vite 代理）→ Spring Security/CSRF → Controller → Service/Transactions → MySQL。生产环境由外部 Tomcat（默认 `8080`，可置于 Nginx/TLS 之后）提供前端资源和接口。

## 目录

```text
campus-event-platform/
├─ backend/
│  ├─ pom.xml、mvnw、mvnw.cmd、.mvn/            # 后端与 Maven Wrapper
│  ├─ src/main/java/com/campus/event/            # 主程序、安全、接口、服务、仓储
│  ├─ src/main/resources/application.yml         # 默认配置（均为环境变量可覆盖）
│  ├─ src/main/resources/db/migration/           # Flyway 迁移脚本（V1 基线，V2 活动地点/联系方式与通知表）
│  ├─ src/main/resources/static/                 # Vite 构建产物（会被打进 WAR）
│  └─ src/test/                                  # 纯单元测试 + 真实 HTTP/MySQL 集成测试
├─ frontend/
│  ├─ src/views/                                 # 登录与三角色页面
│  ├─ src/components/AppShell.vue                # 顶栏、角色导航、退出
│  ├─ src/api/http.ts、src/auth.ts               # CSRF、会话、前端状态
│  └─ package.json、package-lock.json、vite.config.ts
├─ deploy/                                       # Nginx、Tomcat 的 systemd 配置样例
├─ scripts/create-databases.sql                  # 开发库、测试库建库脚本
├─ docs/                                         # 截图、测试报告、Tomcat/WAR 部署说明
├─ 多校区校园活动平台_十天开发计划修订与实施方案.docx
└─ README.md
```

## 快速开始

### 1. 准备

- JDK 17（本初版在 `D:\Java\jdk_17`、17.0.12 验证）
- Node.js 24 + npm（仅当修改前端后重新构建时需要）
- MySQL 8（本初版在 8.0.45 验证）

SQL 结构与数据访问按 MySQL 8 编写。先以有建库权限的账号执行：

```powershell
mysql -h 127.0.0.1 -P 3306 -u root -p < scripts/create-databases.sql
```

这会创建 `campus_event` 与 `campus_event_test`。也可以使用自己的库名/账号，下面通过环境变量指定。**不要把测试库指向开发库或生产库：测试会清空自己的所有表。**

### 本地项目数据库（3307）的自主启停

本机当前使用项目隔离的 MySQL 实例：数据在 `.runtime/mysql-data`，端口为 `127.0.0.1:3307`。它**不是** Windows 的 `MySQL80` 系统服务，不会开机自启；电脑重启、后台任务被取消或手动停止后，运行后端前先执行下面的启动命令。

在仓库根目录 `D:\codex\campus-event-platform` 打开 PowerShell，执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\start-local-db.ps1
```

脚本会：

- 检查 `3307` 是否已经在运行；已在运行则直接提示，无需重复启动；
- 自动创建缺失的数据目录并首次初始化，已有数据库数据会保留，不会重新灌数据；
- 在后台启动 `mysqld.exe`，等待可连接后创建/确认 `campus_event`、`campus_event_test` 两个库；
- 看到 `[local-db] MySQL is ready on 127.0.0.1:3307` 即成功。

停止数据库（按正常流程关闭，不删除数据）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\stop-local-db.ps1
```

其他说明：

- MySQL 默认安装在 `D:\MySQL\MySQL Server 8.0`；如果重装到其他位置，在命令后加参数，例如：`... -File .\scripts\start-local-db.ps1 -MySqlHome 'C:\Program Files\MySQL\MySQL Server 8.0'`。
- 若不想后台运行，可在启动脚本后加 `-Foreground`，在当前 PowerShell 窗口前台运行，按 `Ctrl+C` 停止。
- 日志位于 `.runtime/mysql.err.log`，PID 记录在 `.runtime/mysql.pid`。
- 这个开发实例只监听本机回环地址 `127.0.0.1:3307`，`root` 为空密码，仅供本地开发；不要将 3307 暴露到公网或照搬到生产环境。
- 如果停止后仍要使用项目，**只需先运行启动脚本，再在 IDEA 或命令行运行后端**；数据库启动成功并不会自动启动后端。

### 2. 配置并启动后端

在 PowerShell 中：

```powershell
$env:JAVA_HOME = 'D:\Java\jdk_17'
$env:DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_event?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false&rewriteBatchedStatements=true'
$env:DB_USERNAME = 'root'
$env:DB_PASSWORD = '你的数据库密码'
$env:APP_DEMO_PASSWORD = '选择一个至少8位的演示口令'

cd backend
.\mvnw.cmd spring-boot:run
```

首次构建会下载 Maven 依赖。也可以先打包再运行：

```powershell
.\mvnw.cmd -DskipTests package
java -jar target\campus-event-platform.war
```

课程部署需要的 WAR 产物为 `backend/target/campus-event-platform.war`，已包含前端构建产物。`backend/src/main/resources/static/` 中的前端构建产物随仓库提交，便于用 IDEA 直接运行；修改 `frontend/src` 后请重新执行 `npm run build` 并一并提交这些静态资源。WAR 也可以直接 `java -jar` 在本机运行；启动后访问 <http://localhost:8080>，健康检查：<http://localhost:8080/api/health>。部署到外部 Tomcat 时，以 `ROOT.war` 名称放入 `webapps`，访问地址为 <http://localhost:8080/>。完整步骤见 [Tomcat 10.1 + WAR 部署说明](docs/DEPLOYMENT.md)。

若数据库为空，启动时自动写入 2 个校区、5 名学生、2 名主办方、2 名管理员、8 个兴趣标签及 9 场虚构活动。**只有校区表为空时才写入，不会覆盖已有业务数据。**

数据库结构由 Flyway 在启动时自动迁移：旧库首次升级会建立 `flyway_schema_history` 基线并执行后续版本（V2 增加活动地点、咨询方式及通知表），无需手工删表；升级前请备份数据库，并确保应用账号具备迁移权限。

> 若 Maven Wrapper 提示无法写入用户目录缓存，可把 Maven 用户目录和本地仓库指到一个可写目录后再运行，例如：
> ```powershell
> $env:MAVEN_USER_HOME = 'D:\codex\maven-home'
> .\mvnw.cmd "-Dmaven.repo.local=D:\codex\maven-repo" spring-boot:run
> ```
> 首次运行仍需联网下载依赖；之后可复用缓存。

### 在 IntelliJ IDEA 中运行并打开网页

当前初版的前端构建产物已经放在 `backend/src/main/resources/static`，因此 **IDEA 直接运行后端主类就会在同一地址提供网页和接口**，不需要先另起一个 Vite 进程。

1. 用 IDEA 打开 `backend/pom.xml`（或打开 `backend` 目录），等待 Maven 导入完成；Project SDK 选 **JDK 17**。如果打开的是仓库根目录，先确认 `backend/pom.xml` 已被识别为 Maven 项目。
2. 先按上一节执行 `start-local-db.ps1`，确认本地 MySQL 的 `3307` 端口已经启动。仓库提供了共享运行配置 `.run/CampusFlow Backend (local).run.xml`：主类 `com.campus.event.CampusEventApplication`、JDK 17、工作目录 `backend`，并把 `DB_URL` 指向本项目本地开发库 `127.0.0.1:3307/campus_event`（账号默认 `root`、空密码）。如果运行配置没有自动出现，在 Run Configuration 中选择它，或新建 Application 配置填写同样的主类、模块与环境变量。
3. 在右上角运行 `CampusFlow Backend (local)`。控制台出现 `Started CampusEventApplication` 后，浏览器打开 <http://localhost:8080>。如果数据库是空库，默认 `APP_DEMO_PASSWORD` 为空时会生成随机演示口令并只打印在控制台一次；已有数据的库不会重置口令。
4. **只改 Java / 配置 / `resources/static` 时**：重新点运行即可。**修改 `frontend/src` 后**：IDEA 运行的 Java 不会自动重新编译 Vue；需在终端执行 `cd frontend; npm install; npm run build`（或使用 IDE 的 npm 配置）重新生成 `backend/src/main/resources/static`，然后重新运行后端并刷新页面。当前初版未配置 Vue 热更新；后续若要前端改动即时生效，可单独运行 `npm run dev`（5173 端口，已配置 `/api` 代理）。
5. 若 8080 被已有实例占用，先停止旧进程再运行；不要同时用两个服务绑定 8080。

`DB_URL` 指向的 `3307` 是项目隔离的本地 MySQL 开发实例；如果你使用自己的 MySQL 服务（如 3306），把运行配置里的 `DB_URL` 改为对应的库地址、账号和密码即可。

### 3. 演示口令与账号

设置 `APP_DEMO_PASSWORD` 时，所有演示账号使用该口令。未设置时启动日志会生成并打印一次性随机口令（只打印一次，请即时保存）。仓库不含任何明文演示口令或哈希。

| 角色 | 账号 | 校区 / 年级 |
| --- | --- | --- |
| 学生 | `student1` | 主校区 / 大二（兴趣：编程、人工智能、学术） |
| 学生 | `student2` | 主校区 / 大二（兴趣：音乐、运动，夜间有空） |
| 学生 | `student3` | 主校区 / 大一 |
| 学生 | `student4` | 东校区 / 大二（可观察跨校区评分差异） |
| 学生 | `student5` | 主校区 / 大三 |
| 主办方 | `organizer_zhou` | 主校区 |
| 主办方 | `organizer_lin` | 东校区 |
| 校区管理员 | `admin_main` | 主校区 |
| 校区管理员 | `admin_east` | 东校区 |

登录页提供账号快速填入，口令由部署者掌握。所有数据均为虚构，不包含真实学生个人或教务数据。

### 4. 体验路径建议

1. 用 `student1` 登录「为你推荐」：查看 AI、编程类活动的 100 分及三项理由；`研究生科研经验分享` 分数高但因限大三、大四而显示“不符合报名条件”，点击报名会被后端拒绝。
2. `student1` 报名 `算法竞赛校内选拔`（容量 1），再分别用 `student2`、`student3` 加入候补，能看到候补号 1、2。`student2` 再报名时间重叠的 `机器人创新沙龙`；`student1` 取消算法竞赛后，`student2` 变为“递补已跳过”，原因写明与哪场活动冲突，`student3` 递补成功。也可在「我的参与」查看原因。
3. 用 `organizer_zhou` 查看活动流转、新建/编辑活动，打开 `AI 应用实践讲座` 的「名单与记录」查看参与者与操作日志。新建的活动先为草稿，提交后变待审核。
4. 用 `admin_main` 审核 `创业项目路演`：可填写原因驳回，主办方修改重提后会保留审核轨迹；也可直接通过。驳回后的 `校外研学参访` 可在主办方处修改说明与时间重提。
5. 用 `admin_main` 查看「数据统计」：取消、退出、跳过分列；只统计本校区已通过的活动，待审核不计入。
6. 用 `admin_main` 打开「用户管理」：新建一名本校区学生或主办方账号，用新账号登录验证；再体验编辑账号名/年级、停用/启用以及重置口令。停用或重置口令后，该账号已登录的会话立即失效。其他校区账号与管理员账号不会出现在列表中，也不能在此管理。

### 5. 账号与用户管理规则

- 校区管理员只能查看和维护**本校区**的 `STUDENT` 与 `ORGANIZER` 账号；管理员账号（`CAMPUS_ADMIN`）不在用户管理范围内，管理员本人通过页面右上角的「修改密码」自助改口令。
- 新建账号时：账号名需为 3–50 位字母、数字或下划线，且在全校唯一（不区分大小写）；口令需为 8–64 个字符；学生必须填写 1–4 年级，主办方不需要年级。账号创建后角色与所属校区不可修改。
- 可编辑账号名、学生年级、启用/停用状态；停用后立即无法登录，且该账号已有会话失效；重新启用后可用原口令登录。停用不会自动取消其已有报名记录。
- 管理员重置某账号口令后，该账号所有已登录会话失效，原口令立即作废；所有角色在右上角自助修改口令时，当前会话保留，其他设备/会话失效。
- 会话失效通过 Spring Security 的 `SessionRegistry` 实现，适用于当前单实例部署；若以后扩展为多实例，需要改为共享会话存储。

## 配置项

所有配置都有本地默认值，推荐用环境变量注入：

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | 应用监听端口 |
| `DB_URL` | `jdbc:mysql://127.0.0.1:3306/campus_event?...` | JDBC URL，含时区与字符集参数 |
| `DB_USERNAME` / `DB_PASSWORD` | `root` / 空 | 数据库账号；生产使用最小权限业务账号 |
| `DB_POOL_SIZE` | `5` | HikariCP 最大连接数，2 GB 主机勿盲目调大 |
| `APP_SEED_ENABLED` | `true` | 是否允许空库首次写入演示数据；生产演示可保留，不需要时设 `false` |
| `APP_DEMO_PASSWORD` | 空 | 首次写入演示账号的统一口令；空则生成随机口令并仅在日志出现一次；至少8字符 |
| `SESSION_COOKIE_SECURE` | `false` | 生产 HTTPS 环境务必设为 `true` |
| `APP_REMINDERS_ENABLED` | `true` | 是否启用站内提醒定时扫描；设为 `false` 时不运行“临近开始/截止”提醒，审核/递补等事件通知仍会生成 |

JVM、会话超时、连接池超时、提醒扫描间隔（默认 5 分钟）与提醒窗口（默认 24 小时）等在 `backend/src/main/resources/application.yml`。启动时由 Flyway 自动执行数据库迁移；旧库会按版本升级，应用数据库账号需要 `CREATE`、`ALTER`、`INDEX` 等迁移权限（见部署说明）。生产上线步骤与 2 GB 建议见 [部署说明](#部署说明)及 [Tomcat 10.1 + WAR 部署说明](docs/DEPLOYMENT.md)。

## 测试

前置：创建 `campus_event_test` 测试库（上面脚本已建）。在 PowerShell 中：

```powershell
$env:JAVA_HOME = 'D:\Java\jdk_17'
$env:TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_event_test?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false&rewriteBatchedStatements=true'
$env:TEST_DB_USERNAME = 'root'
$env:TEST_DB_PASSWORD = '你的数据库密码'
$env:TEST_LOCK_DELAY_MS = '45'

cd backend
.\mvnw.cmd test
```

本次交付前实际运行结果（2026-12-31 本地重跑）：**22 个测试全部通过，0 失败、0 错误**。测试直接走真实 HTTP、Cookie/CSRF、固定测试时钟、真实 MySQL；并发测试用独立登录会话和线程闸门同步发起请求，并在测试配置下于取得活动锁后注入短暂延迟，使竞争请求真正进入同一临界区。测试类会自动维护测试库夹具，**只可用于测试库**。`pom.xml` 的 Surefire 配置已内置 Mockito 所需 JVM 参数，受限环境可直接运行测试。

| 测试类 | 数量 | 覆盖重点 |
| --- | --- | --- |
| `RecommendationCalculatorTest` | 5 | 67.50 示例、重叠/相邻空闲时段先合并、越界不重复计分、无标签/无命中、小数舍入。 |
| `CampusEventIntegrationTest` | 17 | 认证与角色越权、审核与跨校区范围、驳回修改重提、审核轨迹保留、偏好与推荐/资格分离、半开时间区间、报名窗口关闭、候补跳过与递补事务、幂等、无人合格留空位、5 类真实并发场景；校区管理员新建/编辑/启停用/重置口令、跨校区隔离、管理员账号不可管理；口令重置、停用及自助改密后的会话失效；活动地点/咨询方式校验与阶段展示；审核/递补/跳过通知、跨用户已读隔离；提醒扫描幂等；推荐/参与记录/活动/通知的搜索、筛选、排序、分页与统计日期范围。 |

并发轮次：最后席位 50 轮；同人同活动 4 客户端并发重复提交 20 轮；同一学生并发报两场重叠活动（交换请求方向）25 轮；并发重复取消 20 轮；取消与新报名竞争 20 轮。详细记录见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

另外使用一次性无头 Chrome 脚本做了界面走查：学生通过页面成功报名后按钮变为“取消报名”、名单抽屉可见 `student1`、操作日志展示“学生报名成功”、管理员待审核与统计页可渲染，390 px 手机宽度无横向溢出，全程无未捕获页面异常。本轮新增界面走查覆盖推荐页关键词检索与分页、消息中心未读角标与全部已读、主办方活动检索与地点/联系方式表单、管理员审核搜索、统计日期范围筛选及移动端；脚本不属于仓库测试套件，截图保留在 `docs/screenshots`。

## API 概览

所有业务接口在 `/api` 下，返回 JSON。除登录、获取 CSRF、健康检查外均需会话认证；`POST/PUT/DELETE` 需携带 `X-XSRF-TOKEN` 请求头。前端已通过 Axios 自动处理；手工调用时先 `GET /api/auth/csrf` 保存返回的 token 与 Cookie。错误统一为 `{ "code": "...", "message": "中文说明" }`，冲突业务错误使用 HTTP 409。

| 方法 | 路径 | 角色 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/health` | 公开 | 应用与数据库健康检查 |
| GET | `/api/auth/csrf` | 公开 | 获取 CSRF token（同时设置 XSRF Cookie） |
| POST | `/api/auth/login` | 公开（需 CSRF） | `{username,password}`，成功后建立会话 |
| POST | `/api/auth/logout` | 已登录 | 注销并使会话失效 |
| GET | `/api/auth/me` | 已登录 | 当前用户、角色、校区、年级 |
| POST | `/api/auth/change-password` | 已登录 | `{currentPassword,newPassword}` 修改本人登录口令；保留当前会话，其他会话失效 |
| GET | `/api/meta/reference` | 已登录 | 校区、标签、年级字典 |
| GET | `/api/student/recommendations` | 学生 | 已通过且未开始的活动、分数、理由与动作状态 |
| GET | `/api/student/recommendations/page?keyword=&campusId=&tagId=&dateFrom=&dateTo=&sort=&scope=&page=&size=` | 学生 | 推荐检索、排序与分页；`sort=score/deadline/start`，`scope=all/open/mine`；返回 `items/total/page/size` 及全局 `allCount/availableCount/mineCount` |
| GET / PUT | `/api/student/preferences` | 学生 | 读取/整体替换兴趣标签和空闲时段 |
| GET | `/api/student/participations` | 学生 | 我的全部参与记录、候补号、跳过原因 |
| GET | `/api/student/participations/page?keyword=&tab=&page=&size=` | 学生 | 参与记录按名称/地点/主办方搜索，`tab=all/confirmed/waitlisted/history`，返回各分类计数与分页 |
| POST | `/api/student/activities/{id}/register` | 学生 | 报名（幂等返回 `ALREADY_REGISTERED`） |
| DELETE | `/api/student/activities/{id}/registration` | 学生 | 取消已确认报名并同步递补 |
| POST | `/api/student/activities/{id}/waitlist` | 学生 | 满额时加入候补 |
| DELETE | `/api/student/activities/{id}/waitlist` | 学生 | 退出候补（不触发递补） |
| GET / POST | `/api/organizer/activities` | 主办方 | 我的活动 / 新建草稿 |
| GET | `/api/organizer/activities/page?keyword=&status=&page=&size=` | 主办方 | 我的活动关键词/状态检索与分页，返回各状态计数 |
| GET / PUT | `/api/organizer/activities/{id}` | 主办方（本人） | 查看 / 修改草稿或已驳回活动 |
| POST | `/api/organizer/activities/{id}/submit` | 主办方（本人） | 草稿/已驳回 → 待审核 |
| GET | `/api/organizer/activities/{id}/participants` | 主办方（本人） | 名单、候补号、原因及操作日志 |
| GET | `/api/admin/activities?status=` | 校区管理员 | 本校区活动，可按状态筛选 |
| GET | `/api/admin/activities/page?keyword=&status=&page=&size=` | 校区管理员 | 本校区活动关键词/状态检索与分页，返回各状态计数 |
| POST | `/api/admin/activities/{id}/approve` | 本校区管理员 | 通过并发布，记录审核轨迹 |
| POST | `/api/admin/activities/{id}/reject` | 本校区管理员 | `{reason}` 必填，驳回并保留轨迹 |
| GET | `/api/admin/statistics?from=&to=` | 校区管理员 | 本校区已通过活动的参与统计；`from/to` 为活动开始日期（含端点）；返回每场活动的阶段与汇总 |
| GET | `/api/admin/users?keyword=&role=&enabled=` | 校区管理员 | 本校区学生与主办方账号列表，可按账号名、角色、启用状态筛选 |
| POST | `/api/admin/users` | 校区管理员 | `{username,password,role,grade}` 新建本校区学生或主办方账号（角色仅 `STUDENT`/`ORGANIZER`） |
| PUT | `/api/admin/users/{id}` | 本校区管理员 | `{username,grade,enabled}` 编辑账号名、学生年级、启用状态；不能修改角色/校区，不能管理管理员账号 |
| POST | `/api/admin/users/{id}/reset-password` | 本校区管理员 | `{password}` 重置口令并使该账号所有会话失效 |
| GET | `/api/notifications?unreadOnly=&page=&size=` | 所有已登录用户 | 本人站内消息分页、未读筛选与未读数 |
| GET | `/api/notifications/unread-count` | 所有已登录用户 | 本人未读消息数（顶栏角标轮询） |
| POST | `/api/notifications/{id}/read` | 所有已登录用户 | 将本人单条消息标为已读；他人消息返回 404 |
| POST | `/api/notifications/read-all` | 所有已登录用户 | 将本人全部未读消息标为已读 |

状态枚举：活动 `DRAFT / PENDING / APPROVED / REJECTED`；活动展示阶段 `UPCOMING / ONGOING / ENDED`（由时间推导，不改变审批状态）；参与 `CONFIRMED / WAITLISTED / CANCELLED / WITHDRAWN / SKIPPED`。动作日志 `REGISTER / WAITLIST_JOIN / CANCEL / WAITLIST_WITHDRAW / PROMOTE / PROMOTE_SKIP`。通知类型 `ACTIVITY_APPROVED / ACTIVITY_REJECTED / WAITLIST_PROMOTED / WAITLIST_SKIPPED / ACTIVITY_STARTING_SOON / REGISTRATION_CLOSING_SOON`。

原有数组列表接口（`/api/student/recommendations`、`/api/student/participations`、`/api/organizer/activities`、`/api/admin/activities`、`/api/admin/users`）继续保留；分页页面使用新增的 `/page` 接口，响应中 `items` 为当前页内容、`total` 为符合条件的总数。

## 关键设计与数据一致性

详细规则在 [十天计划修订方案](多校区校园活动平台_十天开发计划修订与实施方案.docx) 及源码，实现要点：

- **名额事实来源唯一**：`participation` 中 `status='CONFIRMED'` 的记录是唯一事实，容量比较、剩余名额、统计均实时计数；没有独立的可写“已占数”列。
- **事务模板**：`EnrollmentService` 用 `TransactionTemplate` 设 `ISOLATION_READ_COMMITTED`，在 `@Transactional` 外统一对 `ConcurrencyFailureException` 整事务重试最多 3 次；所有状态变更、递补扫描、日志同一事务提交或回滚。
- **锁顺序**：`SELECT id FROM activity WHERE id=? FOR UPDATE` 锁目标活动 → `SELECT ... FROM app_user WHERE id=? FOR UPDATE` 锁学生 → 同活动内复核；候补按 `queue_ticket ASC` 逐个锁学生。
- **唯一约束**：`UK(activity_id, student_id)` 保证每生每活动一条当前记录；`queue_ticket` 由该活动历史最大值递增分配，退出/取消/跳过不回收、不重用，重新排队取新号。
- **冲突规则**：`[start,end)` 左闭右开，只与其他 `CONFIRMED` 活动比较；`existing.start < new.end AND existing.end > new.start` 即冲突。
- **CSRF**：`CookieCsrfTokenRepository` + `X-XSRF-TOKEN`；登录使用 `AuthenticationManager` + BCrypt，成功后轮换会话标识并保存 `SecurityContext`；无状态 API 也受角色 URL 边界保护，另在服务层校验对象归属/校区范围。
- **安全基线**：只开放必要静态资源和 `/api`；`/api/**` 未匹配路径默认拒绝；MyBatis 未使用，所有 SQL 参数化；输入在服务层做存在性和业务范围校验；错误不回显堆栈；真实密钥仅环境变量。生产需再按部署说明启用 HTTPS Cookie。
- **版本化迁移**：数据库结构由 Flyway 管理（`V1__initial_schema.sql` 为原 11 张表基线，`V2__notifications_and_activity_location.sql` 增加活动地点/咨询方式与 `notification` 表）；新库首次启动按顺序建表，旧库自动基线后升级，不再执行旧的 `schema.sql`。
- **通知与提醒**：审核/递补事件通知与业务状态在同一事务提交；提醒扫描在独立事务中运行，`notification` 表的 `dedupe_key` 唯一约束防止重复提醒。提醒只面向已有参与记录的用户（已确认活动的临近开始提醒、候补中活动的报名截止提醒），不做邮件/短信/微信推送。定时任务按当前单实例部署设计，`APP_REMINDERS_ENABLED=false` 可仅关闭扫描。
- **检索与分页**：推荐先按固有评分规则生成完整排序，再做关键词、校区、标签、日期、范围过滤和分页，分数口径不变；主办方/管理员活动列表使用 SQL 条件与 `LIMIT/OFFSET` 分页；每页大小限制为 1–50，关键词最长 50 字。
- **活动阶段**：`UPCOMING / ONGOING / ENDED` 由 `start_at`、`end_at` 与当前时钟推导，仅作为展示与筛选依据，不新增审批状态，也不改变“通过后字段锁定”的规则。

### 筛选条件与计划书的细微差异

- **已通过活动在审核通过后全部业务字段锁定**：草稿/被驳回可编辑；待审核与已通过的后端拒绝修改。
- **取消/退出/加入候补都在报名窗口内**：`now < reg_end_at`；重复取消已取消记录会幂等返回 `ALREADY_CANCELLED`，即便窗口已关闭也不会再触发递补。窗口关闭后新的取消请求返回 409 `WINDOW_CLOSED`。
- **被跳过不自动复活**：窗口仍开放时，学生本人可重新报名/候补，重新入队取尾号。
- **“有效报名总数 ÷ 总容量”汇总**：校区级使用率按容量加权，不平均活动百分比；仅统计本校区已通过活动。
- **推荐只读当前学生档案**：学生只能改兴趣与空闲时段，年级/校区只由数据库档案决定，接口不接受前端传入身份或角色。
- **报名截止后界面不再提供可写动作**：即使此前已确认或候补，推荐项也显示“报名已截止”，仅保留状态展示，不再显示可点击的取消/退出按钮；对应后端写入同样拒绝。
- **统计时间范围**：`from`/`to` 按活动开始日期（含端点）过滤；不传时保持原有“本校区全部已通过活动”的口径。待审核数量仍按本校区全部待审核活动显示。
- **通知与提醒边界**：通知是站内消息，不会发送到校外；提醒扫描默认每 5 分钟一次、窗口 24 小时，只提醒已确认/候补中的学生，不会提醒尚未报名的学生。

## 部署说明

课程要求采用**外部 Tomcat + WAR**，完整命令见 [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)。项目提供 [Tomcat systemd 样例](deploy/systemd/tomcat.service.example)、[HTTPS Nginx 反代样例](deploy/nginx/campus-event.conf.example) 和 [无域名 HTTP 反代样例](deploy/nginx/campus-event-http-ip.conf.example)；样例中的域名、证书路径需按实际环境替换。

上线要点：

1. 本地执行 `npm ci`、`npm run build`，再在 `backend` 执行 `.\mvnw.cmd -DskipTests package`，产物为 `backend/target/campus-event-platform.war`。服务器不需要安装 Node.js 或 Maven。
2. Ubuntu 22.04 自带源里的旧版 Tomcat 9 基于 `javax.*`，与本项目的 Spring Boot 3 / `jakarta.*` 不兼容。应安装 Apache 官方 **Tomcat 10.1.x**（已在 10.1.63 验证），以专用 `tomcat` 用户运行。
3. WAR 必须以 `ROOT.war` 部署到 `/opt/tomcat/webapps`，由 Tomcat 提供根上下文；浏览器里的 `/api`、`/assets` 和 `/favicon.svg` 都依赖根路径。
4. 在 `/etc/campus-event/app.env` 配置数据库连接、首次演示口令和 `SESSION_COOKIE_SECURE`；该文件权限设为 `640 root:tomcat`。JVM 建议 `-Xms128m -Xmx384m -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=96m -Duser.timezone=Asia/Shanghai`。
5. 课程临时演示可让 Tomcat 直接监听公网 `8080`（`SESSION_COOKIE_SECURE=false`）；没有域名时，也可让 Tomcat 仅监听 `127.0.0.1:8080`，由 Nginx 的 80 端口提供临时 HTTP 访问。正式公网访问应由 Nginx 终止 TLS 并反代，同时设 `SESSION_COOKIE_SECURE=true`。MySQL 3306 始终不对公网开放。
6. 每次发版保留上一个 WAR 以便回滚；升级前先备份；应用启动时 Flyway 会自动执行新版本迁移脚本（本次 V2 需要 `ALTER`、`CREATE`、`INDEX` 权限）。`mysqldump` 备份业务库并至少下载一份到本地；上线前使用虚构演示数据。
7. 2 GB 机器的资源校准、停止加压实线、备份恢复与测试方法见计划书第五、六章。项目已在开发机和一台 Ubuntu 22.04 云服务器（Tomcat 10.1.63 + MySQL 8.0.46）上完成 WAR 部署与公网 HTTP 登录验证；域名 HTTPS、ICP 备案和正式容量测试仍需按实际情况完成。

## 初版边界

**已完成 P0**：三类角色完整界面与后端权限、活动全生命周期、可解释推荐、偏好设置、并发安全的报名/取消、候补队列、事务内复核递补、跳过原因、审计日志、名单、统计、账号与用户管理（本校区学生/主办方账号的新建、编辑、启停用、重置口令及全员自助改密）、活动地点与咨询方式、站内通知与提醒、列表检索筛选分页、活动阶段与统计时间范围、WAR 交付与外部 Tomcat 10.1 部署、Flyway 数据库迁移与演示数据、自动化测试。

**暂未实现或不在本初版范围**：

- 无在线支付、签到、统一身份认证、多场次/多轮会签、选座、导出、图表大屏；已实现站内通知，但不做邮件/短信/微信等外部推送；未引入 Redis、消息队列、微服务、容器编排。
- 推荐权重固定为 50/20/30，未提供后台调权界面。
- 后端选型为 **Spring Boot 3.5.16**，而非计划书的 4.x。原因是本机缓存、JDK 17 环境中已先验证 3.5.x 的 Spring Security/JDBC 兼容性，优先保证初版可构建可运行；升级到 4.x 需要单列任务回归，不影响当前业务流程与接口语义。
- 无公开注册入口，也未做找回密码/邮箱或短信验证；校区管理员只能维护本校区的学生与主办方账号，不能创建或停用管理员账号，也不能在后台修改账号的角色或所属校区。演示数据仍由初始化脚本写入。
- 纯单元测试只覆盖推荐计算核心；未做浏览器端自动化进入仓库测试套件（一次性 Chrome 走查见截图与报告）、未做 k6/JMeter 生产压测，不宣称具体并发容量上限。
- 已在开发机（独立 MySQL 8.0.45 + JDK 17）上完成 22 项测试和无头 Chrome 走查，并在 Ubuntu 22.04 云服务器上完成外部 Tomcat 10.1.63 + MySQL 8.0.46 的 WAR 部署、健康检查、公网登录与受保护接口验证；实际 `.top` 域名备案接入、HTTPS 和正式压力测试尚未完成。

## 后续建议

1. 先部署到目标服务器并按计划书 D8 做 2/5/10 会话小规模冒烟与整机内存实测，再决定答辩环境。
2. 补充校区与兴趣标签字典维护、活动取消/改期等需要新状态机或新权限的功能前，先为它们写清规则与交集测试；不要在现有“通过后锁定”路径上直接加旁路。
3. 把浏览器走查脚本整理进独立 e2e 目录；在真实域名后增加自动续期监控、备份定时任务与错误告警。
4. 若后续确需升级 Spring Boot 4.x，另开分支升级依赖并跑完整 22 项测试与界面走查，不同时改业务规则。

---

项目选题与原十天计划书：多校区校园活动推荐与名额分配系统 · Web 开发课程期末项目（第七题）。所有演示数据均为虚构。
