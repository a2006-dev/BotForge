# 插件与工具包规范

本文定义 BotForge 的插件格式、清单字段、执行环境、打包安装规则，以及内置工具包的组织方式。所有字段名、默认值与取值范围均取自当前源码，实现位置在各节末尾标注。

| 项目 | 值 |
| --- | --- |
| 插件清单文件 | `plugin.json` |
| 插件路径协议 | `api`，当前版本 `1` |
| 统一包清单（v2） | `manifest.json`，当前版本 `2` |
| 包封装格式 | `.bfpack`（标准 zip） |
| 脚本执行方式 | Android 系统 `sh` 或 proot 容器 |
| 插件根目录 | 应用私有 `files/plugins/`，容器内可见于 `/data/data/com.ajx.botforge/files/plugins/` |

---

## 1. 概述

插件是一个目录，内含一份清单文件与若干脚本。BotForge 在启动与重载时扫描插件目录，读取清单，把每条指令登记进指令索引；用户在 QQ 中发送对应指令时，进程以应用自身权限执行清单中声明的入口脚本，并把脚本的标准输出作为回复内容。

设计上只有一条接口：`plugin.json`。主程序不向插件暴露任何 Kotlin 对象、类加载器或回调，插件也不链接应用代码。因此插件的全部能力边界由三样东西决定：

1. 清单里声明了什么（指令、配置项、权限标签、运行环境）；
2. 脚本进程继承了哪些环境变量；
3. 进程以什么身份、在哪个目录运行。

清单解析失败、指令名为空、协议版本高于主程序支持的版本时，该插件被跳过并写入一条警告日志，不影响其他插件，也不影响主程序运行。

实现位置：`plugin/PluginManifest.kt`、`plugin/PluginRegistry.kt`、`plugin/PluginRunner.kt`。

---

## 2. 目录结构

```
plugins/                    插件根目录
├── packages/               主目录（安装器落盘位置）
│   ├── <包 id>/
│   │   ├── plugin.json     清单，必需
│   │   ├── README.md       说明文档，可选
│   │   └── main.sh         入口脚本，文件名由 entry 决定
│   └── <包 id>/
└── <包 id>/                兼容位置，根目录同样会被扫描
```

规则如下。

- 扫描根目录为 `plugins/`，并额外扫描 `plugins/packages/`（若存在）。两处都会被读取，同一 `id` 先到先得：先被扫描到的目录生效，后出现的同名插件记录一条「已加载」警告后忽略。
- 目录名可任意。清单里的 `id` 才是唯一标识，与目录名无关。安装器落盘时用 `id` 作为目录名，手工放置时不受此限制。
- 以 `.` 开头的目录被跳过。安装与卸载过程使用的 `.staging_*`、`.backup_*` 临时目录因此不会被当作插件加载。
- 子目录内必须存在 `plugin.json`（或 v2 的 `manifest.json`），否则跳过并记录「缺少 plugin.json」。
- 指令索引以「指令名」为键，与插件来源无关。两个插件声明同名指令时，先加载者占用该名称，后者被忽略并记录「指令冲突」。

### 2.1 README 与详情页

- 详情页读取插件目录下的 `README.md`，文件名兼容小写 `readme.md`。
- 只取前 8000 个字符，超出部分截断并在末尾追加一行提示。
- 文件不存在、内容为空、读取失败时，详情页整块不渲染，不影响页面的其他部分。

实现位置：`plugin/PluginRegistry.kt`（`init` 第 79 至 92 行、`reload` 第 102 至 130 行、`scanDir` 第 138 至 180 行）、`ui/screens/ExtensionDetailScreen.kt`（`readReadme` 第 1467 至 1490 行、`README_MAX_CHARS = 8000` 第 1456 行）。

---

## 3. plugin.json 字段

清单是 JSON 对象。字段全部为顶层键。

| 字段 | 类型 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- | --- |
| `id` | string | 是 | 无 | 唯一标识，建议反向域名形式。`trim()` 后为空则整份清单解析失败 |
| `name` | string | 否 | `id` 的值 | 显示名 |
| `version` | string | 否 | `0.0.0` | 版本号，纯字符串，不参与比较 |
| `api` | int | 否 | `0` | 协议版本。大于 `1` 时插件被跳过 |
| `author` | string | 否 | `""` | 作者。空串表示未声明 |
| `description` | string | 否 | `""` | 一句话说明。长文放入 `README.md` |
| `commands` | array | 是 | 无 | 指令数组，缺失则解析失败；解析后为空同样失败 |
| `config` | array | 否 | `[]` | 配置字段声明，详情页据此生成表单 |
| `license` | string | 否 | `""` | 许可证标识。空串表示未声明 |
| `homepage` | string | 否 | `""` | 主页或仓库地址。空串表示未声明 |
| `permissions` | array | 否 | `[]` | 权限标签声明，详见第 6 节 |
| `runtime` | string | 否 | `android_sh` | 执行环境，详见第 7 节 |
| `releaseDate` | string | 否 | `""` | 作者声明的发布日期。空串表示未提供。`manifest.json`（v2）同样支持这个键，语义一致 |
| `updatedDate` | string | 否 | `""` | 作者声明的更新日期。空串表示未提供。`manifest.json`（v2）同样支持这个键，语义一致 |

