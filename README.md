# 拾光集（shiguangji）· AI 智能行程协同

> 通知抓取 + AI 待办识别 + 时空智能排程 + 三级递进提醒 + 好友两级授权的行程协同系统。
> 交付形态：**Android APP（唯一 C 端）+ Web 管理后台 + Spring Boot 后端**。

---

## 一、功能概览

| 模块 | 能力 |
| --- | --- |
| 通知抓取与 AI 待办识别 | 无障碍服务读取通知、应用级授权与一键撤回、全量留痕、AI 解析、置信度分流、Hash 去重 |
| 时空智能排程 | 硬约束锁定、无时间灵活待办自动排程、优先级、通勤与休息缓冲、冲突标注、超时自动重排 |
| 推送与消息中心 | 站内消息表持久化（离线不丢）、WebSocket 心跳实时推送、UniPush 2.0 + 系统通知栏、未读角标、一键测试推送 |
| 隐私与好友协同 | 手机通讯录读取匹配加好友、手机号/ID 添友、两级好友授权、备注二次授权、行程直推好友并一键导入、留痕与清空 |
| 用户交互与基础功能 | 极简石墨黑金视觉风格、居中时间选择器、RRule 周期、SQLite 离线缓存与补传、系统日历双向同步 |
| Web 管理后台 | 登录、ECharts 数据看板、用户管理、访问日志审计、运营配置（统一石墨黑金配色） |

---

## 二、目录结构

```
Smart-Scheduling/
├── backend/          Spring Boot 2.7 后端（MyBatis-Plus + Sa-Token + MySQL + Redis + WebSocket）
│   ├── src/main/resources/db/   schema.sql / data.sql
│   ├── Dockerfile  docker-compose.yml
│   └── pom.xml
├── app/              uni-app（Vue3 + Vite5）Android 客户端
│   ├── src/          pages / services / api / utils / config
│   └── native/android/notification-listener/   无障碍通知读取原生插件源码（可选）
├── admin-web/        Vue3 + Element Plus + ECharts 管理后台
├── docs/
│   ├── apifox/       OpenAPI 规范（58 paths / 40 schemas）+ 联调说明
│   ├── 打包指南.md    Android 云打包 / 本地打包、iOS 边界与降级步骤
│   ├── 测试记录.md    基线 → 清理 → 格式化 → 回归全记录
│   └── 前端设计规范.md
├── 需求文档.md  技术栈.md  IDEA.md  开发进度与测试报告.md
└── README.md
```

---

## 三、技术栈

- **后端**：Spring Boot 2.7.18、MyBatis-Plus 3.5.5、Sa-Token 1.37、Hutool、MySQL 8、Redis、WebSocket、JDK 17
- **APP**：uni-app 3.x（Vue 3）+ Vite 5，Android 原生能力通过 UTS / 原生插件桥接
- **后台**：Vue 3、Vue Router 4、Element Plus 2.7、ECharts 5、Axios
- **第三方（可选）**：DeepSeek（AI 解析）、阿里云短信、UniPush 2.0（个推）
  —— 未配置凭证时均有降级路径，不影响主流程演示。

---

## 四、本地运行

### 方式 A：直接跑（Windows / CMD）

需要：JDK 17、MySQL 8、Redis、Node.js 18+。

```bat
:: 1) MySQL（示例用独立实例 3307，root 空密码；也可直接用已有 3306 实例并导入 db/schema.sql、data.sql）
"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqld.exe" --no-defaults --port=3307 --datadir="<数据目录>" --console

:: 2) Redis
<项目路径>\Smart-Scheduling\.runtime\redis\redis-server.exe --port 6379

:: 3) 后端（jar 已构建；空密码用命令行参数传，不能用 set VAR= ，CMD 会把变量删掉）
cd /d <项目路径>\Smart-Scheduling\backend
"<JDK17>\bin\java.exe" -jar target\smart-schedule-server-1.0.0.jar ^
  --spring.datasource.url="jdbc:mysql://127.0.0.1:3307/smart_schedule?useUnicode=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai" ^
  --spring.datasource.username=root --spring.datasource.password= ^
  --spring.redis.host=127.0.0.1 --spring.redis.port=6379

:: 4) 前端（各开一个窗口）
cd /d <项目路径>\Smart-Scheduling\app        && npm run dev:h5
cd /d <项目路径>\Smart-Scheduling\admin-web  && npm run dev
```

| 服务 | 地址 |
| --- | --- |
| 后端 | http://127.0.0.1:8080 |
| APP H5 | http://127.0.0.1:5173 |
| 管理后台 | http://127.0.0.1:5174 |

