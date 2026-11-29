package com.ajx.botforge.ui.text

/**
 * 全站界面文案。
 *
 * ## 为什么集中管理
 *
 * 1. 文案散落在 20 个文件里时，改一次措辞要全项目搜，必然漏；
 * 2. 集中后可以一次性校验用词一致性（同一概念不能有三种说法）；
 * 3. 将来做多语言只需换一个实现，页面代码不动。
 *
 * ## 写作规范（强制）
 *
 * 界面文案一律为**系统描述式**，不使用以下成分：
 *  - 语气词：啦、哦、呢、吧、呀、啊
 *  - 感叹号：！
 *  - 表情符号：✅ ❌ ⛔ 🎉 等
 *  - 劝诱表述："快来"、"试试看"、"你一定会"
 *  - 拟人表述："我"、"你"（除非确指用户操作）、"主人"在非权限语境下
 *  - 主观评价："很棒"、"非常简单"、"最强大"
 *
 * 统一采用：
 *  - 陈述句，主语为系统或对象本身（例："服务未运行"而非"服务没跑起来哦"）
 *  - 操作指引用动宾结构（例："点击生成验证码"）
 *  - 状态用「对象 + 状态」二元结构（例："机器人 3 个在线"）
 *  - 数量与单位之间留空格（例："3 个"、"2 分钟前"）
 *  - 冒号统一全角「：」，括号统一全角「（）」
 */
object Txt {

    // ---------------------------------------------------------------- 通用
    const val OK = "确定"
    const val CANCEL = "取消"
    const val SAVE = "保存"
    const val DELETE = "删除"
    const val EDIT = "编辑"
    const val ADD = "添加"
    const val CLOSE = "关闭"
    const val RETRY = "重试"
    const val REFRESH = "刷新"
    const val MORE = "更多"
    const val NONE = "无"
    const val UNKNOWN = "未知"
    const val ENABLED = "已启用"
    const val DISABLED = "已停用"
    const val LOADING = "加载中"
    const val EMPTY = "暂无数据"

    // ---------------------------------------------------------------- 顶栏标题
    const val TITLE_DASHBOARD = "BotForge"
    const val TITLE_BOTS = "机器人"
    const val TITLE_CAPABILITIES = "能力中心"
    const val TITLE_LOGS = "日志"
    const val TITLE_SETTINGS = "设置"
    const val TITLE_PERSONAS = "人设"
    const val TITLE_MODELS = "模型"
    const val TITLE_PLUGINS = "插件"
    const val TITLE_GROUPS = "群管理"
    const val TITLE_PERMISSIONS = "权限中心"
    const val TITLE_TOOLS = "工具集"
    const val TITLE_TERMINAL = "终端"
    const val TITLE_AUDIT = "审计日志"
    const val TITLE_MEMORY = "记忆管理"
    const val TITLE_TESTCHAT = "模型测试"
    const val TITLE_ABOUT = "关于"

    // ---------------------------------------------------------------- 首页
    const val DASH_SUBTITLE = "服务状态与配置概览"
    const val DASH_SERVICE_STOPPED = "服务未运行"
    const val DASH_SERVICE_STOPPED_HINT = "点击下方按钮启动服务"
    const val DASH_NO_BOT = "服务运行中，未配置机器人"
    const val DASH_CONNECTING = "%d 个机器人连接中"
    const val DASH_ALL_ONLINE = "%d 个机器人在线"
    const val DASH_PARTIAL = "%d/%d 在线，%d 个未连接"
    const val DASH_METRIC_UPTIME = "运行时长"
    const val DASH_METRIC_LAST_EVENT = "最近事件"
    const val DASH_METRIC_RECONNECT = "重连次数"
    const val DASH_ACTION_START = "启动服务"
    const val DASH_ACTION_STOP = "停止服务"
    const val DASH_SECTION_BOTS = "机器人"
    const val DASH_SECTION_EVENTS = "最近事件"
    const val DASH_SECTION_MORE = "功能入口"
    const val DASH_NO_EVENT = "无事件记录。服务运行后此处显示最新日志。"
    const val DASH_EMPTY_BOT_TITLE = "未配置机器人"
    const val DASH_EMPTY_BOT_DESC = "需在 QQ 开放平台创建应用并获取 AppID 与 AppSecret"
    const val DASH_EMPTY_BOT_ACTION = "添加机器人"
    const val DASH_EMPTY_BOT_PERM = "检查权限"

    // ---------------------------------------------------------------- 首次引导
    const val ONBOARD_TITLE = "初始配置"
    const val ONBOARD_DESC = "本应用通过 QQ 官方开放接口收发消息，并调用用户自行配置的模型接口生成回复。完成以下三项配置后服务可用。"
    const val ONBOARD_STEP1_TITLE = "配置机器人"
    const val ONBOARD_STEP1_DESC = "在 QQ 开放平台创建机器人应用，获取 AppID 与 AppSecret 后填入。"
    const val ONBOARD_STEP1_ACTION = "配置机器人"
    const val ONBOARD_STEP2_TITLE = "配置模型"
    const val ONBOARD_STEP2_DESC = "填写 OpenAI 兼容接口地址与密钥。未配置模型时仅内置指令可用，无法生成回复。"
    const val ONBOARD_STEP2_ACTION = "配置模型"
    const val ONBOARD_STEP3_TITLE = "授予运行权限"
    const val ONBOARD_STEP3_DESC = "通知权限、电池优化白名单、后台运行权限。缺失任一项会导致服务被系统终止。"
    const val ONBOARD_STEP3_ACTION = "检查权限"
    const val ONBOARD_SKIP = "跳过，进入首页"

    // ---------------------------------------------------------------- 授权
    const val AUTH_OWNER_BOUND = "主人已绑定"
    const val AUTH_OWNER_NONE = "未绑定主人"
    const val AUTH_OWNER_NONE_HINT = "点击生成验证码完成绑定"
    const val AUTH_OWNER_SUMMARY = "%s · 管理员 %d 人"
    const val AUTH_ROLE_OWNER = "主人"
    const val AUTH_ROLE_ADMIN = "管理员"
    const val AUTH_ROLE_USER = "普通用户"
    const val AUTH_SCOPE_GLOBAL = "全局"
    const val AUTH_SCOPE_GROUP = "限群"

    // ---------------------------------------------------------------- 权限页
    const val PERM_SUB_OWNER = "主人与管理员"
    /** 验证码区标题 */
    const val PERM_CODE_TITLE = "绑定验证码"
    /** 未生成验证码时的说明 */
    const val PERM_CODE_EMPTY = "未生成验证码。生成后在手机 QQ 里私聊机器人发送该码即可完成绑定。"
    /** 生成按钮 */
    const val PERM_CODE_GENERATE = "生成验证码"
    /** 重新生成按钮 */
    const val PERM_CODE_REGENERATE = "重新生成"
    /** 有效期说明，参数为剩余秒数 */
    fun PERM_CODE_REMAIN(seconds: Long): String = "剩余有效期 $seconds 秒"
    /** 验证码过期 */
    const val PERM_CODE_EXPIRED = "验证码已过期，请重新生成"
    /** 使用方法 */
    const val PERM_CODE_USAGE = "在手机 QQ 里私聊机器人，直接发送这 8 位验证码。验证码一次性使用，绑定成功后立即失效。"
    const val PERM_CODE_COPY = "复制命令（/绑定主人 验证码）"
    /** 管理员区标题 */
    const val PERM_ADMIN_TITLE = "管理员"
    /** 管理员为空 */
    const val PERM_ADMIN_EMPTY = "还没有管理员。可在 QQ 里用指令授予，也可在此移除已有管理员。"
    /** 移除按钮 */
    const val PERM_ADMIN_REMOVE = "移除"
    /** 解除绑定按钮 */
    const val PERM_UNBIND = "解除主人绑定"
    /** 解除绑定确认标题 */
    const val PERM_UNBIND_TITLE = "确认解除主人绑定"
    /** 解除绑定确认正文 */
    const val PERM_UNBIND_BODY = "解除后，原主人将失去全部管理权限，需要重新生成验证码才能再次绑定。"
    /** 确认 */
    const val PERM_CONFIRM = "确认解除"
    /** 取消 */
    const val PERM_CANCEL = "取消"
    /** 未绑定主人时无解除按钮的含义说明 */
    const val PERM_UNBIND_UNAVAILABLE = "当前未绑定主人，无需解除。"
    /** 权限说明 */
    const val PERM_NOTE_TITLE = "权限说明"
    const val PERM_NOTE_BODY = "主人拥有全部权限；管理员可执行管理类指令，但不能转移主人身份。权限校验在机器人侧进行，此处界面仅用于查看与撤销。"

    // ---------------------------------------------------------------- 机器人
    const val BOT_STATE_ONLINE = "在线"
    const val BOT_STATE_CONNECTING = "连接中"
    const val BOT_STATE_AUTHENTICATING = "鉴权中"
    const val BOT_STATE_RECONNECTING = "重连中"
    const val BOT_STATE_STOPPED = "已停止"
    const val BOT_STATE_ERROR = "异常"
    const val BOT_LABEL_HEARTBEAT = "心跳"
    const val BOT_LABEL_UPTIME = "在线"
    const val BOT_LABEL_RECONNECT = "重连"

    // ---------------------------------------------------------------- 功能入口
    const val LINK_PERSONA = "人设"
    const val LINK_PERSONA_DESC = "提示词、称呼、记忆深度、生成参数"
    const val LINK_MODEL = "模型"
    const val LINK_MODEL_DESC = "接口地址、密钥、连通性测试"
    const val LINK_PLUGIN = "插件"
    const val LINK_PLUGIN_DESC = "导入导出、指令白名单"
    const val LINK_CAPABILITY = "能力中心"
    const val LINK_CAPABILITY_DESC = "联网搜索、工具调用、记忆"
    const val LINK_TOOLS = "工具集"
    const val LINK_TOOLS_DESC = "本地工具包与命令行环境"
    const val LINK_TERMINAL = "终端"
    const val LINK_TERMINAL_DESC = "内置 Linux 环境"
    const val LINK_PERMISSION = "权限中心"
    const val LINK_PERMISSION_DESC = "系统权限、主人绑定、管理员"
    /** 首页快捷入口：关于 */
    const val LINK_ABOUT = "关于"
    const val LINK_ABOUT_DESC = "版本信息、开源许可与第三方组件"
    /** 首页快捷入口：权限 */
    const val LINK_PERMISSIONS = "权限"
    const val LINK_PERMISSIONS_DESC = "主人绑定与管理员管理"
    const val LINK_SETTINGS = "设置"
    const val LINK_SETTINGS_DESC = "主题、保活、日志、关于"