补充说明。

- `api` 的默认值为 `0`。`0` 与 `1` 都通过版本检查，因此旧清单不写这一栏也能加载。写 `2` 及以上会被跳过，日志记录「要求协议 v2，当前 v1」。
- `releaseDate` 与 `updatedDate` 只做字符串透传，程序不解析日期格式，也不参与任何比较或排序。建议使用 `YYYY-MM-DD`。
- 清单里不存放配置值。配置值由用户在本机填写，存于应用私有存储，运行时以环境变量注入脚本。
- 程序另外维护两个不来自 JSON 的字段：`dir`（插件目录，运行时填充）与 `installedAt`（取 `plugin.json` 的最后修改时间，取自文件系统元数据）。二者不可在清单中声明。

实现位置：`plugin/PluginManifest.kt`（`PluginManifest` 数据类第 8 至 25 行、`parse` 第 29 至 106 行、`CURRENT_API = 1` 第 27 行）。

v2 清单的差异：v2 使用 `manifest.json`；在上表字段之外多出 `ai_tools` 与 `ui_actions`，`api` 当前为 `2`；`releaseDate` 与 `updatedDate` 同名同义。

---

## 4. commands 数组字段

`commands` 的每个元素描述一条斜杠指令。

| 字段 | 类型 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- | --- |
| `command` | string | 是 | 无 | 指令名。`trim()` 后去掉前导 `/`，再转小写；为空则跳过该元素 |
| `description` | string | 否 | `""` | 说明文字，显示在帮助列表 |
| `usage` | string | 否 | `/<原始指令名>` | 用法示例，显示在帮助列表 |
| `entry` | string | 否 | `main.sh` | 入口脚本，相对插件目录 |
| `timeout` | int | 否 | `15` | 超时秒数，解析时钳制到 `1..120` |
| `scope` | array 或 string | 否 | `["c2c"]` | 允许触发的场景，取值 `c2c`、`group` |
| `confirm` | bool | 否 | `false` | 是否要求二次确认 |

各字段的判定细节。

**command**：清单里可以写成 `hello` 或 `/hello`，两者等价。最终存的是小写形式，因此 `command` 与 `Command` 视为同一条指令。

**usage**：默认值使用的是去掉前导斜杠、但保留原大小写的名字。它只用于展示，不参与匹配。

**timeout**：解析阶段即钳制，存储值本身已落在 `1..120`。执行层另有相同的边界常量，两处一致。超时到达时进程被强制终止，已有输出仍然返回。

**scope**：两种写法都接受。

- 数组：`["c2c", "group"]`。元素转小写，非空元素才保留；全部为空时按默认处理。
- 字符串：`both` 展开为 `c2c` 与 `group`；`group` 只允许群聊；`c2c` 只允许私聊；其他取值按 `c2c` 处理。

默认只开放私聊。群聊场景的破坏面更大，需要作者显式声明。指令在未声明的场景被触发时，回复「指令不允许在此场景中使用」并计入审计。

**confirm**：置为 `true` 时，命中指令后回复「需要确认后执行」，本次不执行脚本。该确认流程目前未接通，`confirm: true` 的实际效果是禁用该指令。

**空指令列表**：`commands` 解析后为空的清单返回失败。v1 的指令索引按指令名建立，零指令的清单只会产生「已安装但列表为空」的条目。纯 AI 工具包应使用 `manifest.json` 描述。

实现位置：`plugin/PluginManifest.kt`（`PluginCommand` 第 143 至 153 行、`parse` 指令循环第 34 至 51 行、`parseScope` 第 124 至 140 行）、`pkg/PackageSpec.kt`（`PackageCommand` 第 158 至 185 行，`MIN_TIMEOUT_SEC = 1`、`MAX_TIMEOUT_SEC = 120`、`DEFAULT_TIMEOUT_SEC = 15`）。

---

## 5. config 数组字段