默认管理员手机号：`13800000000`；演示模式下验证码直接在接口响应中返回（`devCode`）。

### 方式 B：Docker Compose

```bash
cd backend
docker compose up --build     # MySQL 3306（root/root）+ Redis 6379 + 后端 8080
```

---

## 五、打包

> ⚠️ 重新打后端包前**必须先停掉正在运行的后端进程**，否则 Windows 下 `mvn clean` 删不掉被占用的 jar。

```powershell
# 一键全端打包（生成后端 JAR、管理后台 zip、APP H5 zip、Android .wgt 到 release/）
powershell -ExecutionPolicy Bypass -File scripts/build-all.ps1
```

也可按模块分别打包：

```bat
:: 后端 jar
cd /d <项目路径>\Smart-Scheduling\backend
set JAVA_HOME=<JDK17 路径>
mvn clean package -DskipTests          :: 产物 target\smart-schedule-server-1.0.0.jar

:: 管理后台静态包
cd /d <项目路径>\Smart-Scheduling\admin-web && npm run build     :: 产物 admin-web\dist

:: APP H5 演示版
cd /d <项目路径>\Smart-Scheduling\app       && npm run build:h5   :: 产物 app\dist\build\h5

:: Android 资源编译（云打包前置自检）
cd /d <项目路径>\Smart-Scheduling\app       && npm run build:app  :: 产物 app\dist\build\app
```

**Android APK**（HBuilderX 云打包）：

1. HBuilderX 打开 `Smart-Scheduling/app` 目录；
2. `app/src/manifest.json` 的 `appid` 需登录 DCloud 账号后生成并填入（当前为空）；
3. `app/src/config/index.js` 的非 H5 分支 `BASE_URL` / `WS_URL` 改为真机可访问地址（局域网 IP 或 HTTPS 域名，**不要用 localhost**）；
4. 菜单 **发行 → 原生 App-云打包** → Android → 自有证书（keystore 需自行生成并妥善保管，**不要提交到仓库**）；
5. 若集成通知抓取原生插件：按 `app/native/android/notification-listener/README.md` 编译 AAR 放入 `app/nativeplugins/`，并在 `manifest.json` 登记，打包时勾选「打包原生插件」。

**Web 后台部署**：Nginx 托管 `admin-web/dist`，并反代 `/api/` → `127.0.0.1:8080/api/`、`/ws/` → `127.0.0.1:8080/ws/`（需带 `Upgrade` 头，WebSocket 提醒依赖）。

**iOS**：按需求文档「平台限制」条款不开发 —— 系统沙盒禁止读取第三方 App 通知，核心功能不可用。降级打包步骤见 `docs/打包指南.md` 第三节。

---

## 六、测试结果

| 项目 | 结果 |
| --- | --- |
| 后端接口冒烟 | 59 / 59 通过 |
| 扩展能力（重排建议、硬约束） | 3 / 3 通过 |
| 三级提醒 + WebSocket | 通过 |
| 定时任务（到期回收、自动重排推送） | 2 / 2 通过 |
| 前端 UI 自动化（后台 4 项 + APP 10 项） | 14 / 14 通过 |
| OpenAPI 规范校验 | VALID（58 paths / 40 schemas） |

明细见 `开发进度与测试报告.md` 与 `docs/测试记录.md`。

---

## 七、已知限制 / 未验证项

1. **Android 原生插件**：无障碍通知读取 AAR 需在有 Android SDK 的环境编译并真机验证；当前仓库提供源码与集成步骤。
2. **iOS**：不发布（通知抓取不可用）。
3. **第三方凭证**：UniPush、阿里云短信、DeepSeek 未配置真实凭证，仅验证降级逻辑。
4. **系统日历同步**：仅 Android（CalendarProvider）实现；H5 端为降级提示。
5. **明文 HTTP**：Android 9+ 对明文流量有限制，正式包建议后端走 HTTPS。

---

## 八、文档索引

- [`需求文档.md`](需求文档.md) —— 产品需求
- [`技术栈.md`](技术栈.md) —— 技术选型说明
- [`IDEA.md`](IDEA.md) —— 设计思路
- [`开发进度与测试报告.md`](开发进度与测试报告.md) —— 进度矩阵、启动命令、测试明细
- [`docs/打包指南.md`](docs/打包指南.md) —— Android / iOS 打包与合规
- [`docs/apifox/README.md`](docs/apifox/README.md) —— 接口联调（导入、环境变量、自动登录脚本）
- [`docs/测试记录.md`](docs/测试记录.md) —— 测试全记录
- [`docs/前端设计规范.md`](docs/前端设计规范.md) —— APP 端设计规范
