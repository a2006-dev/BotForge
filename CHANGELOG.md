# 更新日志

本文件记录每个发布版本的用户可见变化。

格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

条目只陈述事实：做了什么、影响到谁、有什么代价。不写效果评价，
因为「更流畅」「更强大」这类词无法验证，读者也无从核对。

---

## [未发布]

对应 `versionName 1.8.7`（versionCode 45）之后提交、尚未单独编号的改动。

### 新增

- **统一扩展包 `.bfpack` v2**。单一包可在 `manifest.json` 中同时声明
  `commands`（QQ 指令）、`ai_tools`（交给模型调用的函数）、`ui_actions`
  （App 内面板动作）与 `permissions`（权限标签，带风险等级）。三种能力可任意组合，
  允许其中两类为空。清单读取收敛到 `pkg/PackageManifestReader`，兼容 v1 的
  `plugin.json` 与 `tool.json`，旧包按兼容模式读取并给出迁移警告。
  规范见 `docs/TOOLPKG.md`。
- **扩展包导入与卸载**。系统文件选择器选 `.bfpack`，解压到临时目录、解析清单、
  校验 api 版本与 id 冲突，展示权限清单与风险警示后由用户确认，再落盘并重载注册中心。
  解压带 zip 路径穿越防护与体积上限。卸载走 L3 核对确认，同时清理 `PackagePrefs`。
  导入入口在扩展中心页与插件页各有一处。
- **扩展详情页**。展示 README 说明、作者/版本/许可证、权限声明清单（按风险四档着色，
  未知权限额外打出原始声明）、可视化配置表单，以及在线试运行面板。
- **扩展中心页**。合并原插件页与工具集页，按「插件」「工具包」两条通道分开陈述，
  因为两者风险模型不同：插件靠聊天指令主动触发，工具包是模型可自行决定调用的函数。
- **工具调用三档权限**。`ALLOW` / `ASK` / `DENY` 逐工具可调。`ASK` 档在 QQ 端触发时
  挂起等待确认：发一张带两颗按钮的 markdown 卡片，点击等同用户自己发消息，落进既有的
  `/确认 <码>` / `/拒绝 <码>` 分支；也支持直接手打指令。确认码 6 位、60 秒有效、
  只能用一次，且只认主人本人（管理员不行）。
- **独立结构化审计中心 `AuditStore`**。高危操作落盘为 JSONL，按天分文件并轮转。
  记录时间、机器人、场景、触发者、包名、工具或指令、脱敏后的参数摘要、决策、
  退出码与耗时。写入绝不抛异常——审计是旁路，失败只记在 `lastError` 里。
- **审计日志页**。按放行/待确认/拦截筛选，时间线展示，点击展开脱敏参数与耗时。
- **能力清单页**。只读看板，陈述当前有哪些包、包是否启用、每个工具什么权限档。
  与工具包设置页分工明确：这一页只看不动，改开关去设置页。
- **记忆管理页**。按「机器人 + 会话」列出本地记忆文件的大小、轮数与最后更新时间，
  支持展开预览对话记录、删除单条对话、清空单个会话、清空全部。
- **应用内试聊页**。无需配置 QQ 机器人或切出 App，选定人设 + 模型 + 启用工具后
  直接在 App 内测试对话与 Function Calling。每次回复下方可展开工具调用详情：
  工具名、入参、返回结果、耗时。工具会真的执行，界面上有明确标注。
- **配置备份与分享包**。导出人设预设与工具包清单为 JSON，`apiKey` 一律置空
  （含 API 池中的每一条），只导出用户覆盖过的包，`ALWAYS_ON` 整包跳过。
  导入只新增不覆盖，按 id 判冲突，新增项重写 id。
- **容器存储隔离选项**（默认关闭）。开启后容器不再整盘绑定 `/storage/emulated/0`，
  改为把工作区挂到 `/workspace` 与 `/sdcard`，另加一个只读分享目录。
- **QQ 媒体消息回传**。新增 `send_to_user` 工具，模型可把图片或文档发回当前会话，
  支持 png/jpg/jpeg/gif/webp 与 pdf/txt/csv/zip/log/md/json。发送经 `MediaOutbox`
  排队，本轮文字回复之后才发出。
- **Anthropic 协议 tool_use 循环**。补齐 `tool_use` / `tool_result` 的收发，
  不再退回纯聊天。工具相关的形状差异（`input_schema`、对象形式的 `tool_choice`、
  user 消息里嵌 `tool_result` 块）都收在 `ai/AnthropicCodec` 里。