`config` 的每个元素声明一个配置项。详情页据此渲染表单，用户填写的值保存于本机，运行时以 `BF_CFG_<name>` 注入脚本。

| 字段 | 类型 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- | --- |
| `name` | string | 是 | 无 | 环境变量名后缀。必须匹配 `[A-Za-z0-9_]+`，不匹配则整项被跳过 |
| `label` | string | 否 | `name` 的值 | 表单标签 |
| `type` | string | 否 | `text` | 控件类型，见下表 |
| `default` | string | 否 | `""` | 默认值，同时作为输入框占位提示 |
| `required` | bool | 否 | `false` | 是否必填，仅在表单上标记 |
| `hint` | string | 否 | `""` | 输入框下方的说明文字 |
| `options` | array | 否 | `[]` | `select` 的候选值。空字符串元素被丢弃 |

`type` 的取值与渲染行为。

| 取值 | 控件 | 说明 |
| --- | --- | --- |
| `text` | 单行输入框 | 默认值 |
| `number` | 单行输入框，数字键盘 | 不校验数值范围 |
| `boolean` | 开关 | 勾选写入 `true`，取消写入 `false` |
| `select` | 下拉选择 | `options` 为空时退化为输入框 |

`name` 的字符限制对应环境变量规则：值最终要拼成 `BF_CFG_<name>`，只有在 `[A-Za-z0-9_]` 范围内才能被脚本可靠读取。含中文、空格、等号的 `name` 会在解析阶段被丢弃，不产生任何提示性错误——表单里不会出现这一项。

配置值不写入清单。清单随包分发，把 Token 写进清单等于公开发布。

实现位置：`plugin/PluginManifest.kt`（`PluginConfigField` 第 163 至 178 行、`parse` 配置循环第 52 至 79 行）、`pkg/PackageSpec.kt`（`isValidConfigKey` 第 364 至 372 行）、`ui/screens/ExtensionDetailScreen.kt`（第 1221 至 1270 行，`TYPE_BOOLEAN`、`TYPE_SELECT` 分支）、`plugin/PluginRunner.kt`（`envPairs` 第 297 至 324 行，`BF_CFG_` 注入）。

---

## 6. permissions 数组

`permissions` 是作者对「这个包会做什么」的自述。它用于详情页展示与导入确认，不构成运行时的强制拦截。真正的执行控制由工具权限档位与插件白名单负责。

两种写法等价，可混用：

```json
"permissions": ["network", "storage_write"]
```

```json
"permissions": [
  { "tag": "network", "reason": "调用第三方天气接口" }
]
```

对象写法只取 `tag`。v1 清单不保存 `reason`。

可识别的标签与风险档：

| 标签 | 风险 | 含义 |
| --- | --- | --- |
| `network` | 1 | 读写网络 |
| `storage_read` | 1 | 读取存储 |
| `storage_write` | 2 | 写入存储 |
| `shizuku` | 2 | 借用 Shizuku 以 ADB 身份执行 |
| `linux_root_cmd` | 3 | 在容器内执行 root 级命令 |
| `sensitive_data` | 3 | 读取敏感数据 |

风险档取值 `0..3`：`0` 无副作用，`1` 只读外界，`2` 改变设备状态，`3` 可获 root 级能力或读取敏感数据。详情页把 `0..1` 显示为低风险、`2` 为中风险、`3` 为高风险。

无法识别的标签不报错，原样保留并显示为「未知权限」，同时附上原始声明文本。标签匹配前统一做 `trim()` 与小写化，因此 `Network` 与 `network` 等价。

实现位置：`plugin/PluginManifest.kt`（`parsePermissions` 第 108 至 122 行）、`pkg/PackageSpec.kt`（`PermissionTag` 第 121 至 145 行）、`ui/screens/ExtensionDetailScreen.kt`（`PermissionRow` 第 451 至 470 行）。

---

## 7. runtime 字段

`runtime` 决定入口脚本由哪个环境执行。

| 取值 | 含义 |
| --- | --- |
| `android_sh` | 由 `/system/bin/sh` 直接执行，不启动容器。冷启动开销为毫秒级 |
| `proot` | 在 proot 容器内的 Termux 用户空间中执行，可使用 `pkg`、`apt` 安装的工具 |

默认值为 `android_sh`：v1 清单原本没有这一栏，缺失时按旧行为处理。

解析是宽容的，取值先做 `trim()` 与小写化，再匹配：

| 写法 | 结果 |
| --- | --- |
| `proot` | `PROOT` |
| `android_sh`、`android-sh`、`android`、`sh` | `ANDROID_SH` |
| 其他任何值（含拼写错误） | 回落为 `ANDROID_SH` |
拼错不会导致拒包，只会在没有预期容器可用时表现为 `command not found`。声明 `proot` 前应先确认目标设备的容器已初始化；容器不可用时执行失败并返回「容器未就绪」类提示，不会静默退回 `android_sh`。

