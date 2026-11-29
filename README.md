# BotForge

在 Android 手机上运行的 QQ 机器人客户端。机器人以 QQ 开放平台的官方机器人身份接入，模型可通过工具调用在本机执行命令、读写文件、操作系统设置，并把结果回传到会话。

应用不依赖服务器、不要求 root；系统级操作经 Shizuku 以 ADB 身份执行，命令执行环境为随包分发的 proot 用户空间。

| 项目 | 值 |
| --- | --- |
| 包名 | `com.ajx.botforge` |
| 版本 | 1.8.7（versionCode 45） |
| 最低系统 | Android 8.0（minSdk 26） |
| 目标版本 | targetSdk 34，compileSdk 34 |
| ABI | 仅 `arm64-v8a` |
| 许可证 | Apache-2.0 |

---

## 1. 功能范围

### 1.1 聊天与人格

- 多机器人并存，每个机器人独立配置 AppID、AppSecret、人格与模型。
- 官方 WebSocket 接入，断线按退避策略重连。
- 人格包含系统提示、语气、称呼、记忆开关、记忆深度、温度、最大输出长度。
- 兼容 OpenAI Chat Completions 协议的接口，另支持 anthropic 类型适配。
- 同一模型可挂多条 Key 与中转地址，调用失败时自动切换候选。
- 可选联网搜索；支持图片输入。

### 1.2 工具调用

- 工具调用循环由 `AgentLoop` 执行，单轮最大轮数可配置，默认 4。
- 工具按「包」分组，可整包关闭，也可逐工具调整权限档。
- 内置工具：`run_command`、`system_command`、`read_file`、`write_file`、`diagnose_terminal`、`send_to_user`、`list_plugins`、`run_plugin`。
- 工具产生的文件可回传到当前会话，支持图片与常用文档格式。

### 1.3 插件与工具包

- 插件以目录加 `plugin.json` 描述，指令经 QQ 斜杠命令触发，脚本以应用自身权限执行。
- 扩展包（`.bfpack`）支持 `manifest.json`、`plugin.json`、`tool.json` 三种清单，导入前展示权限声明与入口缺失警告。
- 统一包规范可为一份清单声明三类能力：QQ 指令、模型工具、App 内面板动作。

### 1.4 群与成员

- 群白名单，单群开关与 @ 触发要求。
- 被动观察到的群自动登记，可在设置页一键写入机器人配置，无需手工抄写 `group_openid`。
- 同一账号在不同群、私聊中的 openid 不同，管理员授权按场景生效。

### 1.5 审计与权限

- 两级角色：主人、管理员；管理员可限定为全局或单个群。
- 插件白名单：用户维度与群维度各一份，群聊插件总开关默认关闭。
- 每次工具调用与插件执行写入审计记录，含时间、机器人、场景、触发者、包、工具或指令名、参数摘要、决策、退出码、耗时。
- 参数只存摘要，不存原文。

### 1.6 记忆

- 会话上下文按机器人加会话维度存储。
- 超出上限时，早期轮次折叠为一条 `system` 摘要，尾部保留最近 60 轮原文。
- 摘要上限 2000 字符。

### 1.7 常驻

- 前台服务、守护服务、开机自启。
- 可选悬浮窗保活与 Shizuku 保活。
- 自动重启的判断同时要求总开关开启且用户未主动停止。

---

## 2. 安装与构建

### 2.1 安装

- 从 Releases 获取 APK。安装包由 CI 构建，`apksigner` 验签通过才上传。
- 仅支持 `arm64-v8a`。其他架构无法启动内置命令环境。
- release 与 debug 变体在提供 `keystore.properties` 时使用同一签名，可覆盖安装。

### 2.2 构建

环境要求：JDK 17、Android SDK（compileSdk 34）、NDK 26.1.10909125、CMake 3.22.1、Gradle 8.5。

```bash
git clone https://github.com/a2006-dev/BotForge.git
cd BotForge
gradle :app:assembleDebug       # 产物：app/build/outputs/apk/debug
gradle :app:testDebugUnitTest   # 单元测试
```

仓库包含 `gradle/wrapper/gradle-wrapper.properties`，但不含 `gradlew` 脚本，本地构建使用已安装的 Gradle 8.5。

原生组件 `libbfpty.so` 由 `app/src/main/cpp/CMakeLists.txt` 编译，用于提供伪终端；Java 层的管道无法充当终端，交互式 shell 会立即退出。

### 2.3 持续集成

`.github/workflows/build.yml` 在推送 `main`、推送 `v*` 标签、手动触发时执行，步骤依次为：安装 JDK 17、配置 Android SDK 与 NDK、运行单元测试、构建 debug、构建 release、逐个 APK 验签、收集产物并上传。

