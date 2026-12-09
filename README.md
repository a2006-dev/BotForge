<div align="center">

<img src="docs/assets/logo.png" width="96" alt="BotForge" />

# BotForge

**在 Android 设备上常驻运行的 QQ 机器人，并允许模型直接操作该设备。**

无需服务器 · 无需 root · 接入 QQ 官方机器人接口 · 内置 Linux 用户空间

[![Release](https://img.shields.io/github/v/release/a2006-dev/BotForge?style=flat-square&label=release)](https://github.com/a2006-dev/BotForge/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/a2006-dev/BotForge/build.yml?style=flat-square&label=build)](https://github.com/a2006-dev/BotForge/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue?style=flat-square)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-555?style=flat-square)
[![QQ群](https://img.shields.io/badge/QQ群-1012917975-12B7F5?style=flat-square&logo=tencentqq&logoColor=white)](https://qm.qq.com/q/1012917975)

[快速开始](#快速开始) · [功能](#功能) · [素材目录](#素材目录) · [安全模型](#安全模型) · [架构](#架构) · [构建](#构建) · [路线图](#路线图) · [文档](#文档)

</div>

---

## 最近更新

**1.16.0**

- 入群欢迎改为插件 `botforge-welcome`：在插件市场安装，欢迎词写在插件配置里，支持 `{at}` 与关闭 @。
- 插件新增入群事件钩子 `group.member.add`；群消息钩子不再要求群已启用 AI，群管这类插件在「只听不说」的群也照常工作。
- 「功能模型分配」按机器人分别指定文本、图片、语音、视频、工具调用用哪个模型，留空跟随主模型。
- 插件市场改为多源：raw 连不上时自动换 jsDelivr / gitmirror / 两个 GitHub 代理，装插件不必先解决网络。
- 群管插件 1.1.0：刷屏检测（窗口内条数超标随机挑人禁言），判定只看消息文本。

**1.15.17**

- 模型能力自动探测：新增或修改模型后，后台各发一轮探针请求，判定「能不能看图」与「能不能调工具」，结果存在本地；
  拿不准（接口报错、回答不相关）时不写结论，留到下次再试。发图前若已知该模型看不了图，就不再送图，直接按文字处理并说明；
  带图请求返回空正文时自动摘图重试，不再整轮失败。
- 图片与工具不再互斥：之前只要本轮带图就不挂工具，图片场景下 `run_command` 永远不执行。图片现在作为多模态内容进同一条消息，工具照常可用。
- 群聊与好友支持查看聊天记录：列表项可点入，按最近 200 轮对话展示机器人与对方的往来。
- 机器人新增「入群欢迎」：开启后新成员入群自动发欢迎语，欢迎词里写 `{at}` 的位置会换成对新成员的 @，不写就自动补在开头；只对已启用的群生效。

**1.15.16**

- 修复发图时工具被关掉、以及能力探测把「HTTP 200 但没回答」当成支持：探测改为必须答对图片颜色、必须真发起工具调用。

**1.15.15**

- 连通性测试新增两项能力探测：工具调用（带一个探针工具，看模型会不会真发起调用）、图片识别（发一张纯红图，看能不能答出颜色）。

**1.15.14**

- 模型参数从 5 项扩到 15 项：温度、top_p、top_k、presence_penalty、frequency_penalty、seed、停止词、Anthropic 版本、自定义请求头、附加请求体。留空的项不写进请求，由厂商按默认值处理；填了才覆盖。
- 设置页新增「模型与 AI」：LLM / TTS / STT 三类供应商与功能模型分配收在一页，模型编辑页拆成折叠分组。
- 「测试连通性」除验证能否对话，还会各发一轮请求探测两项能力，结果显示为支持 / 不支持 / 未确定：
  工具调用（带一个探针工具，看模型会不会发起调用）、图片识别（发一张 1×1 图片，看模型接不接受图片输入）。

**1.15.10**

- 危险操作确认框不再要求手打确认词，风险说明照旧逐条列出，点确认即执行。
- 测试聊天开启工具执行从三步减到两步：点一次直接弹风险提示。
- 群聊接话频率新增「只听不说」：消息照常进上下文，只是不回复。
- 群卡片在静音时段内显示「静音时段」，不再一直显示「会接话」。
- 同群连发的几条会在短时间窗内合并成一次处理，被 @ 的立刻处理；单群不再被一个人的长任务堵死。
- 群卡片新增「最近 … 收到 N 条 · 原因」，不回的原因（群未启用、仅接 @、静音时段、@ 了别人、未命中概率、刚回过一句）直接可见；「发言：…」那行可点开编辑弹窗。
- 群未启用时插件仍能收到消息事件，群管类插件可以只管审核、不让 AI 说话。
- 记下平台侧「接收全部消息」的开关状态，关闭或未知时在群列表给出排查提示；被拉进群时会提示该群还没启用。

**1.15.9**

- 群聊新增「接话频率」与「静音时段」：被 @ 照旧必回，其余消息按五档频率抽样，静音时段只收不回。老配置读出来行为不变。
- 修复「仅响应 @ 消息」开启后完全不回复：判定改用事件类型，不再靠正文里有没有 `@`。
- 修复模型把命令里的双引号塞进参数后整轮卡在同一份坏 JSON 上反复重试；修不好时如实收尾，不再伪造空参数。
- 插件清单里的 `permissions` 开始真正生效：踢人、禁言、撤回、设备信息这些桥接动作没声明权限会被拒绝。
- 统一全部界面文案的标点、空格与术语（OpenID、启用与禁用、中文括号与冒号），日志提示同一套规则。
- 清理源码注释，只保留代码结构。

---

## 项目定位

现有 QQ 机器人方案通常依赖长期在线的电脑或服务器。BotForge 将完整运行环境收敛到设备端：

- **机器人运行于设备本地。** 接入 QQ 开放平台官方机器人接口，以 AppID / AppSecret 鉴权，不登录个人 QQ 账号。
- **模型具备实际操作能力。** 可在 QQ 会话中执行命令、读写文件，并经 Shizuku 操作设备本身（启动应用、修改设置、截屏）。
- **权限默认受限。** 各工具独立开关，分三档权限；工具调用受主人、管理员与插件白名单约束。

> 本项目为独立实现，非云崽或 AstrBot 的移植版本。设计边界以 QQ 开放平台的官方机器人接口为准，以此换取不依赖个人账号、不依赖服务器、可直接操作设备三项能力。

---

## 对话示例

运行日志摘录：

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

模型自行编排「启动、等待、校验进程」三个步骤，全部执行完毕后才发出回复。`[Audit]` 行为审计记录。

---

## 功能

<table>
<tr>
<td width="50%" valign="top">

### 机器人
- 多机器人并存，AppID / 人格 / 模型各自独立
- 入群欢迎走插件「入群欢迎」，欢迎词可自定义，写 `{at}` 自动 @ 新成员
- 官方 WebSocket 接入，断线按指数退避加抖动重连
- 主人 / 管理员两级权限，主人通过一次性验证码绑定
- 群白名单、单群开关与冷却；被动观察到的群可批量写入配置，无需手工抄录 `group_openid`
- 群与好友目录可点开看聊天记录
- 前台服务、守护服务、开机自启，可选 Shizuku 保活

</td>
<td width="50%" valign="top">

### 模型
- 兼容 OpenAI Chat Completions 的服务，含自建与中转
- 多 Key 候选池，失败自动切换下一条
- 工具调用循环（function calling），多轮收敛
- 能力自动探测：看图与工具调用是否可用，由后台探针判定并记住
- 模型参数 15 项可调，留空走厂商默认；连通性测试会额外探测该模型是否支持工具调用与图片输入
- 功能模型分配：文本 / 图片 / 语音 / 视频 / 工具调用可各用不同模型
- 可选联网搜索；支持图片输入
- 人格系统：系统提示、回复风格、记忆开关
- 工具轮次保持人设：预审与失败提示并入 system，回复正文不夹带审计文本
- 自然语气：在提示词约束之外，发送前本地清除对举句、空泛升华与套话，长回复按句分段发出
- 本地语音回复：文字照常发出后追发一条语音，音色由设备端 ZipVoice 模型克隆参考音频复现，推理全程离线；默认关闭，可设字数上限
- 心情表情包：回复末尾由模型给出心情标记，系统剥离后按图名匹配表情库，随机补发一张

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 执行
- `run_command`：在内置 Linux 用户空间（proot）中执行命令，常驻 shell，命令间复用
- `system_command`：经 Shizuku 以 ADB 身份执行（`am`、`pm`、`settings`、`input`、`screencap`）
- `read_file` / `write_file`
- 插件：在 QQ 中通过 `/指令` 触发，带白名单与审计；清单声明 `runtime: "proot"` 的包在内置容器中执行
- 设备能力经桥接读取：时间、机型与存储、位置（含定位权限申请）、应用设置快照

</td>
<td width="50%" valign="top">

### 管控
- 工具按「包」分组，支持整包关闭（核心包固定开启，包内工具仍可逐个禁用）
- 单工具三档：允许 / 需确认 / 禁用
- 插件在能力中心单页管理：开关、权限查看、详情入口、删除
- 插件开关关闭后指令立即失效，模型提示词中不再出现
- 设置项即改即生效
- 跨页入口统一收敛于「能力 → 生态与工具」，设置页仅保留设置项
  （扩展、工具包、本地工具、审计、记忆、试聊六条通道）
- 运行日志：收发、模型调用、工具调用、审计、错误
- `diagnose_terminal`：一键将环境诊断落盘

</td>
</tr>
</table>

---

## 快速开始

运行条件：Android 8.0 及以上、`arm64-v8a` 设备。开发与实测设备为 vivo V2520A（OriginOS 7 / Android 17，无 root）。

**1. 安装**
从 [Releases](https://github.com/a2006-dev/BotForge/releases) 下载最新 APK。安装包由 CI 构建并签名。

**2. 创建机器人**
在 QQ 开放平台创建机器人，获取 AppID 与 AppSecret，于 BotForge 中新建机器人并填入。

**3. 配置模型**
填入接口地址、Key 与模型名，并执行一次连通性探测以确认可用。

**4. 绑定主人**
在 App 中生成 8 位验证码（5 分钟内有效，一次性），随后在 QQ 私聊机器人：

```text
/绑定主人 ABCD2345
```

App 提供「复制命令」按钮，可直接复制整行发送。

**5. 按需开启执行能力**

<details>
<summary><b>内置 Linux 环境（run_command）</b></summary>

在 设置 → 终端环境 中安装。首次安装解包用户空间，之后常驻复用。
环境不可用时，可让机器人调用 `diagnose_terminal`，诊断结果写入 `/sdcard/Download/bf_terminal_diag.txt`。

</details>

<details>
<summary><b>系统控制（system_command）</b></summary>

需先安装并启动 [Shizuku](https://shizuku.rikka.app/)，再在 BotForge 中完成授权。未授权时该工具返回「未获授权」，不会返回虚假的成功结果。

</details>

<details>
<summary><b>保活</b></summary>

在 权限 页按引导授予：电池优化白名单、悬浮窗、通知。国产 ROM 需另行在系统设置中允许自启动与后台运行。

</details>

<details>
<summary><b>位置（位置插件）</b></summary>

1.10.2 起应用已声明定位权限，首次启动时在运行时申请。若此前拒绝，可在 权限 页或系统设置中重新授予「大致位置」。未授权时位置插件返回「未授予定位权限」，不估算坐标。

</details>

<details>
<summary><b>语音回复（本地 TTS）</b></summary>

在 设置 → 说话方式 中开启「回复带语音」，并可设置单条语音的字数上限（10–120 字，默认 40）。开启后文字先发出，语音在独立线程合成，合成完成后作为单独一条消息发出。

语音依赖随包分发的 ZipVoice 模型，无需联网。合成本身慢于实时（实测 RTF 约 1.5），加上上传，语音通常比文字晚十余秒到达；超过字数上限的回复不发语音，仅在日志中记录。

</details>

---

## 素材目录

表情包与语音参考音频均从设备本地读取，路径固定，无需在应用内导入。

### 表情包

放入以下任一目录，仅扫描该层文件，不递归子目录：

| 目录 | 说明 |
| --- | --- |
| `/sdcard/Pictures/表情包/` | 推荐位置 |
| `/sdcard/Download/表情包/` | 兼容路径 |
| `/sdcard/表情包/` | 兼容路径 |
| `/sdcard/Android/data/com.ajx.botforge/files/plugins/botforge-meme/picture/` | 表情包插件的目录 |

- 支持 `png` / `jpg` / `jpeg` / `gif` / `webp`。
- **文件名即心情词**，按包含匹配（忽略大小写），例如 `开心.png`、`开心2.gif` 命中「开心」。
- 可用心情词共 16 个：开心、高兴、兴奋、嘿嘿、害羞、爱心、嗯嗯、打招呼、疑问、惊讶、无语、叹气、困、哭泣、恼怒、生气。
- 心情判定为每轮回复独立掷骰，命中率 30%；同一心情会避开最近 12 次用过的图。
- 文件名不含任一心情词时，该图不会被选中。

### 语音参考音频

内置参考音频位于 APK 的 `assets/tts/`，运行时若应用私有目录 `/data/data/com.ajx.botforge/files/tts/` 下同时存在 `ref.wav` 与 `ref.txt`，则以该目录为准，可覆盖内置音色而无需重新打包。

| 文件 | 要求 |
| --- | --- |
| `ref.wav` | **24 kHz、单声道、16-bit PCM** 的 WAV，时长约 3.5 秒 |
| `ref.txt` | 与该段音频逐字对应的文本，UTF-8 无 BOM，单行 |

注意：

- 仅接受 RIFF/WAVE 16-bit PCM。`mp3`、`m4a`、`aac` 以及 24-bit/32-bit 浮点 WAV 均无法读取，需先转换。
- 参考文本必须与实际发音逐字一致，不对应会明显降低音色相似度。
- 参考音频以 3–4 秒为宜：过短音色特征不足，过长会显著拖慢推理。
- 应用私有目录需 root 或经 Shizuku 访问；普通方式替换音色的做法是修改 `assets/tts/` 后重新构建。

---

## 安全模型

本应用具备较高系统权限，因此需明确其边界。

**三档权限**

| 档位 | 对模型 | 当前行为 |
| --- | --- | --- |
| 允许 | 可见、可调用 | 直接执行 |
| 需确认 | 可见 | 调用时暂停当前轮次：生成 6 位确认码（60 秒内有效、一次性、按会话记账），主人点击卡片按钮或发送 `/确认 <码>` 后，同一轮内原地继续真实执行，并将真实结果回传模型；拒绝或超时以「未执行」收尾 |
| 禁用 | 不可见 | 模型不知道其存在 |

> [!WARNING]
> 当前默认档位：`run_command`、`write_file`、`system_command`、`run_plugin` 为「需确认」；`read_file`、`diagnose_terminal`、`send_to_user`、`list_plugins` 为「允许」；扩展包声明的 `ai_tools` 未标注权限时同样默认为「需确认」。仍可在「工具包」设置页逐项调整；将任一工具设为「允许」即等同免确认直接执行，`system_command` 尤其需要斟酌。

**已实现的约束**

- 工具调用不向任意对象开放：私聊需为机器人主人或已列入插件白名单；群聊需本群在插件白名单内，且发言人为主人或该群管理员。1.10.3 起「群管理 → 本群」可单独关闭本群的工具调用，或以「允许的工具」「允许的插件」两个白名单限定范围（逗号或空格分隔，`*` 通配）。
- 主人绑定采用一次性验证码，5 分钟过期。
- API Key 等敏感配置优先保存在 Android Keystore 托管的加密存储（`EncryptedSharedPreferences`）中；个别 ROM 的 Keystore 异常时该加密存储创建失败，密钥改存明文 `SharedPreferences`，「设置 → 安全 → 密钥存储」一栏显示当前为「安全存储」或「明文降级」。
- 每次工具调用写入审计日志：发起者、会话、工具名与参数。

**已知边界**

- `run_command` 在 proot 容器中运行，**并非强隔离沙箱**。共享存储（`/sdcard`）以读写方式挂入容器，命令可修改其中文件。
- 模型输入可能包含网页搜索结果等不可信文本，存在提示词注入风险；不建议在同一机器人上同时开启联网搜索与高危工具。
- 无 root 设备上，应用私有目录依赖 Android 自身的应用隔离；已 root 设备上该层保护可被绕过。
- 授予 Shizuku 权限等同允许 BotForge 以 ADB 身份行事，请自行评估。
- 定位属敏感信息：`device.location` 仅在插件显式调用时读取，结果经桥接返回给该次插件执行，不写入记忆、不主动上报。未授权时直接返回失败，不做任何估算。
- `screencap` 将屏幕截取到本地后，模型可调用 `send_to_user` 把图片或文档发回当前会话；支持 png/jpg/jpeg/gif/webp 与 pdf/txt/csv/zip/log/md/json。发送为异步：文件先进入待发队列（10 分钟内有效），在本轮文字回复之后逐条发出；投递成败仅写入日志，不回传模型，因此模型无法确认是否送达，工具结果只能回复「已排队」。文档发送走 `file_type=4`，该类型在官方文档中标为「暂不开放」，**待真机验证**。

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

底部五个 Tab 仅承担信息展示，跳转入口统一收敛于能力页，避免同一页面存在多个入口。

| 位置 | 职责 |
| --- | --- |
| 首页 | 机器人概览、事件流、快捷入口 |
| 机器人 | 机器人配置、群与好友目录 |
| 能力 | **唯一的跳转入口**：扩展 / 工具包 / 本地工具 / 审计 / 记忆 / 试聊 |
| 日志 | 收发、模型调用、工具调用、错误 |
| 设置 | 仅含开关与参数，不重复挂载页面入口 |

设置页中「工具包与权限」为上述规则的例外：它嵌于 Agent 开关之下，展示当前启用的包数与工具数，进入后为权限档位配置，属就地设置而非跨页跳转。

---

## 构建

要求：JDK 17+、Android SDK（`compileSdk 34`）。

>当前版本 1.16.0（versionCode 95）；`minSdk 26`、`targetSdk 34`、`compileSdk 34`；仅打包 `arm64-v8a`。

```bash
git clone https://github.com/a2006-dev/BotForge.git
cd BotForge
./gradlew assembleDebug       # 产物在 app/build/outputs/apk/debug
./gradlew testDebugUnitTest   # 单元测试
```

Release 包由 CI 构建：推送 `v*` 标签触发构建，并将 APK 发布至 Releases。
签名密钥不随源码分发。

---

## 路线图

> 计划项，不构成承诺。

- [x] 「需确认」档的完整确认流程 —— `AskGate` 登记 6 位确认码，TTL 60 秒；
      该轮在原线程挂起，用户确认后同一轮继续执行，无需用户补发消息
- [x] 向 QQ 回传图片 —— `qq/MediaUpload.kt` + `QqApi` 富媒体上传
- [x] 插件安装前展示权限声明 —— `BfpackImporter.preview()` 返回
      `permissions` / `apiTools` / `uiActions`，导入面板逐条列出
- [x] 默认权限收紧，高危工具默认需确认 —— `run_command`、`write_file`、
      `system_command`、`run_plugin` 四个内置工具默认档为 `ToolPermission.ASK`
- [x] 上下文压缩 —— `ai/MemoryCompactor` 将超出上限的早期轮次折为一条 `system` 摘要，
      尾部保留最近 60 条原文，不再静默丢弃最早的轮次
- [ ] 记忆本地检索
- [x] 插件索引与一键安装 —— 扩展中心顶部「插件市场」读取 `BotForge-Plugins` 的 `index.json`，下载后校验 `sha256` 再安装
- [x] v2 包在注册中心生效 —— `plugin/PluginRegistry.scanV2Dir()` 读取含 `manifest.json` 的目录并登记其指令与 UI 动作，`ai/tool/PackageToolBridge.syncFrom()` 注册其 `ai_tools`
- [x] 插件目录对容器可见 —— 插件位于应用私有目录 `files/plugins`，proot 启动时将
      整个应用数据目录挂载到容器的 `/data/data/com.ajx.botforge`，模型在容器内可直接执行
      `ls /data/data/com.ajx.botforge/files/plugins`。公共存储 `/sdcard` 在
      Android 11+ 需 `MANAGE_EXTERNAL_STORAGE`，本应用未申请，无法写入
- [x] 插件单独开关 —— 能力中心逐条切换，关闭后指令立即失效，提示词中亦不出现
- [x] 搜索结果走 WebView 真渲染 —— `ai/WebSearchView.kt` 以系统 WebView 打开必应并在页面内
      提取 `li.b_algo`，裸 HTTP 被识别为爬虫时仍可取得结果；失败自动回退到 HTTP 直连
- [x] 工具轮次不冲淡人设 —— 预审约束并入 system（不再插在 user 之后），失败提示与收尾改为口语化表达，
      回复正文不再追加审计括号；system 末尾补充「还是这个人」要求，使工具轮次保持口气与称呼
- [x] 复审只看本条消息 —— 预审不再投喂历史，避免上一轮话题被带偏；判定 fail 时将可用工具名
      写入追问，要求该轮实际调用
- [x] 长回复被动分段 —— `MessageSplitter.splitNatural()` 按句末断句，最多 4 条，
      间隔 450ms 依次发出；系统文案仍走单条
- [x] 定位权限与现取 —— 补充 `ACCESS_COARSE/FINE_LOCATION` 声明与运行时申请；
      缓存为空时现取一次（最长 8 秒）

---

## 常见问题

**是否需要 root？** 不需要。内置环境基于 proot，系统控制经 Shizuku 执行。

**息屏后机器人是否会断线？** 取决于系统对后台运行的限制。按[保活](#快速开始)步骤完成授权后通常可常驻；国产 ROM 需另行放行自启动。

**是否会修改用户文件？** `run_command` 可读写 `/sdcard`。若不希望如此，可在「工具包」设置页将其调为「禁用」。

**非 arm64 架构能否运行？** 不能。内置 Linux 环境仅提供 `arm64-v8a`。

**插件从哪来？** 扩展中心顶部的「插件市场」直接读取 `BotForge-Plugins` 仓库索引，选中后下载 `.bfpack`、校验 `sha256`、解析清单并展示权限声明，确认后安装。亦支持本地导入 `.bfpack` 文件。插件安装后位于应用私有目录 `files/plugins`，在容器内对应 `/data/data/com.ajx.botforge/files/plugins`，模型可直接访问该目录。

**插件已安装但机器人检测不到？** 插件目录必须在容器内可见。1.10.1 起插件位于应用私有目录 `files/plugins`，容器启动时通过 proot 绑定挂载到 `/data/data/com.ajx.botforge`，模型执行 `ls /data/data/com.ajx.botforge/files/plugins` 即可查看。旧版本位于 `Android/data/com.ajx.botforge/files/plugins`，升级后首次启动自动迁移一次。若仍不可见，发送 `/reload-plugins` 使注册表重新扫描。

**模型是否会虚报执行结果？** AgentLoop 设两道校验。规则层：工具未实际调用成功时，模型不得声称成功，也不得断言目录内容、文件是否存在、进程号等环境事实；检出后先追问一轮，仍未改正则替换为如实说明。模型层：用户消息被判定为索要真实环境信息时，先注入一条「先查再答」的约束；回复产出前再由模型对草稿与工具记录做一次复审，不通过同样打回重问，并将可用工具名写入追问，要求该轮即行动手。预审仅查看最新一条消息，不带历史，避免上一轮话题干扰。

**工具出错时回复是否会变成汇报腔？** 1.10.2 起不会。预审提示并入 system，不再插在用户消息之后；工具失败的提示与轮数上限的收尾均改为口语化表达，回复正文不再追加「本轮 N 次工具调用失败…状态…」这类审计括号。system 末尾另有一条要求：该轮无论是否调用工具、中间是否出错，措辞均须保持人设的口气与称呼。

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