### 7.1 容器里到底有什么

这是最容易踩的坑：**容器镜像里没有 `python3`**。它自带的是 Termux 基础系统，能直接用的只有：

| 一定有 | 说明 |
| --- | --- |
| `sh`、`bash` | 容器内解释器 |
| `awk`（含 `gawk`）、`sed`、`grep`、`tr`、`cut`、`sort`、`uniq`、`wc`、`head`、`tail`、`find`、`stat`、`date` | 常规 POSIX 工具 |
| `pkg`、`apt`、`apt-get`、`dpkg` | 可以自行安装软件包 |
| `curl` | 在 `android_sh` 下用系统的 `/system/bin/curl` |

**没有的**：`python3`、`python`、`node`、`jq`。脚本里写 `python3 xxx.py` 一定以 127 退出。

因此：

- **能用 shell 写就别用 python**。数据处理用 `awk` 完全够用，字符串切分用 `sed`/`tr`。
- 必须依赖 python 时，在入口脚本里显式检查，并给出可执行的指引：

```sh
if ! command -v python3 >/dev/null 2>&1; then
  echo "这个包需要 python3，容器里没有。可以先 pkg install python 装一回。"
  exit 1
fi
```

- 应用在遇到 `python3: not found` 时，会尝试自动执行一次 `pkg install -y python` 再重跑；装不上才会把原因回给用户。

### 7.2 推荐：能用 `android_sh` 就用 `android_sh`

`android_sh` 直接调系统的 `/system/bin/sh`，冷启动是毫秒级，而且一样有 `BF_BRIDGE_SH` 桥接。只有确实需要容器内工具（`pkg` 装的软件、Linux 专属命令）时才声明 `proot`。

判断标准很简单：**脚本里只出现 `sh`、`awk`、`sed`、`tr`、`cut`、`sort`、`grep`、`find`、`stat`、`date`、`curl` 和桥接调用，就该用 `android_sh`。**


`runtime` 对流经 `PluginRunner` 的入口生效，包括 `commands` 与 v2 的 `ui_actions`。v2 的 `ai_tools` 目前固定由 `/system/bin/sh` 执行，不读取该字段。

实现位置：`pkg/PackageSpec.kt`（`Runtime` 第 33 至 69 行、`runtimeWarnings` 第 87 至 95 行）、`plugin/PluginRunner.kt`（`execute` 第 107 至 128 行，分流点在第 122 行）。

---

## 8. 完整示例

以下示例与首次启动时自动生成的 `hello` 示例插件一致，可直接使用。

### 8.1 plugin.json

```json
{
  "id": "com.example.hello",
  "name": "打招呼",
  "version": "1.0.0",
  "api": 1,
  "author": "示例作者",
  "description": "接收一个参数并回复问候",
  "license": "MIT",
  "homepage": "https://example.com/hello",
  "releaseDate": "2026-01-01",
  "updatedDate": "2026-02-01",
  "runtime": "android_sh",
  "permissions": ["storage_read"],
  "commands": [
    {
      "command": "hello",
      "description": "回一句问候",
      "usage": "/hello [名字]",
      "entry": "main.sh",
      "timeout": 10,
      "scope": ["c2c"]
    }
  ],
  "config": [
    {
      "name": "GREETING",
      "label": "问候语前缀",
      "type": "text",
      "default": "您好",
      "required": false,
      "hint": "留空时使用默认值"
    }
  ]
}
```

### 8.2 main.sh

```sh
#!/system/bin/sh
# 参数由应用以 $1、$2 ... 传入，工作目录为插件目录本身。
NAME="${1:-世界}"
PREFIX="${BF_CFG_GREETING:-您好}"
echo "$PREFIX，$NAME"
echo "这条消息由插件 $(basename "$BF_PLUGIN_DIR") 在本机执行。"
```

### 8.3 脚本可用的环境变量

| 变量 | 内容 |
| --- | --- |
| `BF_PLUGIN_DIR` | 插件目录的绝对路径 |
| `BF_PLUGIN_ID` | 清单中的 `id` |
| `BF_ARGS` | 指令参数按空格拼接后的字符串 |
| `BF_CFG_<name>` | `config` 中声明的配置项取值 |
| `BF_PARAM_<name>` | v2 面板动作的表单字段取值 |

指令参数另外以位置参数 `$1`、`$2` 的形式传入，按空白（含全角空格）切分。