- **图片消息**。解析 QQ attachments、下载后压缩，多模态送模型。下载带总超时，
  并在 UA 被拒时回退。
- **底部导航栏**。五个 Tab：首页、机器人、能力、日志、设置。二级详情页不画底部栏，
  避免「返回上一级」与「跳到另一个 Tab」两种导航语义并存。
- **深色主题与设计系统**。`Tokens.kt` 提供亮/暗双色系，`Dimen.kt` 提供间距与字号，
  `Shape.kt` 提供圆角形状。设置页可切换跟随系统 / 浅色 / 深色。
- **分级危险确认 `RiskConfirm`**。五个等级 L0–L4，L3 与 L4 需要手输核对词。
  机器人删除、人设删除、模型删除、群配置删除、扩展卸载、清空记忆、停止服务
  已统一接入，废弃旧的简单确认框。
- **插件配置表单**。包可在清单里声明 `config` KV，App 按类型自动生成表单，
  值以 `BF_CFG_<KEY>` 环境变量注入脚本，避免把 Token 硬编码在脚本里。
- **机器人页「已发现的群」**。群配置页顶部列出被动观察到的群（按最后活跃时间倒序），
  已在配置里的标「已配置」，其余给「启用」按钮，点击直接写入一条群配置，
  不用手抄 `group_openid`。「清除观察记录」走 L3 核对确认，只删观察记录，
  不动已配置的群。
- **能力页「生态与工具」入口组**。扩展中心 / 工具包与权限 / 审计日志 / 记忆管理 /
  应用内试聊五个入口收进能力页，此前这些入口只在设置页里。入口只做跳转，
  能力页「只读事实陈述」的定位不变。
- **扩展中心列表行补标签**。插件行显示「N 项高危权限」红标与「指令」能力标；
  工具包行显示「AI工具」能力标、「内置 / 本地导入」来源标与启用状态。
  高危判定为任一权限 `risk >= 2`，**未知标签也算高危**——解析不出来的权限
  风险不可知，宁可多报一条。
- **超长上下文改为摘要压缩**。`ai/MemoryCompactor` 把超出上限的早期轮次折成一条
  `system` 摘要（带 `[压缩摘要]` 前缀），尾部保留最近 60 条原文，
  不再无痕丢弃最早的轮次。

### 变更

- **终端运行环境从 Alpine 换成 Termux bootstrap**。`ASSET_ROOTFS` 指向
  `rootfs/termux-rootfs.tar`（gzip 流，约 32MB，解包约 95MB，4712 个文件）。
  包管理器是 Termux 的 `pkg` / `apt`（deb 仓库），不再是 `apk`。
  预装 bash、coreutils、curl、apt/dpkg；python3、git、gcc 需要自己装。
  身份是普通用户，不是 root。此前 `build.yml`、工具描述、`TOOL_GUIDE` 与 UI 文案
  存在四套互相矛盾的说法，现已统一到这一个事实基准。
- **交互式终端改用自建 JNI PTY**。`app/src/main/cpp/pty.c` 通过 JNI 直接调
  `openpty`，绕开 Android 对 `Os.openpty` 这类 hidden API 的限制。
  渲染仍是逐行文本，不是完整 VT100。
- **模型执行命令改走隐藏执行器 `HiddenExec`**。常驻 bash + 标记信封协议，
  全程不需要界面上那个交互式会话。终端因此从首页快捷入口移除，从设置页仍可进入，
  供人工排查 rootfs 与环境变量问题。
- **`HiddenExec` 增加失败熔断**。连续启动失败达上限后进入冷却，冷却期内直接返回
  上次的失败原因，不再每条消息都重新拉起 proot 并阻塞等待。
  熔断状态可通过 `diagnose_terminal` 查看，用户手动重装环境时清空。
- **高危工具默认收紧为 `ASK`**。`system_command`（借 Shizuku 走 shell:2000，
  能开应用、改系统设置、模拟点击、读屏）与 `run_plugin`（执行第三方脚本，
  脚本以应用自身权限运行）默认不再放行。此前默认 `ALLOW` 的理由是「设置页还没做、
  用户没有改权限的入口」，该前提已不成立。
- **群聊工具改为「白名单群 + 特权人」双闸门**。原实现只判「这个群是否在白名单」，
  不判「说话的人是谁」，等于把主人的手机 shell 敞开给整个群。
  现在两条闸门必须同时通过：群聊插件已开启且本群在白名单，且发言人必须是主人
  或本群管理员。