    // ---------------------------------------------------------------- 提示
    const val HINT_REQUIRED = "必填"
    const val HINT_OPTIONAL = "选填"
    const val HINT_NO_PERMISSION = "当前账号无此权限"
    const val HINT_NEED_OWNER = "需要主人权限"
    const val HINT_FEATURE_UNAVAILABLE = "功能未启用"
    const val HINT_COPY_SUCCESS = "已复制到剪贴板"
    const val HINT_SAVE_SUCCESS = "已保存"
        const val HINT_DELETE_SUCCESS = "已删除"

    // ---------------------------------------------------------------- 错误
    const val ERR_GENERIC = "操作失败"
    const val ERR_NETWORK = "网络请求失败"
    const val ERR_EMPTY_INPUT = "输入不能为空"
    const val ERR_INVALID_FORMAT = "格式不正确"
    // ---------------------------------------------------------------- 关于页
    const val ABOUT_TAGLINE = "QQ 开放平台机器人 · 本地运行实例"
    const val ABOUT_VERSION_FMT = "版本 %s（%d）"
    const val ABOUT_INTRO = "通过 QQ 官方开放接口收发消息，调用本机配置的模型接口生成回复。" +
            "不依赖第三方协议实现，不读取用户 QQ 账号数据，配置与消息记录均保存在本机。"
    const val ABOUT_PRIVACY_TITLE = "隐私与数据"
    const val ABOUT_CRED_STORE = "凭据存储"
    const val ABOUT_CRED_STORE_V = "AppSecret 与 API Key 加密后存于本机"
    const val ABOUT_CHAT = "消息记录"
    const val ABOUT_CHAT_V = "仅存本机数据库"
    const val ABOUT_EGRESS = "网络出站"
    const val ABOUT_EGRESS_V = "仅访问 QQ 开放平台接口与已配置的模型接口"
    const val ABOUT_EXPORT = "数据导出"
    const val ABOUT_EXPORT_V = "设置页可导出全部配置与日志"
    const val ABOUT_LIMIT_TITLE = "安全边界"
    const val ABOUT_LIMIT_BODY = "本机存储在未获得 root 权限的设备上受系统沙箱保护。" +
            "已取得 root 权限的设备上，第三方程序可主动提取应用私有目录，本应用不对该情形提供防护。"
    const val ABOUT_HELP_TITLE = "帮助与反馈"
    const val ABOUT_HELP_OFFICIAL = "QQ 开放平台文档"
    const val ABOUT_HELP_REPO = "代码仓库"
    const val ABOUT_HELP_ISSUE = "问题反馈"
    
    /** 官方交流群。关于页与 README 共用同一份群号，改这里即可。 */
    const val ABOUT_QQ_GROUP = "1012917975"

    const val ABOUT_OSS_TITLE = "开源组件"
    const val ABOUT_ENV_TITLE = "运行环境"
    const val ABOUT_ENV_MODEL = "设备型号"
    const val ABOUT_ENV_ANDROID = "系统版本"
    const val ABOUT_ENV_ABI = "指令集"
    const val ABOUT_LEGAL_TITLE = "法律声明"
    const val ABOUT_LEGAL_BODY = "本应用为独立开发的开源软件，与腾讯公司无隶属关系，不代表 QQ 官方立场。" +
            "接入 QQ 开放平台时须遵守《QQ 机器人运营规范》及所在地法律法规。" +
            "因使用方式不当产生的账号风险由使用者自行承担。"
    const val ABOUT_FOOTER = "Kotlin · Jetpack Compose"

    // ---------------------------------------------------------------- 插件页
    const val PLUGIN_LOADED_FMT = "%d 个已加载"
    const val PLUGIN_EMPTY_TITLE = "未发现插件"
    const val PLUGIN_EMPTY_DESC = "插件目录：Android/data/com.ajx.botforge/files/plugins/\n" +
            "每个插件为一个子目录，目录内需包含 plugin.json。\n" +
            "首次启动时自动生成 hello 示例插件。"
    const val PLUGIN_API_INCOMPATIBLE = "API 不兼容"
    const val PLUGIN_AUTHOR = "作者"
    const val PLUGIN_CMD_FMT = "指令 %d 条"

    // ---------------------------------------------------------------- 列表 / 编辑页
    const val LIST_EMPTY_PERSONA = "未配置人设"
    const val LIST_EMPTY_MODEL = "未配置模型"
    const val LIST_EMPTY_BOT = "未配置机器人"
    const val LIST_EMPTY_GROUP = "未登记群"
    const val LIST_COUNT_PERSONA_FMT = "%d 条"
    const val LIST_COUNT_MODEL_FMT = "%d 个"
    const val LIST_COUNT_GROUP_FMT = "%d 个群 · %d 个已启用"
    const val LIST_BOT_SUMMARY_FMT = "共 %d 个 · %d 个已启用"
    const val LIST_BOT_USED_FMT = "%d 个机器人引用"

    // ---------------------------------------------------------------- 日志页
    const val LOG_COUNT_FMT = "%d 条 · 上限 600"
    const val LOG_EMPTY = "无日志记录"
    const val LOG_ERROR_HINT_FMT = "存在 %d 条错误记录"

    // ---------------------------------------------------------------- 确认对话框
    const val CONFIRM_DELETE_PERSONA = "删除人设「%s」。此操作不可撤销。"
    const val CONFIRM_DELETE_MODEL = "删除模型「%s」。此操作不可撤销。"
    const val CONFIRM_DELETE_GROUP = "删除群「%s」。此操作不可撤销。"
    const val CONFIRM_DELETE_BOT = "删除机器人「%s」及其 %d 条群配置。此操作不可撤销。"
    const val CONFIRM_REF_PERSONA_FMT = "「%s」正被 %d 个机器人引用，删除后这些机器人将失去人设。"
    const val CONFIRM_REF_MODEL_FMT = "「%s」正被 %d 个机器人引用，删除后这些机器人将无法调用模型。"

    // ---------------------------------------------------------------- 表单字段说明
    const val FIELD_APPID_HELP = "QQ 开放平台分配的 AppID，纯数字"
    const val FIELD_APPSECRET_HELP = "QQ 开放平台分配的 AppSecret"
    const val FIELD_BASEURL_HELP = "不含 /chat/completions，末尾斜杠自动去除"
    const val FIELD_APIKEY_HELP = "请求头 Authorization 使用的密钥"
    const val FIELD_MODEL_HELP = "请求体 model 字段的取值"
    const val FIELD_PROMPT_HELP = "作为 system prompt 发送给模型"
    const val FIELD_GROUPID_HELP = "群会话 openid，可在消息回调日志中获取"
    const val FIELD_NOTE_HELP = "备注名，仅本机可见"
    const val FIELD_TEMP_HELP = "取值 0 ~ 2，数值越大输出越发散"
    const val FIELD_TOKENS_HELP = "单条回复的最大 token 数"
    const val FIELD_TIMEOUT_HELP = "单次请求超时时间"
    const val FIELD_COOLDOWN_HELP = "同一用户两次响应的最短间隔"

    // ---------------------------------------------------------------- 状态提示
    const val STATE_NEED_AT = "需 @ 机器人"
    const val STATE_NO_AT = "免 @"
    const val STATE_CONNECTING_FMT = "%d 个机器人连接中"
    const val STATE_STOPPED_HAS_BOT_FMT = "已配置 %d 个机器人，服务未启动"
    const val STATE_RECONNECT_WARN = "24 小时内重连 5 次，建议检查网络"
    const val STATE_ISSUES_FMT = "%d 个问题待处理"
    const val STATE_ABNORMAL_FMT = "%d 个机器人连接异常"
    const val UNIT_TIMES = "次"
    const val UNIT_ITEMS = "条"
    const val UNIT_CHARS = "字"
    // ---------------------------------------------------------------- 列表通用
    const val NEW = "新建"
    const val NOT_SET = "未配置"
    const val NOT_BOUND = "未绑定"
    const val IN_USE = "使用中"
    const val UNUSED = "未使用"
    const val ENABLE = "启用"
    const val DISABLE = "禁用"
    const val PAUSE = "暂停"
    const val RESUME = "继续"
    const val CLEAR = "清空"
    const val SAVE_FAILED = "保存失败"
    const val READ_FAILED = "读取失败"

    // ---------------------------------------------------------------- 机器人列表
    const val BOT_LIST_EMPTY_TITLE = "未配置机器人"
    const val BOT_LIST_EMPTY_DESC = "添加 QQ 开放平台机器人应用，填写 AppID 与 AppSecret 后接入"
    const val BOT_DELETE_TITLE = "删除机器人"
    const val BOT_APPID_FMT = "AppID %s"
    const val BOT_NO_GROUP = "未配置群"
    const val BOT_MISSING_FMT = "缺少%s"
    const val BOT_MANAGE_GROUP = "群管理"
    const val LABEL_PERSONA = "人设"
    const val LABEL_MODEL = "模型"

    // ---------------------------------------------------------------- 人设
    const val PERSONA_TITLE = "人设"
    const val PERSONA_EMPTY_TITLE = "未配置人设"
    const val PERSONA_EMPTY_DESC = "人设包含人格提示词、称呼、温度与记忆深度"
    const val PERSONA_NEW = "新建人设"
    const val PERSONA_DELETE_TITLE = "删除人设"
    const val PERSONA_UNTITLED = "未命名人设"
    const val PERSONA_SUMMARY_FMT = "称呼「%s」· 温度 %s · 上限 %d 字"
    const val PERSONA_MEMORY_FMT = "记忆开启 · 保留 %d 条"
    const val PERSONA_MEMORY_OFF = "记忆关闭"
    const val PERSONA_REF_FMT = "%d 个机器人引用"

    // ---------------------------------------------------------------- 模型
    const val MODEL_TITLE = "模型"
    const val MODEL_EMPTY_TITLE = "未配置模型"
    const val MODEL_EMPTY_DESC = "支持本机反代、官方接口与本地模型，统一使用 OpenAI 兼容协议"
    const val MODEL_NEW = "新建模型"
    const val MODEL_DELETE_TITLE = "删除模型"
    const val MODEL_SUMMARY_FMT = "协议 %s · 超时 %ds · 上限 %d 字"
    const val MODEL_KEY_MISSING = "密钥未配置"
    const val MODEL_KEY_SAVED = "密钥已保存"