其他执行约定：

- 工作目录固定为插件目录，脚本只能以相对路径访问自身资源。
- 标准输入被关闭，脚本不应等待输入。
- 标准输出与标准错误的合并结果作为回复内容，超过 1800 字符时截断并追加「…（已截断）」。
- 退出码非零时，输出前加失败标记，仍照常回复。

实现位置：`plugin/PluginRunner.kt`（`envPairs` 第 297 至 324 行、`MAX_OUTPUT = 1800` 第 39 行）、`plugin/PluginRegistry.kt`（`writeExampleHello` 第 408 至 442 行）。

---

## 9. 打包与安装

### 9.1 封装格式

`.bfpack` 是标准 zip 文件，无额外头部或签名段。选择 zip 而非 tar 的原因是可被系统文件选择器直接识别，且解压无需第三方依赖。

解压后按 `manifest.json`、`plugin.json`、`tool.json` 的顺序查找清单，取第一个存在的文件。三者同时存在时按该顺序取用，其余文件记录一条「同时存在，另一份请删掉」警告。

### 9.2 体积上限

| 常量 | 数值 | 超限提示 |
| --- | --- | --- |
| 单文件 | 32 MB（33554432 字节） | 包内单个文件超过 32MB：\<条目名\> |
| 解压后总量 | 256 MB（268435456 字节） | 解压后总体积超过 256MB |

限制在写入过程中逐块校验，超限即中断解压。目的为阻断 zip bomb。目录型条目不产生写入，不计入这两个上限。

### 9.3 路径安全

每个 zip 条目名先经名称校验，任一条不满足即拒绝整包：

