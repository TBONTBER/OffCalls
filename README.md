# OffCalls

OffCalls 是一款 Android 来电显示与主动查找应用：号码簿同步一次，来电、拨出和日常查找都在本机完成。

- 识别命中才显示姓名与组织，可在锁屏隐藏姓名；所有通话默认放行。
- 按姓名、组织或号码查找，逐层浏览组织树，点号码打开系统拨号盘。
- 直属、行业两层可单独同步；大号码簿只拉变化分片，中断后可续传。
- 零后台任务，不读写系统通讯录，不上传号码或行为，不做拦截或埋点。

**1.0.0 · Android 10（API 29）及以上 · MIT**。已通过真机验证。[截图占位与取景清单](docs/images/README.md)

## 快速开始

1. 准备 JDK 17+、Android SDK 35，把 JAVA_HOME 指向 JDK，打开仓库根目录。
2. 无需设备即可运行 `./gradlew testDebugUnitTest`。运行 `./gradlew assembleDebug`；连接已授权 adb 的设备，运行 `./gradlew installDebug`。
3. 打开 OffCalls，完成角色与通知引导。查找页齿轮进入设置，按健康卡提示授权；READ_CONTACTS 使系统派发已存号码，OffCalls 不读取通讯录。
4. 首装号码库为空。在「直属层」或「行业层」填入自托管 HTTPS 根 URL，点「立即同步」，返回查找。自用号码簿由维护者部署于家庭内网，格式见[接口文档](接口文档.md)及[服务端开发包](server-spec/README.md)。

## 文档地图

|读者|入口与用途|
|---|---|
|产品与实现者|[终版需求](需求-终版.md)定义场景和验收范围；[架构与实现](docs/架构与实现.md)说明线程、持久化、匹配和同步边界。|
|界面开发者|[界面规格](docs/界面规格.md)给出路由、状态、原文、设计 tokens；视觉对照从[最终原型入口](design-v4/offcalls/README.md)开始。|
|维护者|[决策记录](docs/决策记录.md)解释接受与否决的设计；[安卓开发规范](安卓开发规范.md)列出权限、组件与磁盘足迹。|
|服务端开发者|[接口文档](接口文档.md)解释托管与验证；[服务端开发包](server-spec/README.md)提供 OpenAPI、JSON Schema、夹具和号码向量。|
|测试与发布人员|[测试规格](docs/测试规格.md)说明自动化行为；[人工测试脚本](测试清单-P4.md)用于重复验收；[构建与发布](docs/构建与发布.md)列出工具链、命令和签名步骤。|
|接手项目的开发者|[工作指引](CLAUDE.md)列出变更前检查；[变更记录](CHANGELOG.md)记录版本历程。|
|查阅历史|[V0 草稿](需求.md)和[历史路线图](开发计划.md)保留早期范围及阶段取舍。|

本项目采用 [MIT 许可证](LICENSE)。

## 第三方材料

- 启动图标 `res/drawable/ic_launcher_foreground.xml` 的听筒路径取自 Material Icons 的 `call` 图标。[Apache-2.0 许可证](licenses/material-design-icons-LICENSE.txt)
- 三代设计原型中的线性 SVG 图标取自 Feather Icons，部分有改动。[MIT 许可证](licenses/feather-icons-LICENSE.txt)
- Gradle Wrapper（`gradle/wrapper/gradle-wrapper.jar`）来自 Gradle 标准分发，采用 Apache-2.0 许可证。

运行时依赖通过 Gradle 引用，许可证见各依赖自身。