    // ---------------------------------------------------------------- 群配置
    const val GROUP_TITLE = "群配置"
    const val GROUP_EMPTY_TITLE = "未配置群"
    const val GROUP_EMPTY_DESC = "配置群后，机器人在该群响应 @ 消息。\n群 openid 可从消息回调日志获取。"
    const val GROUP_ADD = "添加群"
    const val GROUP_EDIT = "编辑群"
    const val GROUP_DELETE_TITLE = "删除群配置"
    const val GROUP_UNTITLED = "未命名群"
    const val GROUP_COOLDOWN_FMT = "冷却 %ds"
    const val GROUP_OPENID_REQUIRED = "group_openid 为必填项"
    const val GROUP_OPENID_DUPLICATE_FMT = "group_openid「%s」已被另一条群配置占用（备注「%s」），请换一个 ID"
    const val GROUP_OPENID_LABEL = "group_openid"
    const val GROUP_OPENID_PLACEHOLDER = "群会话 openid"
    const val GROUP_NOTE_LABEL = "备注名"
    const val GROUP_NOTE_PLACEHOLDER = "备注名称"
    const val GROUP_COOLDOWN_LABEL = "冷却秒数"
    const val GROUP_COOLDOWN_PLACEHOLDER = "单位 秒"
    const val GROUP_TOGGLE_ENABLED = "启用"
    const val GROUP_TOGGLE_REQUIRE_AT = "仅响应 @ 消息"

    // ---------------------------------------------------------------- 群事件提示（GROUP_ADD_ROBOT / GROUP_DEL_ROBOT）
    /** 事件里带到了 group_openid */
    const val GROUP_EVENT_OPENID_FMT = "%s，群 openid: %s"
    /** 事件里缺 group_openid：如实说缺失，不显示空串、不拿成员 openid 顶替 */
    const val GROUP_EVENT_NO_OPENID_FMT = "%s，事件未带群 openid（群标识缺失）"
    /** 有无群 openid 都要带的操作者字段，单独成句 */
    const val GROUP_EVENT_OP_MEMBER_FMT = "操作者 openid: %s"
    const val GROUP_EVENT_OP_MEMBER_MISSING = "操作者 openid 缺失"

    // ---------------------------------------------------------------- 日志
    const val LOG_TITLE = "运行日志"
    const val LOG_TAILING_ON = "暂停跟随"
    const val LOG_TAILING_OFF = "继续跟随"
    const val LOG_LEVEL_ALL = "全部"
    const val LOG_LEVEL_INFO = "信息"
    const val LOG_LEVEL_WARN = "警告"
    const val LOG_LEVEL_ERROR = "错误"
    const val LOG_EMPTY_DESC = "服务启动后，连接、消息处理与模型调用记录显示在此处"
    const val LOG_CLEAR = "清空"
    // ---------------------------------------------------------------- 补充：表单与机器人编辑
    const val FIELD_APPID_LABEL = "AppID"
    const val FIELD_APPSECRET_LABEL = "AppSecret"
    const val BOT_ENABLED_DESC = "服务启动时建立连接"
    const val BOT_DISABLED_DESC = "服务跳过此机器人"
    const val BOT_INTENTS_DESC = "固定为 GROUP_AND_C2C_EVENT（1<<25）。" +
            "旧版本写入 1174409216，含 3 个无权限位，" +
            "会导致网关在 Identify 后立即断开，因此该项不开放手工填写。"
    const val BOT_CREATE = "创建机器人"
    const val BOT_SAVE = "保存修改"
    // ---------------------------------------------------------------- 补充：编辑页 / 设置页
    const val ON = "开"
    const val OFF = "关"
    const val MODEL_ADD = "添加模型"
    const val MODEL_EDIT = "编辑模型"
    const val MODEL_NAME_PLACEHOLDER = "模型名称"
    const val MODEL_BASEURL_LABEL = "Base URL"
    const val MODEL_APIKEY_LABEL = "API Key"
    const val MODEL_KEY_KEEP = "已保存，留空不修改"
    const val PERSONA_EDIT = "编辑人设"
    const val PERSONA_CREATE = "创建人设"
    const val PERSONA_PROMPT_LABEL = "人格描述（Prompt）"
    const val SET_SEARCH_MODEL = "由模型判定"
    const val SET_SEARCH_KEYWORD = "关键词匹配"
    const val SET_SHIZUKU = "Shizuku 增强"
    // ---------------------------------------------------------------- 补充：状态与无障碍
    const val BOT_PAUSED_DESC = "已手动停止，不参与自动拉起"
    const val BOT_OFFLINE_DESC = "服务未运行，机器人不响应消息"
    const val ISSUE_NO_NOTIFY = "通知权限未授予，后台运行受限"
    const val CD_HIDE = "隐藏"
    const val CD_SHOW = "显示"
    const val CHAR_COUNT_FMT = "%d 字"
    // ---------------------------------------------------------------- 补充：机器人状态说明
    const val BOT_STATE_PAUSED = "已暂停"
    const val BOT_STATE_OFFLINE = "离线"
    const val BOT_HINT_ONLINE = "服务运行中，机器人正常响应"
    const val BOT_HINT_CONNECTING = "正在建立网关连接"
    const val BOT_HINT_RECONNECTING = "连接中断，正在自动重连"
    const val BOT_HINT_ERROR = "连接异常，需要处理"

    // ==================== 终端 ====================

    /** 终端副标题：会话运行中 */
    const val TERM_SUB_RUNNING = "会话运行中"

    /** 终端副标题：会话未启动 */
    const val TERM_SUB_IDLE = "会话未启动"

    /** 解包进度标题 */
    const val TERM_UNPACKING = "正在解包运行环境"

    /** 解包失败 */
    const val TERM_UNPACK_FAILED = "运行环境解包失败"

    /** 缺少可执行文件 */
    const val TERM_NO_BINARY = "缺少运行环境组件"

    /** 缺少可执行文件说明 */
    const val TERM_NO_BINARY_DESC = "点「安装内置环境」从安装包内解出 Linux 用户空间（Termux 布局）；点「跳过」则只在 Android 本机执行命令。"

    /** 终端空态 */
    const val TERM_EMPTY = "点击下方启动按钮开启会话"

    const val TERM_NOT_INSTALLED = "运行环境尚未安装"

    const val TERM_INSTALL = "安装内置环境"

    const val TERM_INSTALL_AGAIN = "改为安装内置环境"

    const val TERM_SKIP = "跳过"

    const val TERM_SKIPPED_TITLE = "当前使用 Android 本机环境"

    const val TERM_SKIPPED_DESC = "未安装 Linux 环境。机器人执行终端命令时只在本机 sh 中运行，" +
        "可以使用 ls、cat、pm、am 等系统命令，但没有 apt/pkg、python3、git 这类 Linux 工具。"

    /** 会话启动失败 */
    const val TERM_START_FAILED = "会话启动失败"

    /** 启动按钮 */
    const val TERM_START = "启动会话"

    /** 重启按钮 */
    const val TERM_RESTART = "重启会话"

    /** 清屏按钮 */
    const val TERM_CLEAR = "清屏"

    /** 发送按钮 */
    const val TERM_SEND = "发送"

    /** 输入提示 */
    const val TERM_INPUT_HINT = "输入命令"

    // ==================== 工具包 ====================

    /** 工具页副标题，参数为工具数量 */
    fun TOOL_SUB(count: Int): String = "已安装 $count 个"

    /** 刷新按钮 */
    const val TOOL_REFRESH = "刷新"

    /** 说明区标题 */
    const val TOOL_INTRO_TITLE = "工具包机制"

    /** 说明区正文 */
    const val TOOL_INTRO_DESC = "工具包由一份清单与一个入口脚本组成，在应用内置的 Linux 环境中执行。界面按清单自动生成参数表单，参数以环境变量传入脚本，标准输出作为结果显示。"

    /** 安全边界声明 */
    const val TOOL_SECURITY_NOTE = "工具包脚本以应用自身权限运行，可读写共享存储与应用私有目录。应用不提供沙箱隔离，启用前请确认来源可信。"

    /** 目录说明 */
    const val TOOL_DIR_NOTE = "工具包目录：Android/data/com.ajx.botforge/files/plugins"

    /** 空态标题 */
    const val TOOL_EMPTY_TITLE = "尚无工具包"

    /** 空态说明 */
    const val TOOL_EMPTY_DESC = "将工具包目录放入上述路径后点击刷新"

    /** 高风险标记 */
    const val TOOL_RISKY = "高风险"

    /** 未标注作者 */
    const val TOOL_UNKNOWN = "未标注"

    /** 工具元信息，参数为版本、作者、超时秒数 */
    fun TOOL_META(version: String, author: String, timeout: Int): String =
        "v$version · $author · 超时 ${timeout}s"

    /** 执行按钮 */
    const val TOOL_RUN = "执行"

    /** 执行中按钮 */
    const val TOOL_RUNNING = "执行中"

    /** 清空结果按钮 */
    const val TOOL_CLEAR_RESULT = "清空结果"

    /** 无输出 */
    const val TOOL_NO_OUTPUT = "无输出"

    /** 结果元信息，参数为退出码与耗时毫秒 */
    fun TOOL_RESULT_META(exitCode: Int, durationMs: Long): String =
        "退出码 $exitCode · ${durationMs}ms"

    // ==================== 工具包权限页（ToolPackageScreen） ====================
    // 这一组只服务于「设置 → 工具包与权限」页面：包级开关、单工具 ALLOW/ASK/DENY。
    // 权限档标签复用上面的 CAP_PERM_ALLOW / CAP_PERM_ASK 与通用的 DISABLE，
    // 因为「允许 / 需确认 / 禁用」在能力清单页与本页指的是同一档语义。

    /** 页面标题 */
    const val PKG_TITLE = "工具包"

    /** 顶栏返回按钮 */
    const val PKG_BACK = "返回"

    /** 顶部概览：已启用包数、包总数、模型可见工具数 */
    const val PKG_SUMMARY_FMT = "当前 %d / %d 个包启用，模型可见 %d 个工具。"

    /** 顶部概览补充：改动生效时机 */
    const val PKG_SUMMARY_NOTE = "改动立即生效，无需重启。"

    /** 底部说明：需确认档在后台无人值守场景下的真实含义 */
    const val PKG_ASK_NOTE = "「需确认」的工具不会出现在模型可见列表里。因为机器人跑在后台，" +
        "没有能点确认的界面，所以这一类按「未授权」处理——" +
        "模型调它会收到明确拒绝，而不是静默执行。想启用就改成「允许」。"

    /** 核心包描述后缀，拼在包描述之后 */
    const val PKG_CORE_LOCKED_SUFFIX = "（核心包，不可关闭）"

    /** 核心包开关位置的锁定标记 */
    const val PKG_LOCKED = "锁定"

    /** 整包关闭说明，参数为包内工具数 */
    const val PKG_DISABLED_NOTE_FMT = "此包已关闭，%d 个工具都不会交给模型。"

    /** 工具级权限区标题，参数为包内工具数 */
    const val PKG_TOOLS_PERM_FMT = "%d 个工具的权限"

    /** 收起工具级权限 */
    const val PKG_COLLAPSE = "收起"

    /** 展开工具级权限 */
    const val PKG_EXPAND = "展开"

