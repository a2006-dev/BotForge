<div align="center">

<img src="docs/assets/logo.png" width="96" alt="BotForge" />

# BotForge

**跑在 Android 手机上的 QQ 机器人：一个 harness，加一个愿意扮演的模型。**

不用服务器 · 不用 root · 接 QQ 官方机器人接口 · 内置 Linux 用户空间

[![Release](https://img.shields.io/github/v/release/a2006-dev/BotForge?style=flat-square&label=release)](https://github.com/a2006-dev/BotForge/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/a2006-dev/BotForge/build.yml?style=flat-square&label=build)](https://github.com/a2006-dev/BotForge/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue?style=flat-square)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-555?style=flat-square)
[![QQ群](https://img.shields.io/badge/QQ群-1012917975-12B7F5?style=flat-square&logo=tencentqq&logoColor=white)](https://qm.qq.com/q/1012917975)

[它是怎么工作的](#它是怎么工作的) · [快速开始](#快速开始) · [直接跟它说](#直接跟它说) · [能力清单](#能力清单) · [安全模型](#安全模型) · [架构](#架构) · [构建](#构建) · [文档](#文档)

</div>

---

## 它是怎么工作的

BotForge 不是一个「关键词 → 回复」的机器人框架。它是**一个 harness**。

harness 是执行骨架。它不扮演角色，不写台词，只做四件事：

1. **接住事件** —— QQ 的消息、入群、戳一戳进得来。
2. **挂工具** —— 把设备、群管、插件、文件系统变成模型可调用的动作。
3. **陈述事实** —— 刚发生了什么，用事实的形式告诉模型，不给它现成的话术。
4. **守边界** —— 权限档位、白名单、一次性确认码，这些不能由模型自己决定。

**说话的一方只有一个：模型。** 人设是模型穿的外壳，不是框架的硬编码。框架里没有「用户说 X 就回 Y」的旁路——凡是给用户看的文字，都由模型按当下语境组织。

这条边界决定了后面所有设计。比如「认主人」这件事：老做法是框架直接吐一句「已把 XX 设为主人」，现在是框架把 `主人已设为 XX` 这条**事实**塞进上下文，措辞交给模型——它可能说「行，以后你就是我主人了」，也可能先吐槽一句再认，取决于人设和当时的气氛。

> 这套思路与 LLBot 的插件体系同源，差别在于「谁发消息」：LLBot 插件常自己 `session.send`，BotForge 要求插件把事实交回模型，由模型统一出口。详见 [插件规范](https://github.com/a2006-dev/BotForge-Plugins#readme)。

---

## 快速开始

运行条件：Android 8.0 及以上、`arm64-v8a` 设备。开发与实测设备为 vivo V2520A（OriginOS 7 / Android 17，无 root）。

首次配置只有三步。**其余全部不用在菜单里翻**——装好之后直接跟它说话就行。

**1. 授权并填入机器人凭据**

在 [QQ 开放平台](https://q.qq.com/) 创建机器人应用，拿到 AppID 与 AppSecret，填进 BotForge 的新建机器人页，再按提示授予后台运行权限（电池优化白名单、悬浮窗、通知；国产 ROM 需另行放行自启动）。

**2. 填接口地址和密钥**

一个 OpenAI 兼容的接口地址 + 密钥，模型名从服务商给的列表里选。填完点一次连通性探测，确认真的通。

**3. 给它一个身份**

起个名字、选个说话风格就够了。

**4. 绑定主人**

在 App 的「主人绑定」页生成 8 位验证码（5 分钟内有效、一次性），然后**在 QQ 里私聊机器人，直接把验证码发过去**——不需要任何命令前缀，就发那 8 个字符。

```
ABCD2345
```

机器人认下你之后会用自己的话回一句。App 上有「复制验证码」按钮，省得手打。

> 为什么是「直接发码」而不是命令：验证码要防的是「别人冒充机主」。让用户记一条命令属于多余门槛，而斜杠命令本身正在被移除——BotForge 里绝大多数操作都不该靠背命令完成。

**5. 按需开启执行能力**

<details>
<summary><b>内置 Linux 环境（run_command）</b></summary>

在 设置 → 终端环境 中安装。首次安装解包用户空间，之后常驻复用。跳过安装则只在 Android 本机执行命令。

环境异常时让机器人调 `diagnose_terminal`，诊断结果写入 `/sdcard/Download/bf_terminal_diag.txt`。

</details>

<details>
<summary><b>系统控制（system_command）</b></summary>

需先安装并启动 [Shizuku](https://shizuku.rikka.app/)，再在 BotForge 中完成授权。未授权时该工具返回「未获授权」，不会伪造成功结果。

</details>

<details>
<summary><b>位置（device_location）</b></summary>

应用已声明定位权限，首次启动时在运行时申请。若此前拒绝，可在权限页或系统设置中重新授予「大致位置」。未授权时直接返回失败，不做坐标估算。

</details>

<details>
<summary><b>语音回复（本地 TTS）</b></summary>

两处都要开：设置 → 说话方式 →「回复带语音」（全局），以及群管理 → 本群 →「语音回复」（按群）。文字先发，语音在独立线程合成后作为单独一条发出。

语音依赖随包分发的 ZipVoice 模型，无需联网。合成本身慢于实时（实测 RTF 约 1.5），加上上传，语音通常比文字晚十余秒。超过字数上限（10–120 字，默认 40）的回复不发语音，仅在日志记录。

</details>

---

## 直接跟它说

这是 BotForge 和「填表式配置」最大的区别：**界面上能改的，对话里都能改。** 模型的工具集直接覆盖了设置页、群配置、人设和插件配置。

```
你  ▸ 以后被艾特的时候，用引用消息回我

Bot ▸ 好，改成引用了。
      [set_setting reply_by_quote=true]
```

```
你  ▸ 这个群别让我每次 @ 你，正常聊天也回，但一分钟最多回三条

Bot ▸ 收到。这个群改成不用 @，回复概率压到三成，合并窗口拉长到一分钟。
      [set_group_config require_at=false, reply_chance=0.3, batch_window_ms=60000]
```

```
你  ▸ 你说话太客气了，毒舌一点，别老道歉

Bot ▸ 行，我试试。
      [set_persona tone=毒舌]
```

```
你  ▸ 群管插件的大模型审核开一下，用你现在这个模型

Bot ▸ 开了。审核走的是我同一个模型。
      [set_plugin_config botforge-guard LLM_PICK=<当前模型>]
```

它也能改自己的名字、主动开口的时段、搜索触发方式、日志开关——完整的 22 项设置、10 项群配置、8 项人设字段、以及任意插件的任意配置项，都是工具。

**只有两条斜杠命令保留**：`确认 <码>` / `拒绝 <码>`。

原因不是懒得改，而是**不能改**：需要确认的工具调用会在原线程挂起、持着会话锁等 `awaitDecision`。如果这个判断交给模型，模型就得在等自己的回复——直接死锁。所以确认必须是一条不经过模型的旁路。

---

## 能力清单

### 工具包

工具按包分组，包本身可整体关闭，包内每个工具还能单独设档（允许 / 需确认 / 禁用）。

| 包 | 工具 | 说明 |
| --- | --- | --- |
| **核心** `core` | `run_command` | proot 容器内执行 shell，默认需确认 |
| | `read_file` / `write_file` | 读写文本文件，写入需确认 |
| | `diagnose_terminal` | 终端环境自检 |
| | `send_to_user` | 把设备上的图片/文件发回当前会话 |
| | `web_search` | 联网搜索并读回正文 |
| **系统控制** `system` | `system_command` | 经 Shizuku 以 ADB 身份执行，默认需确认 |
| **设备能力** `device` | `device_time` / `device_location` | 时间、定位 |
| | `device_info` / `device_permissions` | 机型与系统信息、权限状态 |
| **群管理** `group` | `find_member` | 按昵称、备注或 openid 片段查群成员，返回 openid 与当前称呼 |
| | `sync_member_nicks` | 同步群成员昵称表 |
| | `mute_member` / `kick_member` | 禁言、踢人，默认需确认 |
| | `get_group_config` / `set_group_config` | 读写当前群的配置 |
| **设置** `settings` | `list_settings` / `set_setting` | 读写全局设置 |
| | `get_persona` / `set_persona` | 读写自己的人设 |
| **插件** `plugin` | `list_plugins` / `run_plugin` | 列出与调用插件 |
| | `list_plugin_config` / `set_plugin_config` | 读写任意插件的配置 |

`set_group_config` 覆盖 `enabled`、`require_at`、`tools_enabled`、`voice_enabled`、`meme_enabled`、`reply_chance`、`batch_window_ms`、`quiet_range`、`tool_allow`、`plugin_allow`；只有主人或本群管理员能改，且只能改当前群。

`set_persona` 覆盖 `name`、`address`、`tone`、`prompt`、`memory_enabled`、`memory_depth`、`temperature`、`max_tokens`；改名字时同步机器人名。

### 设置项（`set_setting` 可改的全部）

| 键 | 类型 | 含义 |
| --- | --- | --- |
| `agent_enabled` | bool | AI 工具总开关，关掉后一个工具都调不了 |
| `search_enabled` | bool | 联网搜索 |
| `search_trigger` | enum | `model` 由模型自己决定要不要搜，`always` 每条都先搜 |
| `natural_tone` | bool | 自然口语，去掉书面套话 |
| `reply_by_quote` | bool | 群里被 @ 时用引用消息回复 |
| `mood_enabled` | bool | 情绪状态 |
| `mood_send_image` | bool | 有情绪时顺带发表情包 |
| `voice_reply_enabled` | bool | 语音回复 |
| `voice_reply_max_chars` | int | 语音字数上限（10–120） |
| `proactive_enabled` | bool | 主动开口 |
| `proactive_window` | window | 主动开口时段，如 `9:00-23:00`，可跨午夜 |
| `proactive_quiet_min` | int | 对方说完话后多少分钟内不主动开口 |
| `proactive_min_gap_min` | int | 两次主动开口最小间隔 |
| `proactive_daily_limit` | int | 每日上限 |
| `proactive_min_chars` | int | 想说的话短于这个长度就不发 |
| `proactive_targets` | text | 允许主动搭话的会话 |
| `proactive_prompt` | text | 给模型的额外要求，留空用内置风格 |
| `auto_start` | bool | 开机自启 |
| `keep_alive` | bool | 后台保活 |
| `auto_restart` | bool | 断线自动重连 |
| `log_enabled` | bool | 记录运行日志 |
| `tool_max_rounds` | int | 一次回复内最多连续调几轮工具（1–20） |

### 插件市场

扩展中心读取 [BotForge-Plugins](https://github.com/a2006-dev/BotForge-Plugins) 的索引，选中后下载 `.bfpack`、校验 `sha256`、解析清单并展示权限声明，确认后安装。

| 插件 | 分类 | 作用 |
| --- | --- | --- |
| 群管·关键词与大模型审核 | `tool` | 刷屏、违规词、大模型判定（含图片），命中后按规则警告/禁言/撤回 |
| 入群欢迎 | `chat` | 新人入群发欢迎语，可 @ 可延迟 |
| 表情包 | `tool` | 本地图库建索引、按标签检索、避开最近用过的 |
| 心情 | `chat` | 记录心情并按心情发一张表情包 |
| 时间 / 位置 / 设备信息 | `tool` | 时间、定位、机型与系统状态 |
| 天气 | `tool` | 现在与未来三天，无需密钥 |
| 分段发送 | `tool` | 长文本按句切段、依次发出 |
| 去 AI 味 | `tool` | 按规则清单统计并改写 AI 腔调 |

插件**不提供斜杠指令**。要它做什么，直接跟机器人说——模型会去读插件配置、改配置、再调用它。

---

## 素材目录

表情包与语音参考音频都从设备本地读取，路径固定，无需在应用内导入。

### 表情包

放入以下任一目录，仅扫描该层文件，不递归子目录：

| 目录 | 说明 |
| --- | --- |
| `/sdcard/Pictures/表情包/` | 推荐位置 |
| `/sdcard/Pictures/表情包/picture/` | 同上，子层 |
| `/sdcard/Download/表情包/` | 兼容路径 |
| `/sdcard/表情包/` | 兼容路径 |
| `/sdcard/Android/data/com.ajx.botforge/files/plugins/botforge-meme/picture/` | 表情包插件的目录 |

- 支持 `png` / `jpg` / `jpeg` / `gif` / `webp`。
- **文件名即心情词**，按包含匹配（忽略大小写），例如 `开心.png`、`开心2.gif` 都命中「开心」。
- 可用心情词共 16 个：开心、高兴、兴奋、嘿嘿、害羞、爱心、嗯嗯、打招呼、疑问、惊讶、无语、叹气、困、哭泣、恼怒、生气。
- 心情判定为每轮回复独立掷骰，命中率 30%；同一心情会避开最近用过的图。
- 文件名不含任一心情词时，该图不会被选中。

### 语音参考音频

内置参考音频位于 APK 的 `assets/tts/`。运行时若应用私有目录 `/data/data/com.ajx.botforge/files/tts/` 下同时存在 `ref.wav` 与 `ref.txt`，则以该目录为准，可覆盖内置音色而无需重新打包。

| 文件 | 要求 |
| --- | --- |
| `ref.wav` | **24 kHz、单声道、16-bit PCM** 的 WAV，约 3.5 秒 |
| `ref.txt` | 与该段音频逐字对应的文本，UTF-8 无 BOM，单行 |

注意：

- 仅接受 RIFF/WAVE 16-bit PCM。`mp3`、`m4a`、`aac` 与 24/32-bit 浮点 WAV 都读不了，需先转。
- 参考文本必须与实际发音逐字一致，不对应会明显降低音色相似度。
- 参考音频以 3–4 秒为宜：过短音色特征不足，过长会显著拖慢推理。
- 应用私有目录需 root 或经 Shizuku 访问；普通做法是改 `assets/tts/` 后重新构建。

---

## 安全模型

本应用具备较高系统权限，边界必须写清楚。

**三档权限**

| 档位 | 对模型 | 行为 |
| --- | --- | --- |
| 允许 | 可见、可调用 | 直接执行 |
| 需确认 | 可见 | 调用时挂起当前轮：生成 6 位确认码（60 秒、一次性、按会话记账），主人点卡片按钮或发 `/确认 <码>` 后，**同一轮内原地继续真实执行**并把结果回传模型；拒绝或超时以「未执行」收尾 |
| 禁用 | 不可见 | 模型不知道它存在 |

> [!WARNING]
> 默认档位：`run_command`、`write_file`、`system_command`、`mute_member`、`kick_member`、`set_setting`、`set_plugin_config` 为「需确认」；其余为「允许」（含 `set_persona`）。扩展包声明的 `ai_tools` 未标注时同样默认「需确认」。可在工具包页逐项调整——把任一工具设为「允许」即等同免确认直接执行，`system_command` 尤其需要斟酌。

**已实现的约束**

- 工具不对任意对象开放：私聊需为机器人主人或已列入插件白名单；群聊需本群在白名单内，且发言人为主人或该群管理员。群管理 → 本群 可单独关闭本群的工具调用，或以「允许的工具」「允许的插件」两个白名单限定范围（`*` 通配）。
- 主人绑定用一次性验证码，5 分钟过期，用后即焚。
- API Key 等敏感配置优先存进 Android Keystore 托管的加密存储（`EncryptedSharedPreferences`）。个别 ROM 的 Keystore 异常时创建失败，密钥改存明文 `SharedPreferences`，设置 → 安全 → 密钥存储 会显示当前是「安全存储」还是「明文降级」。
- 每次工具调用写审计日志：发起者、会话、工具名与参数。

**已知边界**

- `run_command` 在 proot 容器中运行，**不是强隔离沙箱**。共享存储（`/sdcard`）以读写挂入容器，命令可改其中文件。
- 模型输入可能包含网页搜索结果等不可信文本，存在提示词注入风险；不建议在同一机器人上同时开联网搜索与高危工具。
- 无 root 设备上，应用私有目录依赖 Android 应用隔离；已 root 设备上该层可被绕过。
- 授予 Shizuku 权限等同允许 BotForge 以 ADB 身份行事，请自行评估。
- 定位属敏感信息：`device_location` 仅在插件显式调用时读取，结果经桥接返回给该次执行，不写入记忆、不主动上报。未授权直接返回失败。
- `send_to_user` 的文档发送走 `file_type=4`，该类型在官方文档中标为「暂不开放」，**待真机验证**。

---

## 架构

```mermaid
flowchart LR
    QQ["QQ 开放平台"] <-->|"WebSocket / HTTP"| BC["BotClient<br/>事件接入 · 去重 · 合并"]
    BC --> MH["MessageHandler<br/>权限 · 事实收集"]
    MH --> CB["ContextBuilder<br/>人设 + 事实 + 工具清单"]
    CB --> AL["AgentLoop<br/>工具调用循环"]
    AL <--> AP["ApiPool<br/>多 Key 候选"]
    AP <--> LLM["模型服务"]
    AL --> TE["ToolExecutor<br/>三档权限"]
    TE --> RC["run_command<br/>proot"]
    TE --> SC["system_command<br/>Shizuku"]
    TE --> CFG["设置 / 群配置 / 人设"]
    TE --> PL["插件"]
    TE --> RS["ReplySender<br/>分段 · 引用 · 语音"]
    RS --> QQ
```

关键点：**事实与措辞分离**。`OwnerClaim`、`SelfIntro` 这类模块只产出事实描述（`你刚认下这个人为你的主人`），经 `ContextBuilder.systemPrompt(fact=...)` 注入；`ReplySender` 只管把模型写的文字分段发出去，不生成任何文案。

```text
app/src/main/java/com/ajx/botforge/
├── qq/        连接、事件分发、上下文构建、回复投递、QQ 接口
├── ai/        模型调用、多 Key 池、记忆、联网搜索
│   └── tool/  工具定义、工具包与权限、执行入口
├── term/      proot 环境、rootfs 解包、隐藏执行器
├── service/   前台服务、守护、开机自启、保活
├── plugin/    插件注册、清单解析、白名单、审计
├── pkg/       .bfpack v2 包读取
├── data/      配置、鉴权、加密存储、日志
└── ui/        Jetpack Compose 界面
```

### 界面分工

底部五个 Tab 只承担信息展示，跳转入口统一收敛到能力页。

| 位置 | 职责 |
| --- | --- |
| 首页 | 机器人概览、事件流、首次配置引导 |
| 机器人 | 机器人配置、群与好友目录 |
| 能力 | **唯一跳转入口**：扩展 / 工具包 / 本地工具 / 审计 / 记忆 / 试聊 |
| 日志 | 收发、模型调用、工具调用、错误 |
| 设置 | 只有开关与参数，不重复挂页面入口 |

设置页里「工具包与权限」是这条规则的例外：它嵌在 Agent 开关之下，属就地设置而非跨页跳转。

---

## 构建

要求：JDK 17+、Android SDK（`compileSdk 34`）。

> 当前版本 1.16.8（versionCode 103）；`minSdk 26`、`targetSdk 34`、`compileSdk 34`；仅打包 `arm64-v8a`。

```bash
git clone https://github.com/a2006-dev/BotForge.git
cd BotForge
./gradlew assembleDebug       # 产物在 app/build/outputs/apk/debug
./gradlew testDebugUnitTest   # 单元测试
```

Release 包由 CI 构建：推送 `v*` 标签触发，APK 发布至 Releases。签名密钥不随源码分发。

---

## 路线图

> 计划项，不构成承诺。

**已完成的架构调整**

- [x] **harness 化** —— 移除全部「固定输入 → 固定输出」旁路。`OwnerClaim` / `SelfIntro` 只产出事实，措辞交给模型；删除重复插话；`PROMPT_IDENTITY_HARNESS` 明确告诉模型「你是唯一说话的一方」
- [x] **斜杠命令退场** —— 只保留 `确认` / `拒绝`（工具线程持锁等确认，交给模型会死锁）。插件不再暴露斜杠入口，只能由 `run_plugin` 调用
- [x] **能力补全** —— 设置项 11 → 22 项；新增 `GroupConfigTool`、`PersonaTool`。界面上能改的，对话里都能改
- [x] **模型改成拉取** —— 插件配置里 `source: models` 的字段直接选 App 已配好的模型，自动写入 baseUrl / key / 模型名；框架以 `BF_MODEL_*` 注入插件
- [x] **引用回复** —— 群里被 @ 时首条回复挂 `message_reference`；批处理合并时锚定到「@ 我那条」而非批次末条
- [x] **插件分类** —— 清单新增 `category`（chat / tool / service / protocol / adapter / theme / other），未知值归 `other`

**继续推进**

- [ ] 记忆本地检索
- [ ] 文档发送（`file_type=4`）真机验证

**早前完成**

- [x] 需确认档的完整挂起/恢复流程 —— `AskGate` 登记 6 位码，TTL 60 秒，该轮在原线程挂起
- [x] 向 QQ 回传图片 —— `qq/MediaUpload.kt` + `QqApi` 富媒体上传
- [x] 插件安装前展示权限声明 —— `BfpackImporter.preview()` 返回 `permissions` / `apiTools` / `uiActions`
- [x] 上下文压缩 —— `ai/MemoryCompactor` 把超限的早期轮次折成一条 `system` 摘要，尾部保留最近 60 条原文
- [x] 插件索引与一键安装 —— 读 `index.json`，下载后校验 `sha256` 再装
- [x] v2 包生效 —— `PluginRegistry.scanV2Dir()` 读含 `manifest.json` 的目录，`PackageToolBridge.syncFrom()` 注册其 `ai_tools`
- [x] 插件目录对容器可见 —— 整个应用数据目录挂到容器 `/data/data/com.ajx.botforge`
- [x] 搜索结果走 WebView 真渲染 —— `ai/WebSearchView.kt` 打开必应并提取 `li.b_algo`，失败回退 HTTP
- [x] 长回复被动分段 —— `MessageSplitter.splitNatural()` 按句末断句，最多 4 条，间隔 450ms

---

## 常见问题

**需要 root 吗？** 不需要。内置环境基于 proot，系统控制经 Shizuku。

**息屏后会断线吗？** 取决于系统对后台的限制。按[保活](#快速开始)完成授权后通常可常驻；国产 ROM 需另行放行自启动。

**会改我的文件吗？** `run_command` 能读写 `/sdcard`。不想如此就把它在工具包页设为「禁用」。

**非 arm64 能跑吗？** 不能。内置 Linux 环境只提供 `arm64-v8a`。

**为什么几乎没斜杠命令？** 因为命令是「固定输入 → 固定输出」的老路子。BotForge 让模型自己判断该做什么——你说「禁言他 10 分钟」，模型会先查成员 openid 再调 `mute_member`，不需要你背一条命令。只有确认码必须走命令，理由见[上文](#直接跟它说)。

**插件从哪来？** 扩展中心顶部的「插件市场」直接读 `BotForge-Plugins` 仓库索引，选中后下载 `.bfpack`、校验 `sha256`、解析清单并展示权限，确认后安装。也支持本地导入 `.bfpack`。装好后在容器内对应 `/data/data/com.ajx.botforge/files/plugins`。

**插件装了但检测不到？** 插件必须在容器内可见。若不可见，重启一次终端环境让注册表重新扫描。

**模型会虚报执行结果吗？** AgentLoop 有两道校验。规则层：工具没真的调成功时，模型不得声称成功，也不得断言目录内容、文件是否存在、进程号等环境事实；检出后追问一轮，仍未改正就替换为如实说明。模型层：判定为索要真实环境信息时先注入「先查再答」约束，回复产出前再由模型对草稿与工具记录复审，不通过打回重问。预审只看最新一条消息，不带历史。

**工具出错时会不会变成汇报腔？** 不会。预审提示并入 system，不插在用户消息之后；失败提示与轮数上限的收尾都改口语化；回复正文不追加「本轮 N 次工具调用失败…」这类审计括号。system 末尾另有一条：该轮无论是否调工具、中间是否出错，措辞都要保持人设的口气与称呼。

**它会自己改自己的设置吗？** 会，而且这是设计目标。你直接说「说话别这么客气」「这个群别要求 @」「审核用现在这个模型」，它调 `set_persona` / `set_group_config` / `set_plugin_config` 完成。改动会写进配置，重启后仍生效。

---

## 文档

- [贡献指南](CONTRIBUTING.md)
- [更新日志](CHANGELOG.md)
- [插件编写规范](https://github.com/a2006-dev/BotForge-Plugins#readme) —— harness 原则、清单字段、`category` 分类、`source: models`、与 LLBot 的对应关系
- [统一包规范（`.bfpack` v2，`manifest.json`）](docs/TOOLPKG.md)
- [插件与工具包规范（`plugin.json`，v1）](docs/PLUGIN_SPEC.md)
- [已知架构风险](docs/KNOWN_RISKS.md)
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
