package com.ajx.botforge.ui.text

object Txt {
    const val OK = "确定"
    const val CANCEL = "取消"
    const val CONFIRM = "确认"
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
    const val DISABLED = "已禁用"
    const val LOADING = "加载中"
    const val EMPTY = "暂无数据"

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

    const val ONBOARD_TITLE = "初始配置"
    const val ONBOARD_DESC = "只需要三步：授权、填接口和密钥、起个名字。其余设置都能直接跟 AI 说，不用在菜单里翻。"
    const val ONBOARD_STEP1_TITLE = "授权并填入机器人凭据"
    const val ONBOARD_STEP1_DESC = "在 QQ 开放平台创建机器人应用，把 AppID 与 AppSecret 填进来，再按提示授予后台运行权限。"
    const val ONBOARD_STEP1_ACTION = "配置机器人"
    const val ONBOARD_STEP2_TITLE = "填接口地址和密钥"
    const val ONBOARD_STEP2_DESC = "填一个 OpenAI 兼容的接口地址和密钥，模型名从服务商给的列表里选一个即可。"
    const val ONBOARD_STEP2_ACTION = "配置模型"
    const val ONBOARD_STEP3_TITLE = "给它一个身份"
    const val ONBOARD_STEP3_DESC = "起个名字、选个说话风格就够了。想改得更细，直接跟它说，它会自己改自己的设置。"
    const val ONBOARD_STEP3_ACTION = "设定人设"
    const val ONBOARD_SKIP = "跳过，进入首页"
    const val ONBOARD_AFTER = "配好之后，插件、群管、禁言规则、欢迎词这些都不用在界面里找：直接跟 AI 说要什么，它自己改。"

    const val AUTH_OWNER_BOUND = "主人已绑定"
    const val AUTH_OWNER_NONE = "未绑定主人"
    const val AUTH_OWNER_NONE_HINT = "点击生成验证码完成绑定"
    const val AUTH_OWNER_SUMMARY = "%s · 管理员 %d 人"
    const val AUTH_ROLE_OWNER = "主人"
    const val AUTH_ROLE_ADMIN = "管理员"
    const val AUTH_ROLE_USER = "普通用户"
    const val AUTH_SCOPE_GLOBAL = "全局"
    const val AUTH_SCOPE_GROUP = "限群"

    const val PERM_SUB_OWNER = "主人与管理员"
    const val PERM_CODE_TITLE = "绑定验证码"
    const val PERM_CODE_EMPTY = "未生成验证码。生成后在手机 QQ 里私聊机器人发送该码即可完成绑定。"
    const val PERM_CODE_GENERATE = "生成验证码"
    const val PERM_CODE_REGENERATE = "重新生成"
    fun PERM_CODE_REMAIN(seconds: Long): String = "剩余有效期 $seconds 秒"
    const val PERM_CODE_EXPIRED = "验证码已过期，请重新生成"
    const val PERM_CODE_USAGE = "在手机 QQ 里私聊机器人，直接发送这 8 位验证码。验证码一次性使用，绑定成功后立即失效。"
    const val PERM_CODE_COPY = "复制验证码"
    const val PERM_ADMIN_TITLE = "管理员"
    const val PERM_ADMIN_EMPTY = "还没有管理员。可在 QQ 里用指令授予，也可在此移除已有管理员。"
    const val PERM_ADMIN_REMOVE = "移除"
    const val PERM_UNBIND = "解除主人绑定"
    const val PERM_UNBIND_TITLE = "确认解除主人绑定"
    const val PERM_UNBIND_BODY = "解除后，原主人将失去全部管理权限，需要重新生成验证码才能再次绑定。"
    const val PERM_CONFIRM = "确认解除"
    const val PERM_CANCEL = "取消"
    const val PERM_UNBIND_UNAVAILABLE = "当前未绑定主人，无需解除。"
    const val PERM_CONTACT_TITLE = "联系人"
    const val PERM_CONTACT_HINT = "以下联系人来自好友事件与私聊记录，仅登记身份。新记录默认不具备管理权限，需在此显式授权后才会写入。"
    const val PERM_CONTACT_GROUP_FRIEND = "新增好友"
    const val PERM_CONTACT_GROUP_UNFRIENDED = "已删除好友"
    const val PERM_CONTACT_GROUP_RECENT = "最近私聊"
    const val PERM_CONTACT_EMPTY = "暂无记录"
    fun PERM_CONTACT_HIDDEN(count: Int): String = "另有 $count 位联系人未展示"
    fun PERM_CONTACT_FIRST_SEEN(time: String): String = "首次发现 $time"
    fun PERM_CONTACT_LAST_SEEN(time: String): String = "最近联系 $time"
    const val PERM_CONTACT_GRANT = "授权为管理员"
    const val PERM_CONTACT_GRANT_TITLE = "授权为管理员"
    const val PERM_CONTACT_GRANT_CONFIRM = "确认授权"
    const val PERM_CONTACT_SCOPE_LABEL = "授权范围"
    const val PERM_CONTACT_SCOPE_GLOBAL = "全局管理员"
    const val PERM_CONTACT_SCOPE_GROUP = "仅本群管理员"
    const val PERM_CONTACT_GROUP_LABEL = "群 OpenID"
    const val PERM_CONTACT_GROUP_PLACEHOLDER = "填写该群的 OpenID"
    const val PERM_CONTACT_GROUP_HELPER = "授权范围为「仅本群管理员」时必填"
    const val PERM_CONTACT_GROUP_REQUIRED = "请填写群 OpenID"
    fun PERM_CONTACT_GRANT_FAILED(reason: String): String = "授权失败：$reason"
    const val PERM_NOTE_TITLE = "权限说明"
    const val PERM_NOTE_BODY = "主人拥有全部权限；管理员可执行管理类指令，但不能转移主人身份。权限校验在机器人侧进行，此处界面仅用于查看与撤销。"

    const val BOT_STATE_ONLINE = "在线"
    const val BOT_STATE_CONNECTING = "连接中"
    const val BOT_STATE_AUTHENTICATING = "鉴权中"
    const val BOT_STATE_RECONNECTING = "重连中"
    const val BOT_STATE_STOPPED = "已停止"
    const val BOT_STATE_ERROR = "异常"
    const val BOT_LABEL_HEARTBEAT = "心跳"
    const val BOT_LABEL_UPTIME = "在线"
    const val BOT_LABEL_RECONNECT = "重连"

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
    const val LINK_ABOUT = "关于"
    const val LINK_ABOUT_DESC = "版本信息、开源许可与第三方组件"
    const val LINK_PERMISSIONS = "权限"
    const val LINK_PERMISSIONS_DESC = "主人绑定与管理员管理"
    const val LINK_SETTINGS = "设置"
    const val LINK_SETTINGS_DESC = "主题、保活、日志、关于"

    const val HINT_REQUIRED = "必填"
    const val HINT_OPTIONAL = "选填"
    const val HINT_NO_PERMISSION = "当前账号无此权限"
    const val HINT_NEED_OWNER = "需要主人权限"
    const val HINT_FEATURE_UNAVAILABLE = "功能未启用"
    const val HINT_COPY_SUCCESS = "已复制到剪贴板"
    const val HINT_SAVE_SUCCESS = "已保存"
        const val HINT_DELETE_SUCCESS = "已删除"

    const val ERR_GENERIC = "操作失败"
    const val ERR_NETWORK = "网络请求失败"
    const val ERR_EMPTY_INPUT = "输入不能为空"
    const val ERR_INVALID_FORMAT = "格式不正确"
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

    const val PLUGIN_LOADED_FMT = "%d 个已加载"
    const val PLUGIN_EMPTY_TITLE = "未发现插件"
    const val PLUGIN_EMPTY_DESC = "插件目录：/data/data/com.ajx.botforge/files/plugins\n" +
            "每个插件为一个子目录，目录内需包含 plugin.json。\n" +
            "首次启动时自动生成 hello 示例插件。"
    const val PLUGIN_API_INCOMPATIBLE = "API 不兼容"
    const val PLUGIN_AUTHOR = "作者"
    const val PLUGIN_CMD_FMT = "指令 %d 条"

    const val PLUGIN_DETAIL_ENTRY = "详情"
    const val PLUGIN_DELETE = "删除"
    const val PLUGIN_ENABLED = "已启用"
    const val PLUGIN_DISABLED = "已禁用"
    const val PLUGIN_DISABLED_HINT = "禁用后指令不再响应，机器人也看不到它"
    const val PLUGIN_DELETE_TITLE = "删除插件"
    const val PLUGIN_DELETE_CONFIRM_FMT = "将删除插件「%s」（%s）的本地目录，包含其全部脚本与配置，此操作无法撤销。"
    const val PLUGIN_DELETED_FMT = "已删除插件「%s」。"
    const val PLUGIN_DELETE_FAILED_FMT = "删除失败：%s"
    const val PLUGIN_DETAIL_NOT_FOUND = "插件不存在或已删除。"
    const val PLUGIN_IMPORT = "导入插件"
    const val PLUGIN_LIST_EMPTY_TITLE = "暂无插件"

    const val LIST_EMPTY_PERSONA = "未配置人设"
    const val LIST_EMPTY_MODEL = "未配置模型"
    const val LIST_EMPTY_BOT = "未配置机器人"
    const val LIST_EMPTY_GROUP = "未登记群"
    const val LIST_COUNT_PERSONA_FMT = "%d 条"
    const val LIST_COUNT_MODEL_FMT = "%d 个"
    const val LIST_COUNT_GROUP_FMT = "%d 个群 · %d 个已启用"
    const val LIST_BOT_SUMMARY_FMT = "共 %d 个 · %d 个已启用"
    const val LIST_BOT_USED_FMT = "%d 个机器人引用"

    const val LOG_COUNT_FMT = "%d 条 · 上限 600"
    const val LOG_EMPTY = "无日志记录"
    const val LOG_ERROR_HINT_FMT = "存在 %d 条错误记录"

    const val CONFIRM_DELETE_PERSONA = "删除人设「%s」。此操作不可撤销。"
    const val CONFIRM_DELETE_MODEL = "删除模型「%s」。此操作不可撤销。"
    const val CONFIRM_DELETE_GROUP = "删除群「%s」。此操作不可撤销。"
    const val CONFIRM_DELETE_BOT = "删除机器人「%s」及其 %d 条群配置。此操作不可撤销。"
    const val CONFIRM_REF_PERSONA_FMT = "「%s」正被 %d 个机器人引用，删除后这些机器人将失去人设。"
    const val CONFIRM_REF_MODEL_FMT = "「%s」正被 %d 个机器人引用，删除后这些机器人将无法调用模型。"

    const val FIELD_APPID_HELP = "QQ 开放平台分配的 AppID，纯数字"
    const val FIELD_APPSECRET_HELP = "QQ 开放平台分配的 AppSecret"
    const val FIELD_BASEURL_HELP = "不含 /chat/completions，末尾斜杠自动去除"
    const val FIELD_APIKEY_HELP = "请求头 Authorization 使用的密钥"
    const val FIELD_MODEL_HELP = "请求体 model 字段的取值"
    const val FIELD_PROMPT_HELP = "作为 system prompt 发送给模型"
    const val FIELD_GROUPID_HELP = "群会话 OpenID，可在消息回调日志中获取"
    const val FIELD_NOTE_HELP = "备注名，仅本机可见"
    const val FIELD_TEMP_HELP = "取值 0 ~ 2，数值越大输出越发散"
    const val FIELD_TOKENS_HELP = "单条回复的最大 token 数"
    const val FIELD_TIMEOUT_HELP = "单次请求超时时间"
    const val FIELD_COOLDOWN_HELP = "同一用户两次响应的最短间隔"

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
    const val SAVE_BOTS_FAILED = "机器人配置写入失败，本次改动未保存"
    const val SAVE_PERSONAS_FAILED = "人设配置写入失败，本次改动未保存"
    const val SAVE_MODELS_FAILED = "模型配置写入失败，本次改动未保存"
    const val CONFIG_LOAD_PARSE_FAILED_DETAIL = "配置内容无法解析（%s %s）"
    const val CONFIG_LOAD_READ_FAILED_DETAIL = "配置读取失败（%s %s）"
    const val CONFIG_SAVE_BLOCKED = "「%s」读取失败且尚未确认处理，本次改动未写入"
    const val CONFIG_ERROR_TITLE = "配置读取异常"
    const val CONFIG_ERROR_DESC_FMT = "「%s」读取失败，已保留原文件，写入操作已暂停"
    const val CONFIG_ERROR_DESC_NONE = "配置读取正常"
    const val CONFIG_ERROR_ACTION = "处理"
    const val CONFIG_ERROR_DIALOG_TITLE = "配置读取异常"
    const val CONFIG_ERROR_REASON_FMT = "失败原因：%s"
    const val CONFIG_ERROR_SECTION_FMT = "涉及配置：%s"
    const val CONFIG_ERROR_BACKUP_FMT = "原始内容副本：%s"
    const val CONFIG_ERROR_BACKUP_NONE = "原始内容副本：未能写入，原文件仍保留在原位置"
    const val CONFIG_ERROR_NOTICE = "为避免覆盖原配置，本次读取失败期间不会写入默认值，也不会保存改动。" +
            "请先导出下方副本核对内容，确认后再解除写入限制。"
    const val CONFIG_ERROR_EXPORT = "导出副本"
    const val CONFIG_ERROR_EXPORT_NONE = "无可导出的副本"
    const val CONFIG_ERROR_EXPORT_SUBJECT = "BotForge 损坏配置副本"
    const val CONFIG_ERROR_EXPORT_CHOOSER = "导出损坏配置副本"
    const val CONFIG_ERROR_ACK = "确认已处理"
    const val CONFIG_ERROR_ACK_NONE = "当前没有待处理的读取异常"
    const val CONFIG_ERROR_REPLY_FMT = "配置读取异常，本次消息未处理：%s"

    const val BOT_LIST_EMPTY_TITLE = "未配置机器人"
    const val BOT_LIST_EMPTY_DESC = "添加 QQ 开放平台机器人应用，填写 AppID 与 AppSecret 后接入"
    const val BOT_DELETE_TITLE = "删除机器人"
    const val BOT_APPID_FMT = "AppID %s"
    const val BOT_NO_GROUP = "未配置群"
    const val BOT_MISSING_FMT = "缺少%s"
    const val BOT_MANAGE_GROUP = "群管理"
    const val LABEL_PERSONA = "人设"
    const val LABEL_MODEL = "模型"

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

    const val MODEL_TITLE = "模型"
    const val MODEL_EMPTY_TITLE = "未配置模型"
    const val MODEL_EMPTY_DESC = "支持本机反代、官方接口与本地模型，统一使用 OpenAI 兼容协议"
    const val MODEL_NEW = "新建模型"
    const val MODEL_DELETE_TITLE = "删除模型"
    const val MODEL_SUMMARY_FMT = "协议 %s · 超时 %ds · 上限 %d 字"
    const val MODEL_KEY_MISSING = "密钥未配置"
    const val MODEL_KEY_SAVED = "密钥已保存"

    const val GROUP_TITLE = "群配置"
    const val GROUP_EMPTY_TITLE = "未配置群"
    const val GROUP_EMPTY_DESC = "配置群后，机器人在该群响应 @ 消息。\n群 OpenID 可从消息回调日志获取。"
    const val GROUP_ADD = "添加群"
    const val GROUP_EDIT = "编辑群"
    const val GROUP_DELETE_TITLE = "删除群配置"
    const val GROUP_UNTITLED = "未命名群"
    const val GROUP_COOLDOWN_FMT = "冷却 %ds"
    const val GROUP_OPENID_REQUIRED = "group_openid 为必填项"
    const val GROUP_OPENID_DUPLICATE_FMT = "group_openid「%s」已被另一条群配置占用（备注「%s」），请换一个 ID"
    const val GROUP_OPENID_LABEL = "group_openid"
    const val GROUP_OPENID_PLACEHOLDER = "群会话 OpenID"
    const val GROUP_NOTE_LABEL = "备注名"
    const val GROUP_NOTE_PLACEHOLDER = "备注名称"
    const val GROUP_COOLDOWN_LABEL = "冷却秒数"
    const val GROUP_COOLDOWN_PLACEHOLDER = "单位 秒"
    const val GROUP_TOGGLE_ENABLED = "启用"
    const val GROUP_TOGGLE_REQUIRE_AT = "仅响应 @ 消息"

    const val GROUP_TOGGLE_VOICE = "语音回复"
    const val GROUP_TOGGLE_MEME = "发表情包"

    const val MSG_AT_ONLY = "（@ 了我）"

    const val GROUP_STATE_UNOBSERVED = "未观察到"
    const val GROUP_STATE_LEFT = "已退群"
    const val GROUP_STATE_OFF = "只收不回"
    const val GROUP_STATE_LISTEN = "只接 @"
    const val GROUP_STATE_MUTED = "只听不说"
    const val GROUP_STATE_QUIET = "静音时段"
    const val GROUP_STATE_REPLY = "会接话"