    /** 单个工具的权限已被用户改动过的标记 */
    const val PKG_MODIFIED = "已改动"

    // ==================== 设置页（SettingsScreen） ====================
    // 本组只服务设置中心：分区标题、开关行说明、入口行动作与配置备份结果条。
    // 带参数的用 %d / %s 非定位格式符，调用处走 String.format。

    /** 分区标题：外观 */
    const val SET_SECTION_APPEARANCE = "外观"

    /** 分区标题：运行 */
    const val SET_SECTION_RUNTIME = "运行"

    /** 分区标题：能力 */
    const val SET_SECTION_CAPABILITY = "能力"

    /** 分区标题：记忆 */
    const val SET_SECTION_MEMORY = "记忆"

    /** 分区标题：保活与权限 */
    const val SET_SECTION_KEEPALIVE = "保活与权限"

    /** 分区标题：安全 */
    const val SET_SECTION_SECURITY = "安全"

    /** 分区标题：维护 */
    const val SET_SECTION_MAINTENANCE = "维护"

    /** 开关：开机自启 */
    const val SET_BOOT_TITLE = "开机自启"

    /** 开机自启说明 */
    const val SET_BOOT_DESC = "系统启动后自动拉起机器人服务"

    /** 开关：后台保活 */
    const val SET_KEEPALIVE_TITLE = "后台保活"

    /** 后台保活说明 */
    const val SET_KEEPALIVE_DESC = "服务被系统回收后尝试重启"

    /** 开关：自动拉起服务 */
    const val SET_AUTORESTART_TITLE = "自动拉起服务"

    /** 自动拉起开启时的说明 */
    const val SET_AUTORESTART_DESC_ON = "服务停止后会被自动重新启动（含划掉任务、被系统回收）"

    /** 自动拉起关闭时的说明 */
    const val SET_AUTORESTART_DESC_OFF = "已关闭：服务停止后保持停止，只有手动点「启动服务」才会运行"

    /** 开关：写入运行日志 */
    const val SET_LOG_TITLE = "写入运行日志"

    /** 写入运行日志说明 */
    const val SET_LOG_DESC = "关闭后不再记录新的日志条目"

    /** 开关：联网搜索 */
    const val SET_SEARCH_TITLE = "联网搜索"

    /** 联网搜索说明 */
    const val SET_SEARCH_DESC = "允许模型在回答前检索网络内容"

    /** 行标题：搜索触发方式 */
    const val SET_SEARCH_TRIGGER = "搜索触发方式"

    /** 触发方式说明：由模型判定 */
    const val SET_SEARCH_MODE_MODEL_DESC = "模型自主决定是否搜索"

    /** 触发方式说明：关键词匹配 */
    const val SET_SEARCH_MODE_KEYWORD_DESC = "关键词命中即搜索"

    /** 开关：工具调用 */
    const val SET_AGENT_TITLE = "工具调用"

    /** 工具调用说明 */
    const val SET_AGENT_DESC = "允许模型自主调用内置工具执行任务"

    /** 行标题：工具轮数上限 */
    const val SET_TOOL_ROUNDS_TITLE = "工具轮数上限"

    /** 工具轮数上限说明 */
    const val SET_TOOL_ROUNDS_DESC = "单次对话最多连续调用几轮工具，默认 4。" +
        "调小省 token，调大能处理更复杂的任务"

    /** 入口行标题：工具包与权限 */
    const val SET_PKG_ENTRY_TITLE = "工具包与权限"

    /** 工具包入口加载态 */
    const val SET_PKG_LOADING = "正在加载工具包…"

    /** 工具包入口概览，参数为包数与可见工具数 */
    const val SET_PKG_SUMMARY_FMT = "%d 个包 · 模型当前可见 %d 个工具"

    /** 开关：命令工作区限制 */
    const val SET_WS_TITLE = "命令工作区限制"

    /** 命令工作区限制说明，参数为工作区根目录 */
    const val SET_WS_DESC_FMT = "开启后 AI 的命令只能在 %s 内操作；" +
        "这是文本级拦截，不是沙箱，绕过写法拦不住。默认关闭。"

    /** 开关：容器存储隔离 */
    const val SET_STORAGE_TITLE = "容器存储隔离"

    /** 容器存储隔离说明 */
    const val SET_STORAGE_DESC = "开启后容器只挂载应用私有工作区，" +
        "看不到整个 /storage/emulated/0；/sdcard 指向工作区本身。" +
        "这是挂载级隔离，改完需重开终端会话。默认关闭。"

    /** 入口行标题：导出配置模板 */
    const val SET_EXPORT_TITLE = "导出配置模板"

    /** 导出配置模板说明 */
    const val SET_EXPORT_DESC = "把人设、模型、工具包偏好导出成一份 JSON 分享包。" +
        "apiKey 不会包含在内，收件人需自己填。"

    /** 入口行标题：导入配置模板 */
    const val SET_IMPORT_TITLE = "导入配置模板"

    /** 导入配置模板说明 */
    const val SET_IMPORT_DESC = "选择一份 .json 分享包。只新增不覆盖：已存在的同名项会跳过并列出原因。"

    /** 入口行标题：试聊 */
    const val SET_TESTCHAT_TITLE = "试聊（测试工具调用）"

    /** 试聊说明 */
    const val SET_TESTCHAT_DESC = "选人设 + 模型直接对话，看每次工具调用的入参、结果与耗时。" +
        "不需要配置 QQ 机器人。工具会真实执行。"

    /** 行标题：终端环境 */
    const val SET_TERM_TITLE = "终端环境"

    /** 终端状态：内置 Termux */
    const val SET_TERM_MODE_INTERNAL = "内置 Termux · 模型可执行 bash / curl / pkg install"

    /** 终端状态：已跳过安装 */
    const val SET_TERM_MODE_SKIPPED = "已跳过 · 模型只能执行 Android 自带命令"

    /** 终端状态：未配置 */
    const val SET_TERM_MODE_UNSET = "未配置 · 建议选择一种方式"

    /** 记忆入口说明 */
    const val SET_MEMORY_ENTRY_DESC = "按会话查看本地记忆占用、轮数与最近对话"

    /** 入口行标题：电池白名单 */
    const val SET_BATTERY_TITLE = "电池白名单"

    /** 电池白名单说明 */
    const val SET_BATTERY_DESC = "避免系统在息屏后杀掉服务"

    /** 入口行标题：悬浮窗权限 */
    const val SET_OVERLAY_TITLE = "悬浮窗权限"

    /** 悬浮窗权限说明 */
    const val SET_OVERLAY_DESC = "用于展示运行状态浮层"

    /** Shizuku 增强说明 */
    const val SET_SHIZUKU_DESC = "一键放开后台限制"

    /** 入口行标题：重载机器人 */
    const val SET_RELOAD_TITLE = "重载机器人"

    /** 重载机器人说明 */
    const val SET_RELOAD_DESC = "重新读取配置并重建网关连接"

    /** 行标题：主题 */
    const val SET_THEME_TITLE = "主题"

    /** 主题说明 */
    const val SET_THEME_DESC = "跟随系统会随系统明暗自动切换"

    /** 行内动作：管理 */
    const val SET_ACTION_MANAGE = "管理"

    /** 行内动作：导出 */
    const val SET_ACTION_EXPORT = "导出"

    /** 行内动作：导入 */
    const val SET_ACTION_IMPORT = "导入"

    /** 行内动作：试聊 */
    const val SET_ACTION_TESTCHAT = "试聊"

    /** 行内动作：重装终端环境 */
    const val SET_ACTION_REINSTALL = "重装"

    /** 行内动作：配置终端环境 */
    const val SET_ACTION_CONFIG = "配置"

    /** 行内动作：去系统设置 */
    const val SET_ACTION_GOTO_SETTINGS = "去设置"

    /** 行内动作：去授权 */
    const val SET_ACTION_GRANT = "去授权"

    /** 行内动作：重载 */
    const val SET_ACTION_RELOAD = "重载"

    /** 导出分享的主题字段 */
    const val SET_EXPORT_SUBJECT = "BotForge 配置模板"

    /** 导出时系统分享面板的标题 */
    const val SET_EXPORT_CHOOSER = "分享配置模板"

    /** 导出写盘失败前缀，后接异常信息 */
    const val SET_EXPORT_WRITE_FAILED = "写文件失败："

    /** 导入读取失败前缀，后接异常信息 */
    const val SET_IMPORT_READ_FAILED = "读取所选文件失败："

    /** 备份结果：失败前缀，后接错误信息 */
    const val SET_BUNDLE_FAILED = "失败："

    /** 备份结果：导入完成 */
    const val SET_BUNDLE_IMPORTED = "已导入。"

    /** 备份结果：导出完成，参数为文件名 */
    const val SET_BUNDLE_EXPORTED_FMT = "已生成 %s，已打开系统分享。"

    /** 打开所选文件失败时的异常信息 */
    const val SET_READ_URI_FAILED = "contentResolver 无法打开所选文件"



    // ------------------------------------------------------------ 模型探测与 API 池
    const val TITLE_API_POOL = "API 池"
    const val MP_TEST_BTN = "测试连通性"
    const val MP_TESTING = "测试中…"
    const val MP_FETCH_BTN = "获取可选模型"
    const val MP_FETCHING = "正在读取模型列表…"
    const val MP_FETCH_EMPTY = "没有获取到模型，检查接口地址与密钥"
    const val MP_PICK_TITLE = "选择模型"
    const val MP_PICK_HINT = "点击任意一项填入模型名"
    const val MP_SECTION_POOL = "故障转移"
    const val MP_POOL_EMPTY = "还没有候选。添加后，主配置失败时会自动切换。"
    const val MP_POOL_ADD = "添加候选"
    const val MP_POOL_MAIN = "主配置"
    const val MP_POOL_INHERIT = "留空则继承主配置"
    const val MP_POOL_NOTE = "备注（可选）"
    const val MP_POOL_BASEURL = "接口地址"
    const val MP_POOL_MODEL = "模型名"
    const val MP_POOL_KEY = "密钥"
    const val MP_POOL_DEL = "删除"
    const val MP_POOL_FAILS = "连续失败"
    const val MP_POOL_HEALTHY = "正常"
    const val MP_POOL_RESET = "重置池状态"
    const val MP_POOL_HINT = "请求失败时会按顺序自动尝试下一条，成功即返回。"
    const val MP_COPIED = "已复制"

    // ==================== 记忆管理（任务书 3.3.4） ====================

    /** 记忆管理页副标题 */
    const val MEM_SUBTITLE = "本地对话记忆与会话占用"

    /** 顶栏刷新按钮 */
    const val MEM_REFRESH = "刷新"

    /** 空态标题：一个会话文件都没有 */
    const val MEM_EMPTY_TITLE = "暂无本地记忆"

