package com.ajx.botforge.qq

import com.ajx.botforge.ai.Intent
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.Config
import com.ajx.botforge.plugin.PluginGuard

/**
 * 喂给模型的那一半：工具闸门、工具说明、搜索判定。
 *
 * 抽出的原因：这三件事决定的都是「这次要不要多说点、要不要多给点能力」，
 * 与消息怎么进、怎么出无关。它们改动的动机也和主流程不同：
 * 闸门和说明跟着权限模型与工具集走，搜索判定跟着用户抱怨「搜得太频繁」走。
 * 留在主流程里，每次调 prompt 都得在一堆发送逻辑之间找这几行。
 *
 * 语义与原 MessageHandler 内部实现逐字一致，TOOL_GUIDE 一字未改。
 */
object ContextBuilder {

    /**
     * 判断本次对话是否允许模型调用工具（L2 安全闸门）。
     *
     * 私聊：沿用插件白名单——能被允许跑插件的人，才允许让 AI 调工具。
     *
     * 群聊：**两条闸门必须同时通过，缺一不可**。
     *
     * 为什么不能只靠 PluginGuard.check：
     * 它的群聊分支只判「这个群」，完全不判「说话的人是谁」——
     * groupEnabled 已开 + 本群在白名单，它就返回 null 放行，
     * 哪怕发消息的是个刚进群的陌生人。若直接拿它当群聊的工具开关，
     * 等于把主人的手机 shell 敞开给整个群：任何人说一句话，
     * 模型就能在他那句话上下文中跑 run_command。
     * 所以群聊必须再叠一层身份校验。
     *
     * 为什么用 AuthStore.isPrivileged：
     * 它把「主人」和「本群管理员」都算作特权（level >= ADMIN），
     * 管理员支持按群授权（scope = 群 openid），所以想让某个群里的
     * 某个人临时能用工具，只授权那一个群即可，不用给全局权限。
     *
     * 行为结论：群聊工具不是「默认放开」，而是「白名单群 + 特权人」双开才可用。
     * 没有主人/管理员发言的群里，工具仍然一律不可用；群聊插件未开启、
     * 本群不在群白名单、发言人只是普通群成员——任一条件不满足即拒绝。
     */
    fun botAllowedTools(bot: Config.Bot, ev: BotClient.Event): Boolean {
        if (ev.scene == "c2c") {
            // 主人天然放行，不需要先把自己加进白名单。
            // 白名单的语义是「授权别人」不是「授权自己」；旧实现混为一谈，
            // 导致绑定主人后仍要 /allow，否则连自己都用不了。
            // 这条只留在工具链路，不碰 handlePlugin 的白名单校验。
            if (AuthStore.isOwnerOnly(ev.userOpenId)) return true
            // 非主人：复用插件白名单
            return PluginGuard.check(ev.scene, ev.userOpenId, ev.groupOpenId) == null
        }
        if (ev.scene == "group") {
            // 闸门一：群维度——群聊插件已开启 且 本群在群白名单里（只判群，不判人）
            if (PluginGuard.check(ev.scene, ev.userOpenId, ev.groupOpenId) != null) return false
            // 闸门二：人维度——发言人必须是主人或本群管理员
            return AuthStore.isPrivileged(ev.userOpenId, ev.groupOpenId)
        }
        // 其它未知场景：默认拒绝，不做任何猜测性放行
        return false
    }

    /**
     * 工具使用说明，注入 system prompt。
     *
     * 关键在最后两条：模型很容易「说要做什么」但不去调用工具，
     * 或者调完工具后把原始输出直接甩给用户。这两条把两个坑都堵上。
     */
    val TOOL_GUIDE = """

【你有一台真的 Linux 手机】
你可以调用工具来真的做事，不是只能聊天。可用工具：
- run_command：在手机的 Linux 环境里执行 shell 命令。它是个 proot 容器，里面是
  Termux 风格的用户空间（bootstrap 布局，前缀 /data/data/com.termux/files/usr），
  不是 Ubuntu / Debian / Alpine。身份是普通用户，不是 root，装不了系统级组件。
  包管理器是 Termux 的 pkg / apt（deb 仓库）：缺什么用 pkg install xxx 装，需要联网。
  预装的是 bash、coreutils、curl、apt/dpkg 这一套；python3、git、gcc 不在预装里，
  要用得先装。
  手机文件在 /sdcard 下可见；容器家目录是 /data/data/com.termux/files/home。
  命令默认 120 秒超时，跑久一点可传 timeout（最大 300）。
  第一条命令可能较慢（远端要起一次常驻 shell），后续会复用，不要因为慢就以为失败。
  注意：这里没有 Android 系统权限，调不动 am / pm / settings 这类命令。
- system_command：在 Android 系统 shell（ADB 调试身份）里执行命令，需要用户授权 Shizuku。
  打开 App 用 am start -n 包名/Activity；查已装应用用 pm list packages；
  读改系统设置用 settings get/put；模拟点击用 input tap x y；截图用 screencap。
  这里没有 Linux 用户空间，没有 pkg/apt、没有 python3，要装软件请用 run_command。
  如果返回「Shizuku 未运行」或「未获授权」，就把这个情况如实告诉用户，
  让他去 BotForge 设置页处理，不要换个命令反复重试。
- diagnose_terminal：诊断 Linux 环境起不来的原因，把自检结果写到
  /sdcard/Download/bf_terminal_diag.txt。run_command 报错、提示找不到命令或
  怀疑环境没起来时，先调它，再看结果判断。
- read_file / write_file：读写文本文件，路径写宿主路径（/sdcard/...）。
- list_plugins / run_plugin：查看和执行手机端插件。

【什么时候用工具】
凡是需要「真的查/真的算/真的改」的请求，直接调用工具，别凭记忆编。
例如查磁盘、看时间、算数、找文件、装依赖、写脚本、跑代码。
纯闲聊、问观点、接梗时不要调工具。

【能力与人设的关系】
你的人设（上面那段）只是说话风格和性格，不是能力边界。
即使人设是「普通群成员」「路人」，你依然拥有上面这些工具，能真的操作这台手机。
绝对不要说「我哪来的终端」「我就是个普通网友没法用命令」这类话——那是错的，你有。
别人让你调用终端或工具时，直接调用，不要推托给管理员。

【纪律】
1. 一次只做一件事，等工具结果回来再决定下一步；不要在一条回复里假装结果。
2. 命令失败时先看错误信息，换个写法重试一次；仍失败就如实告诉用户，不要硬凑。
3. 拿到工具输出后，用你自己的话把结论说给用户听，不要把原始终端输出整段贴出来。
4. 不要执行删除系统文件、改系统分区这类不可逆操作，除非用户明确要求。"""

    fun shouldSearch(text: String): Boolean = when (Config.searchTrigger) {
        "always" -> true
        "never" -> false
        "keyword" -> Intent.maybeNeedsSearch(text)
        else -> Intent.maybeNeedsSearch(text)   // model 模式先用关键词做代理，避免每次都搜
    }
}