签名密钥通过仓库 Secrets 注入：`KEYSTORE_BASE64`、`STORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。密钥缺失时 release 步骤不判失败，但产物不可发布。

---

## 3. 配置

配置全部保存在应用内部存储。API Key 等敏感字段优先写入由 Android Keystore 托管的加密存储，并在界面上标明当前状态。

### 3.1 模型

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `name` | string | — | 显示名 |
| `baseUrl` | string | — | 接口地址 |
| `apiKey` | string | — | 密钥 |
| `model` | string | — | 模型名 |
| `type` | string | `openai` | `openai`、`anthropic`、`llama` |
| `timeout` | int | 120 | 请求超时秒数 |
| `maxTokens` | int | 400 | 单次输出上限 |
| `pool` | array | `[]` | 候选池，见下 |

候选池中每项含 `baseUrl`、`apiKey`、`model`、`note`，三项连接参数均可留空表示继承模型本体。常见用法是同一中转地址挂多把 Key：只填 `apiKey` 即可。

### 3.2 人格

| 字段 | 类型 | 默认值 |
| --- | --- | --- |
| `name` | string | — |
| `prompt` | string | — |
| `tone` | string | `""` |
| `address` | string | `你` |
| `memoryEnabled` | bool | `true` |
| `memoryDepth` | int | 20 |
| `temperature` | float | 0.8 |
| `maxTokens` | int | 400 |

`address` 是机器人对该会话用户的称呼，属于人格文案，与此文档的叙述人称无关。

### 3.3 机器人

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | string | — | 本地标识 |
| `name` | string | — | 显示名 |
| `appId` | string | — | QQ 开放平台 AppID |
| `appSecret` | string | — | QQ 开放平台 AppSecret |
| `personaId` | string | — | 绑定人格 |
| `modelId` | string | — | 绑定模型 |
| `enabled` | bool | — | 是否启用 |
| `intents` | long | `1 << 25` | 事件订阅位，仅 `GROUP_AND_C2C_EVENT` |
| `groups` | array | `[]` | 群配置 |

`intents` 在读取时强制归一到 `1 << 25`。订阅无权限的事件位会导致网关在 Identify 后直接断开连接。

### 3.4 群

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `groupOpenId` | string | QQ 官方提供的群 openid，不是群号 |
| `note` | string | 备注 |
| `enabled` | bool | 本群是否响应 |
| `requireAt` | bool | 是否要求 @ 机器人 |

### 3.5 全局开关

| 开关 | 默认值 | 说明 |
| --- | --- | --- |
| 工具调用（agent） | 关闭 | 关闭时模型不进入工具循环，仅对话 |
| 联网搜索 | 开启 | — |
| 搜索触发方式 | `model` | — |
| 单轮工具轮数上限 | 4 | 模型连续调用工具的最大轮数 |
| 自动重启 | — | 需同时满足总开关开启且用户未主动停止 |

---

## 4. 插件开发

插件是一个目录，内含 `plugin.json` 与若干脚本。主程序只读取清单，不向插件暴露任何应用内部对象。

### 4.1 目录位置

```
Android/data/com.ajx.botforge/files/plugins/
└── packages/
    └── com.example.hello/
        ├── plugin.json
        ├── README.md
        └── main.sh