    /** 空态说明：讲清什么时候才会产生记忆文件 */
    const val MEM_EMPTY_DESC = "机器人收到消息并开启记忆后，这里会按会话列出对话记录"

    /**
     * 概览第一行：会话数 · 总轮数 · 总占用。
     *
     * 用非定位格式符（%d/%s）而非 %1$d：Kotlin 字符串模板把 `$` 当插值起始，
     * 写成 %1$d 时 `$d` 会被解析成变量引用，直接编译不过。
     * 仓库既有文案（如 DASH_PARTIAL）同样只用非定位符。
     */
    const val MEM_SUMMARY_FMT = "%d 个会话 · 共 %d 轮 · %s"

    /** 概览第二行：累计 %d 条消息 */
    const val MEM_SUMMARY_SUB_FMT = "累计 %d 条消息"

    /** 单个机器人下的会话数 */
    const val MEM_BOT_COUNT_FMT = "%d 个会话"

    /** 场景：群聊 */
    const val MEM_SCENE_GROUP = "群聊"

    /** 场景：私聊 */
    const val MEM_SCENE_C2C = "私聊"

    /** 展开预览 */
    const val MEM_EXPAND = "预览"

    /** 收起预览 */
    const val MEM_COLLAPSE = "收起"

    /** 会话元信息一行：轮数 · 条数 · 占用 */
    const val MEM_ROW_META_FMT = "%d 轮 · %d 条 · %s"

    /** 最后更新时间前缀 */
    const val MEM_LAST_UPDATED_FMT = "最后更新 %s"

    /** 存储键标签 */
    const val MEM_KEY_LABEL = "存储键"

    /** 预览为空 */
    const val MEM_PREVIEW_EMPTY = "该会话尚无对话记录"

    /** 预览里的用户角色 */
    const val MEM_ROLE_USER = "用户"

    /** 预览里的机器人角色 */
    const val MEM_ROLE_BOT = "机器人"

    /** 单会话清空按钮 */
    const val MEM_CLEAR_ONE = "清空该会话"

    /** 单会话清空后果 */
    const val MEM_CLEAR_ONE_DESC = "该会话的全部本地对话记忆会被删除，模型将不再记得此前聊过什么。删除后无法恢复。"

    /** 事实行：机器人 */
    const val MEM_FACT_BOT = "机器人"

    /** 事实行：会话对象 */
    const val MEM_FACT_PEER = "会话对象"

    /** 事实行：将失去多少轮 / 多少条 / 多少空间 */
    const val MEM_FACT_LOST_FMT = "将失去 %d 轮对话、%d 条消息，释放 %s"

    /** 全部清空按钮 */
    const val MEM_CLEAR_ALL = "清空全部记忆"

    /** 全部清空后果 */
    const val MEM_CLEAR_ALL_DESC = "所有机器人的全部本地对话记忆都会被删除。机器人配置、人设、群白名单不受影响，但每段对话的上下文将从零开始。"

    /** 全部清空的核对词。用固定短词而非名称：清的是「全部」，没有单一对象名可核对 */
    const val MEM_CLEAR_ALL_WORD = "清空全部"

    /** 事实行：涉及 %d 个会话 */
    const val MEM_FACT_ALL_SESSIONS_FMT = "涉及 %d 个会话"

    /** 事实行：共 %d 轮 */
    const val MEM_FACT_ALL_ROUNDS_FMT = "共 %d 轮对话"

    /** 事实行：占用 %s */
    const val MEM_FACT_ALL_SIZE_FMT = "共占用 %s"

    /** 事实行：影响范围 */
    const val MEM_FACT_ALL_SCOPE = "影响范围：本机全部机器人与全部群聊、私聊会话"

    /** 底部提示：保留上限 */
    const val MEM_LIMIT_HINT = "每个会话最多保留最近 120 条消息，超出后最早的记录被自动丢弃。清空只删本地记忆文件，不影响机器人配置与人设。"
    // ==================== 能力清单（只读看板） ====================
    // 本页只做「陈述事实」：有哪些包、包开没开、每个工具什么权限档。
    // 编辑入口在 设置 → 工具包与权限，两处文案不要互相抄，改了这里不用改那边。

    /** 能力清单页副标题 */
    const val CAP_SUBTITLE = "当前可用的工具与权限档"

    /** 空态标题：注册表里一个包都没有 */
    const val CAP_EMPTY_TITLE = "未发现可用工具"

    /** 空态说明：给出唯一可执行的下一步，不编造原因 */
    const val CAP_EMPTY_DESC = "内置工具包尚未注册。可点右上角刷新重试，或重启应用后重新进入"

    /**
     * 顶部总览：已启用包数 · 工具总数 · 需确认数。
     *
     * 只用非定位格式符（%d），不用 %1$d：Kotlin 字符串模板把 `$` 当插值起始，
     * `%1$d` 里的 `$d` 会被解析成变量引用，直接编译不过。
     */
    const val CAP_OVERVIEW_FMT = "已启用 %d 个包 · 共 %d 个工具 · 其中 %d 个需要确认"

    /** 总览补充：解释「需要确认」在无人值守场景下的真实含义 */
    const val CAP_OVERVIEW_SUB = "需要确认的工具不会真的执行：机器人跑在后台，没有可以点确认的界面，这一类按未授权处理"

    /** 核心包标记：避免用户去设置里找一个不存在的开关 */
    const val CAP_LOCKED = "核心包，不可关闭"

    /** 包内工具数量 */
    const val CAP_TOOL_COUNT_FMT = "%d 个工具"

    /** 权限档：允许 */
    const val CAP_PERM_ALLOW = "允许"

    /** 权限档：需确认 */
    const val CAP_PERM_ASK = "需确认"

    /** 权限档：已禁用 */
    const val CAP_PERM_DENY = "已禁用"

    /** 整包停用时的尾注，参数为包内工具数 */
    const val CAP_PKG_OFF_NOTE_FMT = "此包已停用，包内 %d 个工具都不会交给模型"

    /** 包内存在禁用工具时的尾注，参数为被禁用的工具数 */
    const val CAP_DENY_NOTE_FMT = "其中 %d 个工具已禁用，不会交给模型"

    /** 页面底部：需确认档的说明 */
    const val CAP_ASK_NOTE = "「需确认」的工具仍会出现在模型可见的工具列表里，但执行前会被拦下，模型收到的是未授权提示，而不是静默执行。"

    /** 页面底部：本页只读，编辑在别处 */
    const val CAP_READONLY_NOTE = "本页只读。开关包与调整单个工具的权限在 设置 → 工具包与权限，改动立即生效。"

    /** 设置页入口说明 */
    const val CAP_ENTRY_DESC = "只读查看当前启用的包与工具，以及每个工具的权限档"

    /** 设置页入口按钮 */
    const val CAP_ENTRY_ACTION = "查看"

    // ---------------------------------------------------------------- 审计日志
    // 命名统一 AUDIT_ 前缀，避开其它子代理同时新增的常量。

    /** 设置页入口说明 */
    const val AUDIT_ENTRY_DESC = "查看模型调用过哪些工具、每次决策与结果"

    /** 设置页入口按钮 */
    const val AUDIT_ENTRY_ACTION = "查看"

    /** 页面副标题：共 N 条记录 */
    const val AUDIT_SUBTITLE_FMT = "共 %d 条记录"

    /** 筛选档位：全部 */
    const val AUDIT_FILTER_ALL_FMT = "全部 %d"

    /** 筛选档位：放行 */
    const val AUDIT_FILTER_ALLOW_FMT = "放行 %d"

    /** 筛选档位：待确认 */
    const val AUDIT_FILTER_ASK_FMT = "待确认 %d"

    /** 筛选档位：拒绝 */
    const val AUDIT_FILTER_DENY_FMT = "拒绝 %d"

    /** 决策：直接放行 */
    const val AUDIT_DECISION_ALLOW = "放行"

    /** 决策：询问后同意 */
    const val AUDIT_DECISION_ASK_OK = "确认同意"

    /** 决策：询问后拒绝或超时 */
    const val AUDIT_DECISION_ASK_DENY = "确认拒绝"

    /** 决策：权限档位拒绝，未执行 */
    const val AUDIT_DECISION_BLOCKED = "已拦截"

    /** 决策无法识别的兼容文案 */
    const val AUDIT_DECISION_UNKNOWN = "未知决策"

    /** 结果：执行成功 */
    const val AUDIT_RESULT_SUCCESS = "成功"

    /** 结果：已执行但失败 */
    const val AUDIT_RESULT_FAILED = "失败"

    /** 结果：未执行，被拦截 */
    const val AUDIT_RESULT_BLOCKED = "未执行"

    /** 结果：未执行，用户拒绝 */
    const val AUDIT_RESULT_DENIED = "已拒绝"

    /** 调用来源：机器人 · 场景 · 对象尾号 */
    const val AUDIT_SOURCE_FMT = "%s · %s · %s"

    /** 耗时：N ms */
    const val AUDIT_COST_FMT = "%d ms"

    /** 工具名缺失的兼容文案 */
    const val AUDIT_UNKNOWN_TOOL = "未知工具"

    /** 机器人名缺失的兼容文案 */
    const val AUDIT_UNKNOWN_BOT = "未知机器人"

    /** 系统自发动作没有发起人 */
    const val AUDIT_NO_USER = "无发起人"

    /** 未知或非进程类工具没有退出码 */
    const val AUDIT_NO_EXIT = "不适用"

    /** 内置工具不属于任何扩展包 */
    const val AUDIT_BUILTIN_PACKAGE = "内置工具"

    /** 展开区标签：场景 */
    const val AUDIT_LABEL_SCENE = "场景"

    /** 展开区标签：发起人完整 openid */
    const val AUDIT_LABEL_USER = "发起人"

    /** 展开区标签：来源扩展包 */
    const val AUDIT_LABEL_PACKAGE = "来源包"

    /** 展开区标签：退出码 */
    const val AUDIT_LABEL_EXIT = "退出码"

    /** 空态标题：完全没有记录 */
    const val AUDIT_EMPTY_TITLE = "暂无审计记录"

    /** 空态说明：完全没有记录 */
    const val AUDIT_EMPTY_DESC = "工具调用发生后，这里会显示时间、来源、决策与参数摘要。审计文件按天存放在应用私有目录，不会被普通日志清理。"

    /** 空态标题：当前筛选无结果 */
    const val AUDIT_EMPTY_FILTER_TITLE = "当前筛选无记录"

    /** 空态说明：当前筛选无结果 */
    const val AUDIT_EMPTY_FILTER_DESC = "已加载的记录中没有匹配该决策类型的条目。切回「全部」可查看全部记录。"

    // ==================== 底部导航（NavTab 标签） ====================