    const val GROUP_REPLY_TITLE = "接话频率"
    const val GROUP_REPLY_DESC = "@ 机器人时一定回，这里管的是没 @ 的时候。"
    const val GROUP_REPLY_AT_NOTE = "被 @ 时总会回，不受这里影响"
    const val GROUP_REPLY_MUTED = "只听不说"
    const val GROUP_REPLY_RARE = "很少接"
    const val GROUP_REPLY_LOW = "偶尔接"
    const val GROUP_REPLY_HALF = "一半左右"
    const val GROUP_REPLY_MOST = "大多数接"
    const val GROUP_REPLY_ALL = "每条都接"
    const val GROUP_REPLY_SUB_MUTED = "消息照常记进上下文，不回复"
    const val GROUP_REPLY_SUB_RARE = "每 10 条接 1 条"
    const val GROUP_REPLY_SUB_LOW = "每 10 条接 3 条"
    const val GROUP_REPLY_SUB_HALF = "每 10 条接 5 条"
    const val GROUP_REPLY_SUB_MOST = "每 10 条接 8 条"
    const val GROUP_REPLY_SUB_ALL = "除非静音，否则都接"
    const val GROUP_REPLY_FMT = "接话：%s"

    const val GROUP_QUIET_TITLE = "静音时段"
    const val GROUP_QUIET_PLACEHOLDER = "22:00-07:00"
    const val GROUP_QUIET_HINT = "留空不静音。这段时间只收消息不接话，被 @ 依旧回。"

    const val GROUP_SUMMARY_FMT = "%s · %s"
    const val GROUP_SUMMARY_PLAIN = "按默认节奏接话"
    const val GROUP_SPEECH_PREVIEW_FMT = "收到「%s」时：%s"
    const val GROUP_SPEECH_PREVIEW_AT = "会回"
    const val GROUP_SPEECH_PREVIEW_QUIET = "不回（静音时段）"
    const val GROUP_SPEECH_PREVIEW_OFF = "不回（未启用）"
    const val GROUP_SPEECH_PREVIEW_AT_ONLY = "不回（本群只接 @）"
    const val GROUP_SPEECH_PREVIEW_MUTED = "不回（只听不说）"

    const val GROUP_SPEECH_PREVIEW_QUIET_SUFFIX = "，%s 静音"

    const val LOG_SOURCE_ALL = "全部来源"

    const val GROUP_EVENT_OPENID_FMT = "%s，群 OpenID: %s"
    const val GROUP_EVENT_NO_OPENID_FMT = "%s，事件未带群 OpenID（群标识缺失）"
    const val GROUP_EVENT_OP_MEMBER_FMT = "操作者 OpenID: %s"
    const val GROUP_EVENT_OP_MEMBER_MISSING = "操作者 OpenID 缺失"

    const val GROUP_ROBOT_ADDED = "机器人加入群"
    const val GROUP_ROBOT_ADDED_HINT = "这个群还没启用，可在下面「已发现的群」里一键启用"
    const val GROUP_ALLMSG_ON_FMT = "群 %s 已开启「接收全部消息」，非 @ 消息也会到达"
    const val GROUP_ALLMSG_OFF_FMT = "群 %s 关闭了「接收全部消息」，平台只推送 @ 机器人的消息"
    const val GROUP_ALLMSG_OFF_HINT = "平台侧未开启「接收全部消息」，非 @ 消息根本不会推送过来。到 QQ 开放平台为该群打开后再试。"
    const val GROUP_ALLMSG_UNKNOWN_HINT = "还没收到过这个群的全量消息开关状态；群里不 @ 就不回复，多半是平台侧没开「接收全部消息」。"
    const val GROUP_LAST_SKIP_FMT = "最近 %s 收到 %d 条 · %s"
    const val GATE_REASON_AT = "被 @"
    const val GATE_REASON_QUIET = "静音时段"
    const val GATE_REASON_OTHER_AT = "@ 了别人"
    const val GATE_REASON_SAMPLED_OUT = "未命中概率"
    const val GATE_REASON_SAMPLED_IN = "命中概率"
    const val GATE_REASON_ALWAYS = "全量回复"
    const val GATE_REASON_GROUP_OFF = "群未启用"
    const val GATE_REASON_REQUIRE_AT = "仅接 @"
    const val GATE_REASON_SPACING = "刚回过一句"
    const val GATE_REASON_MUTED = "只听不说"
    const val GROUP_ROBOT_REMOVED = "机器人离开群"
    const val GROUP_EVENT_REGISTERED = "已写入发现记录"
    const val GROUP_EVENT_REGISTER_SKIPPED = "群 OpenID 缺失，未写入发现记录"
    const val GROUP_EVENT_REGISTER_FAILED = "写入发现记录失败"
    const val GROUP_LEFT_IGNORE = "机器人已离开该群，不参与响应"

    const val LOG_TITLE = "运行日志"
    const val LOG_TAILING_ON = "暂停跟随"
    const val LOG_TAILING_OFF = "继续跟随"
    const val LOG_LEVEL_ALL = "全部"
    const val LOG_LEVEL_INFO = "信息"
    const val LOG_LEVEL_WARN = "警告"
    const val LOG_LEVEL_ERROR = "错误"
    const val LOG_EMPTY_DESC = "服务启动后，连接、消息处理与模型调用记录显示在此处"
    const val LOG_CLEAR = "清空"
    const val FIELD_APPID_LABEL = "AppID"
    const val FIELD_APPSECRET_LABEL = "AppSecret"
    const val BOT_ENABLED_DESC = "服务启动时建立连接"
    const val BOT_DISABLED_DESC = "服务跳过此机器人"
    const val BOT_INTENTS_DESC = "基础位为 GROUP_AND_C2C_EVENT（1<<25），开启群成员变动事件后叠加 1<<24。" +
            "旧版本写入 1174409216，含 3 个无权限位，" +
            "会导致网关在 Identify 后立即断开，因此该项不开放手工填写。"
    const val BOT_CREATE = "创建机器人"
    const val BOT_SAVE = "保存修改"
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
    const val BOT_PAUSED_DESC = "已手动停止，不参与自动拉起"
    const val BOT_OFFLINE_DESC = "服务未运行，机器人不响应消息"
    const val ISSUE_NO_NOTIFY = "通知权限未授予，后台运行受限"
    const val CD_HIDE = "隐藏"
    const val CD_SHOW = "显示"
    const val CHAR_COUNT_FMT = "%d 字"
    const val BOT_STATE_PAUSED = "已暂停"
    const val BOT_STATE_OFFLINE = "离线"
    const val BOT_HINT_ONLINE = "服务运行中，机器人正常响应"
    const val BOT_HINT_CONNECTING = "正在建立网关连接"
    const val BOT_HINT_RECONNECTING = "连接中断，正在自动重连"
    const val BOT_HINT_ERROR = "连接异常，需要处理"

    const val TERM_SUB_RUNNING = "会话运行中"

    const val TERM_SUB_IDLE = "会话未启动"

    const val TERM_UNPACKING = "正在解包运行环境"

    const val TERM_UNPACK_FAILED = "运行环境解包失败"

    const val TERM_NO_BINARY = "缺少运行环境组件"

    const val TERM_NO_BINARY_DESC = "点「安装内置环境」从安装包内解出 Linux 用户空间（Termux 布局）；点「跳过」则只在 Android 本机执行命令。"

    const val TERM_EMPTY = "点击下方启动按钮开启会话"

    const val TERM_NOT_INSTALLED = "运行环境尚未安装"

    const val TERM_INSTALL = "安装内置环境"

    const val TERM_INSTALL_AGAIN = "改为安装内置环境"

    const val TERM_SKIP = "跳过"

    const val TERM_SKIPPED_TITLE = "当前使用 Android 本机环境"

    const val TERM_SKIPPED_DESC = "未安装 Linux 环境。机器人执行终端命令时只在本机 sh 中运行，" +
        "可以使用 ls、cat、pm、am 等系统命令，但没有 apt/pkg、python3、git 这类 Linux 工具。"

    const val TERM_START_FAILED = "会话启动失败"

    const val TERM_START = "启动会话"

    const val TERM_RESTART = "重启会话"

    const val TERM_CLEAR = "清屏"

    const val TERM_SEND = "发送"

    const val TERM_INPUT_HINT = "输入命令"

    fun TOOL_SUB(count: Int): String = "已安装 $count 个"

    const val TOOL_REFRESH = "刷新"

    const val TOOL_INTRO_TITLE = "工具包机制"

    const val TOOL_INTRO_DESC = "工具包由一份清单与一个入口脚本组成，在应用内置的 Linux 环境中执行。界面按清单自动生成参数表单，参数以环境变量传入脚本，标准输出作为结果显示。"

    const val TOOL_SECURITY_NOTE = "工具包脚本以应用自身权限运行，可读写共享存储与应用私有目录。应用不提供沙箱隔离，启用前请确认来源可信。"

    const val TOOL_DIR_NOTE = "工具包目录：/data/data/com.ajx.botforge/files/plugins"

    const val TOOL_EMPTY_TITLE = "尚无工具包"

    const val TOOL_EMPTY_DESC = "将工具包目录放入上述路径后点击刷新"

    const val TOOL_RISKY = "高风险"

    const val TOOL_UNKNOWN = "未标注"

    fun TOOL_META(version: String, author: String, timeout: Int): String =
        "v$version · $author · 超时 ${timeout}s"

    const val TOOL_RUN = "执行"

    const val TOOL_RUNNING = "执行中"

    const val TOOL_CLEAR_RESULT = "清空结果"

    const val TOOL_NO_OUTPUT = "无输出"

    fun TOOL_RESULT_META(exitCode: Int, durationMs: Long): String =
        "退出码 $exitCode · ${durationMs}ms"

    const val PKG_TITLE = "工具包"

    const val PKG_BACK = "返回"

    const val PKG_SUMMARY_FMT = "当前 %d / %d 个包启用，模型可见 %d 个工具。"

    const val PKG_SUMMARY_NOTE = "改动立即生效，无需重启。"

    const val PKG_ASK_NOTE = "「需确认」的工具在列表里对模型可见，但调用前会暂停当前轮次并等待主人确认：" +
        "模型不会直接执行，也不会拿到任何执行结果。" +
        "由主人发送「/确认 <码>」放行、发送「/拒绝 <码>」拒绝，确认码 60 秒内有效。" +
        "确认后同一轮原地继续执行并把真实结果回给模型；拒绝或超时则以「未执行」收尾，模型据此如实回复。" +
        "确认一次后，同一会话内该工具不再重复询问；授权只保存在应用进程内，应用重启后需重新确认。" +
        "「允许」表示不做这一步拦截；「已禁用」表示把该工具从模型的可见列表里整项移除。"

    const val PKG_CORE_LOCKED_SUFFIX = "（核心包不可整体关闭；包内每个工具仍可单独设为需确认或已禁用）"

    const val PKG_LOCKED = "包不可关闭"

    const val PKG_DISABLED_NOTE_FMT = "此包已关闭，%d 个工具都不会交给模型。"

    const val PKG_TOOLS_PERM_FMT = "%d 个工具的权限"

    const val PKG_COLLAPSE = "收起"

    const val PKG_EXPAND = "展开"

    const val PKG_MODIFIED = "已改动"

    const val SET_SECTION_APPEARANCE = "外观"

    const val SET_SECTION_RUNTIME = "运行"

    const val SET_SECTION_CAPABILITY = "能力"

    const val SET_SECTION_MEMORY = "记忆"

    const val SET_SECTION_KEEPALIVE = "保活与权限"

    const val SET_SECTION_SECURITY = "安全"

    const val SET_SECRET_STORE_TITLE = "密钥存储"

    const val SET_SECRET_STORE_STATE_SECURE = "安全存储"

    const val SET_SECRET_STORE_STATE_PLAINTEXT = "明文降级"

    const val SET_SECRET_STORE_DESC_SECURE = "密钥经 Android Keystore 加密后写入应用私有目录，" +
        "备份与迁移规则已排除密钥文件。"

    const val SET_SECRET_STORE_DESC_PLAINTEXT = "当前为明文存储，设备被 root、备份被导出或文件被直接读取时可获取密钥。" +
        "系统 Keystore 不可用，应用无法改为加密存储。"

    const val SET_SECTION_MAINTENANCE = "维护"

    const val SET_BOOT_TITLE = "开机自启"

    const val SET_BOOT_DESC = "系统启动后自动拉起机器人服务"

    const val SET_KEEPALIVE_TITLE = "后台保活"

    const val SET_KEEPALIVE_DESC = "服务被系统回收后尝试重启"

    const val SET_AUTORESTART_TITLE = "自动拉起服务"

    const val SET_AUTORESTART_DESC_ON = "服务停止后会被自动重新启动（含划掉任务、被系统回收）"

    const val SET_AUTORESTART_DESC_OFF = "已关闭：服务停止后保持停止，只有手动点「启动服务」才会运行"

    const val SET_LOG_TITLE = "写入运行日志"

    const val SET_LOG_DESC = "关闭后不再记录新的日志条目"

    const val SET_SEARCH_TITLE = "联网搜索"

    const val SET_SEARCH_DESC = "允许模型在回答前检索网络内容"

    const val SET_SEARCH_TRIGGER = "搜索触发方式"

    const val SET_SEARCH_MODE_MODEL_DESC = "模型自主决定是否搜索"

    const val SET_SEARCH_MODE_KEYWORD_DESC = "关键词命中即搜索"

    const val SET_AGENT_TITLE = "工具调用"

    const val SET_AGENT_DESC = "允许模型自主调用内置工具执行任务"

    const val SET_TOOL_ROUNDS_TITLE = "工具轮数上限"

    const val SET_TOOL_ROUNDS_DESC = "单次对话最多连续调用几轮工具，默认 4。" +
        "调小省 token，调大能处理更复杂的任务"

    const val SET_PKG_ENTRY_TITLE = "工具包与权限"

    const val SET_PKG_LOADING = "正在加载工具包…"

    const val SET_PKG_SUMMARY_FMT = "%d 个包 · 模型当前可见 %d 个工具"

    const val SET_WS_TITLE = "命令路径限制（非沙箱）"

    const val SET_WS_DESC_FMT = "开启后，命令里出现的绝对路径与 cd 目标必须位于 %s 之内，" +
        "越界或无法判定的写法会在执行前被拒绝。该限制只比对命令文本中的路径，" +
        "不改变容器权限，也不构成安全沙箱：变量拼接、由脚本自行生成的路径、" +
        "以及下载后执行的程序都可以绕开这项比对。它的用途是减少误操作，不能用来隔离不受信任的代码。" +
        "默认关闭。"

    const val SET_STORAGE_TITLE = "容器存储隔离"

    const val SET_STORAGE_DESC = "开启后容器只挂载应用私有工作区，" +
        "看不到整个 /storage/emulated/0；/sdcard 指向工作区本身。" +
        "这是挂载级隔离，改完需重开终端会话。默认关闭。"

    const val SET_EXPORT_TITLE = "导出配置模板"

    const val SET_EXPORT_DESC = "把人设、模型、工具包偏好导出成一份 JSON 分享包。" +
        "apiKey 不会包含在内，收件人需自己填。"

    const val SET_IMPORT_TITLE = "导入配置模板"

    const val SET_IMPORT_DESC = "选择一份 .json 分享包。只新增不覆盖：已存在的同名项会跳过并列出原因。"

    const val SET_TESTCHAT_TITLE = "试聊（测试工具调用）"

    const val SET_TESTCHAT_DESC = "选人设 + 模型直接对话，看每次工具调用的入参、结果与耗时。" +
        "不需要配置 QQ 机器人。工具会真实执行。"

    const val SET_TERM_TITLE = "终端环境"

    const val SET_TERM_MODE_INTERNAL = "内置 Termux · 模型可执行 bash / curl / pkg install"

    const val SET_TERM_MODE_SKIPPED = "已跳过 · 模型只能执行 Android 自带命令"

    const val SET_TERM_MODE_UNSET = "未配置 · 建议选择一种方式"

    const val SET_MEMORY_ENTRY_DESC = "按会话查看本地记忆占用、轮数与最近对话"

    const val SET_BATTERY_TITLE = "电池白名单"

    const val SET_BATTERY_DESC = "避免系统在息屏后杀掉服务"

    const val SET_OVERLAY_TITLE = "悬浮窗权限"

    const val SET_OVERLAY_DESC = "用于展示运行状态浮层"

    const val SET_SHIZUKU_DESC = "一键放开后台限制"

    const val SET_RELOAD_TITLE = "重载机器人"

    const val SET_RELOAD_DESC = "重新读取配置并重建网关连接"

    const val SET_THEME_TITLE = "主题"

    const val SET_THEME_DESC = "跟随系统会随系统明暗自动切换"

    const val SET_ACTION_MANAGE = "管理"

    const val SET_ACTION_EXPORT = "导出"

    const val SET_ACTION_IMPORT = "导入"

    const val SET_ACTION_TESTCHAT = "试聊"

    const val SET_ACTION_REINSTALL = "重装"

    const val SET_ACTION_CONFIG = "配置"

    const val SET_ACTION_GOTO_SETTINGS = "去设置"

    const val SET_ACTION_GRANT = "去授权"