```

`packages/` 为安装器落盘位置，插件根目录同样会被扫描。目录名不限，清单里的 `id` 才是唯一标识。

### 4.2 最简清单

```json
{
  "id": "com.example.hello",
  "name": "打招呼",
  "version": "1.0.0",
  "api": 1,
  "author": "示例作者",
  "description": "接收一个参数并回复问候",
  "releaseDate": "2026-01-01",
  "updatedDate": "2026-02-01",
  "commands": [
    {
      "command": "hello",
      "description": "回一句问候",
      "usage": "/hello [名字]",
      "entry": "main.sh",
      "timeout": 10,
      "scope": ["c2c"]
    }
  ]
}
```

```sh
#!/system/bin/sh
NAME="${1:-世界}"
echo "问候：$NAME"
```

### 4.3 详情页展示

扩展详情页按清单展示以下字段，缺失时使用固定文案而不推测：

标识、版本、协议、发布日期、更新日期、安装时间、作者、许可证、主页、说明、目录、权限声明（含风险档）、README 正文、配置项表单、指令清单（入口与超时）、面板动作、试运行、卸载。

安装时间取 `plugin.json` 的最后修改时间，不由作者声明。

### 4.4 规范文档

字段表、默认值、脚本环境变量、打包与安装校验、工具包组织方式，见 [插件与工具包规范](docs/PLUGIN_SPEC.md)。

---

## 5. 工具开发

工具包与插件是两套体系：插件由 QQ 指令触发，工具包由模型在工具调用循环中选择。

### 5.1 权限档

| 档位 | 对模型可见 | 执行行为 |
| --- | --- | --- |
| 允许 | 是 | 直接执行 |
| 需确认 | 是 | 生成 6 位确认码，有效期 60 秒；未确认前调用返回失败 |
| 禁用 | 否 | 不进入 schema |

需确认档仍注入 schema，因为后台进程没有可交互的确认框：只有模型先发起调用，确认码才能传达给用户。用户在 QQ 中发送 `/确认 <码>` 放行一次，或 `/拒绝 <码>` 撤销。

### 5.2 内置包

| 包 id | 显示名 | 工具 | 默认档 |
| --- | --- | --- | --- |
| `core` | 核心 | `run_command`、`read_file`、`write_file`、`diagnose_terminal`、`send_to_user` | 全部允许 |
| `system` | 系统控制 | `system_command` | 需确认 |
| `plugin` | 插件 | `list_plugins`、`run_plugin` | 列出允许、执行需确认 |

`core` 恒启用，关闭请求被忽略。其余包可整包关闭。

### 5.3 扩展包

`manifest.json` 中声明 `ai_tools` 的包注册为社区工具包，`builtin` 为 `false`，可整包关闭，也可逐工具改档。工具名与已有工具重名时跳过该条并记录日志。

### 5.4 规范文档

`ToolPackage`、`ToolDef`、`ToolPermission` 的字段与新增内置包的步骤，见 [插件与工具包规范](docs/PLUGIN_SPEC.md) 第 11 节。

---

## 6. 权限模型

权限由三层共同决定，任一层拒绝即不执行。

### 6.1 角色

| 角色 | 等级 | 获取方式 |
| --- | --- | --- |
| 主人 | 2 | 在 App 内生成 8 位一次性验证码（5 分钟有效），在 QQ 中发送 `/绑定主人 <验证码>` |
| 管理员 | 1 | 由主人发送 `/授权 [openid]`；在群内执行时范围为该群，在私聊执行时为全局 |
| 普通用户 | 0 | 默认 |

主人在私聊中天然通过插件白名单校验：白名单的语义是授权他人，不是授权自身。该豁免只作用于调用方这一层，群聊仍需人维度校验。

### 6.2 插件白名单

- 用户白名单与群白名单各一份，存于本地。
- 用户白名单为空时，私聊中除主人外一律拒绝。
- 群聊需同时满足：群聊插件总开关开启、本群在群白名单内、发言人为主人或本群管理员。
- 白名单由 `/allow`、`/disallow` 维护，仅主人或本群管理员可执行。

### 6.3 工具权限

- 生效档位取「用户覆盖优先，否则取包声明」。
- 需确认档在未确认时返回失败，不执行。
- 禁用档不进入 schema，模型无法得知该工具存在。

### 6.4 工具调用闸门

| 场景 | 条件 |
| --- | --- |
| 私聊 | 主人直接通过；其他用户需在白名单内 |
| 群聊 | 群维度校验通过，且发言人为主人或本群管理员 |
| 其他 | 拒绝 |

### 6.5 需要说明的边界

- `run_command` 在 proot 中执行，不是强隔离沙箱。共享存储以读写方式挂入容器。
- `system_command` 依赖 Shizuku 授权。未授权时返回明确的失败信息，不伪造成功。
- 已 root 的设备上，应用私有目录的隔离可被绕过。
- 模型输入可能包含网页搜索结果等不可信文本，存在提示词注入风险。
- `/plugins` 与 `/reload-plugins` 当前未做角色校验，任何能触达机器人的用户均可列出插件、触发重新扫描。

---

## 7. 命令清单

内置指令由 `CommandDispatcher` 处理，未命中的消息进入模型。插件指令必须带 `/`，且需通过白名单与人维度校验。

「无前缀可用」指可以省略 `/`。可省略时，除 `/确认`、`/拒绝` 必须带参数外，指令词必须独占整条消息。

| 命令 | 无前缀可用 | 需要权限 |
| --- | --- | --- |
| `/reset`、`/清空` | 是 | 无 |
| `/ping`、`/在吗` | 是 | 无 |
| `/help`、`/帮助` | 是 | 无 |
| `/whoami`、`/我是谁` | 是 | 无 |
| `/plugins`、`/插件` | 是 | 无 |
| `/reload-plugins`、`/重载插件` | 是 | 无 |
| `/确认`、`/ask-ok <码>` | 是，必须带参数 | 主人 |
| `/拒绝`、`/ask-no <码>` | 是，必须带参数 | 主人 |
| `/绑定主人 <验证码>`、`/bindowner`、`/设置主人` | 否 | 验证码 |
| `/解除主人`、`/unbindowner` | 否 | 主人 |
| `/授权 [openid]`、`/addadmin` | 否 | 主人 |
| `/取消授权 [openid]`、`/rmadmin` | 否 | 主人 |
| `/allow [openid]`、`/允许` | 否 | 主人或本群管理员 |
| `/disallow <openid>`、`/禁止` | 否 | 主人或本群管理员 |
| 插件指令 | 否 | 插件白名单 + 角色 |

补充说明：

- 前缀判定同时接受半角 `/` 与全角 `／`。
- 未登记的指令名只有显式带 `/` 才会继续匹配插件。
- `/确认` 与 `/拒绝` 的确认码按会话记账，跨会话提交无效。
- 已绑定主人后，`/绑定主人` 只回复提示，不执行切换；更换主人需先在 App 内解除绑定。
- 帮助文本中的权限指令列表仅在已绑定主人时展示。

---

## 8. 目录结构

```
app/src/main/java/com/ajx/botforge/
├── App.kt
├── qq/         连接、消息分发、指令、上下文构建、媒体上传
│   ├── BotClient.kt          WebSocket 事件与心跳
│   ├── BotManager.kt         多机器人生命周期
│   ├── MessageHandler.kt     消息入口：去重、指令、模型
│   ├── CommandDispatcher.kt  内置指令与插件路由
│   ├── ContextBuilder.kt     工具闸门、工具说明、搜索判定
│   ├── ReplySender.kt        分段发送
│   ├── MediaUpload.kt        富媒体上传
│   └── QqApi.kt              开放平台 HTTP 接口
├── ai/         模型调用、候选池、记忆、压缩、联网搜索
│   ├── AiEngine.kt
│   ├── ApiPool.kt
│   ├── Memory.kt
│   ├── MemoryCompactor.kt
│   ├── WebSearch.kt
│   └── tool/   工具定义、工具包、权限、执行
│       ├── Tool.kt
│       ├── ToolPackage.kt
│       ├── BuiltinPackages.kt
│       ├── BuiltinTools.kt
│       ├── SystemCommandTool.kt
│       ├── PackageToolBridge.kt
│       ├── PackagePrefs.kt
│       ├── AskGate.kt
│       ├── ToolExecutor.kt
│       └── AgentLoop.kt
├── plugin/     插件注册、清单、执行、导入、白名单
│   ├── PluginRegistry.kt
│   ├── PluginManifest.kt
│   ├── PluginRunner.kt
│   ├── PluginGuard.kt
│   ├── PackageCommandBridge.kt
│   └── BfpackImporter.kt
├── pkg/        统一包规范与清单读取
│   ├── PackageSpec.kt
│   └── PackageManifestReader.kt
├── term/       proot 环境、pty、rootfs 解包、隐藏执行
├── service/    前台服务、守护、开机自启、保活
├── permission/ 权限引导
├── data/       配置、鉴权、加密存储、审计、日志、群与成员登记
└── ui/         Jetpack Compose 界面
```

---

## 9. 文档索引

| 文档 | 内容 |
| --- | --- |
| [插件与工具包规范](docs/PLUGIN_SPEC.md) | `plugin.json` 字段表、`commands`、`config`、权限标签、`runtime`、脚本环境变量、`.bfpack` 校验、详情页展示项、工具包与权限三档 |
| [工具包规范（v2）](docs/TOOLPKG.md) | `manifest.json` 完整字段、三类能力、v1 兼容、常见错误 |
| [已知架构风险](docs/KNOWN_RISKS.md) | 已核实但未修复的结构性缺陷，含证据位置 |
| [更新日志](CHANGELOG.md) | 各版本的用户可见变化 |
| [贡献指南](CONTRIBUTING.md) | 提交与代码约定 |
| [设计规范](docs/01-设计规范.md) · [信息架构](docs/02-信息架构.md) · [界面设计系统](docs/UI_DESIGN_SYSTEM.md) | 界面约定 |

---

## 10. 第三方组件

| 组件 | 用途 | 许可 |
| --- | --- | --- |
| proot | 无 root 环境下模拟 chroot，以独立可执行文件随包分发 | GPL-2.0 |
| Termux bootstrap | 内置 Linux 用户空间 | — |
| Shizuku | 以 ADB 身份执行系统命令 | Apache-2.0 |
| Jetpack Compose / Material 3 | 界面 | Apache-2.0 |
| OkHttp / kotlinx.serialization | 网络与序列化 | Apache-2.0 |

---

## 11. 许可

本项目以 [Apache-2.0](LICENSE) 发布。

随包分发的 proot 为 GPL-2.0，以独立可执行程序形式提供，不修改、不链接。

BotForge 与腾讯、QQ 无隶属关系。使用时应遵守 QQ 用户协议与适用法律。