    /**
     * 底部导航固定占 5 格，每格文字宽度有限（360dp 屏约 64dp），
     * 因此这里用的是短词，不是各页面标题。页面标题见 TITLE_*。
     */

    /** 底部导航：首页 */
    const val NAV_DASHBOARD = "首页"

    /** 底部导航：能力清单 */
    const val NAV_CAPABILITIES = "能力"

    /** 底部导航：日志 */
    const val NAV_LOGS = "日志"

    /** 底部导航：设置 */
    const val NAV_SETTINGS = "设置"

    // ==================== 扩展中心（ExtensionHubScreen / SettingsScreen 入口） ====================

    /** 页面标题：扩展中心（本页与设置页入口共用） */
    const val EXT_TITLE = "扩展中心"

    /** 页面副标题：两条扩展通道 */
    const val EXT_SUBTITLE = "插件与工具包"

    /** 加载态文案 */
    const val EXT_LOADING = "加载中"

    /** 空态标题：插件与工具包都没有 */
    const val EXT_EMPTY_TITLE = "还没有任何扩展"

    /** 空态说明：插件与工具包都没有 */
    const val EXT_EMPTY_DESC = "插件目录里没有 plugin.json，工具包注册表也是空的。放一个插件进去，或重进一次设置页让内置工具包重新注册。"

    /** 空态图标：无扩展 */
    const val EXT_EMPTY_ICON = "◎"

    /** 概览卡格式串：插件数、工具包数、工具总数 */
    const val EXT_OVERVIEW_FMT = "插件 %d 个 · 工具包 %d 个 · 共 %d 个工具"

    /** 概览卡说明：两条通道的区别 */
    const val EXT_OVERVIEW_SUB = "插件靠聊天指令触发；工具包由模型直接调用。两者互不包含。"

    /** 区块标题：插件 */
    const val EXT_SECTION_PLUGIN = "插件"

    /** 区块说明：插件是什么 */
    const val EXT_PLUGIN_DESC = "你自己写的脚本，靠聊天指令触发，跑在内置 Linux 里"

    /** 空态标题：没有插件 */
    const val EXT_PLUGIN_EMPTY_TITLE = "没有插件"

    /** 空态说明：没有插件 */
    const val EXT_PLUGIN_EMPTY_DESC = "插件目录里没有可用的 plugin.json。"

    /** 区块空态图标：列表为空 */
    const val EXT_SECTION_ICON = "○"

    /** 插件行格式串：版本、指令数 */
    const val EXT_PLUGIN_ROW_FMT = "v%s · %d 条指令"

    /** 插件行摘要：只有面板动作、没有指令的包（v2 ui_actions）。参数为版本号、动作数 */
    const val EXT_PLUGIN_ROW_UI_FMT = "v%s · %d 个面板动作"

    /** 按钮：进入插件管理页 */
    const val EXT_MANAGE_PLUGIN = "管理插件"

    /** 区块标题：工具包 */
    const val EXT_SECTION_PACKAGE = "工具包"

    /** 区块说明：工具包是什么 */
    const val EXT_PACKAGE_DESC = "给 AI 模型直接调用的工具，按 ALLOW/ASK/DENY 分档管控"

    /** 空态标题：没有工具包 */
    const val EXT_PACKAGE_EMPTY_TITLE = "没有工具包"

    /** 空态说明：没有工具包 */
    const val EXT_PACKAGE_EMPTY_DESC = "工具包注册表是空的，模型目前没有任何可调用的工具。"

    /** 工具包行格式串：工具数 */
    const val EXT_PACKAGE_ROW_FMT = "%d 个工具"
    /** 按钮：进入工具包管理页 */
    const val EXT_MANAGE_PACKAGE = "管理工具包"

    /** 设置页入口说明 */
    const val EXT_ENTRY_DESC = "插件与工具包统一入口，先说清楚两者区别"

    /** 设置页入口按钮 */
    const val EXT_ENTRY_ACTION = "打开"

    // ==================== 首页（DashboardScreen） ====================
    // 只服务首页：控制台副标题、停服风险事实、状态汇总行、异常提示与运行时长。
    // 带参数的用 _FMT 后缀，调用处 String.format 拼接，占位符只用 %d / %s。

    /** 顶栏副标题：本页定位 */
    const val DASH_CONSOLE_SUBTITLE = "机器人托管控制台"

    /** 停服风险确认：后果说明，两句拼接避免单行过长 */
    const val DASH_STOP_CONSEQUENCE = "停止后所有机器人立即断开连接，QQ 侧不会再收到回复；" +
        "机器人配置不会丢失，重新启动即可恢复。"

    /** 停服风险确认：当前在线机器人数 */
    const val DASH_FACT_ONLINE_FMT = "当前在线 %d 个机器人"

    /** 停服风险确认：本次运行时长 */
    const val DASH_FACT_UPTIME_FMT = "本次已运行 %s"

    /** 区块标题：机器人列表，参数为已加载数与配置数 */
    const val DASH_SECTION_BOTS_FMT = "机器人 · %d/%d"

    /** 兜底名称：机器人与模型都未填名称时显示 */
    const val DASH_UNTITLED = "未命名"

    /** 事件区空态说明 */
    const val DASH_EVENTS_EMPTY_HINT = "暂无事件。服务运行后这里会滚动显示最新日志。"

    /** 引导第三步按钮：跳系统权限页一次授权 */
    const val DASH_ONBOARD_CHECK_PERM = "一键检查权限"

    /** 引导跳过按钮 */
    const val DASH_ONBOARD_SKIP = "跳过引导，直接进首页"

    /** 机器人列表空态标题 */
    const val DASH_BOTS_EMPTY_TITLE = "还没有机器人"

    /** 计数后缀：重连次数 */
    const val DASH_TIMES_FMT = "%d 次"

    /** 状态汇总：服务未启动 */
    const val DASH_SUMMARY_STOPPED = "服务未运行，点下方按钮启动"

    /** 状态汇总：服务在跑但没有机器人 */
    const val DASH_SUMMARY_NO_BOT = "服务在跑，但还没添加机器人"

    /** 状态汇总：有机器人但都还没连上 */
    const val DASH_SUMMARY_CONNECTING_FMT = "%d 个机器人，正在连接"

    /** 状态汇总：全部在线 */
    const val DASH_SUMMARY_ONLINE_FMT = "%d 个机器人在线"

    /** 状态汇总：部分在线，参数为在线数、总数、未连接数 */
    const val DASH_SUMMARY_PARTIAL_FMT = "%d/%d 在线，%d 个未连接"

    /** Hero 指标：断线（累计重连次数） */
    const val DASH_METRIC_DISCONNECT = "断线"

    /** 需关注：连接异常的机器人数 */
    const val DASH_ISSUE_ABNORMAL_FMT = "%d 个机器人连接异常："

    /** 需关注：近期错误日志条数 */
    const val DASH_ISSUE_ERROR_LOG_FMT = "最近有 %d 条错误日志"

    /** 需关注：已配置机器人但服务未启动 */
    const val DASH_ISSUE_STOPPED_FMT = "已配置 %d 个机器人但服务未启动"

    /** 运行时长：天 + 小时 */
    const val DASH_UPTIME_DH_FMT = "%d 天 %d 小时"

    /** 运行时长：小时 + 分 */
    const val DASH_UPTIME_HM_FMT = "%d 小时 %d 分"

    /** 运行时长：分 + 秒 */
    const val DASH_UPTIME_MS_FMT = "%d 分 %d 秒"

    /** 运行时长：只有秒 */
    const val DASH_UPTIME_S_FMT = "%d 秒"

    // ==================== 机器人编辑（BotEditScreen） ====================
    // 只服务机器人编辑页：标题、分区标题、字段标签与占位说明、选择弹窗标题。
    // 通用的「读取失败」「保存失败」「未绑定」「人设」「模型」复用上面的常量。

    /** 页面标题：编辑已存在的机器人 */
    const val BOTEDIT_TITLE = "编辑机器人"

    /** 读取：按 ID 找不到机器人 */
    const val BOTEDIT_NOT_FOUND = "机器人不存在"

    /** 分区标题：基本信息 */
    const val BOTEDIT_SECTION_BASIC = "基本信息"

    /** 字段标签：机器人名称 */
    const val BOTEDIT_NAME_LABEL = "机器人名称"

    /** 输入占位：机器人名称示例 */
    const val BOTEDIT_NAME_PLACEHOLDER = "例如：404ERROR"

    /** 输入占位：AppID */
    const val BOTEDIT_APPID_PLACEHOLDER = "QQ 开放平台分配的 AppID"

    /** 输入占位：AppSecret，编辑时留空表示沿用原值 */
    const val BOTEDIT_APPSECRET_PLACEHOLDER = "留空表示不修改"

    /** 字段说明：AppSecret 的存储方式 */
    const val BOTEDIT_APPSECRET_HELP = "密钥保存在本地保险箱，不会明文写入配置文件"

    /** 分区标题：绑定配置 */
    const val BOTEDIT_SECTION_BINDING = "绑定配置"

    /** 分区标题：运行状态 */
    const val BOTEDIT_SECTION_RUNTIME = "运行状态"

    /** 开关行标题：启用此机器人 */
    const val BOTEDIT_TOGGLE_ENABLED = "启用此机器人"

    /** 分区标题：事件订阅 */
    const val BOTEDIT_SECTION_INTENTS = "事件订阅"

    /** 选择弹窗标题：人设 */
    const val BOTEDIT_PICK_PERSONA = "选择人设"

    // ==================== 模型编辑（ModelEditScreen） ====================
    // 只服务模型编辑页：协议标签、分区标题、字段标签与说明。
    // 「读取失败」「保存失败」「未命名」「选择模型」复用上面的常量。

    /** 协议类型标签：OpenAI 兼容 */
    const val MODELEDIT_TYPE_OPENAI = "OpenAI 兼容"

    /** 读取：按 ID 找不到模型 */
    const val MODELEDIT_NOT_FOUND = "模型不存在"

    /** 分区标题：接口信息 */
    const val MODELEDIT_SECTION_API = "接口信息"

    /** 字段标签：名称 */
    const val MODELEDIT_NAME_LABEL = "名称"

    /** 字段说明：apiKey 的存储方式 */
    const val MODELEDIT_APIKEY_HELP = "保存在本地保险箱，界面不回显明文"

    /** 字段标签：模型标识 */
    const val MODELEDIT_MODEL_LABEL = "模型标识"

    /** 分区标题：协议类型 */
    const val MODELEDIT_SECTION_PROTOCOL = "协议类型"

    /** 分区标题：参数 */
    const val MODELEDIT_SECTION_PARAMS = "参数"

    /** 字段标签：超时秒数 */
    const val MODELEDIT_TIMEOUT_LABEL = "超时（秒）"

    /** 分区标题：连通性测试 */
    const val MODELEDIT_SECTION_TEST = "连通性"