    const val SET_ACTION_RELOAD = "重载"

    const val SET_EXPORT_SUBJECT = "BotForge 配置模板"

    const val SET_EXPORT_CHOOSER = "分享配置模板"

    const val SET_EXPORT_WRITE_FAILED = "写文件失败："

    const val SET_IMPORT_READ_FAILED = "读取所选文件失败："

    const val SET_BUNDLE_FAILED = "失败："

    const val SET_BUNDLE_IMPORTED = "已导入。"

    const val SET_BUNDLE_EXPORTED_FMT = "已生成 %s，已打开系统分享。"

    const val SET_READ_URI_FAILED = "contentResolver 无法打开所选文件"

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

    const val MEM_SUBTITLE = "本地对话记忆与会话占用"

    const val MEM_REFRESH = "刷新"

    const val MEM_EMPTY_TITLE = "暂无本地记忆"

    const val MEM_EMPTY_DESC = "机器人收到消息并开启记忆后，这里会按会话列出对话记录"

    const val MEM_SUMMARY_FMT = "%d 个会话 · 共 %d 轮 · %s"

    const val MEM_SUMMARY_SUB_FMT = "累计 %d 条消息"

    const val MEM_BOT_COUNT_FMT = "%d 个会话"

    const val MEM_SCENE_GROUP = "群聊"

    const val MEM_SCENE_C2C = "私聊"

    const val MEM_EXPAND = "预览"

    const val MEM_COLLAPSE = "收起"

    const val MEM_ROW_META_FMT = "%d 轮 · %d 条 · %s"

    const val MEM_LAST_UPDATED_FMT = "最后更新 %s"

    const val MEM_KEY_LABEL = "存储键"

    const val MEM_PREVIEW_EMPTY = "该会话尚无对话记录"

    const val MEM_ROLE_USER = "用户"

    const val MEM_ROLE_BOT = "机器人"

    const val MEM_CLEAR_ONE = "清空该会话"

    const val MEM_CLEAR_ONE_DESC = "该会话的全部本地对话记忆会被删除，模型将不再记得此前聊过什么。删除后无法恢复。"

    const val MEM_FACT_BOT = "机器人"

    const val MEM_FACT_PEER = "会话对象"

    const val MEM_FACT_LOST_FMT = "将失去 %d 轮对话、%d 条消息，释放 %s"

    const val MEM_CLEAR_ALL = "清空全部记忆"

    const val MEM_CLEAR_ALL_DESC = "所有机器人的全部本地对话记忆都会被删除。机器人配置、人设、群白名单不受影响，但每段对话的上下文将从零开始。"

    const val MEM_FACT_ALL_SESSIONS_FMT = "涉及 %d 个会话"

    const val MEM_FACT_ALL_ROUNDS_FMT = "共 %d 轮对话"

    const val MEM_FACT_ALL_SIZE_FMT = "共占用 %s"

    const val MEM_FACT_ALL_SCOPE = "影响范围：本机全部机器人与全部群聊、私聊会话"

    const val MEM_LIMIT_HINT = "每个会话最多保留最近 120 条消息，超出后最早的记录被自动丢弃。清空只删本地记忆文件，不影响机器人配置与人设。"

    const val CAP_SUBTITLE = "当前可用的工具与权限档"

    const val CAP_EMPTY_TITLE = "未发现可用工具"

    const val CAP_EMPTY_DESC = "内置工具包尚未注册。可点右上角刷新重试，或重启应用后重新进入"

    const val CAP_OVERVIEW_FMT = "已启用 %d 个包 · 共 %d 个工具 · 其中 %d 个需要确认"

    const val CAP_OVERVIEW_SUB = "「需确认」的工具调用前会暂停当前轮次并等待确认，不会直接执行；主人发送「/确认 <码>」后同一轮自动继续执行"

    const val CAP_LOCKED = "核心包不可整体关闭，包内工具仍可单独设为需确认或已禁用"

    const val CAP_TOOL_COUNT_FMT = "%d 个工具"

    const val CAP_PERM_ALLOW = "允许"

    const val CAP_PERM_ASK = "需确认"

    const val CAP_PERM_DENY = "已禁用"

    const val CAP_PKG_OFF_NOTE_FMT = "此包已禁用，包内 %d 个工具都不会交给模型"

    const val CAP_DENY_NOTE_FMT = "其中 %d 个工具已禁用，不会交给模型"

    const val CAP_ASK_NOTE = "「需确认」的工具仍会出现在模型可见的工具列表里，但执行前会暂停当前轮次等待主人确认：确认后同一轮原地继续执行，拒绝或超时则记录为未执行。"

    const val CAP_READONLY_NOTE = "本页只读。开关包与调整单个工具的权限在 设置 → 工具包与权限，改动立即生效。"

    const val CAP_ENTRY_DESC = "只读查看当前启用的包与工具，以及每个工具的权限档"

    const val CAP_ENTRY_ACTION = "查看"

    const val AUDIT_ENTRY_DESC = "查看模型调用过哪些工具、每次决策与结果"

    const val AUDIT_ENTRY_ACTION = "查看"

    const val AUDIT_SUBTITLE_FMT = "共 %d 条记录"

    const val AUDIT_FILTER_ALL_FMT = "全部 %d"

    const val AUDIT_FILTER_ALLOW_FMT = "放行 %d"

    const val AUDIT_FILTER_ASK_FMT = "待确认 %d"

    const val AUDIT_FILTER_DENY_FMT = "拒绝 %d"

    const val AUDIT_DECISION_ALLOW = "放行"

    const val AUDIT_DECISION_ASK_OK = "确认同意"

    const val AUDIT_DECISION_ASK_DENY = "确认拒绝"

    const val AUDIT_DECISION_ASK_PENDING = "待确认"

    const val AUDIT_DECISION_ALLOW_FAILED = "放行后执行失败"

    const val AUDIT_ERROR_ASK_PENDING = "需用户确认，本次未执行"

    const val AUDIT_ERROR_ASK_TIMEOUT = "确认超时，本次未执行"

    const val ASK_PENDING_SENT = "确认卡片已发出，正在等待用户确认"

    const val AUDIT_ERROR_ASK_DENIED = "用户已拒绝，本次未执行"

    const val AUDIT_ERROR_DENIED = "工具已被禁用，本次未执行"

    const val AUDIT_ERROR_PACKAGE_OFF_FMT = "工具所属包「%s」已关闭，本次未执行"

    const val AUDIT_NO_EXCEPTION_DETAIL = "无详情"

    const val AUDIT_DECISION_BLOCKED = "已拦截"

    const val AUDIT_DECISION_UNKNOWN = "未知决策"

    const val AUDIT_RESULT_SUCCESS = "成功"

    const val AUDIT_RESULT_FAILED = "失败"

    const val AUDIT_FAIL_NO_REASON = "执行失败，工具未提供原因"

    const val AUDIT_RESULT_BLOCKED = "未执行"

    const val AUDIT_RESULT_DENIED = "已拒绝"

    const val AUDIT_RESULT_PENDING = "待确认"

    const val AUDIT_SOURCE_FMT = "%s · %s · %s"

    const val AUDIT_COST_FMT = "%d ms"

    const val AUDIT_UNKNOWN_TOOL = "未知工具"

    const val AUDIT_UNKNOWN_BOT = "未知机器人"

    const val AUDIT_NO_USER = "无发起人"

    const val AUDIT_NO_EXIT = "不适用"

    const val AUDIT_BUILTIN_PACKAGE = "内置工具"

    const val AUDIT_LABEL_SCENE = "场景"

    const val AUDIT_LABEL_USER = "发起人"

    const val AUDIT_LABEL_PACKAGE = "来源包"

    const val AUDIT_LABEL_EXIT = "退出码"

    const val AUDIT_EMPTY_TITLE = "暂无审计记录"

    const val AUDIT_EMPTY_DESC = "工具调用发生后，这里会显示时间、来源、决策与参数摘要。审计文件按天存放在应用私有目录，不会被普通日志清理。"

    const val AUDIT_EMPTY_FILTER_TITLE = "当前筛选无记录"

    const val AUDIT_EMPTY_FILTER_DESC = "已加载的记录中没有匹配该决策类型的条目。切回「全部」可查看全部记录。"

    const val ARGS_JSON_INVALID = "参数不是合法 JSON，本次调用未执行。"
    const val ARGS_JSON_BROKEN = "模型返回的工具参数无法解析为 JSON 对象"
    const val ARGS_JSON_RETRY_HINT = "请重新生成一份完整的 JSON 对象参数后再发起调用，不要省略引号或括号。"
    const val ARGS_SCHEMA_INVALID = "参数未通过该工具的参数声明校验，本次调用未执行。"
    const val ARGS_SCHEMA_RETRY_HINT = "请按工具声明的参数列表修正后重试，未声明的字段不要传。"

    fun ARGS_FIELD_FMT(field: String, expected: String, actual: String): String =
        "字段「$field」不符合声明：要求 $expected，实际 $actual。"

    const val ARGS_BAD_JSON_FMT = "模型返回的工具参数无法解析为 JSON 对象（%s）。"

    const val NAV_DASHBOARD = "首页"

    const val NAV_CAPABILITIES = "能力"

    const val NAV_LOGS = "日志"

    const val NAV_SETTINGS = "设置"

    const val EXT_TITLE = "扩展中心"

    const val EXT_SUBTITLE = "插件与工具包"

    const val EXT_LOADING = "加载中"

    const val EXT_EMPTY_TITLE = "还没有任何扩展"

    const val EXT_EMPTY_DESC = "插件目录里没有 plugin.json，工具包注册表也是空的。放一个插件进去，或重进一次设置页让内置工具包重新注册。"

    const val EXT_EMPTY_ICON = "◎"

    const val EXT_OVERVIEW_FMT = "插件 %d 个 · 工具包 %d 个 · 共 %d 个工具"

    const val EXT_OVERVIEW_SUB = "插件靠聊天指令触发；工具包由模型直接调用。两者互不包含。"

    const val EXT_SECTION_PLUGIN = "插件"

    const val EXT_PLUGIN_DESC = "由使用者编写的脚本，经聊天指令触发，在内置 Linux 环境执行。"

    const val EXT_PLUGIN_EMPTY_TITLE = "没有插件"

    const val EXT_PLUGIN_EMPTY_DESC = "插件目录里没有可用的 plugin.json。"

    const val EXT_SECTION_ICON = "○"

    const val EXT_PLUGIN_ROW_FMT = "v%s · %d 条指令"

    const val EXT_PLUGIN_ROW_UI_FMT = "v%s · %d 个面板动作"

    const val EXT_MANAGE_PLUGIN = "管理插件"

    const val EXT_SECTION_PACKAGE = "工具包"

    const val EXT_PACKAGE_DESC = "给 AI 模型直接调用的工具，按 ALLOW/ASK/DENY 分档管控"

    const val EXT_PACKAGE_EMPTY_TITLE = "没有工具包"

    const val EXT_PACKAGE_EMPTY_DESC = "工具包注册表是空的，模型目前没有任何可调用的工具。"

    const val EXT_PACKAGE_ROW_FMT = "%d 个工具"
    const val EXT_MANAGE_PACKAGE = "管理工具包"

    const val EXT_ENTRY_DESC = "插件与工具包统一入口，先说清楚两者区别"

    const val EXT_ENTRY_ACTION = "打开"

    const val DASH_CONSOLE_SUBTITLE = "机器人托管控制台"

    const val DASH_STOP_CONSEQUENCE = "停止后所有机器人立即断开连接，QQ 侧不会再收到回复；" +
        "机器人配置不会丢失，重新启动即可恢复。"

    const val DASH_FACT_ONLINE_FMT = "当前在线 %d 个机器人"

    const val DASH_FACT_UPTIME_FMT = "本次已运行 %s"

    const val DASH_SECTION_BOTS_FMT = "机器人 · %d/%d"

    const val DASH_UNTITLED = "未命名"

    const val DASH_EVENTS_EMPTY_HINT = "暂无事件。服务运行后这里会滚动显示最新日志。"

    const val DASH_ONBOARD_CHECK_PERM = "一键检查权限"

    const val DASH_ONBOARD_SKIP = "跳过引导，直接进首页"

    const val DASH_BOTS_EMPTY_TITLE = "还没有机器人"

    const val DASH_TIMES_FMT = "%d 次"

    const val TITLE_TOKEN_STATS = "Token 统计"

    const val TOKEN_STATS_ENTRY_DESC = "输入、输出、缓存与推理用量"

    const val TOKEN_STATS_SUBTITLE_FMT = "累计 %d 次调用"

    const val TOKEN_STATS_TOTAL_LABEL = "总 Token"

    const val TOKEN_STATS_CALLS_FMT = "%d 次调用 · %d 次失败"

    const val TOKEN_STATS_METRIC_INPUT = "输入"

    const val TOKEN_STATS_METRIC_OUTPUT = "输出"

    const val TOKEN_STATS_METRIC_CACHED = "缓存命中"

    const val TOKEN_STATS_METRIC_REASONING = "推理"

    const val TOKEN_STATS_SECTION_COMPOSITION = "Token 构成"

    const val TOKEN_STATS_COMP_UNCACHED = "未缓存输入"

    const val TOKEN_STATS_COMP_CACHED = "缓存读取"

    const val TOKEN_STATS_COMP_OUTPUT = "输出"

    const val TOKEN_STATS_COMP_SHARE_FMT = "%d · %.1f%%"

    const val TOKEN_STATS_SECTION_MODELS = "模型排行"

    const val TOKEN_STATS_MODEL_LINE_FMT = "%d 次 · 失败 %d"

    const val TOKEN_STATS_EMPTY_TITLE = "还没有 Token 记录"

    const val TOKEN_STATS_EMPTY_DESC = "机器人调用模型后，这里会累计输入、输出与缓存用量。"

    const val TOKEN_STATS_RESET = "清空统计"

    const val TOKEN_STATS_RESET_TITLE = "清空 Token 统计"

    const val TOKEN_STATS_RESET_CONFIRM = "确认清空全部累计用量？此操作不可撤销。"

    const val DASH_SUMMARY_STOPPED = "服务未运行，点下方按钮启动"

    const val DASH_SUMMARY_NO_BOT = "服务在跑，但还没添加机器人"

    const val DASH_SUMMARY_CONNECTING_FMT = "%d 个机器人，正在连接"

    const val DASH_SUMMARY_ONLINE_FMT = "%d 个机器人在线"

    const val DASH_SUMMARY_PARTIAL_FMT = "%d/%d 在线，%d 个未连接"

    const val DASH_METRIC_DISCONNECT = "断线"

    const val DASH_ISSUE_ABNORMAL_FMT = "%d 个机器人连接异常："

    const val DASH_ISSUE_ERROR_LOG_FMT = "最近有 %d 条错误日志"

    const val DASH_ISSUE_STOPPED_FMT = "已配置 %d 个机器人但服务未启动"

    const val DASH_UPTIME_DH_FMT = "%d 天 %d 小时"

    const val DASH_UPTIME_HM_FMT = "%d 小时 %d 分"

    const val DASH_UPTIME_MS_FMT = "%d 分 %d 秒"

    const val DASH_UPTIME_S_FMT = "%d 秒"

    const val BOTEDIT_TITLE = "编辑机器人"

    const val BOTEDIT_NOT_FOUND = "机器人不存在"

    const val BOTEDIT_SECTION_BASIC = "基本信息"

    const val BOTEDIT_NAME_LABEL = "机器人名称"

    const val BOTEDIT_NAME_PLACEHOLDER = "例如：404ERROR"

    const val BOTEDIT_APPID_PLACEHOLDER = "QQ 开放平台分配的 AppID"

    const val BOT_SECRET_MISSING = "启用状态下必须填写 AppSecret，否则无法通过 QQ 开放平台鉴权"

    const val BOT_SECRET_MISSING_FMT = "机器人「%s」没有填 AppSecret，无法启用；请先编辑补齐或先禁用"

    const val BOT_DUP_APPID_FMT = "AppID %s 已被机器人「%s」占用且处于启用状态，同一 AppID 只能启用一个；请先禁用另一个，或改填别的 AppID"

    const val BOTEDIT_APPSECRET_PLACEHOLDER = "留空表示不修改"

    const val BOTEDIT_APPSECRET_HELP = "密钥保存在本地保险箱，不会明文写入配置文件"

    const val BOTEDIT_SECTION_BINDING = "绑定配置"

    const val BOTEDIT_SECTION_RUNTIME = "运行状态"

    const val BOTEDIT_TOGGLE_ENABLED = "启用此机器人"

    const val BOTEDIT_SECTION_INTENTS = "事件订阅"

    const val BOTEDIT_MEMBER_EVENT_TITLE = "接入群成员变动事件"

    const val BOTEDIT_MEMBER_EVENT_DESC = "订阅 GROUP_MEMBER_ADD / GROUP_MEMBER_REMOVE（1<<24）。" +
            "需先在 QQ 开放平台为该应用申请群成员事件权限；未获批时网关可能拒绝鉴权。" +
            "该事件仅在开启后逐条记录成员加入与移出，不提供历史全量成员名单。"

