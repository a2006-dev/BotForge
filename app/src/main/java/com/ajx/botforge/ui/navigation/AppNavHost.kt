package com.ajx.botforge.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ajx.botforge.ui.components.BotBottomBar
import com.ajx.botforge.ui.components.NavTab
import com.ajx.botforge.ui.screens.AboutScreen
import com.ajx.botforge.ui.screens.AuditLogScreen
import com.ajx.botforge.ui.screens.BotEditScreen
import com.ajx.botforge.ui.screens.BotListScreen
import com.ajx.botforge.ui.screens.CapabilitiesScreen
import com.ajx.botforge.ui.screens.DashboardScreen
import com.ajx.botforge.ui.screens.ExtensionDetailScreen
import com.ajx.botforge.ui.screens.ExtensionHubScreen
import com.ajx.botforge.ui.screens.GroupListScreen
import com.ajx.botforge.ui.screens.LogScreen
import com.ajx.botforge.ui.screens.MemoryScreen
import com.ajx.botforge.ui.screens.ModelEditScreen
import com.ajx.botforge.ui.screens.ModelListScreen
import com.ajx.botforge.ui.screens.PersonaEditScreen
import com.ajx.botforge.ui.screens.PersonaListScreen
import com.ajx.botforge.ui.screens.PermissionsScreen
import com.ajx.botforge.ui.screens.PluginScreen
import com.ajx.botforge.ui.screens.SettingsScreen
import com.ajx.botforge.ui.screens.TerminalScreen
import com.ajx.botforge.ui.screens.TestChatScreen
import com.ajx.botforge.ui.screens.ToolPackageScreen
import com.ajx.botforge.ui.screens.ToolScreen

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController(),
    onRequestBattery: () -> Unit = {},
    onRequestOverlay: () -> Unit = {},
    onApplyShizuku: () -> Unit = {},
    onReloadBots: () -> Unit = {},
    /** 首页的启动/停止主操作 */
    onToggleService: () -> Unit = {},
    /** 补齐通知/悬浮窗/电池白名单权限 */
    onRequestPermissions: () -> Unit = {}
) {
    // 当前所在路由。底部栏画在 NavHost 外面，只有订阅返回栈变化才能跟着页面切走。
    // 这里拿到的是路由模板（如 "bots/edit?id={id}"）而不是填好参数的地址，
    // 但 NavTab 的五个顶层路由都不带参数，模板即等于 Routes 里的常量值。
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Column 让 NavHost 与底部栏成为上下排列的「兄弟」，而不是互相叠放：
    // NavHost 拿 weight(1f)，只占底部栏以上的空间；底部栏按自身内容高度
    // （1dp 分隔线 + 56dp 导航行）单独占位。这样内容永不被遮挡，
    // 也不需要把底部栏高度写死成一段底部 padding 去凑。
    // 注意：不能改成 Box + fillMaxSize，那样 NavHost 会铺满整屏、被底部栏压住。
    Column(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.weight(1f)
        ) {

            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onOpenBots = { navController.navigate(Routes.BOTS) },
                    onOpenModels = { navController.navigate(Routes.MODELS) },
                    onOpenLogs = { navController.navigate(Routes.LOGS) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    onToggleService = onToggleService,
                    onRequestPermissions = onRequestPermissions
                )
            }

            composable(Routes.BOTS) {
                BotListScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.botEdit(id)) },
                    onGroups = { botId -> navController.navigate(Routes.botGroups(botId)) }
                )
            }

            composable(
                route = "${Routes.BOT_EDIT}?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                BotEditScreen(
                    botId = id,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(
                route = "${Routes.BOT_GROUPS}?botId={botId}",
                arguments = listOf(
                    navArgument("botId") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val botId = entry.arguments?.getString("botId").orEmpty()
                GroupListScreen(
                    botId = botId,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.PERSONAS) {
                PersonaListScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.personaEdit(id)) }
                )
            }

            composable(
                route = "${Routes.PERSONA_EDIT}?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                PersonaEditScreen(
                    personaId = id,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.MODELS) {
                ModelListScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.modelEdit(id)) }
                )
            }

            composable(
                route = "${Routes.MODEL_EDIT}?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                ModelEditScreen(
                    modelId = id,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.LOGS) {
                LogScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onRequestBattery = onRequestBattery,
                    onRequestOverlay = onRequestOverlay,
                    onApplyShizuku = onApplyShizuku,
                    onReloadBots = onReloadBots,
                    onOpenToolPackages = { navController.navigate(Routes.TOOL_PACKAGES) },
                    onOpenCapabilities = { navController.navigate(Routes.CAPABILITIES) },
                    onOpenTestChat = { navController.navigate(Routes.TEST_CHAT) },
                    onOpenMemory = { navController.navigate(Routes.MEMORY) },
                    onOpenExtensions = { navController.navigate(Routes.EXTENSIONS) },
                    // QuickLinks 移除后，原本只能从首页进入的几个二级页改由设置页承接。
                    onOpenPersonas = { navController.navigate(Routes.PERSONAS) },
                    onOpenModels = { navController.navigate(Routes.MODELS) },
                    onOpenTools = { navController.navigate(Routes.TOOLS) },
                    onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    // 设置页的「终端环境 → 配置/重装」跳这里。
                    // 之前漏传此参数，走的是默认空 lambda，点击毫无反应。
                    onOpenTerminal = { navController.navigate(Routes.TERMINAL) }
                )
            }

            composable(Routes.PLUGINS) {
                PluginScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.PERMISSIONS) {
                PermissionsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.TERMINAL) {
                TerminalScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.TOOLS) {
                ToolScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.TOOL_PACKAGES) {
                ToolPackageScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.CAPABILITIES) {
                // 能力页是生态聚合页：入口都在这一页上，所以五个回调全要接线。
                // 不接的话它们走默认空 lambda，点了没反应——这正是 B2 那一类漏传。
                CapabilitiesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExtensions = { navController.navigate(Routes.EXTENSIONS) },
                    onOpenToolPackages = { navController.navigate(Routes.TOOL_PACKAGES) },
                    onOpenAuditLog = { navController.navigate(Routes.AUDIT_LOG) },
                    onOpenMemory = { navController.navigate(Routes.MEMORY) },
                    onOpenTestChat = { navController.navigate(Routes.TEST_CHAT) }
                )
            }

            composable(Routes.TEST_CHAT) {
                TestChatScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.MEMORY) {
                MemoryScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.AUDIT_LOG) {
                AuditLogScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.EXTENSIONS) {
                ExtensionHubScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlugin = { navController.navigate(Routes.PLUGINS) },
                    onOpenToolPackages = { navController.navigate(Routes.TOOL_PACKAGES) },
                    onOpenDetail = { pluginId ->
                        navController.navigate(Routes.extensionDetail(pluginId))
                    }
                )
            }

            // 单个扩展详情。插件 id 可能含 `/`、空格等字符，作为路径段会破坏匹配，
            // 所以沿用本文件既有带参路由的 query 参数写法。
            composable(
                route = "${Routes.EXTENSION_DETAIL}?pluginId={pluginId}",
                arguments = listOf(
                    navArgument("pluginId") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val pluginId = entry.arguments?.getString("pluginId").orEmpty()
                ExtensionDetailScreen(
                    pluginId = pluginId,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        // 只在 NavTab 声明的五个顶层路由（dashboard / bots / capabilities / logs /
        // settings）上出现。indexOfRoute 对任何二级页返回 -1，这里就整条不画——
        // 那些页面自己有 PageTopBar 的返回按钮，再叠一条底部栏会出现
        // 「返回上一级」与「跳到另一个 Tab」两种导航语义并存。
        if (NavTab.indexOfRoute(currentRoute) >= 0) {
            BotBottomBar(
                currentRoute = currentRoute,
                onSelect = { tab ->
                    navController.navigate(tab.route) {
                        // 顶层 Tab 之间是平级切换，不是层层下钻：
                        // 先回到起点并把途经页面的状态存起来，restoreState 再恢复目标
                        // Tab 原有的栈，所以来回切 Tab 不会被重置。
                        // launchSingleTop 保证连点同一个 Tab 不会叠出多份副本。
                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    }
}