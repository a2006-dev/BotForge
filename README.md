<div align="center">

<img src="docs/assets/logo.png" width="96" alt="BotForge" />

# BotForge

**把手机变成一台常驻的 QQ 机器人，并且让模型真的能操作它。**

无需服务器 · 无需 root · 接入 QQ 官方机器人 · 内置 Linux 环境

[![Release](https://img.shields.io/github/v/release/a2006-dev/BotForge?style=flat-square&label=release)](https://github.com/a2006-dev/BotForge/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/a2006-dev/BotForge/build.yml?style=flat-square&label=build)](https://github.com/a2006-dev/BotForge/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue?style=flat-square)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-555?style=flat-square)
[![QQ群](https://img.shields.io/badge/QQ群-1012917975-12B7F5?style=flat-square&logo=tencentqq&logoColor=white)](https://qm.qq.com/q/1012917975)

[快速开始](#快速开始) · [能做什么](#能做什么) · [安全模型](#安全模型) · [架构](#架构) · [构建](#构建) · [路线图](#路线图) · [文档](#文档)

</div>

---

## 为什么做它

多数 QQ 机器人方案需要一台一直开着的电脑或服务器。BotForge 将完整运行环境收进手机：

- **机器人在手机上跑。** 连接 QQ 开放平台的官方机器人接口，用 AppID / AppSecret，不登录你的个人 QQ。
- **模型可执行实际操作。** 在 QQ 中指示模型执行命令、读写文件，并可通过 Shizuku 操作手机本身（打开应用、修改设置、截图）。
- **默认限制权限范围。** 每个工具均有独立开关，分三档权限；工具调用受主人、管理员与插件白名单限制。

> 本项目为独立实现，并非云崽或 AstrBot 的移植版；设计取舍以 QQ 开放平台的官方机器人接口为边界，换取不依赖个人号、不依赖服务器、可直接操作手机三项能力。

---

## 一次对话长什么样

以下截自实测运行日志：

```text
你    ▸ 打开b站

[Bot]     → 私聊消息 打开b站
[Agent]   调用工具 system_command({
             "cmd":"am start -n tv.danmaku.bili/.MainActivityV2\nsleep 2\npidof tv.danmaku.bili"
           })
[SysCmd]  执行系统命令: am start -n tv.danmaku.bili/.MainActivityV2
          sleep 2
          pidof tv.danmaku.bili
[Audit]   OK [c2c] D378…909F → /tool:system_command
[Agent]   第 2 轮收敛，工具调用 1 次

Bot   ▸ B站起来了，进程 pid 19902，Starting 返回正常
```

模型自行编排「启动、等待、校验进程」三个步骤，全部执行完毕后才发出回复。`[Audit]` 那一行是审计记录。

---

## 能做什么

<table>
<tr>
<td width="50%" valign="top">

### 机器人
- 多机器人并存，各自独立的 AppID / 人格 / 模型
- 官方 WebSocket 接入，断线按指数退避加抖动重连
- 主人 / 管理员两级权限，主人用一次性验证码绑定
- 群白名单、单群开关与冷却；被动观察到的群可一次写入配置，无需手工抄写 `group_openid`
- 前台服务、守护服务、开机自启，可选 Shizuku 保活

</td>
<td width="50%" valign="top">

### 模型
- 兼容 OpenAI Chat Completions 的服务，包括自建与中转
- 多 Key 候选池，失败自动切换下一条
- 工具调用循环（function calling），多轮收敛
- 可选联网搜索；支持图片输入
- 人格系统：系统提示、回复风格、记忆开关
- 工具轮次也保持人设：预审与失败提示并进 system，回复正文不夹审计文本
- 自然语气：提示词约束之外，发送前本地清掉对举句、空泛升华与套话，长回复按句分段发出

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 执行
- `run_command`：内置 Linux 用户空间（proot）里执行命令，常驻 shell，命令间复用
- `system_command`：经 Shizuku 以 ADB 身份执行（`am`、`pm`、`settings`、`input`、`screencap`）
- `read_file` / `write_file`
- 插件：在 QQ 中以 `/指令` 触发，带白名单与审计；清单声明 `runtime: "proot"` 的包在内置容器中执行
- 设备能力经桥接读取：时间、机型与存储、位置（含定位权限申请）、应用设置快照

</td>
<td width="50%" valign="top">

### 管控
- 工具按"包"分组，整包可关（核心包固定开启，包内工具仍可逐个禁用）
- 每个工具三档：允许 / 需确认 / 禁用
- 插件在能力中心一页里管完：开关、看权限、进详情、删除，不再单独开第二个插件页
- 插件开关关掉后指令立刻失效，模型提示词里也不再出现它
- 设置页即改即生效
- 所有跳转到其他页面的入口只在「能力 → 生态与工具」一处，设置页只放设置项
  （扩展、工具包、本地工具、审计、记忆、试聊六条通道）
- 运行日志：收发、模型调用、工具调用、审计、错误
- `diagnose_terminal`：一键把环境诊断落盘

</td>
</tr>
</table>

---

## 快速开始

需要：Android 8.0+、`arm64-v8a` 设备。开发与实测设备为 vivo V2520A（OriginOS 7 / Android 17，无 root）。

**1. 安装**
从 [Releases](https://github.com/a2006-dev/BotForge/releases) 下载最新 APK。安装包由 CI 构建并签名。

**2. 创建机器人**
在 QQ 开放平台创建机器人，拿到 AppID 与 AppSecret，在 BotForge 里新建机器人并填入。

**3. 配置模型**
填入接口地址、Key 与模型名，并做一次模型连通性探测确认可用。

**4. 绑定主人**
在 App 中生成 8 位验证码（5 分钟内有效，一次性），随后在 QQ 私聊机器人：

```text
/绑定主人 ABCD2345
```

App 里有「复制命令」按钮，直接复制整行发送即可。

**5. 按需开启执行能力**

<details>
<summary><b>内置 Linux 环境（run_command）</b></summary>

在 设置 → 终端环境 中安装。首次会解包用户空间，之后常驻复用。
环境不可用时，让机器人调用 `diagnose_terminal`，诊断结果写入 `/sdcard/Download/bf_terminal_diag.txt`。

</details>

<details>
<summary><b>系统控制（system_command）</b></summary>

需要先安装并启动 [Shizuku](https://shizuku.rikka.app/)，再在 BotForge 里授权。未授权时该工具会如实返回"未获授权"，不会返回虚假的成功结果。

</details>

<details>
<summary><b>保活</b></summary>

在 权限 页按引导授予：电池优化白名单、悬浮窗、通知。国产 ROM 请另外在系统设置里允许自启动与后台运行。

</details>

<details>
<summary><b>位置（位置插件）</b></summary>

1.10.2 起应用已声明定位权限，首次启动会在运行时申请。若当时点了拒绝，到 权限 页或系统设置里重新授予「大致位置」即可。未授权时位置插件会如实返回「未授予定位权限」，不会编造坐标。

</details>

---

## 安全模型

由于本应用具备较高系统权限，有必要明确边界。

**三档权限**

| 档位 | 对模型 | 当前行为 |
| --- | --- | --- |
| 允许 | 可见、可调用 | 直接执行 |
| 需确认 | 可见 | 调用时暂停当前轮次：生成 6 位确认码（60 秒内有效、一次性、按会话记账），主人点卡片按钮或发送 `/确认 <码>` 后，同一轮内原地继续真实执行，把真实结果回给模型；拒绝或超时以「未执行」收尾 |
| 禁用 | 不可见 | 模型不知道它存在 |

> [!WARNING]
> 当前默认档位：`run_command`、`write_file`、`system_command`、`run_plugin` 为「需确认」；`read_file`、`diagnose_terminal`、`send_to_user`、`list_plugins` 为「允许」；扩展包声明的 `ai_tools` 未标注权限时同样默认「需确认」。仍可在「工具包」设置页逐项调整，把任一工具设为「允许」即等于免确认直接执行，`system_command` 尤其需要斟酌。

**已经有的约束**

- 工具调用不对任意对方开放：私聊需为机器人主人或已列入插件白名单；群聊需本群在插件白名单内，且发言人为主人或该群管理员。1.10.3 起「群管理 → 本群」还能单独关掉本群的工具调用，或用「允许的工具」「允许的插件」两个白名单限定范围（逗号或空格分隔，`*` 通配）。
- 主人绑定为一次性验证码，5 分钟过期。
- API Key 等敏感配置优先保存在 Android Keystore 托管的加密存储（`EncryptedSharedPreferences`）中；个别 ROM 的 Keystore 异常时该加密存储创建失败，密钥改存明文 `SharedPreferences`，「设置 → 安全 → 密钥存储」一栏会显示当前为「安全存储」还是「明文降级」。
- 每次工具调用写审计日志：谁、在哪个会话、调了什么、参数是什么。

**需要你知道的边界**

- `run_command` 在 proot 容器里运行，**不是强隔离沙箱**。共享存储（`/sdcard`）以读写方式挂入容器，命令可以修改其中的文件。
- 模型的输入里可能含网页搜索结果等不可信文本，存在提示词注入风险；不建议在同一个机器人上同时打开联网搜索和高危工具。
- 无 root 的设备上，应用私有目录依赖 Android 自身的应用隔离；已 root 的设备上这层保护可被绕过。
- 授予 Shizuku 权限等于允许 BotForge 以 ADB 身份行事，请自行判断。
- 定位属于敏感信息：`device.location` 只在插件显式调用时读取，结果经桥接返回给该次插件执行，不写入记忆、不主动上报。未授权时直接返回失败，不做任何估算。
- `screencap` 把屏幕截到本地后，模型可调用 `send_to_user` 将图片或文档发回当前会话；支持 png/jpg/jpeg/gif/webp 与 pdf/txt/csv/zip/log/md/json。发送是异步的：文件先进入待发队列（10 分钟内有效），在本轮文字回复之后才逐条发出；投递成败只写入日志，不回传给模型，因此模型无法确认用户是否收到，工具结果只能回复"已排队"。文档发送走 `file_type=4`，该类型在官方文档中标为「暂不开放」，**待真机验证**。

---

## 架构

```mermaid
flowchart LR
    QQ["QQ 开放平台"] <-->|"WebSocket / HTTP"| BC["BotClient"]
    BC --> MH["MessageHandler<br/>指令 · 记忆 · 白名单"]
    MH --> AL["AgentLoop<br/>工具调用循环"]
    AL <--> AP["ApiPool<br/>多 Key 候选"]
    AP <--> LLM["模型服务"]
    AL --> TE["ToolExecutor<br/>三档权限"]
    TE --> RC["run_command<br/>proot"]
    TE --> SC["system_command<br/>Shizuku"]
    TE --> FS["read_file / write_file"]
    TE --> PL["插件"]
```

```text
app/src/main/java/com/ajx/botforge/
├── qq/        连接、消息分发、指令、QQ 接口
├── ai/        模型调用、多 Key 池、记忆、联网搜索
│   └── tool/  工具定义、工具包与权限、执行入口
├── term/      proot 环境、rootfs 解包、隐藏执行器
├── service/   前台服务、守护、开机自启、保活
├── plugin/    插件注册、白名单、审计
├── data/      配置、鉴权、加密存储、日志
└── ui/        Jetpack Compose 界面
```

### 界面分工

底部五个 Tab 只负责「看什么」，跳转入口收在能力页，避免同一个页面从多处进入。

| 位置 | 职责 |
| --- | --- |
| 首页 | 机器人概览、事件流、快捷入口 |
| 机器人 | 机器人配置、群与好友目录 |
| 能力 | **唯一的跳转入口**：扩展 / 工具包 / 本地工具 / 审计 / 记忆 / 试聊 |
| 日志 | 收发、模型调用、工具调用、错误 |
| 设置 | 只管开关与参数，不再重复挂页面入口 |

设置页里「工具包与权限」这一项是例外：它嵌在 Agent 开关下面，展示当前启用的
包数与工具数，点进去是权限档位配置，属于就地设置而非跨页跳转。

---

## 构建

要求：JDK 17+、Android SDK（`compileSdk 34`）。

>当前版本 1.10.4（versionCode 54）；`minSdk 26`、`targetSdk 34`、`compileSdk 34`；仅打包 `arm64-v8a`。

```bash
git clone https://github.com/a2006-dev/BotForge.git
cd BotForge
./gradlew assembleDebug       # 产物在 app/build/outputs/apk/debug
./gradlew testDebugUnitTest   # 单元测试
```

Release 包由 CI 构建：推送 `v*` 标签会触发构建并把 APK 发布到 Releases。
签名密钥不随源码分发。

---

## 路线图

> 计划中，不构成承诺。

- [x] 「需确认」档的真正确认流程 —— `AskGate` 登记 6 位确认码，TTL 60 秒；
      该轮在原线程挂起，用户确认后同一轮继续执行，不再要求用户补发消息
- [x] 向 QQ 回传图片 —— `qq/MediaUpload.kt` + `QqApi` 富媒体上传
- [x] 插件安装前展示权限声明 —— `BfpackImporter.preview()` 返回
      `permissions` / `apiTools` / `uiActions`，导入面板逐条列出
- [x] 默认权限收紧，高危工具默认需确认 —— `run_command`、`write_file`、
      `system_command`、`run_plugin` 四个内置工具默认档为 `ToolPermission.ASK`
- [x] 上下文压缩 —— `ai/MemoryCompactor` 把超出上限的早期轮次折成一条 `system` 摘要，
      尾部保留最近 60 条原文，不再静默丢弃最早的轮次
- [ ] 记忆本地检索
- [x] 插件索引与一键安装 —— 扩展中心顶部「插件市场」读 `BotForge-Plugins` 的 `index.json`，下载后校验 `sha256` 再安装
- [x] v2 包在注册中心真正生效 —— `plugin/PluginRegistry.scanV2Dir()` 读取含 `manifest.json` 的目录并登记其指令与 UI 动作，`ai/tool/PackageToolBridge.syncFrom()` 注册其 `ai_tools`
- [x] 插件目录对容器可见 —— 插件放在应用私有目录 `files/plugins`，proot 启动时把
      整个应用数据目录挂到容器的 `/data/data/com.ajx.botforge`，模型在容器里直接
      `ls /data/data/com.ajx.botforge/files/plugins`。公共存储 `/sdcard` 在
      Android 11+ 需要 `MANAGE_EXTERNAL_STORAGE`，本应用没申请，写不进去
- [x] 插件单独开关 —— 能力中心逐条切换，关掉后指令立刻失效，提示词里也不出现
- [x] 搜索结果走 WebView 真渲染 —— `ai/WebSearchView.kt` 用系统 WebView 打开必应并在页面内
      提取 `li.b_algo`，裸 HTTP 被识别为爬虫时仍能拿到结果；失败自动回退到 HTTP 直连
- [x] 工具轮次不冲淡人设 —— 预审约束并进 system（不再插在 user 之后），失败提示与收尾改成口语，
      回复正文不再追加审计括号；system 末尾补「还是这个人」要求工具轮次也保持口气与称呼
- [x] 复审只看本条消息 —— 预审不再喂历史，避免上一轮话题被带偏；判 fail 时把可用工具名
      写进追问，要求这一轮真的去调
- [x] 长回复被动分段 —— `MessageSplitter.splitNatural()` 按句末断开，最多 4 条，
      间隔 450ms 依次发出；系统文案仍走单条
- [x] 定位权限与现取 —— 补 `ACCESS_COARSE/FINE_LOCATION` 声明与运行时申请；
      缓存为空时现取一次（最多 8 秒）

---

## 常见问题

**是否需要 root？** 不需要。内置环境基于 proot，系统控制经 Shizuku 执行。

**息屏后机器人是否会断线？** 取决于系统对后台运行的限制。按[保活](#快速开始)步骤完成授权后通常可以常驻；国产 ROM 需另行放行自启动。

**是否会修改用户文件？** `run_command` 可读写 `/sdcard`。如不希望如此，可在「工具包」设置页将其调为「禁用」。

**非 arm64 架构能否运行？** 不能。内置 Linux 环境仅提供 `arm64-v8a`。

**插件从哪来？** 扩展中心顶部的「插件市场」直接读取 `BotForge-Plugins` 仓库索引，选中后下载 `.bfpack`、校验 `sha256`、解析清单并展示权限声明，确认才安装。也可以本地导入 `.bfpack` 文件。插件装好后落在应用私有目录 `files/plugins`，在容器里对应 `/data/data/com.ajx.botforge/files/plugins`，模型能直接看到这个目录。

**插件装了但机器人说没有？** 插件目录必须在容器里可见。1.10.1 起插件放在应用私有目录 `files/plugins`，容器启动时通过 proot 绑定挂到 `/data/data/com.ajx.botforge`，模型用 `ls /data/data/com.ajx.botforge/files/plugins` 就能看到。旧版本位于 `Android/data/com.ajx.botforge/files/plugins`，升级后首次启动会自动迁移一次。如果仍然看不到，发 `/reload-plugins` 让注册表重新扫描。

**模型是否会虚报执行结果？** AgentLoop 有两道校验。规则层：工具未实际调用成功时，模型不能声称成功，也不能断言目录内容、文件是否存在、进程号这类环境事实；检出后先追问一轮，仍未改正则替换为如实说明。模型层：用户消息被判定为索要真实环境信息时，先注入一条「先查再答」的约束；回复产出前再由模型对草稿与工具记录做一次复审，不通过同样打回重问，并把可用的工具名写进追问，要求这一轮就动手。预审只看最新这条消息，不带历史，避免上一轮的话题被带偏。

**工具出错时回复会不会变成汇报腔？** 1.10.2 起不会。预审提示并进 system，不再插在用户消息之后；工具失败的提示与轮数上限的收尾都写成口语，回复正文不再追加「本轮 N 次工具调用失败…状态…」这类审计括号。system 末尾另有一条要求：这一轮不管调没调工具、中间有没有出错，说话都得保持人设的口气和称呼。

**回复会不会一条发一大堆？** 开了「自然语气」后，超过 60 字的回复按句末断开，最多 4 条，间隔 450ms 依次发出；帮助、报错这类系统文案仍发单条。

**位置插件读不到坐标？** 1.10.3 起插件改为纯 shell 实现，不再依赖容器里的 python3；另外还提供内置的 `device_location`，走应用自身的定位桥接。读取时先取系统缓存定位，缓存为空会现取一次，最多等 8 秒；拿不到会区分「没授予定位权限」「后台定位受限」「定位总开关关着」「信号差」四种原因分别说明，不会假装有数据。

**插件跑不起来只回退出码 127？** 那多半是包里用了 `python3`，而应用内置容器不含 python3。1.10.3 起会直接说明这一点，并给出 `pkg install python` 或改用内置 `device_time` / `device_location` / `device_info` 两条路。

---

## 文档

- [贡献指南](CONTRIBUTING.md)
- [更新日志](CHANGELOG.md)
- [插件与工具包规范（`plugin.json`，v1）](docs/PLUGIN_SPEC.md) —— 旧档：`plugin.json` 清单字段、目录结构、打包安装与详情页展示项，兼含内置工具包章节
- [统一包规范（`.bfpack` v2，`manifest.json`）](docs/TOOLPKG.md) —— 新档：单个 `manifest.json` 同时声明 commands / ai_tools / ui_actions / permissions 四类能力
- [已知架构风险](docs/KNOWN_RISKS.md) —— 已核实但尚未修复的结构性缺陷，含证据位置
- [信息架构](docs/02-信息架构.md) · [设计规范](docs/01-设计规范.md)

## 致谢与第三方组件

| 组件 | 用途 |
| --- | --- |
| [proot](https://proot-me.github.io/)（GPL-2.0，以二进制随包分发） | 无 root 环境下模拟 chroot |
| [Termux](https://termux.dev/) bootstrap | 内置 Linux 用户空间（`rootfs/termux-rootfs.tar`） |
| [Shizuku](https://github.com/RikkaApps/Shizuku) | 以 ADB 身份执行系统命令 |
| Jetpack Compose / Material 3 | 界面 |
| OkHttp / kotlinx.serialization | 网络与序列化 |

## 许可证

[Apache-2.0](LICENSE)

内置的 proot 为 GPL-2.0，以独立可执行程序形式随包分发，不修改、不链接。

---

<div align="center">
<sub>BotForge 与腾讯 / QQ 无隶属关系。请遵守 QQ 用户协议与适用法律。</sub>

<br/>
<br/>

*Made with ❤️ by [a2006-dev](https://github.com/a2006-dev)*
</div>