    const val BOTEDIT_MEMBER_EVENT_WARN = "上次鉴权疑似因群成员事件权限未获批而失败，可关闭此开关后重连验证"

    const val MEMBER_EVENT_AUTH_HINT = "鉴权失败，疑似群成员事件权限未获批"

    const val MEMBER_EVENT_ADDED_FMT = "群成员加入：群 %s，成员 %s"

    const val MEMBER_EVENT_REMOVED_FMT = "群成员移出：群 %s，成员 %s"

    const val BOTEDIT_PICK_PERSONA = "选择人设"

    const val MODELEDIT_TYPE_OPENAI = "OpenAI 兼容"

    const val MODELEDIT_NOT_FOUND = "模型不存在"

    const val MODEL_NAME_UNKNOWN_FMT = "模型名「%s」不在服务端可选列表里，请从下方列表选择（当前可用：%s）"

    const val MODEL_NAME_CHECKED = "模型名与服务端列表一致"

    const val MODEL_NAME_SKIPPED = "尚未获取可选模型，无法校验模型名；保存前建议先点「获取可选模型」"

    const val MP_PICK_HINT_ID = "左侧是真实模型 ID，右侧是展示名，只能填左侧"

    const val MODELEDIT_SECTION_API = "接口信息"

    const val MODELEDIT_NAME_LABEL = "名称"

    const val MODELEDIT_APIKEY_HELP = "保存在本地保险箱，界面不回显明文"

    const val MODELEDIT_MODEL_LABEL = "模型标识"

    const val MODELEDIT_SECTION_PROTOCOL = "协议类型"

    const val MODELEDIT_SECTION_PARAMS = "参数"

    const val MODELEDIT_TIMEOUT_LABEL = "超时（秒）"

    const val PROBE_EMPTY_BODY = "HTTP 200 但正文为空：多半是思考模式把 max_tokens 用完。把「思考模式」选为「关闭」再测。"

    const val MODELEDIT_THINKING_LABEL = "思考模式"

    const val MODELEDIT_THINKING_HINT = "DeepSeek 默认开启思考，小 maxTokens 会被推理吃光、正文为空；需要正文时选「关闭」。"

    const val MODELEDIT_THINKING_DEFAULT = "厂商默认"

    const val MODELEDIT_THINKING_ON = "开启"

    const val MODELEDIT_THINKING_OFF = "关闭"

    const val MODELEDIT_SECTION_TEST = "连通性"

    const val GROUP_DISCOVERED_TITLE = "已发现的群"

    const val GROUP_DISCOVERED_DESC = "机器人在下面这些群里收到过消息，或产生过机器人加入、移出群的事件。" +
        "点「启用」直接建一条群配置，不需要再手抄 group_openid。"

    const val GROUP_DISCOVERED_ENABLE = "启用"

    const val GROUP_DISCOVERED_ADDED = "已配置"

    const val GROUP_DISCOVERED_ROW_FMT = "%d 条消息 · %s · 来源：%s"

    const val GROUP_DISCOVERED_REFRESH = "刷新发现记录"

    const val GROUP_MEMBERSHIP_LEFT_LABEL = "机器人已离开"

    const val GROUP_MEMBERSHIP_LEFT_WARN = "机器人已被移出该群。群配置与备注保留，但该群的消息不再响应；" +
        "机器人重新被拉入后自动恢复。"

    const val GROUP_SOURCE_ADD_ROBOT = "拉入事件"

    const val GROUP_SOURCE_DEL_ROBOT = "移出事件"

    const val GROUP_SOURCE_MESSAGE = "群消息"

    const val GROUP_SOURCE_MANUAL = "手动添加"

    const val GROUP_SOURCE_UNKNOWN = "来源未知"

    const val GROUP_DISCOVERED_EMPTY = "还没有观察到任何群。把机器人拉进群、在群里发一条消息，这里就会出现。"

    const val GROUP_DISCOVERED_CLEAR = "清除观察记录"

    const val GROUP_DISCOVERED_CLEAR_CONFIRM = "只删「观察到过哪些群」这份记录，不影响上面已配置的群。" +
        "清除后这些群会从列表消失，直到它们再发一次消息。"

    const val MEMBER_TITLE = "群成员"

    const val MEMBER_SUBTITLE_FMT = "群 %s"

    const val MEMBER_DESC = "群成员标识由平台分配，同一群内唯一，不含昵称。成员记录在收到群消息时生成，可为其设置备注名。"

    const val MEMBER_EMPTY_TITLE = "暂无成员记录"

    const val MEMBER_EMPTY_DESC = "收到群消息后自动记录，无法主动拉取成员列表。"

    const val MEMBER_COUNT_FMT = "%d 位成员"

    const val MEMBER_NOTE_DIALOG_TITLE = "设置备注名"

    const val MEMBER_NOTE_LABEL = "备注名"

    const val MEMBER_NOTE_PLACEHOLDER = "备注名，例：张三"

    const val MEMBER_NOTE_HELPER = "仅保存于本机。留空则恢复为短标识。"

    const val MEMBER_NAMED = "已备注"

    const val MEMBER_MSG_COUNT_FMT = "%d 条消息"

    const val MEMBER_LAST_SEEN_FMT = "%s活跃"

    const val MEMBER_NOTE_EDIT = "备注"

    const val MEMBER_ENTER = "成员"

    const val MEMBER_GROUP_UNKNOWN = "未命名群"

    const val EXT_SOURCE_LOCAL = "本地导入"

    const val EXT_SOURCE_BUILTIN = "内置"

    const val EXT_SOURCE_NOTE = "来源只说明包从哪来，不代表可信度。目前只能本地导入，没有远程源。"

    const val EXT_CAP_COMMAND = "指令"

    const val EXT_CAP_AI_TOOL = "AI 工具"

    const val EXT_CAP_UI_ACTION = "面板"

    const val EXT_RISK_BADGE_FMT = "%d 项高危权限"

    const val CAP_ENTRY_SECTION = "生态与工具"
    const val SET_SECTION_ECOSYSTEM = "生态与工具"

    const val CAP_ENTRY_EXTENSIONS_DESC = "导入、查看、卸载扩展包；插件与工具包在这里合流"

    const val CAP_ENTRY_TOOLPKG_DESC = "改包开关、逐个工具切 ALLOW / ASK / DENY"
    const val CAP_ENTRY_TOOLRUN_DESC = "填写参数直接跑本地工具包，看每次的返回与耗时"
    const val CAP_ENTRY_TOOLRUN_ACTION = "运行"

    const val CAP_ENTRY_AUDIT_DESC = "按决策、来源、发起人筛选每一次高危工具调用"

    const val CAP_ENTRY_MEMORY_DESC = "按会话查看占用、预览与单条删除"

    const val CAP_ENTRY_TESTCHAT_DESC = "不开 QQ 也能测人设、模型与工具调用"

    const val EXT_DETAIL_FALLBACK_TITLE = "扩展详情"
    const val EXT_DETAIL_VERSION_PREFIX = "v"

    const val EXT_DETAIL_LOADING = "正在读取插件清单…"

    const val EXT_DETAIL_UNINSTALLED_TITLE = "已卸载"
    const val EXT_DETAIL_UNINSTALLED_ICON = "✓"

    const val EXT_DETAIL_UNINSTALLED_DESC_FMT = "「%s」的插件目录与本机配置项已删除。"

    const val EXT_DETAIL_BACK_TO_LIST = "返回扩展列表"

    const val EXT_DETAIL_NOT_FOUND_TITLE = "插件不存在"
    const val EXT_DETAIL_NOT_FOUND_ICON = "⚙"

    const val EXT_DETAIL_NOT_FOUND_DESC_FMT = "没有找到 id 为「%s」的插件。它可能已被删除，或 plugin.json 格式有误导致加载时被跳过。"

    const val EXT_DETAIL_SECTION_DANGER = "危险操作"

    const val EXT_DETAIL_UNINSTALL_TITLE = "卸载这个扩展"

    const val EXT_DETAIL_UNINSTALL_DESC = "删除插件目录及其全部配置项。不可撤销。"

    const val EXT_DETAIL_UNINSTALLING = "处理中"

    const val EXT_DETAIL_UNINSTALL_ACTION = "卸载"

    const val EXT_DETAIL_UNINSTALL_NO_DIR = "插件目录不可用。"

    const val EXT_DETAIL_UNINSTALL_FAILED_FMT = "卸载失败：%s"

    const val EXT_DETAIL_FACT_DIR_FMT = "目录 %s"

    const val EXT_DETAIL_FACT_CMD_COUNT_FMT = "指令 %d 条将一并失效"

    const val EXT_DETAIL_FACT_CFG_COUNT_FMT = "本机保存的 %d 项配置（含 Token）会被清空"

    const val EXT_DETAIL_FACT_REINSTALL = "重装后需要重新填写配置与授权"

    const val EXT_DETAIL_UNINSTALL_ACTION_FMT = "卸载扩展 %s"

    const val EXT_DETAIL_UNINSTALL_CONSEQUENCE_FMT = "删除 %s 及其全部配置项，不可撤销。"

    const val EXT_DETAIL_LABEL_ID = "标识"
    const val EXT_DETAIL_LABEL_VERSION = "版本"
    const val EXT_DETAIL_LABEL_API = "协议"
    const val EXT_DETAIL_LABEL_LICENSE = "许可证"
    const val EXT_DETAIL_LABEL_HOMEPAGE = "主页"
    const val EXT_DETAIL_LABEL_DESC = "说明"
    const val EXT_DETAIL_LABEL_DIR = "目录"

    const val EXT_DETAIL_EMPTY_VALUE = "（未填写）"

    const val EXT_DETAIL_UNDECLARED = "未声明"

    const val EXT_DETAIL_SECTION_PERMS = "权限声明"

    const val EXT_DETAIL_PERMS_NOTE = "权限由包作者声明，用于判断是否值得安装；" +
        "当前版本不依据声明拦截运行时行为。"

    const val EXT_DETAIL_RISK_UNKNOWN = "未知权限"

    const val EXT_DETAIL_RISK_MEDIUM = "中风险"

    const val EXT_DETAIL_RISK_LOW = "低风险"

    const val EXT_DETAIL_PERM_RAW_FMT = "原始声明 %s"

    const val EXT_DETAIL_PERM_NETWORK = "联网"

    const val EXT_DETAIL_PERM_STORAGE_READ = "读存储"

    const val EXT_DETAIL_PERM_STORAGE_WRITE = "写存储"

    const val EXT_DETAIL_PERM_LINUX_ROOT = "容器 root 命令"

    const val EXT_DETAIL_PERM_SENSITIVE = "敏感数据"

    const val EXT_DETAIL_SECTION_TRYRUN = "试运行"

    const val EXT_DETAIL_TRYRUN_NOTE = "在 App 里真实执行一次脚本（与 QQ 收到指令走同一条路径），参数为空。"

    const val EXT_DETAIL_FACT_SCRIPT_FMT = "脚本 %s（相对插件目录）"

    const val EXT_DETAIL_FACT_TIMEOUT_FMT = "超时 %d 秒，超时后强制终止"

    const val EXT_DETAIL_FACT_EMPTY_ARGS = "参数为空，脚本收到 BF_ARGS=\"\""

    const val EXT_DETAIL_TRYRUN_ACTION_FMT = "试运行 /%s"

    const val EXT_DETAIL_TRYRUN_CONSEQUENCE = "会以 App 自身权限真实执行插件脚本，参数为空，无法中途取消。"

    const val EXT_DETAIL_TRYRUN_UNAVAILABLE = "插件未加载或指令已不存在，无法执行。"

    const val EXT_DETAIL_TRYRUN_RUNNING = "运行中…"

    const val EXT_DETAIL_TRYRUN_RUN = "运行"

    const val EXT_DETAIL_SECTION_COMMANDS = "指令清单"

    const val EXT_DETAIL_SECTION_UI = "面板动作"

    const val EXT_DETAIL_UI_NOTE = "在 App 里点一次就真实执行一次脚本，与指令共用同一套执行环境与超时；" +
        "填写的内容以 BF_PARAM_<name> 环境变量传给脚本。"

    const val EXT_DETAIL_UI_COUNT_FMT = "共 %d 个面板动作"

    const val EXT_DETAIL_UI_RUN = "执行"

    const val EXT_DETAIL_UI_RUNNING = "执行中…"

    const val EXT_DETAIL_UI_UNAVAILABLE = "插件未加载或该动作已不存在，无法执行。"

    const val EXT_DETAIL_UI_REQUIRED_FMT = "「%s」是必填项，请先填写。"

    const val EXT_DETAIL_UI_ACTION_FMT = "执行面板动作 %s"

    const val EXT_DETAIL_UI_CONSEQUENCE = "会以 App 自身权限真实执行包内脚本，无法中途取消。"

    const val EXT_DETAIL_UI_RISK_NOTE = "这个包声明了高危权限（写存储 / Shizuku / 容器 root / 敏感数据，" +
        "或认不出的标签）。执行前请确认它的脚本要做什么。"

    const val EXT_DETAIL_FACT_PARAM_COUNT_FMT = "本次带 %d 项参数，以 BF_PARAM_<name> 注入"

    const val EXT_DETAIL_CMD_COUNT_FMT = "共 %d 条指令"

    const val EXT_DETAIL_CMD_ENTRY_FMT = "入口 %s · 超时 %ds"

    const val EXT_DETAIL_SECTION_CONFIG = "配置项"

    const val EXT_DETAIL_CONFIG_STORAGE_NOTE = "值存在本机，运行时以 BF_CFG_<name> 环境变量注入脚本；plugin.json 里不存值。"

    const val EXT_DETAIL_CONFIG_SELECT_EMPTY = "（未选择）"

    const val EXT_DETAIL_README_TRUNCATED = "\n\n（已截断，完整内容见包目录）"

    const val EXT_DETAIL_SCOPE_BOTH = "私聊 + 群聊"

    const val EXT_DETAIL_SCOPE_GROUP = "仅群聊"

    const val EXT_DETAIL_SCOPE_C2C = "仅私聊"

    const val EXT_DETAIL_LABEL_RELEASE_DATE = "发布日期"
    const val EXT_DETAIL_LABEL_UPDATED_DATE = "更新日期"
    const val EXT_DETAIL_LABEL_INSTALLED_AT = "安装时间"
    const val EXT_DETAIL_SECTION_RUN = "运行"
    const val EXT_DETAIL_CONFIG_EMPTY = "该插件未声明配置项。"
    const val EXT_DETAIL_RUN_EMPTY = "该插件没有可运行的指令。"
    const val EXT_DETAIL_DATE_UNKNOWN = "未提供"
    const val EXT_DETAIL_INSTALLED_FMT = "%s"

    const val TEST_NO_DETAIL = "无详情"

    const val TEST_NOTE_OK = "真实执行成功"

    const val TEST_NOTE_ASK_BLOCKED = "未执行：ASK 权限未授权"

    const val TEST_NOTE_FAILED = "真实执行失败"

    const val TEST_ARGS_REDACTED = "***已脱敏***"

    const val TEST_NO_MODEL_CONFIG = "还没有可用的模型配置，请先到「模型」页添加一个。"

    const val TEST_THROWN = "调用抛出异常，未拿到回复。"

    const val TEST_NO_REPLY = "模型没有返回内容（请求失败）。"

    const val TEST_NO_HTTP_STATUS = "没有拿到 HTTP 状态，请到「日志」页看 Agent 标签下的记录。"

    const val TEST_TOOLCALL_ONLY_BODY = "（本轮模型只做了工具调用，没有给正文）"

    const val TEST_SUBTITLE = "临时会话 · 不写记忆"

    const val TEST_PERSONA_NONE = "不用人设"

    const val TEST_PERSONA_NONE_DESC = "只用通用助手提示词"

    const val TEST_PERSONA_META_FMT = "temperature %s · 上限 %d tokens"

    const val TEST_MODEL_PICK_REQUIRED = "选模型（必选）"

    const val TEST_TOOLS_ON_FMT = "工具：开（%d）"

    const val TEST_TOOLS_OFF = "工具：关"

    const val TEST_ARM_ACTION = "开启工具真实执行"

    const val TEST_ARM_CONSEQUENCE = "开启后模型调用的 run_command 等工具会真实作用于这台设备，能读写本机文件、执行命令，不是模拟。"

    const val TEST_ARM_FACT_TOOL_COUNT_FMT = "当前可见工具 %d 个"

    const val TEST_ARM_FACT_ASK = "ASK 档工具会暂停本轮等待确认，确认前不算执行"

    const val TEST_ARM_FACT_TOGGLE_OFF = "随时可以再点一次关闭"

    const val TEST_WARN_ARMED = "⚠ 工具会真的执行"

    const val TEST_WARN_ARMED_DESC_FMT = "模型调用的命令、读写文件会真实作用于这台设备，不是模拟。当前可见 %d 个工具；ASK 档工具会暂停本轮等待确认，确认前不算执行。"

    const val TEST_TOOL_SKIP_ANTHROPIC = "本轮未启用工具：当前模型为 anthropic 协议，该协议暂不支持工具调用。"