- **插件白名单改为默认拒绝**。
- **`RestartReceiver` 尊重用户主动停止**。除 `Config.keepAlive` 外还检查
  `canAutoRestart()` 与 `userStopped`，用户点了停止之后不再被系统拉回。
- **消息处理逐层拆出**。消息分片（`qq/MessageSplitter`）、冷却去重
  （`qq/CooldownGate`）、群发现（`data/GroupRegistry`）、审计归属
  （`ai/tool/AuditContext`）已从 `MessageHandler` 分离。`MessageHandler` 本身
  仍是单文件，尚未完成全部拆分。
- **密钥加密存储**。模型 API Key 走 `data/SecretStore`（Android Keystore），
  迁移后回写配置并清除磁盘上的明文残留。
- **错误分类与脱敏**。`data/ErrorTaxonomy` 把连接异常归为 14 类
  （DNS / TCP 建连 / TLS / WebSocket 握手 / 鉴权 / 读取超时 / 帧读取中途超时 /
  对端提前关闭 / 连接已关闭 / 网络不可达 / IO / 解析失败 / 心跳超时 / 未知），
  每类带一句可执行的排查方向。日志里的密钥、Cookie、Basic/Bearer 凭据统一脱敏。
- **WebSocket 层重写**。补齐分片帧拼装、帧边界超时、连接代次隔离
  （generation）与退避重连，对外暴露真实连接状态而非推测值。
- **界面全面迁到 Compose**。移除 9 个旧 AppCompat Activity，`appcompat` 依赖一并删除。
- **首页改为推送式状态同步**。由 `Logger` 订阅驱动，去掉 3 秒轮询。
- **全站文案收进 `Txt.kt`**。当前 594 个常量。文案统一为陈述句，
  用于后续多语言（i18n）。
- **包级 `runtime` 在 v1 指令包上真正生效**。`PluginManifest` 从清单读 `runtime`，
  `PluginRunner.run()` 按它分流：`android_sh` 仍走 `/system/bin/sh`，`proot` 交给
  `HiddenExec` 在 Termux 容器里用 `bash` 执行。插件目录自动映射到
  `/sdcard/Android/data/<包名>/files/...`（容器里没有宿主那条 `/storage/emulated/0` 路径），
  `BF_CFG_*` 改为逐条 `export` 注入。容器不可用时前置一句「容器不可用…请先到
  设置 → 终端环境 完成初始化」，不静默回落到 `sh`；调用方没传 `Context` 时明确失败。
  v1 `plugin.json` 的导入预览同样按清单读，不再写死 `android_sh`。
  v2 `manifest.json` 的 `runtime` 仍只是声明——它的 `commands` 还没有执行路径。

### 修复

- 首页机器人卡片把状态写死比较 `"ONLINE"`，而 `BotConnState` 枚举里是 `CONNECTED`，
  导致在线时显示原始英文且颜色恒灰。改为按枚举映射。
- 设置页「终端环境 → 配置/重装」的 `onOpenTerminal` 回调在 `AppNavHost` 里漏传，
  点击无反应。补上路由跳转。
- `AgentLoop` 达到 `maxRounds` 后构造了收尾约束提示却从未加入 `msgs`，
  模型收不到「轮数耗尽、禁止编造已完成」的约束。已在收尾请求前注入。
- `Config.seedDefaults()` 硬编码过真实 `appId` 与 `apiKey`，与
  `MainActivity.seedIfEmpty()` 逻辑重复。已清除并统一为一份干净的空模板。
- 图片消息在 `text.isEmpty()` 处被提前拦截，永远进不了读图分支。
- 读图卡死：下载补 8 秒总超时，并在 UA 被拒时回退。
- 审计脱敏正则会把 Basic/Bearer 方案名之后的凭据一起吃掉。
- `.bfpack` 导入器两处缺陷：`PluginManifest.parse()` 以 `null` 表示失败而不抛异常，
  `runCatching{}.getOrElse{}` 接不住；`commit()` 与 `uninstall()` 的包 id 校验规则
  曾各写一套。已统一到 `pkg.isSafePackageId`。
- 重复 Compose key 导致的崩溃（同一秒内出现两条完全相同的日志）。
- 终端 `argv` 拼成 `bash bash -c` 导致 `cannot execute binary file`。
- 终端解析压缩连续空行，改为按信封协议解析。

---

## [1.8.7]

