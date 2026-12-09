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
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.screens.ChatHistoryScreen
import com.ajx.botforge.ui.screens.ModelAssignScreen
import com.ajx.botforge.ui.screens.FriendListScreen
import com.ajx.botforge.ui.screens.GroupListScreen
import com.ajx.botforge.ui.screens.GroupMembersScreen
import com.ajx.botforge.ui.screens.LogScreen
import com.ajx.botforge.ui.screens.MemoryScreen
import com.ajx.botforge.ui.screens.ModelEditScreen
import com.ajx.botforge.ui.screens.ModelHubScreen
import com.ajx.botforge.ui.screens.ModelListScreen
import com.ajx.botforge.ui.screens.LearnedProfileScreen
import com.ajx.botforge.ui.screens.PersonaEditScreen
import com.ajx.botforge.ui.screens.PersonaListScreen
import com.ajx.botforge.ui.screens.PermissionsScreen
import com.ajx.botforge.ui.screens.PluginMarketScreen
import com.ajx.botforge.ui.screens.SettingsScreen
import com.ajx.botforge.ui.screens.TerminalScreen
import com.ajx.botforge.ui.screens.TestChatScreen
import com.ajx.botforge.ui.screens.ToolPackageScreen
import com.ajx.botforge.ui.screens.TokenStatsScreen
import com.ajx.botforge.ui.screens.ToolScreen
import com.ajx.botforge.ui.screens.TtsLoginScreen

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController(),
    onRequestBattery: () -> Unit = {},
    onRequestOverlay: () -> Unit = {},
    onApplyShizuku: () -> Unit = {},
    onReloadBots: () -> Unit = {},
    onToggleService: () -> Unit = {},
    onRequestPermissions: () -> Unit = {}
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Column(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.weight(1f)
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onOpenBots = { navController.navigate(Routes.BOTS) },
                    onOpenModels = { navController.navigate(Routes.MODEL_HUB) },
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
                    onBack = { navController.popBackStack() },
                    onOpenMembers = { gid ->
                        navController.navigate(Routes.botGroupMembers(botId, gid))
                    },
                    onOpenFriends = {
                        navController.navigate(Routes.botFriends(botId))
                    },
                    onOpenHistory = { gid, name ->
                        navController.navigate(Routes.chatHistory(botId, "group", gid, name))
                    }
                )
            }

            composable(
                route = "${Routes.BOT_GROUP_MEMBERS}?botId={botId}&groupOpenId={groupOpenId}",
                arguments = listOf(
                    navArgument("botId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("groupOpenId") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                GroupMembersScreen(
                    botId = entry.arguments?.getString("botId").orEmpty(),
                    groupOpenId = entry.arguments?.getString("groupOpenId").orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "${Routes.BOT_FRIENDS}?botId={botId}",
                arguments = listOf(
                    navArgument("botId") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                FriendListScreen(
                    botId = entry.arguments?.getString("botId").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenHistory = { uid, name ->
                        navController.navigate(
                            Routes.chatHistory(
                                entry.arguments?.getString("botId").orEmpty(),
                                "c2c", uid, name
                            )
                        )
                    }
                )
            }

            composable(
                route = "${Routes.CHAT_HISTORY}?botId={botId}&scene={scene}&targetId={targetId}&title={title}",
                arguments = listOf(
                    navArgument("botId") { type = NavType.StringType; defaultValue = "" },
                    navArgument("scene") { type = NavType.StringType; defaultValue = "group" },
                    navArgument("targetId") { type = NavType.StringType; defaultValue = "" },
                    navArgument("title") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val args = entry.arguments
                ChatHistoryScreen(
                    botId = args?.getString("botId").orEmpty(),
                    scene = args?.getString("scene").orEmpty().ifEmpty { "group" },
                    targetId = args?.getString("targetId").orEmpty(),
                    title = args?.getString("title").orEmpty().ifEmpty { Txt.CHAT_HISTORY_ENTER },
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
                    onSaved = { navController.popBackStack() },
                    onOpenLearned = { navController.navigate(Routes.personaLearned(it)) }
                )
            }

            composable(
                route = "${Routes.PERSONA_LEARNED}?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                LearnedProfileScreen(
                    personaId = id,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.MODEL_HUB) {
                ModelHubScreen(
                    onBack = { navController.popBackStack() },
                    onOpenLlm = { navController.navigate(Routes.MODELS) },
                    onOpenTtsAccounts = { navController.navigate(Routes.SETTINGS) },
                    onOpenAssignment = { navController.navigate(Routes.MODEL_ASSIGN) }
                )
            }

            composable(Routes.MODEL_ASSIGN) {
                ModelAssignScreen(onBack = { navController.popBackStack() })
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
                    onOpenPersonas = { navController.navigate(Routes.PERSONAS) },
                    onOpenModels = { navController.navigate(Routes.MODEL_HUB) },
                    onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    onOpenTerminal = { navController.navigate(Routes.TERMINAL) },
                    onOpenTokenStats = { navController.navigate(Routes.TOKEN_STATS) },
                    onOpenTtsLogin = { id -> navController.navigate(Routes.ttsLogin(id)) }
                )
            }

            composable(
                route = "${Routes.TTS_LOGIN}?accountId={accountId}",
                arguments = listOf(
                    navArgument("accountId") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val id = entry.arguments?.getString("accountId").orEmpty()
                TtsLoginScreen(
                    accountId = id,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.TOKEN_STATS) {
                TokenStatsScreen(onBack = { navController.popBackStack() })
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
                CapabilitiesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExtensions = { navController.navigate(Routes.EXTENSIONS) },
                    onOpenToolPackages = { navController.navigate(Routes.TOOL_PACKAGES) },
                    onOpenTools = { navController.navigate(Routes.TOOLS) },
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
                    onOpenToolPackages = { navController.navigate(Routes.TOOL_PACKAGES) },
                    onOpenDetail = { pluginId ->
                        navController.navigate(Routes.extensionDetail(pluginId))
                    },
                    onOpenMarket = { navController.navigate(Routes.PLUGIN_MARKET) }
                )
            }

            composable(Routes.PLUGIN_MARKET) {
                PluginMarketScreen(onBack = { navController.popBackStack() })
            }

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

        if (NavTab.indexOfRoute(currentRoute) >= 0) {
            BotBottomBar(
                currentRoute = currentRoute,
                onSelect = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    }
}