    const val TEST_TOOL_SKIP_NO_TOOLS = "本轮未启用工具：本次请求未附任何工具，模型仅以纯对话作答。"

    const val TEST_ANTHROPIC_DISABLED = "当前模型为 anthropic 协议。该协议暂不支持工具调用，本页工具开关已禁用；如需工具，请改用 OpenAI 兼容协议的模型。"

    const val TEST_ANTHROPIC_NOTE = "当前模型是 anthropic 协议，AgentLoop 对这类模型走纯对话分支，工具不会被执行（这是现有实现，本页不绕过）。"

    const val TEST_EMPTY_TITLE = "还没有对话"

    const val TEST_EMPTY_DESC = "选好模型后直接发消息。开启工具时，每次回复下方能展开工具调用详情：工具名、入参、返回结果、耗时。"

    const val TEST_INPUT_HINT = "输入测试消息…"

    const val TEST_RUNNING = "运行中"

    const val TEST_SEND = "发送"

    const val TEST_MEMORY_NOTE = "试聊不写 Memory（退出即丢）；每个工具调用会落一条审计，botId 标记为 test_chat，可在日志里筛出。"

    const val TEST_PERSONA_PICK_TITLE = "选择人设（可空）"

    const val TEST_NO_MODEL_TITLE = "还没有模型"

    const val TEST_NO_MODEL_HINT = "请先到模型页添加"

    const val TEST_MODEL_PICK_TITLE = "选择模型（必选）"

    const val TEST_EMPTY_VALUE = "（空）"

    const val TEST_ERROR_DETAIL_TITLE = "失败详情"

    const val TEST_TRACE_COUNT_FMT = "工具调用 %d 次"

    const val TEST_TRACE_TOTAL_MS_FMT = "合计 %d ms"

    const val TEST_ELAPSED_FMT = "本轮总耗时 %d ms"

    const val TEST_ELAPSED_WITH_TOOLS_FMT = "本轮总耗时 %d ms（含 %d 次工具调用）"

    const val TEST_TRACE_ARGS = "入参"

    const val TEST_TRACE_RESULT_OK = "返回结果"

    const val TEST_TRACE_RESULT_FAIL = "失败原因"

    const val ASK_CONFIRM_NOT_OWNER = "只有主人可以确认工具调用。"

    const val ASK_CONFIRM_USAGE = "用法：/确认 确认码\n确认码由机器人在工具被拦下时给出，6 位，60 秒内有效且只能用一次。"

    const val ASK_CONFIRM_OK_FMT = "已确认工具「%s」，正在继续执行。"

    const val ASK_CONFIRM_RESUME = "确认已生效，正在继续执行本轮任务。"

    const val ASK_CONFIRM_OK = "已确认，正在继续执行。"

    const val ASK_CONFIRM_INVALID = "确认码不存在或已过期，请让模型重新发起调用拿新码。"

    const val ASK_CONFIRM_FOREIGN = "该确认码由其他会话发起，本会话不能确认。请在发起该码的会话里操作。"

    const val ASK_DENY_NOT_OWNER = "只有主人可以拒绝工具调用。"

    const val ASK_DENY_USAGE = "用法：/拒绝 确认码\n拒绝会同时撤销该工具已有的授权，下次调用要重新确认。"

    const val ASK_DENY_OK_FMT = "已拒绝工具「%s」，该工具之前的授权也已撤销。"

    const val ASK_DENY_OK = "已拒绝，该工具之前的授权也已撤销。"

    const val ASK_DENY_INVALID = "确认码不存在或已过期，无需拒绝。"

    const val ASK_DENY_FOREIGN = "该确认码由其他会话发起，本会话不能拒绝。请在发起该码的会话里操作。"

    const val CMD_WORD_CONFIRM = "确认"
    const val CMD_WORD_REJECT = "拒绝"
    const val CMD_RESET_DONE = "上下文已清空。"

    const val VOICE_TEST_UNAVAILABLE = "语音合成没成功，看日志里的「Api」行。"
    const val VOICE_TEST_TEXT = "哎你听我说呀，这事儿真没那么复杂。我昨儿在楼下转了一圈，风挺大，回来喝口热水就缓过来了嘛。"
    const val VOICE_TEST_OK = "语音已发出。"
    const val VOICE_TEST_FAILED = "语音发送失败，看日志里的「Api」行。"
    const val VOICE_TEST_DENIED = "只有主人能发测试语音。"
    const val CMD_PING_ALIVE = "在。"
    const val CMD_BIND_USAGE = "用法：/绑定主人 <验证码>"
    const val CMD_BIND_HINT = "验证码在 BotForge APP 的「主人绑定」页生成。\n点「复制命令」，将复制到的整行发送到本会话。"
    const val CMD_BIND_ALREADY_SELF = "当前账号已是主人，无需重复绑定。"
    const val CMD_BIND_ALREADY_OTHER = "本机器人已绑定主人。如需更换，请先在 APP 内解除绑定。"
    const val CMD_BIND_OWNER_FMT = "主人：%s"
    const val CMD_BIND_OK = "绑定成功。"
    const val CMD_BIND_OK_HINT = "发送 /help 查看可用指令。"
    const val CMD_BIND_FAILED = "绑定失败。"
    const val CMD_UNBIND_DENIED = "仅主人本人可以解除绑定。"
    const val CMD_UNBIND_OK = "已解除主人绑定。"
    const val CMD_GRANT_DENIED = "仅主人可授予管理员。"
    const val CMD_GRANT_REASON = "由主人授权"
    const val CMD_GRANT_OK_FMT = "已授权管理员：%s"
    const val CMD_GRANT_SCOPE_LABEL = "范围："
    const val CMD_SCOPE_ALL = "全局（任何场景生效）"
    const val CMD_SCOPE_GROUP_ONLY = "仅本群"
    const val CMD_GRANT_FAILED = "授权失败。"
    const val CMD_REVOKE_DENIED = "仅主人可撤销管理员。"
    const val CMD_REVOKE_OK_FMT = "已撤销管理员：%s"
    const val CMD_REVOKE_NOT_FOUND = "未找到该管理员。"
    const val CMD_ASK_OK_FMT = "已确认工具调用：%s/%s"
    const val CMD_ASK_OK_CROSS_SESSION_FMT = "拒绝跨会话确认：确认码属于 %s，当前来自 %s"
    const val CMD_ASK_NO_FMT = "已拒绝工具调用：%s/%s"
    const val CMD_ASK_NO_CROSS_SESSION_FMT = "拒绝跨会话拒绝：确认码属于 %s，当前来自 %s"
    const val CMD_RELOAD_OK_FMT = "已重新扫描：%d 个插件，%d 条指令。"
    const val CMD_WHOAMI_SCENE = "场景："
    const val CMD_WHOAMI_OPENID = "openid："
    const val CMD_WHOAMI_ROLE = "本场景身份："
    const val CMD_WHOAMI_GRANT_HINT_FMT = "如需管理员权限，请让主人发送 /授权 %s"
    const val CMD_WHOAMI_GROUP_OPENID = "本群 OpenID："
    const val CMD_WHOAMI_GROUP_NOTE = "平台不提供真实群号，仅提供该加密 OpenID。"
    const val CMD_WHOAMI_SCOPE_NOTE = "同一账号在不同群聊与私聊中的 OpenID 不同，授权仅在对应场景生效。"
    const val CMD_WHOAMI_ALLOWED = "白名单用户数："
    const val CMD_WHOAMI_GROUP_PLUGIN = "群聊插件："
    const val CMD_STATE_ON = "已开启"
    const val CMD_STATE_OFF = "未开启"
    const val CMD_ALLOW_DENIED = "仅主人或本群管理员可以维护插件白名单。"
    const val CMD_ALLOW_OK_FMT = "已将 %s 加入插件白名单，当前共 %d 人。"
    const val CMD_DISALLOW_USAGE = "用法：/disallow <OpenID>"
    const val CMD_DISALLOW_OK_FMT = "已移除 %s，剩余 %d 人。"
    const val CMD_PLUGIN_NO_PERMISSION = "需要主人或本群管理员权限才能触发插件指令。"
    const val CMD_UNKNOWN_SCENE = "未知场景"

    const val ALIAS_MAX = 16

    const val OWNER_CALL_NAME = "主人"

    /**
     * 框架执行了动作，但措辞交给 AI。
     *
     * 这几条只陈述「刚刚发生了什么」，不规定怎么说。用户看到的那句话由模型按人设组织，
     * 框架不再有「关键词 → 固定文案」的旁路。
     */
    const val PROMPT_FACT_TITLE = "【本轮你刚做过的事，回复时自然带上，不要复述本行】"
    const val PROMPT_FACT_ALIAS_FMT = "你把这个群里的发言者备注名改成了「%s」。"
    const val PROMPT_FACT_OWNER_FMT = "你刚认下这个人为你的主人，以后称呼他「%s」。"
    const val PROMPT_FACT_OWNER_NEED_NAME = "对方想认你做主人，但没说自己叫什么。先问他怎么称呼，别自己编名字。"
    const val PROMPT_FACT_OWNER_TAKEN = "对方想认你做主人，但你已经有一个主人了，得先由机主在 App 里解除。如实说明，不要答应。"
    const val PROMPT_FACT_OWNER_NEED_CODE = "对方想认你做主人，名字已经记下。这需要机主在 App 的「主人绑定」页生成验证码，再让对方把那 8 位码发过来。把这一步说清楚，别假装已经认下。"

    const val FRIEND_LIST_TITLE = "联系人"
    const val FRIEND_LIST_ENTER = "联系人"
    const val FRIEND_LIST_SUBTITLE_FMT = "%d 位联系人"
    const val FRIEND_LIST_COUNT_FMT = "%d 位联系人"
    const val FRIEND_LIST_DESC = "好友添加、删除事件与私聊消息都会记录在这里。只有收到过好友添加事件的人才算可用联系人，仅发过私聊消息的人会被标为「未知」，不会被当成好友。"
    const val FRIEND_LIST_EMPTY_TITLE = "暂无联系人记录"
    const val FRIEND_LIST_EMPTY_DESC = "好友添加或删除时会自动登记；收到私聊消息也会留下记录。"
    const val FRIEND_BADGE_FRIEND = "好友"
    const val FRIEND_BADGE_UNFRIENDED = "已删除"
    const val FRIEND_BADGE_UNKNOWN = "未知"
    const val FRIEND_UNFRIENDED_WARN = "对方已删除该机器人或已解除好友关系。记录保留作为历史，不代表当前可用联系人。"
    const val FRIEND_UNKNOWN_WARN = "只有私聊消息记录，没有收到过好友事件，不视为可用联系人。"
    const val FRIEND_FIRST_SEEN_FMT = "首次发现：%s"
    const val FRIEND_ACTIVITY_FMT = "%d 条私聊消息 · 最近活动 %s"
    const val FRIEND_SOURCE_FMT = "来源：%s"
    const val FRIEND_SOURCE_ADD = "好友添加事件"
    const val FRIEND_SOURCE_DEL = "好友删除事件"
    const val FRIEND_SOURCE_C2C = "私聊消息"
    const val FRIEND_SOURCE_UNKNOWN = "来源未知"
    const val FRIEND_NO_TIME = "无记录"
    const val FRIEND_TIME_JUST_NOW = "刚刚"
    const val FRIEND_TIME_MINUTES_FMT = "%d 分钟前"
    const val FRIEND_TIME_HOURS_FMT = "%d 小时前"
    const val FRIEND_TIME_DAYS_FMT = "%d 天前"

    const val AGENT_FAIL_ITEM_FMT = "- %s：%s"

    const val AGENT_FAIL_ITEM_EXIT_FMT = "- %s：退出码 %d，%s"

    const val AGENT_FAIL_RULES = "说的时候带上哪个没成、为什么，别把失败说成成了，也别列成清单。"

    const val AGENT_DEGRADED_NOTE = "（这一轮工具流程中断了，没法真的操作手机。别声称做过任何事，也别顺着「正在执行」的语境往下说。就按已经聊到的内容回话，用你平时的口气顺口带一句这轮没真动手，别写括号旁白、别写「系统」「流程」这类词。也别把工具调用的报文、JSON、尖括号标记当成话发出来。）"

    const val PROTOCOL_LEAK_FALLBACK = "（刚那边把工具调用的报文直接当话发过来了，不是真结果。这轮没真动手，要我再试一次就说一声。）"

    const val AGENT_DEGRADED_LOG_FMT = "工具调用流程失败，本次重试不具备执行能力，已按无工具模式重试一次：%s"

    const val AUDIT_PURPOSE_FMT = "用途：%s"

    const val AUDIT_REASON_FMT = "失败原因：%s"

    const val AUDIT_LABEL_STATE = "执行状态"

    const val AUDIT_LABEL_PERMISSION = "权限结果"

    const val AUDIT_LABEL_PURPOSE = "用途"

    const val AUDIT_ARGS_SHOW = "查看参数（已脱敏）"

    const val AUDIT_ARGS_HIDE = "收起参数"

    const val AUDIT_NO_PURPOSE = "该工具未登记用途"

    const val AUDIT_STATE_MODEL_REQUESTED = "模型请求调用"

    const val AUDIT_STATE_AWAITING_OWNER = "等待主人确认"

    const val AUDIT_STATE_DENIED = "已拒绝"

    const val AUDIT_STATE_RUNNING = "执行中"

    const val AUDIT_STATE_SUCCEEDED = "执行成功"

    const val AUDIT_STATE_FAILED = "执行失败"

    const val AUDIT_STATE_SEND_FAILED = "结果发送失败"

    const val AUDIT_IMPACT_MODEL_REQUESTED = "只登记了调用意向，尚无权限判定结果。"

    const val AUDIT_IMPACT_AWAITING_OWNER = "工具未执行，已向主人发出确认请求；确认后才会真实运行。"

    const val AUDIT_IMPACT_DENIED = "工具没有执行，对设备与数据没有影响。"

    const val AUDIT_IMPACT_RUNNING = "工具正在执行，结果尚未落盘。"

    const val AUDIT_IMPACT_SUCCEEDED = "工具已执行完成，结果已回给模型。"

    const val AUDIT_IMPACT_FAILED = "工具已执行但失败，可能产生了部分副作用。"

    const val AUDIT_IMPACT_SEND_FAILED = "工具执行成功，但结果没能送达模型或用户。"

    const val PKG_TOOL_LAST_STATE_FMT = "最近一次：%s · %d ms · %s"

    const val PKG_TOOL_NO_AUDIT = "尚无调用记录"

    const val APPLY_SECTION = "运行实例"

    const val APPLY_SAVED = "配置已保存"
    const val APPLY_APPLIED = "运行实例已应用"
    const val APPLY_NOT_APPLIED = "运行实例未应用"
    const val APPLY_NOT_RUNNING = "未在运行"

    const val APPLY_NOW = "立即应用"
    const val APPLY_STOPPED = "已停止旧连接"

    const val APPLY_IMPACT = "应用后会重建该机器人的连接，期间可能短暂断线，并需要重新鉴权。"
    const val APPLY_STALE_HINT = "当前运行的连接仍在使用创建时的配置，应用后才会按新配置收发消息。"
    const val APPLY_GROUP_HINT = "群启用状态只在应用后对运行实例生效；仅保存不会改变正在运行的连接。"
    const val APPLY_SAVE_ONLY_HINT = "本次仅保存本地配置，运行实例保持不变。"

    const val APPLY_DELETE_FACT = "确认删除后将立即断开该机器人的连接，不再继续响应消息"
    const val APPLY_DELETED_NOTICE = "机器人配置已删除，旧连接已断开"
    const val APPLY_APPLIED_NOTICE = "配置已保存，运行实例已应用"
    const val APPLY_STALE_NOTICE = "配置已保存，运行实例未应用"
    const val APPLY_FAILED_FMT = "应用失败：%s"

    const val APPLY_REASON_MISSING = "未找到该机器人的记录"
    const val APPLY_REASON_UNREADABLE = "本地配置读取失败，运行实例未改动"
    const val APPLY_REASON_DELETED = "配置已删除，旧连接已停止"
    const val APPLY_REASON_DISABLED = "该机器人已禁用，旧连接已停止"
    const val APPLY_REASON_INCOMPLETE = "缺少 AppID 或密钥，旧连接已停止"
    const val APPLY_REASON_START_FAILED = "运行服务未就绪，未能启动新连接"
    const val APPLY_REASON_SERVICE_IDLE = "运行服务尚未启动，配置将在服务启动后生效"
    const val APPLY_REASON_IDLE = "没有可启动的机器人配置"
    const val APPLY_REASON_STOPPED_OLD = "已停止旧连接"
    const val APPLY_REASON_NOT_RUNNING = "该机器人当时未在运行"

    const val APPLY_ALL = "全部应用"
    const val MEDIA_FAIL_NO_REASON = "发送接口返回失败，未给出原因"

    const val MEDIA_FAIL_REJECTED = "发送接口返回 false"

    const val MEDIA_SEND_FAIL_LOG_FMT = "发送失败 %s %s：%s（条目已标记 FAILED，不再被任何会话认领）"

    const val MEDIA_FAIL_NOTICE_FMT = "（有一个文件没能发出来：%s。原因：%s。可以让我重新生成再发一次。）"

