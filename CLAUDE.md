# OffCalls 维护指引

V1 1.0.0 定版。230 个 JVM 单测通过。7 个仪器测试，其中读写竞态一项在慢速模拟器上可能因样本量守卫失败（不是正确性失败），见[测试规格](docs/测试规格.md#已知问题)。已通过真机验证。

先读[终版需求](需求-终版.md)、[架构与实现](docs/架构与实现.md)、[决策记录](docs/决策记录.md)。工具链与 JAVA_HOME 设置见[构建与发布](docs/构建与发布.md)。

## 工作约定

- TDD：纯逻辑放可纯 JVM 单测的对象里，先补单测再改实现
- 隐私：号码簿外号码一律不写日志（日志走 `util.OffLog` + `util.Redact`）
- 不新增权限：只有 INTERNET + POST_NOTIFICATIONS + ROLE_CALL_SCREENING + READ_CONTACTS（**持有不读**：只为让 Telecom 筛查已存联系人的来电；不得访问通讯录 provider，`NoContactsReadTest` 守护）；不申请 CALL_PHONE / READ_CALL_LOG / READ_PHONE_STATE / READ_PHONE_NUMBERS / RECEIVE_BOOT_COMPLETED
- 新增任何文件/组件/后台任务/通知渠道/权限/依赖前先对照 `安卓开发规范.md`，并同步更新其中的足迹清单（§1.6）与渠道清单（§5）；提交前过一遍 §13 自检
- 行为变更应更新对应的实现、界面或测试规格，并登记 CHANGELOG。