接入 Shizuku，新增 `system_command` 工具。模型可通过 ADB 身份执行系统命令：
用 `am start` 打开应用、`pm list packages` 查已装应用、`settings get/put` 读写
系统设置、`input tap` 模拟点击、`screencap` 截图。需要用户授权 Shizuku。

## [1.8.6]

工具轮数上限改为可配置。

## [1.8.0]

抽出 `term/Envelope` 命令封装协议，并补齐单元测试。后续 1.8.1–1.8.5 为终端
启动与解析修复，包括连续空行压缩、`argv` 拼接错误、构建期 `LD_PRELOAD` 引号问题。

## [1.6.0]

自建 JNI PTY（`app/src/main/cpp/pty.c`），交互式终端会话真正可用。
此前用 `script` 建 PTY，会话会闪退。

## [1.5.0]

跳过 bootstrap fallback 的自动执行，改为在 `isReady` 之前做前置修复。

## [1.4.0]

rootfs 从 Alpine 换成 Termux 官方 `bootstrap-aarch64`。此后 1.4.1–1.4.9
均为终端启动修复：解包完整性校验改用 Termux 布局、proot/loader 不再复制到私有目录、
移除 `/linkerconfig` 绑定、bootstrap 第二阶段 uid 校验、`bash -il` 配合 home 目录。

## [1.1.5]

内置 Linux 终端（当时为 Alpine 3.19 rootfs）、工具包机制初版、
全站界面文案集中到 `ui/text/Txt.kt`。

## [1.1.5] 之前

此版本之前的发布记录未按本格式整理，变更内容见仓库的提交历史与 Release 说明。

---

## 说明

### 版本号约定

- 主版本：不兼容的接口或数据结构变更，需要用户迁移
- 次版本：向后兼容的功能新增
- 修订号：向后兼容的缺陷修复

内置 rootfs 的升级（如 Termux bootstrap 换版本）算作构建层面的变更，
记为修订号发布，因为用户无需做任何迁移操作。

### 已知限制

以下是当前版本明确的能力边界，写在这里避免被当成缺陷：

- **终端是逐行文本渲染，不是完整 VT100 模拟**。`vim`、`top`、`htop` 这类全屏程序
  显示会错乱，命令行流式输出正常。
- **只提供 `arm64-v8a` 一种架构**（`app/build.gradle` 的 `abiFilters`）。
  其他架构的设备上终端不可用，其余功能不受影响。
- **扩展包脚本没有沙箱**。脚本以应用自身权限运行，能读写 `/sdcard` 与应用私有目录。
  权限声明只用于安装前审查与提示，不是运行时强制隔离。
- **包级 `runtime` 字段：v1 `plugin.json` 已生效，v2 `manifest.json` 仍只声明**。
  v1 指令包写 `"runtime": "proot"` 会在 Termux 容器里用 bash 执行（插件目录经
  `/sdcard` 映射进容器，`BF_CFG_*` 以 `export` 注入）；v2 清单的 commands 还没有
  执行路径，加载器仍会提示「实际仍以 android_sh 方式运行」。proot 包首次执行前
  必须先完成终端环境初始化，否则会明确报「容器不可用」并给出设置入口。
- **存储隔离是拦截层，不是沙箱**。开启隔离后容器的工作区被限定在 `/workspace`
  与只读分享目录，但这是基于挂载配置的约束，不是内核级隔离。
- **QQ 媒体回传是异步单向的**。文件在本轮文字回复之后才发出，成败不回报给模型，
  所以模型无法确认用户是否收到。文档发送走 `file_type=4`，该类型在官方文档中
  标为「暂不开放」，待真机验证。同一 `msg_id` 下连发文字与图片是否被判重复，
  也待真机验证。
- **`/确认` 按钮依赖 QQ 的 `enter=true` 语义**。点击等同用户自己发一条消息，
  因此不需要互动回调端点。该行为在真机上的表现待验证。
- **数据存储：模型凭据已加密，其余为明文**。模型 API Key 与 App Secret 走
  Android Keystore 加密；人设、记忆、群配置、包配置仍是明文 JSON 或文本，
  存放在应用私有目录，仅依赖 Android 的应用隔离机制保护。
  已 root 的设备上这层保护可被绕过。
- **授予 Shizuku 权限等于允许 BotForge 以 ADB 身份行事**。该身份能读屏、模拟点击、
  修改系统设置。
- **模型输入可能含不可信文本**。联网搜索结果、群消息、被读取的文件内容都可能
  含有提示词注入，不建议在同一个机器人上同时打开联网搜索与高危工具。