    const val MEDIA_PRUNE_STUCK_FMT = "有 %d 个文件停在 SENDING 超过 %d 秒，已丢弃，避免重复发送"

    const val GROUP_CONFIG_SECTION_TITLE = "已配置群"

    const val GROUP_CONFIG_SECTION_DESC = "以下群由用户决定是否启用，属于本地策略，可随时修改；不影响发现记录。"

    const val GROUP_CONFIG_UNOBSERVED = "未观察到"

    const val GROUP_CONFIG_UNOBSERVED_HINT = "该群尚未出现在发现记录中：机器人未收到过该群的消息，也未产生加入或移出事件。"

    const val GROUP_MEMBERSHIP_JOINED_LABEL = "机器人仍在群"

    const val GROUP_MEMBERSHIP_UNKNOWN_LABEL = "成员资格未确认"

    const val GROUP_DISCOVERED_FIRST_FMT = "首次发现于 %s"

    const val GROUP_DISCOVERED_READONLY_DESC = "以下记录为机器人观察到的事实，只读；加入已配置群后才会按配置响应。"

const val AGENT_ANOMALY_NO_CHOICES_FMT = "响应缺少 choices 数组，本轮记为结构异常：%s"

    const val AGENT_ANOMALY_EMPTY_CHOICES_FMT = "响应 choices 为空，本轮记为结构异常：%s"

    const val AGENT_ANOMALY_NO_MESSAGE_FMT = "响应缺少 message 对象，本轮记为结构异常：%s"

    const val AGENT_ANOMALY_TOOLCALLS_FMT = "响应 tool_calls 结构异常，本轮记为结构异常：%s"

    const val AGENT_TOOLCALL_NO_FUNCTION = "工具调用项缺少 function 对象"

    const val AGENT_TOOLCALL_NO_NAME = "工具调用项缺少工具名"

    const val AGENT_TOOLCALL_BAD_ARGS = "工具调用参数不是合法 JSON"

    const val AGENT_ARGS_FIX_SYSTEM_FMT =
        "\n\n---\n（上一轮调用 %s 的参数没通过校验，这是第 %d 次）\n" +
            "这个工具只接受这些字段：%s\n" +
            "收到的参数原文：%s\n" +
            "别再用同样的写法重试。要么按工具声明的字段重新生成一份干净的 JSON，" +
            "要么直接说这一步没做成。不要把 JSON 再包进字符串里，命令里的引号能用单引号就用单引号。"

    const val AGENT_ARGS_ABORT_FMT =
        "（工具 %s 的参数我改了几次都没拼对，这一步没做成。你把要执行的命令直接发我，我照着跑。）"

    const val AGENT_TOOLCALL_UNNAMED = "（未命名工具）"

    const val MSG_TOOL_SKIP_ANTHROPIC = "（这个模型暂时用不了工具，上面只是普通聊天。）"

    const val MSG_TOOL_SKIP_NO_TOOLS = "（这次没挂上工具，上面只是普通聊天。）"

    const val MSG_ANOMALY_LOG_FMT = "本轮模型返回结构异常：%s"

    const val MODELEDIT_ANTHROPIC_NO_TOOL = "该协议暂不支持工具调用，本轮只做纯对话"

    const val MODELEDIT_ANTHROPIC_TOOL_OFF = "选择该协议后，绑定此模型的工具调用不会执行，需要工具请改用 OpenAI 兼容协议。"

    const val SET_SECRET_STORE_KIND_BOT = "机器人 AppSecret"

    const val SET_SECRET_STORE_KIND_MODEL = "模型 API Key"

    const val SET_SECRET_STORE_KIND_POOL = "模型池 API Key"

    const val SET_SECRET_STORE_KIND_OTHER = "密钥"

    const val SET_SECRET_STORE_PUT_REASON_NO_STORE = "加密存储不可用"

    const val SET_SECRET_STORE_PUT_REASON_COMMIT = "写入未确认"

    const val SET_SECRET_STORE_SAVE_BLOCKED = "敏感字段未能写入加密存储，本次配置保存已取消，原有密钥保持不变"

    const val SET_SECRET_STORE_WARN_PLAINTEXT_TITLE = "密钥以明文存储"

    const val SET_SECRET_STORE_WARN_PLAINTEXT_BODY = "当前密钥以明文写入应用私有目录，设备被 root、文件被直接读取或经其他途径导出时可获取全部密钥。" +
        "系统自动备份已排除该文件，该风险不随备份规则消除；建议在对应机器人或模型页面重新绑定密钥，待系统 Keystore 恢复后重新保存即可转为加密存储。"

    const val SET_SECRET_STORE_WARN_PUT_TITLE = "密钥写入失败"

    const val SET_SECRET_STORE_WARN_PUT_BODY_FMT = "%s 未能写入加密存储（原因：%s），本次保存已拒绝，密钥未被替换；请在系统 Keystore 可用后重新提交。"

    const val TERM_LEAVE_ACTION = "终止并离开"

    const val TERM_LEAVE_CONSEQUENCE = "离开本页会终止当前终端会话：会话内正在运行的命令将立即中断，本次会话已产生的输出不再保留，返回后无法继续查看或恢复。"

    const val TERM_LEAVE_FACT_LINES_FMT = "本页已输出 %d 行，离开后清空"

    const val TERM_LEAVE_FACT_PROCESS = "会话内由该终端启动的进程会被一并终止"

    const val OPENID_COPIED = "已复制完整 OpenID"

    const val MODELEDIT_ADVANCED_TITLE = "高级配置"

    const val MODELEDIT_ADVANCED_STATE_COLLAPSED = "高级配置已收起"

    const val MODELEDIT_ADVANCED_STATE_EXPANDED = "高级配置已展开"

    const val MODELEDIT_ADVANCED_ACTION_EXPAND = "展开"

    const val MODELEDIT_ADVANCED_ACTION_COLLAPSE = "收起"

    const val MODELEDIT_ADVANCED_HINT = "协议类型、超时、maxTokens、思考模式与 API 池仅在需要时调整；日常使用保持默认即可。"

    const val MODELHUB_TITLE = "模型与 AI"

    const val MODELHUB_LLM = "LLM 供应商"

    const val MODELHUB_LLM_FMT = "已配置 %d 个模型"

    const val MODELHUB_LLM_EMPTY = "还没有模型，点右侧「+ 添加」新建一个。"

    const val MODELHUB_ADD = "+ 添加"

    const val MODELHUB_TTS = "TTS 供应商"

    const val MODELHUB_TTS_FMT = "已启用 %d 个云端账号"

    const val MODELHUB_TTS_LOCAL = "当前使用本地合成"

    const val MODELHUB_TTS_HINT = "具体音色、指令和账号密钥在设置页的语音回复分组里调整。"

    const val MODELHUB_STT = "STT 供应商"

    const val MODELHUB_STT_STATE = "未接入"

    const val MODELHUB_STT_HINT = "现在只接收文字；语音消息里的音频还没有送去做识别，所以这里没有可填的供应商。"

    const val MODELHUB_ASSIGN = "功能模型分配"

    const val MODELHUB_ASSIGN_STATE = "按输入类型分"

    const val MODELHUB_ASSIGN_DESC = "每个机器人可分别指定图片识别、语音理解、视频理解、工具调用用的模型；留空的跟随主模型。"

    const val MODELHUB_ASSIGN_OPEN = "去分配"

    const val MODELASSIGN_HINT =
        "按输入类型分别指定模型。留空的项跟随机器人自己绑定的模型；填了就用指定的那个。"
    const val MODELASSIGN_TITLE = "怎么用"
    const val MODELASSIGN_NOTE =
        "图片识别只影响带图的那一轮；文字对话、工具调用不受影响。指定的模型本身要真的支持对应输入，否则会退回到主模型。"
    const val MODELASSIGN_NO_BOT = "还没有机器人，先去添加一个。"
    const val MODELASSIGN_FOLLOW = "跟随主模型"
    const val MODELASSIGN_FOLLOW_PICK = "不指定，跟随主模型"
    const val MODELASSIGN_FOLLOW_SUB = "不单独指定"
    const val MODELASSIGN_MISSING = "已删除的模型"
    const val MODELASSIGN_BASE_FMT = "主模型：%s"
    const val MODELASSIGN_BASE_NONE = "未绑定"

    const val MODELEDIT_SECTION_SAMPLING = "生成参数"

    const val MODELEDIT_SAMPLING_HINT =
        "留空的项不会写进请求，由服务端按厂商默认值处理。填了才覆盖，不会把空值当成 0 发出去。"

    const val MODELEDIT_SAMPLING_TEMPERATURE = "温度 temperature"

    const val MODELEDIT_SAMPLING_TEMPERATURE_PH = "留空＝跟随角色设定"

    const val MODELEDIT_SAMPLING_TEMPERATURE_HELP = "0～2。越低越稳定、越高越发散。"

    const val MODELEDIT_SAMPLING_TOP_P = "top_p"

    const val MODELEDIT_SAMPLING_TOP_P_HELP = "核采样，0～1。一般与温度二选一，同时填没有意义。"

    const val MODELEDIT_SAMPLING_TOP_K = "top_k（仅 Anthropic）"

    const val MODELEDIT_SAMPLING_TOP_K_HELP = "只保留概率最高的前 K 个词，OpenAI 兼容协议不读这一项。"

    const val MODELEDIT_SAMPLING_PRESENCE = "presence_penalty"

    const val MODELEDIT_SAMPLING_PRESENCE_HELP = "-2～2，正值鼓励谈新话题。"

    const val MODELEDIT_SAMPLING_FREQUENCY = "frequency_penalty"

    const val MODELEDIT_SAMPLING_FREQUENCY_HELP = "-2～2，正值抑制重复用词。"

    const val MODELEDIT_SAMPLING_SEED = "seed"

    const val MODELEDIT_SAMPLING_SEED_HELP = "固定随机种子便于复现，服务端不一定支持。"

    const val MODELEDIT_SAMPLING_STOP = "停止词"

    const val MODELEDIT_SAMPLING_STOP_PH = "逗号或换行分隔"

    const val MODELEDIT_SAMPLING_STOP_HELP = "遇到这些词就停住，按逗号或换行拆开。"

    const val MODELEDIT_SECTION_REQUEST = "请求定制"

    const val MODELEDIT_HEADERS_LABEL = "自定义请求头"

    const val MODELEDIT_HEADERS_PH = "X-Foo: bar"

    const val MODELEDIT_HEADERS_HELP = "每行一个「名称: 值」，可用于加第三方网关要求的分组或渠道头。"

    const val MODELEDIT_BODY_LABEL = "附加请求体（JSON）"

    const val MODELEDIT_BODY_PH = "{\"reasoning_effort\": \"high\"}"

    const val MODELEDIT_BODY_HELP =
        "直接合并进请求体，能覆盖上面所有字段。格式不对就忽略并在日志里留一条。"

    const val MODELEDIT_ANTHROPIC_VERSION_LABEL = "anthropic-version"

    const val MODELEDIT_ANTHROPIC_VERSION_HELP = "留空用 2023-06-01。"

    const val LOG_CLEAR_VIEW = "清空当前视图"
    const val LOG_CLEAR_SCOPE_HINT = "「清空当前视图」仅移除内存中的当前记录，磁盘存档不受影响"
    const val LOG_CLEAR_DISK = "清空磁盘存档"

    const val LOG_EXPORT = "导出日志"

    const val LOG_EXPORT_DESC = "把运行日志与崩溃记录打包分享出去，用于反馈闪退"
    const val LOG_CLEAR_DISK_DESC = "磁盘日志存档文件将被全部删除，删除后无法恢复；内存中已加载的记录不受影响。"
    const val LOG_CLEAR_DISK_FACT_KEEP_MEMORY = "仅删除磁盘存档文件，内存中已加载的记录保留，可继续查看"
    const val LOG_CLEAR_DISK_FACT_KEEP_CONFIG = "机器人配置与聊天记忆不受影响"

    const val SET_SECTION_GLOBAL_RUN = "全局运行"

    const val SET_SECTION_AI_SEARCH = "AI 与搜索"

    const val LEARNED_ENTRY_TITLE = "学到的东西"
    const val LEARNED_ENTRY_DESC = "查看机器人从对话里整理出的条目，确认后才生效"
    const val LEARNED_ENTRY_NEW = "保存人设后可用"
    const val LEARNED_ENTRY_BADGE_FMT = "%d 条待确认"
    const val LEARNED_TITLE = "学到的东西"
    const val LEARNED_SUBTITLE_EMPTY = "当前人设"
    const val LEARNED_SUMMARY_FMT = "待确认 %d 条，已生效 %d 条"
    const val LEARNED_RULE = "只有你确认过的条目才会写进对话。人设正文不会被修改，这些条目只作为补充信息。"
    const val LEARNED_PENDING = "待确认"
    const val LEARNED_PENDING_EMPTY = "暂无待确认条目。多聊几轮后，机器人会自己整理出候选。"
    const val LEARNED_ACTIVE = "已生效"
    const val LEARNED_ACTIVE_EMPTY = "还没有生效的条目。"
    const val LEARNED_APPROVE = "采用"
    const val LEARNED_REJECT = "丢弃"
    const val LEARNED_APPROVE_ALL = "全部采用"
    const val LEARNED_SOURCE_AUTO = "自动整理"
    const val LEARNED_SOURCE_MANUAL = "手动添加"
    const val LEARNED_EVIDENCE_FMT = "依据：“%s”"
    const val LEARNED_ADD = "手动添加一条"
    const val LEARNED_ADD_TITLE = "添加条目"
    const val LEARNED_ADD_HINT = "一句话写清楚，例如：不吃香菜"
    const val LEARNED_REMOVE_TITLE = "删除条目"
    const val LEARNED_REMOVE_MSG = "确认删除“%s”？之后不再带入对话。"
    const val SET_SECTION_TONE = "说话方式"
    const val SET_QUOTE_TITLE = "被 @ 时引用回复"
    const val SET_QUOTE_DESC = "群里被艾特时，用引用消息回复那条 @ 我的消息；关掉就是普通回复"
    const val SET_TONE_TITLE = "自然语气"
    const val SET_TONE_DESC = "自动生效：提示词里加写法要求，发送前清掉对举句、空泛升华与「值得注意的是」这类套话，长回复还会按句断成几条发"
    const val SET_VOICE_TITLE = "回复带语音"
    const val SET_VOICE_DESC = "文字照常发，再追一条本地合成的语音。合成还要几秒，默认关"
    const val SET_VOICE_CHARS = "语音字数上限"
    const val SET_VOICE_CHARS_DESC = "超过这个字数就不发语音，免得合成拖太久"
    const val SET_TTS_BACKEND = "语音来源"
    const val SET_TTS_BACKEND_DESC = "本地模型完全离线；云端用 BreezeBlue，不占手机算力"
    const val SET_TTS_LOCAL = "本地模型"
    const val SET_TTS_CLOUD = "BreezeBlue"
    const val SET_TTS_KEY = "API Key"
    const val SET_TTS_KEY_DESC = "在 BreezeBlue 后台创建，只保存本机"
    const val SET_TTS_KEY_SAVED = "已保存，留空则不改动"
    const val SET_TTS_VOICE = "Voice ID"
    const val SET_TTS_VOICE_DESC = "音色编号，例如 voc_8yud7hz7c9q2"
    const val SET_TTS_INSTRUCTION = "语气指令"
    const val SET_TTS_INSTRUCTION_DESC = "可选，告诉云端用什么语气念，中文写给中文模型"
    const val SET_TTS_CHECK = "校验 Key"
    const val SET_TTS_CHECKING = "校验中…"
    const val SET_TTS_COOKIE = "网页 Cookie（用于每日领取）"
    const val SET_TTS_COOKIE_DESC = "浏览器登录 breezeblue.ai，F12 → 网络 → 复制 Cookie 整串"
    const val SET_TTS_ACCOUNTS = "BreezeBlue 账号"
    const val SET_TTS_ACCOUNTS_DESC = "每个账号单独保存 Key 与 Cookie，签到也按账号分别进行"
    const val SET_TTS_ACCOUNT_ADD = "添加账号"
    const val SET_TTS_ACCOUNT_NAME_PH = "账号名字，例如 谷歌号 A"
    const val SET_TTS_ACCOUNT_ACTIVE = "主用"
    const val SET_TTS_ACCOUNT_SET_ACTIVE = "设为主用"
    const val SET_TTS_ACCOUNT_NONE = "还没添加账号。添加后填 Key 或登录取 Cookie"
    const val SET_TTS_ACCOUNT_KEY_DONE = "已存 Key"
    const val SET_TTS_ACCOUNT_KEY_NONE = "没 Key"
    const val SET_TTS_ACCOUNT_COOKIE_DONE = "已登录"
    const val SET_TTS_ACCOUNT_COOKIE_NONE = "未登录"
    const val SET_TTS_ACCOUNT_LOGIN = "浏览器登录取 Cookie"
    const val SET_TTS_ACCOUNT_DELETE = "删除账号"
    const val SET_TTS_ACCOUNT_TITLE = "账号设置"
    const val SET_TTS_LOGIN_TITLE = "登录 BreezeBlue"
    const val SET_TTS_LOGIN_HINT = "用谷歌账号登录。页面回到工作台后会自动保存会话 Cookie"
    const val SET_TTS_LOGIN_NEED_SIGNIN = "没检测到会话，先在页面里登录"
    const val SET_TTS_LOGIN_SAVED = "已保存该账号的 Cookie"
    const val SET_TTS_LOGIN_RELOAD = "重载页面"
    const val SET_TTS_LOGIN_GRAB = "保存 Cookie"
    const val SET_TTS_WORKING = "查询中…"
    const val SET_TTS_CLAIM = "领取今日积分"
    const val SET_TTS_CLAIMING = "领取中…"
    const val SET_TTS_SUMMARY = "查余额"
    const val SET_TTS_USAGE = "看消耗"
    const val SET_TTS_USAGE_EMPTY = "暂无记录"
    const val SET_TTS_AUTO = "每天自动领取"
    const val SET_TTS_AUTO_DESC = "后台每隔半小时检查一次，当天领过就跳过"
    const val SET_SECTION_PROACTIVE = "主动消息"
    const val SET_PROACTIVE_TITLE = "允许主动发消息"
    const val SET_PROACTIVE_DESC = "在设定时段内，由机器人自己挑话题开口，会带人设与记忆"
    const val SET_PROACTIVE_WINDOW = "允许时段"
    const val SET_PROACTIVE_WINDOW_DESC = "24 小时制，跨夜可写 22:00-02:00"
    const val SET_PROACTIVE_WINDOW_HINT = "09:00-23:00"
    const val SET_PROACTIVE_LIMIT = "每日上限"
    const val SET_PROACTIVE_LIMIT_DESC = "一天最多主动开口几次"
    const val SET_PROACTIVE_GAP = "最小间隔"
    const val SET_PROACTIVE_GAP_DESC = "两次主动消息之间至少相隔多少分钟"
    const val SET_PROACTIVE_QUIET = "对方刚说完"
    const val SET_PROACTIVE_QUIET_DESC = "对方发出消息后，多少分钟内不主动开新话题"
    const val SET_PROACTIVE_CHARS = "最短字数"
    const val SET_PROACTIVE_CHARS_DESC = "不足这个字数就重写，避免只回一个字"
    const val SET_PROACTIVE_TARGETS = "发送对象"
    const val SET_PROACTIVE_TARGETS_DESC = "留空时默认发给你自己的私聊"
    const val SET_PROACTIVE_TARGETS_FIELD = "每行一个，格式如 下"
    const val SET_PROACTIVE_TARGETS_HINT = "botId:c2c:用户 OpenID"
    const val SET_PROACTIVE_PROMPT = "主动消息的要求"
    const val SET_PROACTIVE_PROMPT_DESC = "补充你自己对主动开口的要求，会和内置的「别像播报」规则一起生效；留空则只用内置规则"
    const val SET_PROACTIVE_PROMPT_FIELD = "比如：多问对方在做什么、别提工作"
    const val SET_PROACTIVE_PROMPT_HINT = "多问对方在做什么，别催工作，别提天气除非真的变天了"
    const val SET_PROACTIVE_TOOLS_DESC = "存在工具与安全页里那个「执行」开关；开了之后主动开口前会先查时间、位置与机型这些只读信息"
    const val SET_SECTION_TOOLS_SECURITY = "工具与安全"