- 空名称；
- 以 `/` 或 `\` 开头；
- 第二个字符为 `:`（盘符写法）；
- 归一化 `\` 为 `/` 后，任一段等于 `..`。

通过名称校验后还有一次实际路径校验：解析符号链接与 `..` 之后的绝对路径必须仍位于暂存目录内，否则拒绝。

`__MACOSX/` 开头的条目与以 `.DS_Store` 结尾的条目被静默跳过，不计入统计。

### 9.4 包 id 规则

`id` 会被拼接成目录路径，因此校验在落盘与卸载两处各做一次。判定条件与提示：

| 条件 | 提示 |
| --- | --- |
| 空白 | 包 id 不能为空 |
| 首尾含空白 | 包 id 首尾不能有空白字符 |
| 含 `/` | 包 id 不能包含斜杠，否则会被拼成越界路径 |
| 含 `\` | 包 id 不能包含反斜杠 |
| 含 `..` | 包 id 不能包含两个连续的点 |
| 以 `.` 开头 | 包 id 不能以点开头，会与隐藏目录混淆 |

以上为全部判定条件，代码不含字符白名单，因此中间含空格的 `id` 可以通过校验。

### 9.5 协议版本

安装器允许的最高协议版本为 `2`，与统一包规范一致。

| 清单中的 `api` | 结果 |
| --- | --- |
| `2` | 正常安装（`manifest.json` 路径） |
| `1` | 正常安装（`plugin.json` / `tool.json` 兼容路径），附带「建议迁移到 manifest.json」的警告 |
| 大于 `2` | 拒绝，提示更新 BotForge |

### 9.6 安装流程

分两步，均以目标目录下的 `.staging_<时间戳>` 为暂存区。

1. **预览**：解压到暂存区，解析清单，返回包名、版本、协议、作者、说明、指令名、AI 工具名、面板动作 id、权限、运行环境、解压体积、文件数，以及警告列表。最后清空暂存区。
2. **提交**：重新解压一次，确认清单中的 `id` 与预览阶段一致（防止确认内容与实际安装内容不同），再落盘。

落盘时若目标目录已存在，先改名为 `.backup_<id>`，再把暂存区改名为正式目录；成功后删除备份，失败则回滚并返回「写入失败，已回滚到原版本」。

### 9.7 预览阶段的警告

警告不影响安装，只用于提示。

| 场景 | 文本 |
| --- | --- |
| 已存在同 `id` 的包 | 已存在同 id 的包（\<id\>），继续安装会覆盖它 |
| 指令入口缺失 | 指令 /\<名\> 声明的入口 \<文件\> 不在包里，运行时会失败 |
| AI 工具入口缺失 | AI 工具 \<名\> 声明的入口 \<文件\> 不在包里，运行时会失败 |
| 面板动作入口缺失 | 面板动作 \<id\> 声明的入口 \<文件\> 不在包里，运行时会失败 |

实现位置：`plugin/BfpackImporter.kt`（`MAX_API` 第 81 行、`MAX_TOTAL_BYTES` 第 84 行、`MAX_FILE_BYTES` 第 87 行、`preview` 第 144 行起、`commit` 第 226 行起、`uninstall` 第 292 行起、`isSafeEntryName` 第 431 至 437 行）、`pkg/PackageSpec.kt`（`packageIdProblem` 第 462 至 470 行、`CURRENT_API = 2` 第 439 行）、`pkg/PackageManifestReader.kt`（清单查找顺序第 96 至 112 行）。

---

## 10. 详情页展示项

扩展详情页读取清单后按下表展示。空值有固定文案，不使用推测值。

| 顺序 | 展示项 | 数据来源 | 空值文案 |
| --- | --- | --- | --- |
| 1 | 标识 | `id` | — |
| 2 | 版本 | `version` | — |
| 3 | 协议 | `api`，前缀 `v` | — |
| 4 | 发布日期 | `releaseDate` | 未提供 |
| 5 | 更新日期 | `updatedDate` | 未提供 |
| 6 | 安装时间 | `installedAt`（`plugin.json` 最后修改时间） | 未提供 |
| 7 | 作者 | `author` | （未填写） |
| 8 | 许可证 | `license` | 未声明 |
| 9 | 主页 | `homepage` | 未声明 |
| 10 | 说明 | `description` | （未填写） |
| 11 | 目录 | 插件目录绝对路径 | — |

其余区块：权限声明（含风险档）、README 说明、配置项表单、指令清单（入口与超时）、面板动作、试运行、卸载。没有任何指令时才显示「试运行」区块说明的占位文本。

许可证、主页在清单缺失时显示「未声明」，不填入任何默认许可证：猜错等于给出错误的法律信息。

实现位置：`ui/screens/ExtensionDetailScreen.kt`（`BasicInfoCard` 第 323 至 360 行）、`ui/text/Txt.kt`（`EXT_DETAIL_LABEL_RELEASE_DATE` 第 1645 行、`EXT_DETAIL_LABEL_UPDATED_DATE` 第 1646 行、`EXT_DETAIL_LABEL_INSTALLED_AT` 第 1647 行、`EXT_DETAIL_DATE_UNKNOWN` 第 1651 行）。

---

## 11. 工具包

工具包与插件是两套独立体系，服务于不同入口。

| 维度 | 插件 | 工具包 |
| --- | --- | --- |
| 触发者 | 用户在 QQ 中发送指令 | 模型在工具调用循环中选择 |
| 声明位置 | `plugin.json` 的 `commands` | `ToolPackage` 对象或其清单 |
| 权限模型 | 插件白名单 + 角色 + `scope` | `ToolPermission` 三档 |
| 执行入口 | `PluginRunner` | `ToolExecutor` |

同一份 `manifest.json` 同时声明 `commands` 与 `ai_tools` 时，两部分分别进入各自的链路。

### 11.1 包结构

一个工具包由以下字段构成。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | string | 包标识，注册表的键 |
| `displayName` | string | 设置页显示名 |
| `description` | string | 用途说明 |
| `defs` | `List<ToolDef>` | 包内工具声明 |
| `builtin` | bool | 是否为内置包，默认 `true` |
| `category` | string | 分组标签，默认空串 |

`ToolDef` 描述单个工具。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `tool` | `Tool` | 工具实现，含名称、描述、参数 schema、执行逻辑 |
| `permission` | `ToolPermission` | 默认权限档，默认 `ALLOW` |
| `note` | string | 给用户看的说明，解释该开关值得关注的原因 |

### 11.2 权限三档

| 档位 | 对模型可见 | 执行行为 |
| --- | --- | --- |
| `ALLOW` | 是 | 直接执行 |
| `ASK` | 是 | 挂起当前轮次并生成 6 位确认码，有效期 60 秒。确认后同一轮原地执行，拒绝或超时以「未执行」收尾 |
| `DENY` | 否 | 不进入 schema，模型不知道该工具存在 |

`ASK` 仍把工具放进 schema，原因是后台进程没有可点的确认框：只有让模型先发起一次调用，确认码才可能传递到用户手中。用户通过 QQ 指令 `/确认 <码>` 放行一次，或 `/拒绝 <码>` 撤销。确认码按会话记账，跨会话提交无效。

生效权限取「用户覆盖优先，否则取包声明」。用户可在设置页对单个工具改档，覆盖值存于本机。

`core` 包属于恒启用集合，关闭请求被忽略。

### 11.3 内置包清单

| 包 id | 显示名 | 分组 | 工具 | 默认档 |
| --- | --- | --- | --- | --- |
| `core` | 核心 | 基础 | `run_command` | `ALLOW` |
| | | | `read_file` | `ALLOW` |
| | | | `write_file` | `ALLOW` |
| | | | `diagnose_terminal` | `ALLOW` |
| | | | `send_to_user` | `ALLOW` |
| `system` | 系统控制 | 高级 | `system_command` | `ASK` |
| `plugin` | 插件 | 扩展 | `list_plugins` | `ALLOW` |
| | | | `run_plugin` | `ASK` |

`core` 恒启用。`system` 与 `plugin` 默认启用，可整包关闭；两者的高危工具默认 `ASK`。

### 11.4 新增内置包

三步。

1. 在实现文件内编写 `ToolPackage` 实例，填入 `id`、`displayName`、`description`、`category` 与 `defs`。
2. 在 `BuiltinPackages` 中增加一个返回该实例的函数，命名沿用 `xxxPackage()`。
3. 把该函数调用加入 `BuiltinPackages.all()` 的列表。

`BuiltinTools.ensureRegistered()` 在首次调用时把 `all()` 装入注册表，并记录可用包数与工具数。

实现位置：`ai/tool/ToolPackage.kt`（`ToolPermission` 第 36 至 47 行、`ToolDef` 第 54 至 58 行、`ToolPackage` 第 66 至 73 行、`PackageRegistry` 第 86 至 167 行、`ALWAYS_ON` 第 91 行）、`ai/tool/BuiltinPackages.kt`（第 22 至 119 行）、`ai/tool/BuiltinTools.kt`（`ensureRegistered` 第 46 至 54 行）、`ai/tool/AskGate.kt`（`TTL_MS = 60_000` 第 59 行、6 位码第 61 行）。

---

## 12. 风格与许可

**清单与文档的分工**：`plugin.json` 的 `description` 保持一句话，用于列表与搜索结果。安装说明、参数解释、变更记录放入 `README.md`。

**`license` 字段**：填写 SPDX 标识符，如 `MIT`、`Apache-2.0`。未确定许可证时留空或省略该字段，详情页显示「未声明」。不要填写猜测值。

**`author` 字段**：填写可追溯的署名。留空时详情页显示「（未填写）」，不代填应用名。

**日期字段**：`releaseDate` 为首个发布版本日期，`updatedDate` 为当前版本发布日期，均使用 `YYYY-MM-DD`。两者只做展示。

**权限自述**：声明了 `permissions` 的包，其脚本行为应与声明一致。声明是给使用者的判断依据，与实际行为不符会使该字段失去作用。

**脚本**：使用 LF 换行。首行写 shebang `#!/system/bin/sh`。不依赖 `bash` 专有语法时保持 POSIX `sh` 兼容，因为 `android_sh` 环境下解释器为系统的 `sh`。

