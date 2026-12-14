<div align="center">

<img src="docs/assets/logo.png" width="96" alt="BotForge" />

# BotForge

**运行于 Android 设备的 QQ 机器人：以 harness 为执行骨架，由模型承担全部表述。**

无需服务器 · 无需 root · 接入 QQ 官方机器人接口 · 内置 Linux 用户空间

[![Release](https://img.shields.io/github/v/release/a2006-dev/BotForge?style=flat-square&label=release)](https://github.com/a2006-dev/BotForge/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/a2006-dev/BotForge/build.yml?style=flat-square&label=build)](https://github.com/a2006-dev/BotForge/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue?style=flat-square)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-555?style=flat-square)
[![QQ群](https://img.shields.io/badge/QQ群-1012917975-12B7F5?style=flat-square&logo=tencentqq&logoColor=white)](https://qm.qq.com/q/1012917975)

[执行模型](#执行模型) · [快速开始](#快速开始) · [对话式配置](#对话式配置) · [能力清单](#能力清单) · [安全模型](#安全模型) · [架构](#架构) · [构建](#构建) · [文档](#文档)

</div>

---

## 执行模型

BotForge 不属于「关键词 → 回复」型机器人框架，其运行时是一个 harness。

harness 指执行骨架。它不承担角色、不生成台词，仅执行四项职责：

1. **事件接入**：接收 QQ 消息、入群事件、戳一戳事件。
2. **工具挂载**：将设备能力、群管理、插件、文件系统暴露为模型可调用的动作。
3. **事实陈述**：将刚发生的变化以事实形式注入上下文，不提供预置措辞。
4. **边界约束**：权限档位、白名单、一次性确认码由框架决定，不由模型决定。

**承担表述的组件仅有一个：模型。** 人设是模型采用的外壳，不是框架的硬编码。框架内不存在「输入 X 即输出 Y」的固定分支，所有面向用户的文字均由模型按当前语境生成。

该边界决定其余全部设计。以主人绑定为例：旧实现由框架直接输出「已把 XX 设为主人」；现实现将 `主人已设为 XX` 作为事实注入上下文，措辞交由模型生成，表达形式随人设与上下文变化。

> 该设计思路与 LLBot 插件体系同源，差异在于消息出口：LLBot 插件通常自行调用 `session.send`，BotForge 要求插件将结果作为事实交回模型，由模型统一出口。参见 [插件规范](https://github.com/a2006-dev/BotForge-Plugins#readme)。

---

## 快速开始

运行条件：Android 8.0 及以上，`arm64-v8a` 设备。开发与实测设备为 vivo V2520A（OriginOS 7 / Android 17，无 root）。

首次配置共四步。其余配置项均可通过对话修改，无需在界面中逐项设置。

**1. 填入机器人凭据**

在 [QQ 开放平台](https://q.qq.com/) 创建机器人应用，取得 AppID 与 AppSecret，填入 BotForge 新建机器人页。随后按提示授予后台运行权限：电池优化白名单、悬浮窗、通知。国产 ROM 需另行允许自启动。

**2. 填入模型接口**

填写 OpenAI 兼容的接口地址与密钥，模型名从服务商提供的列表中选择。填写后执行一次连通性探测以确认可用。

**3. 设定人设**

设定名称与说话风格即可，其余人设字段可后续通过对话修改。

**4. 绑定主人**

在 App 的「主人绑定」页生成 8 位验证码（有效期 5 分钟，一次性使用），随后在 QQ 中与机器人私聊，直接发送该验证码，无需任何命令前缀。

```
ABCD2345
```

绑定完成后，机器人以自身措辞回复一条消息。App 提供「复制验证码」按钮。

> 采用直接发送验证码而非命令，原因在于验证码需要防范围的是身份冒用，而记忆命令属于额外负担。BotForge 正在移除斜杠命令，绝大多数操作不依赖命令完成。

**5. 按需启用执行能力**

<details>
<summary><b>内置 Linux 环境（run_command）</b></summary>

在 设置 → 终端环境 中安装。首次安装解包用户空间，后续常驻复用。跳过安装时，命令仅在 Android 本机执行。

环境异常时调用 `diagnose_terminal`，诊断结果写入 `/sdcard/Download/bf_terminal_diag.txt`。

</details>

<details>
<summary><b>系统控制（system_command）</b></summary>

需先安装并启动 [Shizuku](https://shizuku.rikka.app/)，再在 BotForge 中完成授权。未授权时该工具返回「未获授权」，不返回伪造的成功结果。

</details>

<details>
<summary><b>位置（device_location）</b></summary>

应用已声明定位权限，首次启动时于运行时申请。此前拒绝授权时，可在权限页或系统设置中重新授予「大致位置」。未授权时直接返回失败，不进行坐标估算。

</details>

<details>
<summary><b>语音回复（本地 TTS）</b></summary>

需同时开启两处开关：设置 → 说话方式 →「回复带语音」（全局），以及群管理 → 本群 →「语音回复」（按群）。文字消息先发送，语音在独立线程合成后作为单独一条消息发送。

语音依赖随包分发的 ZipVoice 模型，无需联网。合成速度低于实时（实测 RTF 约 1.5），叠加上传耗时后，语音通常晚于文字十余秒到达。超过字数上限（10–120 字，默认 40）的回复不发送语音，仅在日志中记录。

</details>

---

## 对话式配置

BotForge 与表单式配置的主要差异在于：界面上可修改的配置项，均可在对话中修改。模型可调用的工具集覆盖设置页、群配置、人设与插件配置。

| 用户输入 | 工具调用 |
| --- | --- |
| 被艾特时用引用消息回复 | `set_setting reply_by_quote=true` |
| 本群不需要 @，正常聊天也回复，每分钟最多三条 | `set_group_config require_at=false, reply_chance=0.3, batch_window_ms=60000` |
| 语气改为毒舌，减少致歉 | `set_persona tone=毒舌` |
| 开启群管插件的大模型审核，复用当前模型 | `set_plugin_config botforge-guard LLM_PICK=<模型 id>` |

可修改范围包括：22 项全局设置、10 项群配置、8 项人设字段，以及任意插件的任意配置项。

**保留的斜杠命令仅两条**：`确认 <码>` 与 `拒绝 <码>`。

保留原因不属实现取舍，而属约束：需确认的工具调用在原线程挂起并持有会话锁，等待 `awaitDecision` 返回。若该判定交由模型执行，模型将等待自身回复，构成死锁。因此确认流程必须为不经过模型的旁路。

---

## 能力清单

### 工具包

工具按包分组。包可整体关闭，包内单个工具可单独设定档位（允许 / 需确认 / 禁用）。

| 包 | 工具 | 说明 |
| --- | --- | --- |
| **核心** `core` | `run_command` | 在 proot 容器内执行 shell，默认需确认 |
| | `read_file` / `write_file` | 读写文本文件，写入默认需确认 |
| | `diagnose_terminal` | 终端环境自检 |
| | `send_to_user` | 将设备上的图片或文件发回当前会话 |
| | `web_search` | 联网搜索并读回页面正文 |
| **系统控制** `system` | `system_command` | 经 Shizuku 以 ADB 身份执行，默认需确认 |
| **设备能力** `device` | `device_time` / `device_location` | 时间、定位 |
| | `device_info` / `device_permissions` | 机型与系统信息、权限状态 |
| **群管理** `group` | `find_member` | 按昵称、备注或 openid 片段查询群成员，返回 openid 与当前称呼 |
| | `sync_member_nicks` | 同步群成员昵称表 |
| | `mute_member` / `kick_member` | 禁言、踢出，默认需确认 |
| | `get_group_config` / `set_group_config` | 读写当前群配置 |
| **设置** `settings` | `list_settings` / `set_setting` | 读写全局设置 |
| | `get_persona` / `set_persona` | 读写当前人设 |
| **插件** `plugin` | `list_plugins` / `run_plugin` | 列出并调用插件 |
| | `list_plugin_config` / `set_plugin_config` | 读写任意插件的配置 |

`set_group_config` 覆盖 `enabled`、`require_at`、`tools_enabled`、`voice_enabled`、`meme_enabled`、`reply_chance`、`batch_window_ms`、`quiet_range`、`tool_allow`、`plugin_allow`。调用者须为主人或本群管理员，且仅能修改当前群。

`set_persona` 覆盖 `name`、`address`、`tone`、`prompt`、`memory_enabled`、`memory_depth`、`temperature`、`max_tokens`。修改名称时同步更新机器人名。

### 设置项

下表为 `set_setting` 可修改的全部键。

| 键 | 类型 | 含义 |
| --- | --- | --- |
| `agent_enabled` | bool | AI 工具总开关，关闭后不执行任何工具调用 |
| `search_enabled` | bool | 联网搜索 |
| `search_trigger` | enum | `model` 由模型判定是否搜索，`always` 每次请求前均搜索 |
| `natural_tone` | bool | 自然口语，去除书面套话 |
| `reply_by_quote` | bool | 群内被 @ 时以引用消息回复 |
| `mood_enabled` | bool | 情绪状态 |
| `mood_send_image` | bool | 存在情绪时附带表情图 |
| `voice_reply_enabled` | bool | 语音回复 |
| `voice_reply_max_chars` | int | 语音字数上限（10–120） |
| `proactive_enabled` | bool | 主动发言 |
| `proactive_window` | window | 主动发言时段，如 `9:00-23:00`，支持跨午夜 |
| `proactive_quiet_min` | int | 对方发言后静默分钟数 |
| `proactive_min_gap_min` | int | 两次主动发言的最小间隔 |
| `proactive_daily_limit` | int | 每日上限 |
| `proactive_min_chars` | int | 触发发言的最短文本长度 |
| `proactive_targets` | text | 允许主动发言的会话 |
| `proactive_prompt` | text | 附加给模型的要求，留空时使用内置风格 |
| `auto_start` | bool | 开机自启 |
| `keep_alive` | bool | 后台保活 |
| `auto_restart` | bool | 断线自动重连 |
| `log_enabled` | bool | 记录运行日志 |
| `tool_max_rounds` | int | 单次回复内连续调用工具的最大轮数（1–20） |

### 插件市场

扩展中心读取 [BotForge-Plugins](https://github.com/a2006-dev/BotForge-Plugins) 的索引，选中后下载 `.bfpack`、校验 `sha256`、解析清单并展示权限声明，确认后安装。

| 插件 | 分类 | 作用 |
| --- | --- | --- |
| 群管·关键词与大模型审核 | `tool` | 刷屏、违规词、大模型判定（含图片），命中后按规则警告、禁言或撤回 |
| 入群欢迎 | `chat` | 新成员入群时发送欢迎语，可 @ 成员并设置延迟 |
| 表情包 | `tool` | 本地图库建索引，按标签检索，避开近期使用过的图片 |
| 心情 | `chat` | 记录心情并按当前心情发送表情图 |
| 时间 / 位置 / 设备信息 | `tool` | 时间、定位、机型与系统状态 |
| 天气 | `tool` | 当前与未来三天天气，无需密钥 |
| 分段发送 | `tool` | 长文本按句切分并依次发送 |
| 去 AI 味 | `tool` | 按规则清单统计并改写 AI 腔调文本 |

插件不提供斜杠指令。调用方式为向机器人提出需求，由模型读取插件配置、修改配置并调用插件。

---

## 素材目录

表情包与语音参考音频均从设备本地读取，路径固定，无需在应用内导入。

### 表情包

放入以下任一目录。仅扫描该层文件，不递归子目录。

| 目录 | 说明 |
| --- | --- |
| `/sdcard/Pictures/表情包/` | 推荐位置 |
| `/sdcard/Pictures/表情包/picture/` | 同上，子层 |
| `/sdcard/Download/表情包/` | 兼容路径 |
| `/sdcard/表情包/` | 兼容路径 |
| `/sdcard/Android/data/com.ajx.botforge/files/plugins/botforge-meme/picture/` | 表情包插件目录 |

- 支持 `png`、`jpg`、`jpeg`、`gif`、`webp`。
- 文件名即心情词，按包含匹配（忽略大小写），例如 `开心.png` 与 `开心2.gif` 均命中「开心」。
- 可用心情词共 16 个：开心、高兴、兴奋、嘿嘿、害羞、爱心、嗯嗯、打招呼、疑问、惊讶、无语、叹气、困、哭泣、恼怒、生气。
- 心情判定为每轮回复独立进行，命中率 30%，同一心情避开最近使用过的 12 张图。
- 文件名不含任一心情词时，该图不会被选中。

### 语音参考音频

内置参考音频位于 APK 的 `assets/tts/`。运行时若应用私有目录 `/data/data/com.ajx.botforge/files/tts/` 下同时存在 `ref.wav` 与 `ref.txt`，则以该目录为准，可在不重新打包的情况下覆盖内置音色。

| 文件 | 要求 |
| --- | --- |
| `ref.wav` | 24 kHz、单声道、16-bit PCM 的 WAV，时长约 3.5 秒 |
| `ref.txt` | 与该段音频逐字对应的文本，UTF-8 无 BOM，单行 |

限制条件：

- 仅接受 RIFF/WAVE 16-bit PCM。`mp3`、`m4a`、`aac` 及 24-bit 或 32-bit 浮点 WAV 无法读取，需预先转换。
- 参考文本须与实际发音逐字一致，不对应将显著降低音色相似度。
- 参考音频以 3–4 秒为宜。过短时音色特征不足，过长将显著拖慢推理。
- 应用私有目录需 root 或经 Shizuku 访问。常规替换音色的方式为修改 `assets/tts/` 后重新构建。

---

## 安全模型

本应用具备较高系统权限，其边界定义如下。

### 权限档位

| 档位 | 对模型的可见性 | 行为 |
| --- | --- | --- |
| 允许 | 可见、可调用 | 直接执行 |
| 需确认 | 可见 | 调用时挂起当前轮次，生成 6 位确认码（有效期 60 秒，一次性，按会话记账）。主人点击卡片按钮或发送 `/确认 <码>` 后，于同一轮次内原地继续执行，并将真实结果回传模型；拒绝或超时以「未执行」收尾 |
| 禁用 | 不可见 | 模型无法感知其存在 |

> [!WARNING]
> 默认档位：`run_command`、`write_file`、`system_command`、`mute_member`、`kick_member`、`set_setting`、`set_plugin_config` 为「需确认」，其余为「允许」（含 `set_persona`）。扩展包声明的 `ai_tools` 未标注权限时同样默认为「需确认」。可在工具包页逐项调整。将任一工具设为「允许」即等同免确认直接执行，`system_command` 需审慎评估。

### 已实现的约束

- 工具调用不对任意对象开放。私聊需为机器人主人或已列入插件白名单；群聊需本群在白名单内，且发言人为该群管理员。群管理 → 本群 可单独关闭本群的工具调用，或以「允许的工具」「允许的插件」两个白名单限定范围（`*` 通配）。
- 主人绑定采用一次性验证码，有效期 5 分钟，使用后失效。
- API Key 等敏感配置优先写入 Android Keystore 托管的加密存储（`EncryptedSharedPreferences`）。个别 ROM 上 Keystore 异常导致加密存储创建失败时，密钥改存明文 `SharedPreferences`，设置 → 安全 → 密钥存储 一栏显示当前状态为「安全存储」或「明文降级」。
- 每次工具调用写入审计日志，包含发起者、会话、工具名与参数。

### 已知边界

- `run_command` 在 proot 容器中运行，不构成强隔离沙箱。共享存储（`/sdcard`）以读写方式挂入容器，命令可修改其中文件。
- 模型输入可能包含网页搜索结果等不可信文本，存在提示词注入风险。不建议在同一机器人上同时启用联网搜索与高危工具。
- 无 root 设备上，应用私有目录依赖 Android 应用隔离机制；已 root 设备上该层保护可被绕过。
- 授予 Shizuku 权限等同允许 BotForge 以 ADB 身份行事，需自行评估。
- 定位属敏感信息。`device_location` 仅在插件显式调用时读取，结果经桥接返回该次执行，不写入记忆、不主动上报。未授权时直接返回失败。
- `send_to_user` 的文档发送使用 `file_type=4`，该类型在官方文档中标为「暂不开放」，待真机验证。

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

关键设计为事实与措辞分离。`OwnerClaim`、`SelfIntro` 等模块仅产出事实描述（例如「刚认下该成员为主人」这类陈述），经 `ContextBuilder.systemPrompt(fact=...)` 注入；`ReplySender` 仅负责将模型生成的文本分段发送，不生成任何文案。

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

底部五个 Tab 仅承担信息展示，跳转入口统一收敛于能力页。

| 位置 | 职责 |
| --- | --- |
| 首页 | 机器人概览、事件流、首次配置引导 |
| 机器人 | 机器人配置、群与好友目录 |
| 能力 | 唯一跳转入口：扩展 / 工具包 / 本地工具 / 审计 / 记忆 / 试聊 |
| 日志 | 收发、模型调用、工具调用、错误 |
| 设置 | 仅含开关与参数，不重复挂载页面入口 |

设置页中「工具包与权限」为该规则的例外：其嵌于 Agent 开关之下，属就地设置而非跨页跳转。

---

## 构建

要求：JDK 17+、Android SDK（`compileSdk 34`）。

> 当前版本 1.16.8（versionCode 103）；`minSdk 26`、`targetSdk 34`、`compileSdk 34`；仅打包 `arm64-v8a`。

```bash
git clone https://github.com/a2006-dev/BotForge.git
cd BotForge
./gradlew assembleDebug       # 产物位于 app/build/outputs/apk/debug
./gradlew testDebugUnitTest   # 单元测试
```

Release 包由 CI 构建：推送 `v*` 标签触发，APK 发布至 Releases。签名密钥不随源码分发。

---

## 路线图

以下为计划项，不构成承诺。

**已完成的架构调整**

- [x] **harness 化**：移除全部固定输入到固定输出的分支。`OwnerClaim` / `SelfIntro` 仅产出事实，措辞交由模型生成；删除重复插话；`PROMPT_IDENTITY_HARNESS` 明确声明模型为唯一表述方
- [x] **斜杠命令退场**：仅保留 `确认` / `拒绝`（工具线程持锁等待确认，交由模型判定将导致死锁）。插件不再暴露斜杠入口，仅可由 `run_plugin` 调用
- [x] **能力补全**：设置项由 11 项扩展至 22 项；新增 `GroupConfigTool`、`PersonaTool`。界面上可修改的配置项均可在对话中修改
- [x] **模型选择改为拉取**：插件配置中声明 `source: models` 的字段直接选取 App 已配置的模型，自动写入 baseUrl、key 与模型名；框架以 `BF_MODEL_*` 注入插件
- [x] **引用回复**：群内消息被 @ 时，首条回复附带 `message_reference`；批处理合并时锚定至被 @ 的那条消息，而非批次末条
- [x] **插件分类**：清单新增 `category`（chat / tool / service / protocol / adapter / theme / other），未知值归入 `other`

**继续推进**

- [ ] 记忆本地检索
- [ ] 文档发送（`file_type=4`）真机验证

**早前完成**

- [x] 需确认档的完整挂起与恢复流程：`AskGate` 登记 6 位确认码，TTL 60 秒，该轮在原线程挂起
- [x] 向 QQ 回传图片：`qq/MediaUpload.kt` 与 `QqApi` 富媒体上传
- [x] 插件安装前展示权限声明：`BfpackImporter.preview()` 返回 `permissions`、`apiTools`、`uiActions`
- [x] 上下文压缩：`ai/MemoryCompactor` 将超限的早期轮次折为一条 `system` 摘要，尾部保留最近 60 条原文
- [x] 插件索引与一键安装：读取 `index.json`，下载后校验 `sha256` 再安装
- [x] v2 包生效：`PluginRegistry.scanV2Dir()` 读取含 `manifest.json` 的目录，`PackageToolBridge.syncFrom()` 注册其 `ai_tools`
- [x] 插件目录对容器可见：应用数据目录挂载至容器 `/data/data/com.ajx.botforge`
- [x] 搜索结果经 WebView 渲染：`ai/WebSearchView.kt` 打开必应并提取 `li.b_algo`，失败时回退至 HTTP 直连
- [x] 长回复被动分段：`MessageSplitter.splitNatural()` 按句末断句，最多 4 条，间隔 450ms

---

## 常见问题

**是否需要 root？** 不需要。内置环境基于 proot，系统控制经 Shizuku 执行。

**息屏后是否断线？** 取决于系统对后台运行的限制。按[快速开始](#快速开始)完成授权后通常可常驻；国产 ROM 需另行允许自启动。

**是否会修改用户文件？** `run_command` 可读写 `/sdcard`。若不希望如此，可在工具包页将其设为「禁用」。

**非 arm64 架构是否支持？** 不支持。内置 Linux 环境仅提供 `arm64-v8a`。

**为何几乎没有斜杠命令？** 命令属于固定输入到固定输出的实现方式。BotForge 由模型判断应执行的动作：发出「禁言该成员 10 分钟」后，模型先查询成员 openid 再调用 `mute_member`，无需记忆命令。仅确认码必须由命令完成，原因见[对话式配置](#对话式配置)。

**插件来源？** 扩展中心顶部的「插件市场」直接读取 `BotForge-Plugins` 仓库索引，选中后下载 `.bfpack`、校验 `sha256`、解析清单并展示权限，确认后安装。亦支持本地导入 `.bfpack`。安装后于容器内对应 `/data/data/com.ajx.botforge/files/plugins`。

**插件安装后未被检测到？** 插件须在容器内可见。若不可见，重启终端环境以重新扫描注册表。

**模型是否会虚报执行结果？** AgentLoop 设两道校验。规则层：工具未实际调用成功时，模型不得声称成功，亦不得断言目录内容、文件是否存在、进程号等环境事实；检出后追问一轮，仍未改正则替换为如实说明。该层为纯正则判定，不额外消耗模型调用。入口层：判定为索要真实环境信息时，先注入「先查再答」约束。入口判定仅查看最新一条消息，不携带历史，且仅在消息命中环境词表时才发起查询。

**工具出错时是否产生汇报腔？** 不会。预审提示并入 system，不插在用户消息之后；失败提示与轮数上限的收尾均改为口语化表达；回复正文不追加「本轮 N 次工具调用失败」一类审计括号。system 末尾另有一条要求：该轮无论是否调用工具、中间是否出错，措辞均须保持人设的口气与称呼。

**是否可以由机器人修改自身配置？** 可以，此为设计目标。向机器人提出「语气改为毒舌」「本群不需要 @」「审核复用当前模型」等要求后，其调用 `set_persona`、`set_group_config`、`set_plugin_config` 完成修改。改动写入配置，重启后仍然生效。

---

## 文档

- [贡献指南](CONTRIBUTING.md)
- [更新日志](CHANGELOG.md)
- [插件编写规范](https://github.com/a2006-dev/BotForge-Plugins#readme)：harness 原则、清单字段、`category` 分类、`source: models`、与 LLBot 的对应关系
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