    // ------------------------------------------------------------ 本轮新增（M3/M4 收尾）
    // 命名统一 M4_ 前缀：本文件会被多路并行改动，前缀隔离是唯一可靠的分区手段。
    // 这里只放「本轮新增页面/行」用的字符串，已存在的常量一律复用不重写。

    /** 已发现群区块标题（机器人页 → 群配置） */
    const val GROUP_DISCOVERED_TITLE = "已发现的群"

    /** 已发现群区块说明 */
    const val GROUP_DISCOVERED_DESC = "机器人在下面这些群里收到过消息。点「启用」直接建一条群配置，" +
        "不需要再手抄 group_openid。"

    /** 已发现群的「启用」按钮 */
    const val GROUP_DISCOVERED_ENABLE = "启用"

    /** 已发现群已经在配置里时的标记 */
    const val GROUP_DISCOVERED_ADDED = "已配置"

    /** 已发现群一行的副标题格式：群 openid 尾 6 位 · N 条消息 · 最近活跃时间 */
    const val GROUP_DISCOVERED_ROW_FMT = "%d 条消息 · %s"

    /** 已发现群为空时的说明 */
    const val GROUP_DISCOVERED_EMPTY = "还没有观察到任何群。把机器人拉进群、在群里发一条消息，这里就会出现。"

    /** 已发现群的观察记录清理按钮 */
    const val GROUP_DISCOVERED_CLEAR = "清除观察记录"

    /** 已发现群清理的确认文案 */
    const val GROUP_DISCOVERED_CLEAR_CONFIRM = "只删「观察到过哪些群」这份记录，不影响上面已配置的群。" +
        "清除后这些群会从列表消失，直到它们再发一次消息。"

    /** 扩展中心：来源标签（本地导入） */
    const val EXT_SOURCE_LOCAL = "本地导入"

    /** 扩展中心：来源标签（内置） */
    const val EXT_SOURCE_BUILTIN = "内置"

    /** 扩展中心：来源标签说明 */
    const val EXT_SOURCE_NOTE = "来源只说明包从哪来，不代表可信度。目前只能本地导入，没有远程源。"

    /** 扩展中心：能力标签——QQ 指令 */
    const val EXT_CAP_COMMAND = "指令"

    /** 扩展中心：能力标签——AI 工具 */
    const val EXT_CAP_AI_TOOL = "AI工具"

    /** 能力标签：App 内面板动作（v2 ui_actions）。与 PackageSpec.CAP_UI_ACTIONS 同义 */
    const val EXT_CAP_UI_ACTION = "面板"

    /** 扩展中心：插件的风险徽标文字（有高危权限声明时） */
    const val EXT_RISK_BADGE_FMT = "%d 项高危权限"

    /** 能力页（M3.1）：生态聚合入口组标题 */
    const val CAP_ENTRY_SECTION = "生态与工具"

    /** 能力页：扩展中心入口说明的用途行 */
    const val CAP_ENTRY_EXTENSIONS_DESC = "导入、查看、卸载扩展包；插件与工具包在这里合流"

    /** 能力页：工具包与权限入口 */
    const val CAP_ENTRY_TOOLPKG_DESC = "改包开关、逐个工具切 ALLOW / ASK / DENY"

    /** 能力页：审计日志入口 */
    const val CAP_ENTRY_AUDIT_DESC = "按决策、来源、发起人筛选每一次高危工具调用"

    /** 能力页：记忆管理入口 */
    const val CAP_ENTRY_MEMORY_DESC = "按会话查看占用、预览与单条删除"

    /** 能力页：应用内试聊入口 */
    const val CAP_ENTRY_TESTCHAT_DESC = "不开 QQ 也能测人设、模型与工具调用"

    // ==================== 扩展详情（ExtensionDetailScreen） ====================
    // 带参数的用 _FMT 后缀，调用处 String.format(Locale.US, Txt.X, ...)，占位符只用 %d / %s。

    /** 详情页兜底标题：清单尚未读到或找不到插件时顶栏显示 */
    const val EXT_DETAIL_FALLBACK_TITLE = "扩展详情"
    /** 版本号前缀（顶栏副标题与「协议」行共用） */
    const val EXT_DETAIL_VERSION_PREFIX = "v"

    /** 加载态文案：正在扫插件目录读清单 */
    const val EXT_DETAIL_LOADING = "正在读取插件清单…"

    /** 已卸载空态标题 */
    const val EXT_DETAIL_UNINSTALLED_TITLE = "已卸载"
    /** 已卸载空态图标 */
    const val EXT_DETAIL_UNINSTALLED_ICON = "✓"

    /** 已卸载空态说明：参数为插件 id */
    const val EXT_DETAIL_UNINSTALLED_DESC_FMT = "「%s」的插件目录与本机配置项已删除。"

    /** 已卸载空态按钮：回到扩展中心 */
    const val EXT_DETAIL_BACK_TO_LIST = "返回扩展列表"

    /** 找不到插件时的空态标题 */
    const val EXT_DETAIL_NOT_FOUND_TITLE = "插件不存在"
    /** 找不到插件时的空态图标 */
    const val EXT_DETAIL_NOT_FOUND_ICON = "⚙"

    /** 找不到插件时的空态说明：参数为插件 id */
    const val EXT_DETAIL_NOT_FOUND_DESC_FMT = "没有找到 id 为「%s」的插件。它可能已被删除，或 plugin.json 格式有误导致加载时被跳过。"

    /** 区块标题：卸载入口 */
    const val EXT_DETAIL_SECTION_DANGER = "危险操作"

    /** 卸载行标题 */
    const val EXT_DETAIL_UNINSTALL_TITLE = "卸载这个扩展"

    /** 卸载行说明 */
    const val EXT_DETAIL_UNINSTALL_DESC = "删除插件目录及其全部配置项。不可撤销。"

    /** 卸载进行中的行内状态 */
    const val EXT_DETAIL_UNINSTALLING = "处理中"

    /** 卸载行内动作 */
    const val EXT_DETAIL_UNINSTALL_ACTION = "卸载"

    /** 卸载失败：插件根目录拿不到 */
    const val EXT_DETAIL_UNINSTALL_NO_DIR = "插件目录不可用。"

    /** 卸载失败：参数为异常信息 */
    const val EXT_DETAIL_UNINSTALL_FAILED_FMT = "卸载失败：%s"

    /** 卸载确认事实：插件目录，参数为绝对路径 */
    const val EXT_DETAIL_FACT_DIR_FMT = "目录 %s"

    /** 卸载确认事实：受影响指令数 */
    const val EXT_DETAIL_FACT_CMD_COUNT_FMT = "指令 %d 条将一并失效"

    /** 卸载确认事实：会被清空的配置项数 */
    const val EXT_DETAIL_FACT_CFG_COUNT_FMT = "本机保存的 %d 项配置（含 Token）会被清空"

    /** 卸载确认事实：重装后需重新填写 */
    const val EXT_DETAIL_FACT_REINSTALL = "重装后需要重新填写配置与授权"

    /** 卸载确认面板标题：参数为插件 id */
    const val EXT_DETAIL_UNINSTALL_ACTION_FMT = "卸载扩展 %s"

    /** 卸载确认面板后果：参数为插件目录 */
    const val EXT_DETAIL_UNINSTALL_CONSEQUENCE_FMT = "删除 %s 及其全部配置项，不可撤销。"

    /** 基本信息行标签：标识、版本、协议、许可证、主页、目录；「说明」同时用作 README 区块标题 */
    const val EXT_DETAIL_LABEL_ID = "标识"
    const val EXT_DETAIL_LABEL_VERSION = "版本"
    const val EXT_DETAIL_LABEL_API = "协议"
    const val EXT_DETAIL_LABEL_LICENSE = "许可证"
    const val EXT_DETAIL_LABEL_HOMEPAGE = "主页"
    const val EXT_DETAIL_LABEL_DESC = "说明"
    const val EXT_DETAIL_LABEL_DIR = "目录"

    /** 字段占位：清单里没填 */
    const val EXT_DETAIL_EMPTY_VALUE = "（未填写）"

    /** 字段占位：作者未声明（许可证、主页、作用域共用） */
    const val EXT_DETAIL_UNDECLARED = "未声明"

    /** 区块标题：权限声明 */
    const val EXT_DETAIL_SECTION_PERMS = "权限声明"

    /** 权限块说明：声明不等于沙箱 */
    const val EXT_DETAIL_PERMS_NOTE = "权限是包作者声明的，用来帮你判断该不该装；" +
        "当前版本不按声明拦截运行时行为。"

    /** 风险档位：认不出的标签，按最高风险处理 */
    const val EXT_DETAIL_RISK_UNKNOWN = "未知权限"

    /** 风险档位：中 */
    const val EXT_DETAIL_RISK_MEDIUM = "中风险"

    /** 风险档位：低 */
    const val EXT_DETAIL_RISK_LOW = "低风险"

    /** 认不出的权限标签：附上清单原文 */
    const val EXT_DETAIL_PERM_RAW_FMT = "原始声明 %s"

    /** 权限中文名：联网 */
    const val EXT_DETAIL_PERM_NETWORK = "联网"

    /** 权限中文名：读存储 */
    const val EXT_DETAIL_PERM_STORAGE_READ = "读存储"

    /** 权限中文名：写存储 */
    const val EXT_DETAIL_PERM_STORAGE_WRITE = "写存储"

    /** 权限中文名：容器 root 命令 */
    const val EXT_DETAIL_PERM_LINUX_ROOT = "容器 root 命令"

    /** 权限中文名：敏感数据 */
    const val EXT_DETAIL_PERM_SENSITIVE = "敏感数据"

    /** 区块标题：试运行 */
    const val EXT_DETAIL_SECTION_TRYRUN = "试运行"

    /** 试运行块说明：真执行，同 QQ 路径，空参数 */
    const val EXT_DETAIL_TRYRUN_NOTE = "在 App 里真实执行一次脚本（与 QQ 收到指令走同一条路径），参数为空。"

    /** 试运行确认事实：入口文件，参数为相对路径 */
    const val EXT_DETAIL_FACT_SCRIPT_FMT = "脚本 %s（相对插件目录）"

    /** 试运行确认事实：超时秒数 */
    const val EXT_DETAIL_FACT_TIMEOUT_FMT = "超时 %d 秒，超时后强制终止"

    /** 试运行确认事实：参数为空 */
    const val EXT_DETAIL_FACT_EMPTY_ARGS = "参数为空，脚本收到 BF_ARGS=\"\""

    /** 试运行确认面板标题：参数为指令名 */
    const val EXT_DETAIL_TRYRUN_ACTION_FMT = "试运行 /%s"