---

## 13. 已知落差

以下现象在当前实现中真实存在，编写插件时应主动规避。

| 现象 | 说明 |
| --- | --- |
| `plugin.json` 的 `api` 只能写 `1` | 安装器按统一规范的 `2` 判上限，而 v1 加载路径按 `1` 判上限。写 `2` 会导致能导入但不加载 |
| `confirm: true` 不执行脚本 | 二次确认流程未接通，命中的指令只回复提示 |
| `config[].required` 不做校验 | 仅用于在表单上标记必填，不阻止保存空值 |
| v2 `ai_tools` 不读 `runtime` | 只有 `ai_tools` 的包即使声明 `proot`，仍由 `/system/bin/sh` 执行 |
| 目录型 zip 条目不计数 | 不计入单文件与总量上限 |
| 中间含空格的 `id` 可通过校验 | 校验只覆盖六个条件，无字符白名单 |

实现位置与证据：`docs/KNOWN_RISKS.md` R1、R2、R9、R10；`plugin/CommandDispatcher.kt`（`confirm` 分支）；`pkg/PackageSpec.kt`（`WARNING_PROOT_NO_COMMANDS` 第 49 至 51 行）。
## 14. 宿主能力桥接

脚本运行时可以回调宿主执行受限操作，包括群成员管理、入群审批、消息撤回和卡片发送。这些能力不把 access token 交给脚本，也不暴露任何 Kotlin 对象；脚本只能通过受控队列提交请求，由宿主进程代发 HTTP 调用。

### 14.1 注入的变量

只有通过机器人事件触发的执行（QQ 指令、卡片按钮点击）才会建立桥接。从 App 面板试跑、AI 工具调用不建立桥接，此时 `BF_BRIDGE_DIR` 不存在。