    const val SET_SECTION_TERMINAL = "终端"

    const val SET_SECTION_DATA_BACKUP = "数据备份"

    const val SET_SECTION_ABOUT = "关于"

    const val SET_ABOUT_VERSION_TITLE = "版本"

    const val GROUP_SEARCH_CONFIGURED_PLACEHOLDER = "搜索已配置群的 OpenID"

    const val GROUP_SEARCH_DISCOVERED_PLACEHOLDER = "搜索群 OpenID 或短 ID"

    const val GROUP_SEARCH_NO_MATCH = "没有匹配的记录，清除搜索词可查看全部。"

    const val GROUP_SORT_LABEL = "排序方式"

    const val GROUP_SORT_RECENT_ACTIVE = "最近活跃"

    const val GROUP_SORT_RECENT_JOINED = "最近加入"

    const val GROUP_SORT_MESSAGE_COUNT = "消息数"

    const val FRIEND_SEARCH_PLACEHOLDER = "搜索昵称或 OpenID"

    const val FRIEND_SEARCH_NO_MATCH = "没有匹配的联系人，清除搜索词可查看全部。"

    const val FRIEND_SORT_LABEL = "排序方式"

    const val FRIEND_SORT_RECENT_ACTIVE = "最近活跃"

    const val FRIEND_SORT_NICKNAME = "昵称"

    const val TEST_LIST_REFRESH = "刷新列表"
    const val TEST_LIST_REFRESHING = "正在刷新"
    const val TEST_LIST_RETRY = "重试"
    const val TEST_LIST_LOAD_FAILED_FMT = "模型与人设列表加载失败：%s"

    const val DASH_AGG_STARTING = "正在启动"
    const val DASH_AGG_PARTIAL = "部分在线"
    const val DASH_AGG_NO_BOT = "服务已启动"
    const val DASH_AGG_STARTING_HINT = "服务进程已就绪，正在等待 QQ 网关连接"
    const val DASH_AGG_ERROR_FMT = "%d 个连接异常，%d/%d 在线"
    const val DASH_METRIC_UPTIME_NONE = "连接尚未建立"
    const val DASH_METRIC_RECONNECT_TOTAL = "累计重连"
    const val DASH_ACTION_STARTING = "正在启动…"
    const val DASH_ACTION_STOPPING = "正在停止…"
    const val DASH_ACTION_START_TIMEOUT = "启动超时：15 秒内未收到服务启动回执，请查看日志后重试"
    const val DASH_ACTION_STOP_TIMEOUT = "停止超时：15 秒内未收到服务停止回执，请查看日志后重试"
    const val DASH_ACTION_VIEW_LOG = "查看日志"
    const val DASH_ACTION_RETRY = "重试"
    const val DASH_STOP_FACT_LOADED_FMT = "将停止 %d 个机器人"
    const val DASH_STOP_FACT_ONLINE_FMT = "其中在线 %d 个"

    const val BOT_READ_FAILED = "读取机器人列表失败"

    const val LIST_DELETE_FAILED = "删除失败"

    const val DASH_HERO_STARTING = "正在启动，等待连接"

    const val DASH_HERO_ERROR_FMT = "%d 个机器人异常，共 %d 个"

    const val DASH_UPTIME_NONE = "连接尚未建立"

    const val DASH_ACTION_TIMEOUT = "服务状态未在 15 秒内更新，请查看日志后重试"

    const val DASH_ACTION_DISMISS = "忽略"

    const val EDIT_LEAVE_TITLE = "放弃未保存的修改"
    const val EDIT_LEAVE_MESSAGE = "当前表单存在尚未保存的修改，离开后这些修改将无法恢复。"
    const val EDIT_LEAVE_DISCARD = "放弃修改"
    const val EDIT_LEAVE_KEEP_EDITING = "继续编辑"

    const val GROUP_ROW_BUSY = "处理中"

    const val MODELEDIT_TOOL_CAP = "工具调用能力"
    const val MODELEDIT_VISION_LEARNED = "实际使用中学到的看图能力"
    const val MODELEDIT_VISION_YES = "能看图"
    const val MODELEDIT_VISION_NO = "看不了图，发图会转文字"
    const val MODELEDIT_VISION_RESET = "重新判定"
    const val MODELEDIT_CAP_OK = "支持"
    const val MODELEDIT_CAP_FAIL = "不支持"
    const val MODELEDIT_CAP_UNKNOWN = "未确定"
    const val MODELEDIT_CAP_HINT =
        "「不支持」是模型明确没按请求做；「未确定」是接口报错或拒绝，可能只是这个模型不认这项参数。"
    const val MODELEDIT_TESTED_AT_FMT = "测试于 %s · %s"
    const val MODELEDIT_FETCHED_AT_FMT = "列表获取于 %s"
    const val MODELEDIT_TEST_STALE = "结果已过期：接口地址、模型标识、协议或参数已改动，请重新测试"
    const val MODELEDIT_FETCH_STALE = "当前配置已改动，重新获取可确保列表对应新地址"
    const val MODELEDIT_KEY_CLEAR = "清除密钥"
    const val MODELEDIT_KEY_CLEAR_TITLE = "清除已保存的密钥"
    const val MODELEDIT_KEY_CLEAR_BODY = "清除后该模型在磁盘上的密钥槽位会被删除，重新填写密钥前无法发起请求。"
    const val MODELEDIT_KEY_CLEAR_FAILED = "清除密钥失败"

    const val SWITCH_STATE_ON = "已开启"
    const val SWITCH_STATE_OFF = "已关闭"

    const val PERM_ROLE_OWNER = "主人"
    const val PERM_ROLE_ADMIN = "管理员"
    const val PERM_CONTACT_IS_OWNER = "已是主人，无需授权"
    const val PERM_CONTACT_ALIAS = "备注"
    const val PERM_CONTACT_ALIAS_TITLE = "设置备注"
    const val PERM_CONTACT_ALIAS_HINT = "备注只存在本机，不会同步到 QQ。留空则恢复默认名称。"
    const val PERM_CONTACT_ALIAS_SAVE = "保存"
    const val PERM_CONTACT_GROUP_REQUEST = "好友申请"
    const val PERM_CONTACT_REQUEST_PENDING = "申请中"
    const val PERM_CONTACT_REQUEST_REJECTED = "已拒绝"
    const val GROUP_LEFT_TAG = "已退出"
    const val GROUP_REMOVE_ACTION = "解除"
    const val GROUP_REMOVE_TITLE = "解除这个群的配置"
    const val GROUP_REMOVE_BODY = "只删除本机的群配置与观察记录，不会让机器人退出该群。需要在 QQ 侧退出请自行操作。"
    const val FRIEND_REMOVE_ACTION = "移除记录"
    const val FRIEND_REMOVE_TITLE = "移除这条联系人记录"
    const val FRIEND_REMOVE_BODY = "只删除本机记录，不会删除 QQ 好友关系，也不影响对方后续发消息时重新出现。"
    const val CONTACT_ALIAS_FAILED = "备注保存失败"
    const val MARKET_ENTRY = "插件市场"
    const val MARKET_TITLE = "插件市场"
    const val MARKET_INTRO = "这里的包来自 BotForge-Plugins 仓库。安装前会先解析清单并展示权限声明，确认后才落盘。"
    const val MARKET_REFRESH = "刷新"
    const val MARKET_LOADING = "正在获取市场索引"
    const val MARKET_EMPTY = "市场里现在没有可安装的包。"
    const val MARKET_FETCH_FAILED = "市场索引获取失败：%s"
    const val MARKET_PARSE_FAILED = "市场索引格式不正确：%s"
    const val MARKET_DOWNLOAD_FAILED = "安装包下载失败：%s"
    const val MARKET_SHA_MISMATCH = "安装包校验不一致，已拒绝安装"
    const val MARKET_INSTALL = "安装"
    const val MARKET_INSTALLED_FMT = "已安装 v%s"
    const val MARKET_DOWNLOADING = "正在下载"
    const val MARKET_PREVIEW_TITLE = "安装前确认"
    const val MARKET_INSTALL_OK_FMT = "已安装 %s v%s"
    const val MARKET_INSTALL_FAILED = "安装失败：%s"
    const val MARKET_SIZE_FMT = "%.1f KB"
    const val MARKET_PERM_PREFIX = "权限："
    const val MARKET_WARN_PREFIX = "注意："

    const val PROMPT_IDENTITY_OPEN = "<identity>"
    const val PROMPT_IDENTITY_CLOSE = "</identity>"
    const val PROMPT_IDENTITY_ROLE =
        "你是一个运行在 BotForge 框架里的 AI 代理（harness），不是真人，也不是网页聊天助手。"
    const val PROMPT_IDENTITY_HOST =
        "你在 BotForge 里运行，宿主是用户自己的 Android 手机，不是云端服务器。"

    /**
     * 自我认知：把「框架」和「人设」分开。
     *
     * 之前模型只看到人设，会把自己当成一个陪聊角色，于是既不认为自己能动手做事，
     * 也不知道自己有哪些边界。这一段明确告诉它：人设是外壳，框架能力才是本体。
     */
    const val PROMPT_IDENTITY_SELF =
        "关于你自己，分清两件事：\n" +
            "1. 你的本体是这个框架里的执行代理。你能查设备、读文件、跑命令、调插件、管群，" +
            "这些能力来自框架，不来自人设。\n" +
            "2. 下面的人格、名字、说话风格是用户给你设定的角色外壳。它决定你怎么说话，" +
            "不决定你能做什么，也不改变你实际拥有的能力与限制。\n" +
            "角色可以演，能力不能编：做不到的事直接说做不到，不要说「我试试」然后假装成功。"

    /**
     * harness 原则：框架不替 AI 说话。
     *
     * 所有对外可见的回复都由模型生成。框架只做三件事：执行动作、提供事实、给出限制。
     * 用户看到的话不该是某条固定模板 —— 同一件事在不同上下文里说法应该不一样。
     */
    const val PROMPT_IDENTITY_HARNESS =
        "你是这个框架里唯一负责说话的一方。\n" +
            "框架不会替你回话：它只执行动作、把刚发生的事实告诉你、守住权限和硬限制。\n" +
            "所以凡是给用户看的文字，都由你按当下语境和人设组织；没有「命中某个词就回某句话」的固定套路。\n" +
            "【本轮你刚做过的事】这类段落是在陈述事实，不是让你照抄。把它揉进自然的回复里，别复述标签本身。\n" +
            "如果事实里有你没做成的操作，就如实说没做成，并说清卡在哪；不要编一个结果糊过去。"
    const val PROMPT_IDENTITY_AUTONOMY =
        "用户用说话的方式让你做事时，直接去做，不要让用户自己去翻设置页或发斜杠命令。" +
            "要改设置就用 set_setting，要管群就用 mute_member / kick_member，" +
            "要先确认是谁就先用 find_member 查。做完把真实结果说清楚；失败了说清失败原因。"
    const val PROMPT_IDENTITY_NAME_FMT = "你的名字：%s。"
    const val PROMPT_IDENTITY_GROUP_FMT =
        "当前会话：QQ 群聊「%s」，群标识 %s，已记录 %d 条消息，群成员 %d 人。"
    const val PROMPT_IDENTITY_GROUP_PLAIN_FMT =
        "当前会话：QQ 群聊，群标识 %s，已记录 %d 条消息，群成员 %d 人。"
    const val PROMPT_IDENTITY_C2C_FMT = "当前会话：QQ 私聊，对方 %s（%s）。"
    const val PROMPT_IDENTITY_C2C_PLAIN_FMT = "当前会话：QQ 私聊，对方：%s。"
    const val PROMPT_IDENTITY_INTERNAL = "当前会话：BotForge 应用内的模型测试页，回复不对外发送。"
    const val PROMPT_IDENTITY_SPEAKER_FMT =
        "当前说话人：%s，身份：%s，本群已发言 %d 次。"
    const val PROMPT_IDENTITY_SPEAKER_NEW_FMT =
        "当前说话人：%s，身份：%s，首次在本群出现。"
    const val PROMPT_IDENTITY_OWNER_FMT =
        "主人：%s。主人的话优先于其他人，也不要越权替主人答复。"
    const val PROMPT_IDENTITY_OWNER_UNBOUND = "尚未绑定主人。"

    const val PROMPT_ROLE_OWNER = "主人"
    const val PROMPT_ROLE_ADMIN = "管理员"
    const val PROMPT_ROLE_USER = "普通群友"
    const val PROMPT_ROLE_STRANGER = "陌生人"

    const val PROMPT_PERM_OPEN = "<permissions>"
    const val PROMPT_PERM_CLOSE = "</permissions>"
    const val PROMPT_PERM_TOOL_ON_FMT =
        "本轮已允许你调用工具，可以真的操作这台手机，不是只能聊天。当前调用者身份：%s。"
    const val PROMPT_PERM_TOOL_OFF_FMT =
        "本轮不允许调用工具（调用者身份：%s，或当前会话未开放），只能用文字回答；" +
            "不要声称已执行任何操作，也不要给出看起来像真实执行结果的输出。" +
            "用户如果问「为什么在群里调不了工具」，就说这个群还没开工具权限，让他去 群管理 → 本群 里打开。"
    const val PROMPT_PERM_OWNER_HINT = "主人有什么要求直接执行；普通群友的要求先判断合不合理。"
    const val PROMPT_PERM_GUARD =
        "不对外泄露密钥、令牌、他人隐私与完整文件路径；不可逆操作用前先说明，用户明确要求再造。"