    /** 试运行确认面板后果 */
    const val EXT_DETAIL_TRYRUN_CONSEQUENCE = "会以 App 自身权限真实执行插件脚本，参数为空，无法中途取消。"

    /** 试运行失败：注册中心里已找不到该指令 */
    const val EXT_DETAIL_TRYRUN_UNAVAILABLE = "插件未加载或指令已不存在，无法执行。"

    /** 试运行行内状态：正在跑 */
    const val EXT_DETAIL_TRYRUN_RUNNING = "运行中…"

    /** 试运行行内按钮 */
    const val EXT_DETAIL_TRYRUN_RUN = "运行"

    /** 区块标题：指令清单 */
    const val EXT_DETAIL_SECTION_COMMANDS = "指令清单"

    /** 区块标题：面板动作（v2 ui_actions） */
    const val EXT_DETAIL_SECTION_UI = "面板动作"

    /** 面板动作块说明：真执行、参数走 BF_PARAM_<name> */
    const val EXT_DETAIL_UI_NOTE = "在 App 里点一次就真实执行一次脚本，与指令共用同一套执行环境与超时；" +
        "填写的内容以 BF_PARAM_<name> 环境变量传给脚本。"

    /** 面板动作条数摘要 */
    const val EXT_DETAIL_UI_COUNT_FMT = "共 %d 个面板动作"

    /** 面板动作行内按钮 */
    const val EXT_DETAIL_UI_RUN = "执行"

    /** 面板动作行内状态：正在跑 */
    const val EXT_DETAIL_UI_RUNNING = "执行中…"

    /** 面板动作执行失败：注册中心里已找不到该动作或包 */
    const val EXT_DETAIL_UI_UNAVAILABLE = "插件未加载或该动作已不存在，无法执行。"

    /** 面板动作必填项未填：参数为字段名 */
    const val EXT_DETAIL_UI_REQUIRED_FMT = "「%s」是必填项，请先填写。"

    /** 面板动作确认面板标题：参数为动作名 */
    const val EXT_DETAIL_UI_ACTION_FMT = "执行面板动作 %s"

    /** 面板动作确认面板后果 */
    const val EXT_DETAIL_UI_CONSEQUENCE = "会以 App 自身权限真实执行包内脚本，无法中途取消。"

    /** 高危权限提示：面板动作是「点一下就真跑脚本」，声明了高危项要先说清 */
    const val EXT_DETAIL_UI_RISK_NOTE = "这个包声明了高危权限（写存储 / Shizuku / 容器 root / 敏感数据，" +
        "或认不出的标签）。执行前请确认它的脚本要做什么。"

    /** 面板动作确认事实：本次带入的参数个数 */
    const val EXT_DETAIL_FACT_PARAM_COUNT_FMT = "本次带 %d 项参数，以 BF_PARAM_<name> 注入"

    /** 指令条数摘要 */
    const val EXT_DETAIL_CMD_COUNT_FMT = "共 %d 条指令"

    /** 单条指令的入口与超时：参数为入口文件、超时秒数 */
    const val EXT_DETAIL_CMD_ENTRY_FMT = "入口 %s · 超时 %ds"

    /** 区块标题：配置项 */
    const val EXT_DETAIL_SECTION_CONFIG = "配置项"

    /** 配置块说明：值存本机，运行时注入环境变量 */
    const val EXT_DETAIL_CONFIG_STORAGE_NOTE = "值存在本机，运行时以 BF_CFG_<name> 环境变量注入脚本；plugin.json 里不存值。"

    /** 下拉控件占位：尚未选择 */
    const val EXT_DETAIL_CONFIG_SELECT_EMPTY = "（未选择）"

    /** README 截断提示，接在正文末尾（自带前置换行） */
    const val EXT_DETAIL_README_TRUNCATED = "\n\n（已截断，完整内容见包目录）"

    /** 作用域：两处都能触发 */
    const val EXT_DETAIL_SCOPE_BOTH = "私聊 + 群聊"

    /** 作用域：仅群聊 */
    const val EXT_DETAIL_SCOPE_GROUP = "仅群聊"

    /** 作用域：仅私聊 */
    const val EXT_DETAIL_SCOPE_C2C = "仅私聊"

    // ==================== 试聊页（TestChatScreen） ====================

    /** 异常兜底文案：异常对象没有 message 时的占位 */
    const val TEST_NO_DETAIL = "无详情"

    /** 工具轨迹状态：工具真实执行且成功 */
    const val TEST_NOTE_OK = "真实执行成功"

    /** 工具轨迹状态：被 ASK 权限拦下，未执行 */
    const val TEST_NOTE_ASK_BLOCKED = "未执行：ASK 权限未授权"

    /** 工具轨迹状态：执行了但失败 */
    const val TEST_NOTE_FAILED = "真实执行失败"

    /** 入参打码后的值 */
    const val TEST_ARGS_REDACTED = "***已脱敏***"

    /** 未配置任何模型时，发送消息的错误气泡 */
    const val TEST_NO_MODEL_CONFIG = "还没有可用的模型配置，请先到「模型」页添加一个。"

    /** 调用抛出异常时的错误气泡 */
    const val TEST_THROWN = "调用抛出异常，未拿到回复。"

    /** 模型返回空内容时的错误气泡 */
    const val TEST_NO_REPLY = "模型没有返回内容（请求失败）。"

    /** 拿不到 HTTP 状态时的补充说明 */
    const val TEST_NO_HTTP_STATUS = "没有拿到 HTTP 状态，请到「日志」页看 Agent 标签下的记录。"

    /** 模型本轮只调用了工具、没有正文时的占位 */
    const val TEST_TOOLCALL_ONLY_BODY = "（本轮模型只做了工具调用，没有给正文）"

    /** 顶栏副标题 */
    const val TEST_SUBTITLE = "临时会话 · 不写记忆"

    /** 人设按钮：未选择时的文案 */
    const val TEST_PERSONA_NONE = "不用人设"

    /** 人设弹窗：不用人设一项的说明 */
    const val TEST_PERSONA_NONE_DESC = "只用通用助手提示词"

    /** 人设弹窗：人设项的元信息，参数为 temperature 与 maxTokens */
    const val TEST_PERSONA_META_FMT = "temperature %s · 上限 %d tokens"

    /** 模型按钮：未选择时的文案 */
    const val TEST_MODEL_PICK_REQUIRED = "选模型（必选）"

    /** 工具开关：已开启，参数为可见工具数量 */
    const val TEST_TOOLS_ON_FMT = "工具：开(%d)"

    /** 工具开关：未开启 */
    const val TEST_TOOLS_OFF = "工具：关"

    /** 风险确认：动作名 */
    const val TEST_ARM_ACTION = "开启工具真实执行"

    /** 风险确认：后果说明 */
    const val TEST_ARM_CONSEQUENCE = "开启后模型调用的 run_command 等工具会真实作用于这台设备，能读写本机文件、执行命令，不是模拟。"

    /** 风险确认：可见工具数量，参数为工具数 */
    const val TEST_ARM_FACT_TOOL_COUNT_FMT = "当前可见工具 %d 个"

    /** 风险确认：ASK 档说明 */
    const val TEST_ARM_FACT_ASK = "ASK 档工具会被拦下并返回确认码，不算执行"

    /** 风险确认：可撤销说明 */
    const val TEST_ARM_FACT_TOGGLE_OFF = "随时可以再点一次关闭"

    /** 警示条标题：工具已开启 */
    const val TEST_WARN_ARMED = "⚠ 工具会真的执行"

    /** 警示条标题：等待二次确认 */
    const val TEST_WARN_ARM_PENDING = "⚠ 再点一次确认开启工具"

    /** 警示条正文：工具已开启，参数为可见工具数量 */
    const val TEST_WARN_ARMED_DESC_FMT = "模型调用的命令、读写文件会真实作用于这台设备，不是模拟。当前可见 %d 个工具；ASK 档工具会被拦下并返回确认码，不算执行。"

    /** 警示条正文：等待二次确认 */
    const val TEST_WARN_ARM_PENDING_DESC = "开启后模型可以执行 run_command 等真实动作，可能改动磁盘内容。确认要测就再点一次按钮。"

    /** anthropic 协议提示：该分支不执行工具 */
    const val TEST_ANTHROPIC_NOTE = "当前模型是 anthropic 协议，AgentLoop 对这类模型走纯对话分支，工具不会被执行（这是现有实现，本页不绕过）。"

    /** 空态标题 */
    const val TEST_EMPTY_TITLE = "还没有对话"

    /** 空态说明 */
    const val TEST_EMPTY_DESC = "选好模型后直接发消息。开启工具时，每次回复下方能展开工具调用详情：工具名、入参、返回结果、耗时。"

    /** 输入框占位 */
    const val TEST_INPUT_HINT = "输入测试消息…"

    /** 发送按钮：请求进行中 */
    const val TEST_RUNNING = "运行中"

    /** 发送按钮：空闲 */
    const val TEST_SEND = "发送"

    /** 输入区下方说明：不写记忆、会写审计 */
    const val TEST_MEMORY_NOTE = "试聊不写 Memory（退出即丢）；每个工具调用会落一条审计，botId 标记为 test_chat，可在日志里筛出。"

    /** 人设弹窗标题 */
    const val TEST_PERSONA_PICK_TITLE = "选择人设（可空）"

    /** 模型弹窗标题：一个模型都没有 */
    const val TEST_NO_MODEL_TITLE = "还没有模型"

    /** 模型弹窗：空态说明 */
    const val TEST_NO_MODEL_HINT = "请先到模型页添加"

    /** 模型弹窗标题 */
    const val TEST_MODEL_PICK_TITLE = "选择模型（必选）"

    /** 空值占位 */
    const val TEST_EMPTY_VALUE = "（空）"

    /** 错误气泡里的明细标题 */
    const val TEST_ERROR_DETAIL_TITLE = "失败详情"

    /** 工具轨迹折叠行，参数为调用次数 */
    const val TEST_TRACE_COUNT_FMT = "工具调用 %d 次"

    /** 工具耗时合计，参数为毫秒 */
    const val TEST_TRACE_TOTAL_MS_FMT = "合计 %d ms"

    /** 本轮总耗时，参数为毫秒 */
    const val TEST_ELAPSED_FMT = "本轮总耗时 %d ms"

    /** 本轮总耗时（含工具调用），参数为毫秒与调用次数 */
    const val TEST_ELAPSED_WITH_TOOLS_FMT = "本轮总耗时 %d ms（含 %d 次工具调用）"

    /** 工具轨迹：入参标题 */
    const val TEST_TRACE_ARGS = "入参"

    /** 工具轨迹：成功时的结果标题 */
    const val TEST_TRACE_RESULT_OK = "返回结果"

    /** 工具轨迹：失败时的结果标题 */
    const val TEST_TRACE_RESULT_FAIL = "失败原因"
}