| 变量 | 含义 |
| --- | --- |
| `BF_BRIDGE_DIR` | 桥接目录绝对路径，请求与响应文件都在这里 |
| `BF_BRIDGE_SH` | 辅助函数库路径，`source` 它之后可用 `bf_call` |

### 14.2 调用方式

```sh
. "$BF_BRIDGE_SH"
bf_call bot.info '{}'
bf_call group.mute '{"members":"A1B2","seconds":600}'
```

`bf_call` 同步阻塞至多约 20 秒，把宿主返回的 JSON 打到标准输出。返回结构固定为：

```json
{"ok": true, "data": {"appId": "...", "name": "..."}}
{"ok": false, "error": "原因"}
```

`data` 是接口原始返回，能解析为对象时直接内联，否则为字符串。失败时 `error` 为可直接展示的中文原因，包括成员数超限、接口未开通、缺少上下文等。

取字段时注意两点，`botforge-device` 早期版本就在这里踩过：

- 业务字段在 `data` 里面，不是顶层。`{"ok":true,"data":{"model":"..."}}` 直接 grep `"model"` 能命中，但 `"ok"` 也在顶层，两者层级不同，混着取会互相干扰。
- `ok` 是布尔值，不是字符串。用 `sed 's/.*"ok":\s*"\([^"]*\)".*/\1/'` 这类只认引号的写法会取空，应单独按 `true`/`false` 匹配。

一个够用的取值写法：

```sh
RAW=$(bf_call device.info '{}')
DATA=$(printf '%s' "$RAW" | sed 's/^.*"data"[[:space:]]*:[[:space:]]*//')
ok()  { printf '%s' "$RAW"  | sed -n 's/.*"ok"[[:space:]]*:[[:space:]]*\(true\|false\).*/\1/p' | head -1; }
str() { printf '%s' "$DATA" | sed -n 's/.*"'"$1"'"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1; }
num() { printf '%s' "$DATA" | sed -n 's/.*"'"$1"'"[[:space:]]*:[[:space:]]*\(-\{0,1\}[0-9][0-9]*\).*/\1/p' | head -1; }
```

### 14.3 能力清单

| action | 参数 | 说明 |
| --- | --- | --- |
| `bot.info` | 无 | 返回当前机器人 appId、名称、场景、会话 openid、消息 id、触发文本与可用能力列表 |
| `reply.text` | `text` | 在当前会话回一条纯文本，自动续用触发消息 |
| `reply.card` | `markdown`、`plain`、`keyboard` | 发送 markdown 卡片；`markdown` 为空时退化为纯文本；`keyboard` 为按钮结构 |
| `group.kick` | `members` | 移出群成员，逗号分隔，单次 1 至 20 人 |
| `group.mute` | `members`、`seconds` | 禁言，单次 1 至 10 人，`seconds` 取值 1 至 2592000，默认 600 |
| `group.unmute` | `members` | 解除禁言，单次 1 至 10 人 |
| `group.recall` | `message_id` | 撤回群消息，省略时撤回触发消息。QQ 限 2 分钟内且需管理员 |
| `group.join_list` | `cursor`、`limit` | 拉取待审批入群申请，`limit` 最大 100，默认 20 |
| `group.join_review` | `member_openid`、`join_request_id`、`op`、`reject_reason` | 审批入群申请，`op` 取 `approve` 或 `decline` |

`group.*` 系列只在群聊场景可用，且要求机器人是该群管理员并已在开放平台开通对应接口；接口未开通时 `error` 会带回 QQ 返回的状态码与原因。

### 14.4 卡片按钮回调

`reply.card` 的 `keyboard` 使用 QQ 内联键盘结构，按钮 `action.type` 取 `2` 时点击结果以用户消息形式回传。宿主同时处理 `INTERACTION_CREATE` 事件：收到按钮交互后先 ACK，再把 `button_data` 当作一条普通指令交给同一套指令分发，因此插件可以给卡片按钮配自己的子指令完成审批动作。

按钮数据结构：

```json
{"content":{"rows":[{"buttons":[{"id":"approve","render_data":{"label":"同意","visited_label":"已同意","style":1},"action":{"type":2,"permission":{"type":2},"data":"/审批同意 12345","enter":true,"unsupport_tips":"请直接回复 /审批同意 12345"}}]}]}}
```

实现位置：`plugin/PluginBridge.kt`（能力表与调度）、`app/src/main/assets/plugin_bridge.sh`（`bf_call`）、`plugin/PluginRunner.kt`（会话级启停）、`qq/QqApi.kt`（接口封装）、`qq/BotClient.kt`（`onInteractionCreate`）、`qq/CommandDispatcher.kt`（上下文注入）。