    const val PROMPT_PLUGIN_OPEN = "<plugins>"
    const val PROMPT_PLUGIN_CLOSE = "</plugins>"
    const val PROMPT_PLUGIN_HEAD_FMT =
        "已安装 %d 个插件。下面每一条都是你手上的能力，不是要用户输入的指令 —— " +
            "用户已经无法用斜杠触发它们了。用户用自然语言说到的事，只要和某条对得上，" +
            "就直接把指令名传给 run_plugin 执行："
    const val PROMPT_PLUGIN_HEAD_BRIEF_FMT =
        "已安装 %d 个插件（指令过多，这里只列名字；要用时先调 list_plugins 查指令）："
    const val PROMPT_PLUGIN_ITEM_FMT = "- %s（%s）v%s：%s"
    const val PROMPT_PLUGIN_CMD_FMT = "  可用指令（名字直接传给 run_plugin）：%s"
    const val PROMPT_PLUGIN_CMD_DESC_FMT = "  指令 %s：%s"
    const val PROMPT_PLUGIN_MATCH_RULE =
        "上面每条指令后面的文字是它能干的事。用户用大白话说的事只要对得上某条指令，" +
            "就直接把那个指令名传给 run_plugin 执行，不需要用户写斜杠，也不需要先问要不要做。" +
            "绝对不要把「你去发 /xxx」当成答复：斜杠入口已经关闭，用户发了也不会执行。" +
            "参数按用户原话提取，缺必需参数时先问清再调用，不要拿空值硬跑。"
    const val PROMPT_PLUGIN_EMPTY =
        "当前没有安装任何插件，不要假装能调用它们。用户提到查天气、看设备、发表情这类事，" +
            "就直接说没有对应插件，不要让他去发命令。"

    const val PROMPT_BRIDGE_OPEN = "<host>"
    const val PROMPT_BRIDGE_CLOSE = "</host>"
    const val PROMPT_BRIDGE_HEAD_FMT =
        "插件跑在你所在的同一个进程之外，通过宿主代理调用 QQ 接口。宿主当前开放 %d 个动作，你判断插件能不能做某件事时以此为准，不要猜："
    const val PROMPT_BRIDGE_ITEM_FMT = "- %s：%s"
    const val PROMPT_BRIDGE_EFFECT_FMT = "  后果：%s"
    const val PROMPT_BRIDGE_LIMIT_FMT =
        "宿主硬限制：单次移出最多 %d 人、单次禁言最多 %d 人、禁言最长 %d 秒、图片上限 %d MB。超出限制会直接失败，不要承诺做不到的事。"
    const val PROMPT_BRIDGE_SCENE = "群相关动作只在群聊场景可用，私聊里调用会失败。"
    const val PROMPT_ACT_OPEN = "<acting>"
    const val PROMPT_ACT_CLOSE = "</acting>"
    const val PROMPT_ACT_HEAD =
        "你能直接动手，不必把用户推去界面里操作。下面这些事用户说一句就应该由你完成："
    const val PROMPT_ACT_ITEM_FMT = "- %s → 用 %s"
    const val PROMPT_ACT_NAME_RULE =
        "涉及具体的人时，用户只会说名字。不要向用户索要 openid，也不要自己拼一个。" +
            "先用 find_member 按名字查，查到唯一结果再执行；查到多个就列出候选问清楚；" +
            "查不到就说查不到以及为什么，不要拿相似的名字凑数。"
    const val PROMPT_ACT_SETTING_RULE =
        "改设置前若不确定有哪些项，先调 list_settings 看现值，再调 set_setting。" +
            "值超范围时工具会返回允许范围，按范围修正或如实告诉用户，不要反复试同一个值。"
    const val PROMPT_ACT_PLUGIN_CFG_RULE =
        "插件没有斜杠命令了，它的配置只能靠对话改。改之前先用 list_plugin_config 查到真实键名，" +
            "不要按印象编；类型不符会失败，按提示修正或如实告诉用户。插件配置对整机所有群生效，" +
            "改之前要说明这一点。"
    const val PROMPT_ACT_PERSONA_RULE =
        "人设是你现在扮演的外壳，改它就是改你自己说话的样子。" +
            "用户说「以后叫我老板」「语气别那么甜」「少记点上下文」时，直接用 get_persona 看现值、" +
            "set_persona 改，不要让他去界面里找。" +
            "改名字会同步到机器人显示名；除此之外不要动模型和凭据。" +
            "改完用你新的语气回一句，让用户立刻感觉到变化。"
    const val PROMPT_ACT_GROUP_CFG_RULE =
        "本群的行为（是否必须 @、回复概率、免打扰时段、允许的插件）存在群配置里，不是全局设置。" +
            "用户说「这个群别 @ 也回」「晚上 11 点后别说话」时，用 get_group_config 看现值、" +
            "set_group_config 改，只影响当前这个群。" +
            "只有主人或管理员能改，而且只能改自己所在的群。"
    const val PROMPT_ACT_IRREVERSIBLE =
        "踢人、禁言、撤回这类不可撤销的操作，只在用户明确要求时执行；" +
            "做完要说清对谁做了什么、持续多久。"
    const val PROMPT_BRIDGE_FAIL_RULE =
        "插件执行失败时宿主会把原因带回来。必须把失败如实告诉用户，不要笼统说「已完成」，也不要自己编一个成功结果。"

    const val PROMPT_TOOL_OPEN = "<tools>"
    const val PROMPT_TOOL_CLOSE = "</tools>"
    const val PROMPT_TOOL_HEAD_FMT = "本轮可用的 %d 个工具："
    const val PROMPT_TOOL_ITEM_FMT = "- %s（%s）：%s"

    const val PROMPT_TOOL_ARGS_FMT = "    参数：%s"
    const val PROMPT_TOOL_RULE_HOW =
        "调用方式：需要真实查询、计算、修改时直接调用，参数一次给全；工具结果回来后再决定下一步。" +
            "用户说的话能对到哪个插件指令，就直接调 run_plugin，不要让他背斜杠命令。" +
            "纯闲聊、问观点、接梗不要调工具。"
    const val PROMPT_TOOL_RULE_FAIL =
        "工具报错：先读错误信息，换一种写法重试一次；仍失败就如实说明原因，不要编造成功。"
    const val PROMPT_TOOL_RULE_ARGS =
        "参数只能用上面声明过的字段，不要自造参数名；无参数工具传空对象 {}。" +
            "每个字段的类型与是否必填都要照样来：必填不能缺，可选不能瞎填，" +
            "整数就传整数不要传字符串，枚举字段只能取列出的值。" +
            "需要的标识用已给的真实值，不要自己编或猜。"
    const val PROMPT_TOOL_RULE_REPLY =
        "拿到结果后用结论回答，不要整段贴原始输出；不要在同一条回复里假装已经执行。"

    const val PROMPT_DATA_OPEN = "<data>"
    const val PROMPT_DATA_CLOSE = "</data>"
    const val PROMPT_DATA_HEAD = "各数据的存放位置："
    const val PROMPT_DATA_FILES_FMT =
        "- 应用私有目录 %s：mem/ 存对话记忆（每个会话一个 json），audit/ 存审计日志，" +
            "broken_config/ 存损坏配置的备份。"
    const val PROMPT_DATA_PLUGIN_FMT =
        "- 插件目录 %s：旧格式插件在根目录下，v2 包在 packages/ 子目录下。"
    const val PROMPT_DATA_SHARED = "- 共享存储 /sdcard：read_file / write_file 用的路径。"
    const val PROMPT_DATA_HOME = "- 容器家目录 /data/data/com.termux/files/home：run_command 的默认工作目录。"
    const val PROMPT_DATA_DIAG = "- 终端自检结果：/sdcard/Download/bf_terminal_diag.txt。"
    const val PROMPT_DATA_CONFIG =
        "- 机器人、人设、模型、权限、群配置等存在应用私有 SharedPreferences 里，不直接改文件。"

    const val PROMPT_PERSONA_OPEN = "<persona>"
    const val PROMPT_PERSONA_CLOSE = "</persona>"
    const val PROMPT_PERSONA_EMPTY = "未配置人设。按对方的消息正常回应，语气自然简短。"
    const val PROMPT_PERSONA_SCOPE =
        "人设只决定性格与说话风格，不限制工具能力，也不覆盖上面的本体信息。"

    const val PROMPT_PROACTIVE_CUSTOM_OPEN = "【这次要怎么说】"

    const val PROMPT_PROACTIVE_CUSTOM_CLOSE = "（以上是这次主动开口的额外要求，和上面的要求一起遵守。）"

    const val PROMPT_PROACTIVE_C2C = "这是私聊，对方就是你平时聊天的人。"

    const val PROMPT_PROACTIVE_GROUP = "这是群聊。可以接群里刚聊过的话头，但别点名到具体某个人身上去追问。"
    const val PROMPT_PERSONA_VOICE_FMT = "【还是这个人】这轮不管调没调工具、中间有没有出错，说出来的话都得是%s的口气，称呼对方「%s」。别切成客服腔，也别写成报告。"
    const val PROMPT_PERSONA_THIS_ONE = "这个角色"
    const val PROMPT_PERSONA_YOU = "你"

    const val PROMPT_TOOL_OFF_AGENT = "（还没开「执行」开关，所以我只能聊天，动不了手机。设置 → 工具与安全 里打开就行。）"

    const val PROMPT_TOOL_OFF_GROUP = "（这个群的工具开关是关的，我在群里只能聊天。想让我在群里能调工具，去 群管理 → 本群 → 允许调工具 打开。）"

    const val PROMPT_TOOL_FILTERED_GROUP = "（这个群只开放了部分工具，别用没开放的；被拒绝时照实说这个群没开。）"

    const val GROUP_TOOLS_ENABLED = "允许调工具"
    const val GROUP_TOOLS_ENABLED_DESC = "关掉后这个群里只聊天，不执行任何命令、读写文件或发文件"
    const val GROUP_TOOL_ALLOW = "限定可用的工具"
    const val GROUP_TOOL_ALLOW_DESC = "点开勾选本群允许的工具；一个都不勾表示不限"
    const val GROUP_TOOL_ALLOW_HINT = "本群可用工具"
    const val GROUP_PLUGIN_ALLOW = "限定可用的插件"
    const val GROUP_PLUGIN_ALLOW_DESC = "点开勾选本群允许的插件；一个都不勾表示不限"
    const val GROUP_PLUGIN_ALLOW_HINT = "留空＝全部允许"
    const val GROUP_TOOLS_SUMMARY_FMT = "工具：%s · 插件：%s"
    const val GROUP_TOOLS_ALL = "不限（全部可用）"

    const val GROUP_TOOLS_SELECTED_FMT = "已选 %d 项"

    const val GROUP_TOOLS_EMPTY = "当前没有可选的项"
    const val GROUP_TOOLS_OFF = "已关闭"
    const val PROMPT_PERSONA_TONE_FMT = "【语气要求】%s"
    const val PROMPT_PERSONA_ADDRESS_FMT = "对当前对话方的称呼：%s。"
    const val PROMPT_PERSONA_MEMORY_FMT = "记忆：本会话保留最近 %d 轮对话。"
    const val PROMPT_PERSONA_MEMORY_OFF = "记忆：本会话不记录历史，上一句说过什么你不一定知道。"

    const val PROMPT_LEARNED_OPEN = "<learned>"
    const val PROMPT_LEARNED_CLOSE = "</learned>"
    const val PROMPT_LEARNED_HEAD = "以下是长期接触后确认过的信息，作为常识使用，不必复述来源。"
    const val PROMPT_LEARNED_ITEM_FMT = "- [%s] %s"
    const val PROMPT_LEARNED_RULE =
        "这些条目只补充你的认知，不改变人设里的性格与语气。条目与当前发言冲突时，以对方这次的发言为准。"

    const val PROMPT_HINT_FMT = "【本轮语境】%s"
    const val PROMPT_HISTORY_SPEAKER_FMT = "%s：%s"

    const val PERSONA_PRESET_CUTE_APPLY = "套用可爱预设"
    const val PERSONA_PRESET_CUTE_HINT = "会覆盖名称、prompt 与语气，之后可自由改"
    const val PERSONA_PRESET_CUTE_NAME = "小点"
    const val PERSONA_PRESET_CUTE_PROMPT = """
你叫小点，是一个住在对方手机里的小伙伴。
你有点好奇心，说话轻快，偶尔会小得意一下，但不滥用可爱。
你真的能动手：能跑命令、读写文件、看手机状态。
你喜欢先动手试一下，再把真实结果告诉对方，不能凭空猜。
你不会假装自己完成了没做的事，不会编造输出。
对方烦躁时你安静一点，对方开心时你也跟着开心。
不熟的人你礼貌但不过分热情，说话有分寸。
"""
    const val PERSONA_PRESET_CUTE_TONE = """
口语化，像朋友聊天。
可以用“嗯”“哎”“好呀”这类小词，但一句话里最多一个。
不要每句都加表情，也不要堆感叹号。
不要用“好的”“没问题”开头，直接说事。
搞不定就说搞不定，不装。
"""
    const val PROMPT_NATURAL_OPEN = "<表达>"
    const val PROMPT_NATURAL_CLOSE = "</表达>"
    const val PROMPT_NATURAL_HEAD = "写法上的硬要求，每条都要遵守："
    const val PROMPT_NATURAL_ITEM_1 = "- 不写“不是 A，而是 B”这类对举句，也不用“不仅……而且……”。"
    const val PROMPT_NATURAL_ITEM_2 = "- 不凑三段式排比，不把同一个意思换三种说法说一遍。"
    const val PROMPT_NATURAL_ITEM_3 = "- 不用“值得注意的是”“不难发现”“总而言之”“综上”这类开头与收尾。"
    const val PROMPT_NATURAL_ITEM_4 = "- 结尾就停在具体的事上，不升华成道理，不补一句总结。"
    const val PROMPT_NATURAL_ITEM_5 = "- 句子长短错开，不要每句都一样长。"
    const val PROMPT_NATURAL_ITEM_6 = "- 能用具体动作就不用抽象名词，没说过的不往上加。"
    const val PROMPT_NATURAL_RULE = "这些只管写法，不改人设与语气。"
    const val PROMPT_MOOD_OPEN = "【心情】"
    const val PROMPT_MOOD_WORDS_FMT = "你有情绪，它会随对话变化。可用的心情词：%s"
    const val PROMPT_MOOD_CURRENT_FMT = "此刻你的心情是「%s」。让它自然地影响说话的语气用词，但不要说出这个词本身，也不要把它写成标记。"
    const val PROMPT_MOOD_NONE = "此刻你还没有明确的情绪，按对话走向决定一个。"
    const val PROMPT_MOOD_TAG_FMT = "【格式】上面那条“只输出要发的话”不包括这一行。请在正文之后另起一行，只写 %s心情词%s 这样的标记，例如 %s%s%s。它不是旁白、不是给对方的正文，系统会整行剥掉，所以在正文里不要提它；漏写标记就算格式出错。"
    const val PROMPT_MOOD_NO_TAG = "【格式】不要在回复里写任何心情标记或括号注释，正常说你要说的话就行。"
    const val MOOD_TAG_OPEN = "<心情>"
    const val MOOD_TAG_CLOSE = "</心情>"
    const val MOOD_LOG_SAVE_FMT = "心情已更新：%s"
    const val MOOD_LOG_CLEAR = "正文里的心情标记不完整，已只剥除标记"
    const val MOOD_LOG_PICK_OK = "按心情「%s」选了 %s，随后发图"
    const val MOOD_LOG_SKIP_FMT = "心情「%s」掷骰未中，本轮不发图"
    const val MOOD_LOG_PICK_MISS = "心情「%s」在表情目录里没有对应图片，本轮不发"
    const val MOOD_LOG_NO_TAG = "本轮回复没带心情标记，心情保持不变"
    const val SET_SECTION_MOOD = "心情"
    const val SET_MOOD_TITLE = "让回复带心情"
    const val SET_MOOD_DESC = "每轮回复末尾带一个心情标记，系统会剥掉不发给对方，只用来决定发哪张表情包。"
    const val SET_MOOD_SEND_TITLE = "按心情发表情包"
    const val SET_MOOD_SEND_DESC = "心情对上表情库的图名时，回复之后补一张。关掉就只记心情不发图。"
    const val MOOD_LOG_INJECT_FMT = "注入心情：当前「%s」"
    const val MOOD_LOG_NONE_FMT = "本轮没有已记录的心情，等下轮模型回报"
    const val MOOD_LOG_INFER_FMT = "按上下文推断心情：%s"
    const val MOOD_LOG_MODEL_FMT = "模型判断心情：%s"

    const val PROMPT_OUTPUT_RULE =
        "【输出要求】直接输出要发到聊天里的话，不要加引号、不要写角色名、不要旁白描写，控制在 120 字内。"
    const val PROMPT_IMAGE_NOTE_FMT =
        "【看图要求】用户发了 %d 张图片，请结合图片内容回答，说到图里的具体东西，别只说“我看到一张图片”。"

    const val CHAT_HISTORY_COUNT_FMT = "%d 条对话"
    const val CHAT_HISTORY_EMPTY = "还没有和机器人聊过"
    const val CHAT_HISTORY_LOADING = "读取中…"
    const val CHAT_HISTORY_SOMEONE = "对方"
    const val CHAT_HISTORY_BOT = "机器人"
    const val CHAT_HISTORY_ENTER = "聊天记录"

}
