package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.ajx.botforge.data.AuthStore
import com.ajx.botforge.data.FriendRegistry
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SecondaryButton
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.components.DangerButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val c = botColors

    var hasOwner by remember { mutableStateOf(AuthStore.hasOwner) }
    var ownerMasked by remember {
        mutableStateOf(if (AuthStore.hasOwner) AuthStore.mask(AuthStore.ownerOpenId) else "")
    }
    var admins by remember { mutableStateOf(AuthStore.admins()) }

    var code by remember { mutableStateOf(AuthStore.pendingCode()?.code.orEmpty()) }
    val clipboard = LocalClipboardManager.current
    var remainSec by remember { mutableStateOf(0L) }
    var showUnbind by remember { mutableStateOf(false) }
    var pendingRemove by remember { mutableStateOf<AuthStore.Admin?>(null) }

    var contacts by remember { mutableStateOf(FriendRegistry.allFriends()) }
    var pendingGrant by remember { mutableStateOf<FriendRegistry.SeenFriend?>(null) }
    var grantGlobal by remember { mutableStateOf(true) }
    var grantGroup by remember { mutableStateOf("") }
    var grantGroupError by remember { mutableStateOf("") }
    var grantErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var aliasTarget by remember { mutableStateOf<FriendRegistry.SeenFriend?>(null) }
    var aliasText by remember { mutableStateOf("") }
    var aliasError by remember { mutableStateOf("") }

    LaunchedEffect(code) {
        while (true) {
            val p = AuthStore.pendingCode()
            if (p == null) {
                remainSec = 0
                if (code.isNotEmpty()) code = ""
                break
            }
            remainSec = (p.remainMs() + 999) / 1000
            delay(1000)
        }
    }

    fun startGrant(friend: FriendRegistry.SeenFriend) {
        pendingGrant = friend
        grantGroup = ""
        grantGroupError = ""
        grantGlobal = true
    }

    fun startAlias(friend: FriendRegistry.SeenFriend) {
        aliasTarget = friend
        aliasText = friend.alias
        aliasError = ""
    }

    fun refreshAll() {
        hasOwner = AuthStore.hasOwner
        ownerMasked = if (hasOwner) AuthStore.mask(AuthStore.ownerOpenId) else ""
        admins = AuthStore.admins()
        contacts = FriendRegistry.allFriends()
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = Txt.TITLE_PERMISSIONS,
            subtitle = Txt.PERM_SUB_OWNER,
            onBack = onBack
        )

        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
        ) {
            Spacer(Modifier.height(Spacing.md))

            SectionHeader(Txt.AUTH_ROLE_OWNER)
            CardBox {
                Column(modifier = Modifier.padding(Spacing.lg)) {
                    Text(
                        text = if (hasOwner) Txt.AUTH_OWNER_BOUND else Txt.AUTH_OWNER_NONE,
                        color = if (hasOwner) c.textHigh else c.textMid,
                        fontSize = FontSize.body,
                        fontWeight = FontWeight.Medium
                    )
                    if (hasOwner) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = ownerMasked,
                            color = c.textLow,
                            fontSize = FontSize.caption,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(Modifier.height(Spacing.md))
                    if (hasOwner) {
                        DangerButton(
                            text = Txt.PERM_UNBIND,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showUnbind = true }
                        )
                    } else {
                        Text(
                            text = Txt.PERM_UNBIND_UNAVAILABLE,
                            color = c.textLow,
                            fontSize = FontSize.caption
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))

            SectionHeader(Txt.PERM_CODE_TITLE)
            CardBox {
                Column(modifier = Modifier.padding(Spacing.lg)) {
                    if (code.isEmpty()) {
                        Text(
                            text = Txt.PERM_CODE_EMPTY,
                            color = c.textMid,
                            fontSize = FontSize.caption
                        )
                    } else {
                        Text(
                            text = code,
                            color = c.brand,
                            fontSize = FontSize.title,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = if (remainSec > 0) Txt.PERM_CODE_REMAIN(remainSec)
                            else Txt.PERM_CODE_EXPIRED,
                            color = if (remainSec > 0) c.textLow else c.danger,
                            fontSize = FontSize.caption
                        )
                    }
                    Spacer(Modifier.height(Spacing.md))
                    PrimaryButton(
                        text = if (code.isEmpty()) Txt.PERM_CODE_GENERATE
                        else Txt.PERM_CODE_REGENERATE,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            code = AuthStore.generateCode().code
                            remainSec = (AuthStore.CODE_TTL_MS + 999) / 1000
                        }
                    )
                    if (code.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.sm))
                        SecondaryButton(
                            text = Txt.PERM_CODE_COPY,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                clipboard.setText(AnnotatedString(AuthStore.bindCommand(code)))
                            }
                        )
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        text = Txt.PERM_CODE_USAGE,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                }
            }

            Spacer(Modifier.height(Spacing.lg))

            SectionHeader(Txt.PERM_ADMIN_TITLE)
            CardBox {
                Column(modifier = Modifier.padding(vertical = Spacing.sm)) {
                    if (admins.isEmpty()) {
                        Text(
                            text = Txt.PERM_ADMIN_EMPTY,
                            color = c.textLow,
                            fontSize = FontSize.caption,
                            modifier = Modifier.padding(Spacing.lg)
                        )
                    } else {
                        admins.forEachIndexed { index, admin ->
                            if (index > 0) {
                                Spacer(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.lg)
                                        .height(Sizes.hairline)
                                        .background(c.line)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = AuthStore.mask(admin.openId),
                                        color = c.textHigh,
                                        fontSize = FontSize.body,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOf(
                                            if (admin.scope.isEmpty()) Txt.AUTH_SCOPE_GLOBAL
                                            else Txt.AUTH_SCOPE_GROUP,
                                            admin.note.ifEmpty { Txt.AUTH_ROLE_ADMIN }
                                        ).joinToString(" · "),
                                        color = c.textLow,
                                        fontSize = FontSize.caption
                                    )
                                }
                                Spacer(Modifier.width(Spacing.sm))
                                SmallButton(
                                    text = Txt.PERM_ADMIN_REMOVE,
                                    onClick = { pendingRemove = admin }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))

            SectionHeader(Txt.PERM_CONTACT_TITLE)
            CardBox {
                Column(modifier = Modifier.padding(vertical = Spacing.sm)) {
                    Text(
                        text = Txt.PERM_CONTACT_HINT,
                        color = c.textLow,
                        fontSize = FontSize.caption,
                        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                    )
                    ContactGroup(
                        title = Txt.PERM_CONTACT_GROUP_FRIEND,
                        rows = contacts.filter {
                            it.membership == FriendRegistry.Membership.FRIEND
                        },
                        errors = grantErrors,
                        onGrant = { startGrant(it) },
                        onAlias = { startAlias(it) }
                    )
                    ContactGroup(
                        title = Txt.PERM_CONTACT_GROUP_UNFRIENDED,
                        rows = contacts.filter {
                            it.membership == FriendRegistry.Membership.UNFRIENDED
                        },
                        errors = grantErrors,
                        onGrant = { startGrant(it) },
                        onAlias = { startAlias(it) }
                    )
                    ContactGroup(
                        title = Txt.PERM_CONTACT_GROUP_RECENT,
                        rows = contacts.filter { it.lastMessageAt > 0L },
                        errors = grantErrors,
                        onGrant = { startGrant(it) },
                        onAlias = { startAlias(it) }
                    )
                    ContactGroup(
                        title = Txt.PERM_CONTACT_GROUP_REQUEST,
                        rows = contacts.filter { it.isRequest() },
                        errors = grantErrors,
                        onGrant = { startGrant(it) },
                        onAlias = { startAlias(it) }
                    )
                }
            }

            Spacer(Modifier.height(Spacing.lg))

            SectionHeader(Txt.PERM_NOTE_TITLE)
            CardBox {
                Text(
                    text = Txt.PERM_NOTE_BODY,
                    color = c.textMid,
                    fontSize = FontSize.caption,
                    modifier = Modifier.padding(Spacing.lg)
                )
            }

            Spacer(Modifier.height(Spacing.xxl))
        }
    }

    if (showUnbind) {
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.PERM_UNBIND,
                consequence = Txt.PERM_UNBIND_BODY,
                confirmWord = "解除绑定",
                facts = listOf(
                    "当前主人 " + ownerMasked,
                    "管理员 " + admins.size + " 人保留，不受影响",
                    "解除后需要重新生成验证码才能再绑定"
                )
            ),
            onConfirm = {
                AuthStore.unbindOwner()
                AuthStore.clearCode()
                code = ""
                remainSec = 0
                refreshAll()
                showUnbind = false
            },
            onDismiss = { showUnbind = false }
        )
    }

    val removing = pendingRemove
    if (removing != null) {
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.PERM_ADMIN_REMOVE,
                consequence = "移除后该账号立即失去管理权限，已经执行过的操作不会回滚。",
                confirmWord = "移除管理员",
                facts = listOf(
                    "账号 " + AuthStore.mask(removing.openId),
                    "范围 " + (if (removing.isGlobal) Txt.AUTH_SCOPE_GLOBAL else Txt.AUTH_SCOPE_GROUP),
                    "移除后需要重新授权才能恢复"
                )
            ),
            onConfirm = {
                AuthStore.removeAdmin(removing.openId, removing.scope)
                pendingRemove = null
                refreshAll()
            },
            onDismiss = { pendingRemove = null }
        )
    }

    val granting = pendingGrant
    if (granting != null) {
        BotDialog(
            onDismiss = { pendingGrant = null },
            title = Txt.PERM_CONTACT_GRANT_TITLE
        ) {
            Text(
                text = granting.displayName() + " · " + AuthStore.mask(granting.userOpenId),
                color = c.textLow,
                fontSize = FontSize.caption
            )
            Text(
                text = Txt.PERM_CONTACT_SCOPE_LABEL,
                color = c.textMid,
                fontSize = FontSize.small,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = Spacing.md, bottom = Spacing.sm)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallButton(
                    text = Txt.PERM_CONTACT_SCOPE_GLOBAL,
                    primary = grantGlobal,
                    onClick = { grantGlobal = true }
                )
                Spacer(Modifier.width(Spacing.sm))
                SmallButton(
                    text = Txt.PERM_CONTACT_SCOPE_GROUP,
                    primary = !grantGlobal,
                    onClick = { grantGlobal = false }
                )
            }
            if (!grantGlobal) {
                Spacer(Modifier.height(Spacing.md))
                FormField(
                    label = Txt.PERM_CONTACT_GROUP_LABEL,
                    value = grantGroup,
                    onValueChange = {
                        grantGroup = it
                        grantGroupError = ""
                    },
                    placeholder = Txt.PERM_CONTACT_GROUP_PLACEHOLDER,
                    helper = Txt.PERM_CONTACT_GROUP_HELPER,
                    error = grantGroupError.ifEmpty { null }
                )
            }
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = Txt.PERM_CANCEL,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pendingGrant = null
                        grantGroupError = ""
                    }
                )
                Spacer(Modifier.width(Spacing.sm))
                PrimaryButton(
                    text = Txt.PERM_CONTACT_GRANT_CONFIRM,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val scope = if (grantGlobal) "" else grantGroup.trim()
                        if (!grantGlobal && scope.isEmpty()) {
                            grantGroupError = Txt.PERM_CONTACT_GROUP_REQUIRED
                        } else {
                            val res = AuthStore.addAdmin(
                                AuthStore.Admin(
                                    openId = granting.userOpenId,
                                    scope = scope,
                                    note = ""
                                )
                            )
                            if (res.isSuccess) {
                                grantErrors = grantErrors - granting.userOpenId
                                grantGroupError = ""
                                pendingGrant = null
                                refreshAll()
                            } else {
                                grantErrors = grantErrors + (
                                    granting.userOpenId to Txt.PERM_CONTACT_GRANT_FAILED(
                                        res.exceptionOrNull()?.message ?: Txt.UNKNOWN
                                    )
                                    )
                                pendingGrant = null
                            }
                        }
                    }
                )
            }
        }
    }

    val aliasing = aliasTarget
    if (aliasing != null) {
        BotDialog(
            onDismiss = {
                aliasTarget = null
                aliasError = ""
            },
            title = Txt.PERM_CONTACT_ALIAS_TITLE
        ) {
            Text(
                text = aliasing.displayName() + " · " + AuthStore.mask(aliasing.userOpenId),
                color = c.textLow,
                fontSize = FontSize.caption
            )
            Spacer(Modifier.height(Spacing.md))
            FormField(
                label = Txt.PERM_CONTACT_ALIAS,
                value = aliasText,
                onValueChange = {
                    aliasText = it
                    aliasError = ""
                },
                placeholder = Txt.PERM_CONTACT_ALIAS,
                helper = Txt.PERM_CONTACT_ALIAS_HINT
            )
            if (aliasError.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = aliasError,
                    color = c.danger,
                    fontSize = FontSize.caption
                )
            }
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = Txt.PERM_CANCEL,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        aliasTarget = null
                        aliasError = ""
                    }
                )
                Spacer(Modifier.width(Spacing.sm))
                PrimaryButton(
                    text = Txt.PERM_CONTACT_ALIAS_SAVE,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        try {
                            FriendRegistry.setAlias(
                                botId = aliasing.botId,
                                userOpenId = aliasing.userOpenId,
                                alias = aliasText
                            )
                            aliasTarget = null
                            aliasError = ""
                            refreshAll()
                        } catch (e: Exception) {
                            aliasError = Txt.CONTACT_ALIAS_FAILED
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CardBox(content: @Composable () -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
    ) {
        content()
    }
}

private const val CONTACT_GROUP_LIMIT = 20

@Composable
private fun ContactGroup(
    title: String,
    rows: List<FriendRegistry.SeenFriend>,
    errors: Map<String, String>,
    onGrant: (FriendRegistry.SeenFriend) -> Unit,
    onAlias: (FriendRegistry.SeenFriend) -> Unit
) {
    val c = botColors
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val visible = rows.take(CONTACT_GROUP_LIMIT)
    val hidden = rows.size - visible.size

    Text(
        text = title,
        color = c.textMid,
        fontSize = FontSize.small,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(
            start = Spacing.lg,
            end = Spacing.lg,
            top = Spacing.md,
            bottom = Spacing.xs
        )
    )
    if (visible.isEmpty()) {
        Text(
            text = Txt.PERM_CONTACT_EMPTY,
            color = c.textLow,
            fontSize = FontSize.caption,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)
        )
    } else {
        visible.forEach { friend ->
            ContactRow(
                friend = friend,
                timeFmt = timeFmt,
                error = errors[friend.userOpenId],
                onGrant = onGrant,
                onAlias = onAlias
            )
        }
    }
    if (hidden > 0) {
        Text(
            text = Txt.PERM_CONTACT_HIDDEN(hidden),
            color = c.textLow,
            fontSize = FontSize.caption,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)
        )
    }
}

@Composable
private fun ContactRow(
    friend: FriendRegistry.SeenFriend,
    timeFmt: SimpleDateFormat,
    error: String?,
    onGrant: (FriendRegistry.SeenFriend) -> Unit,
    onAlias: (FriendRegistry.SeenFriend) -> Unit
) {
    val c = botColors
    val owner = friend.isOwner()
    val role = AuthStore.roleOf(friend.userOpenId, "")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = friend.displayName(),
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                if (owner) {
                    Spacer(Modifier.width(Spacing.xs))
                    StatusBadge(text = Txt.PERM_ROLE_OWNER, tone = StatusTone.Success)
                } else if (role == AuthStore.Role.ADMIN) {
                    Spacer(Modifier.width(Spacing.xs))
                    StatusBadge(text = Txt.PERM_ROLE_ADMIN, tone = StatusTone.Info)
                }
            }
            if (friend.isRequest()) {
                Text(
                    text = if (friend.membership == FriendRegistry.Membership.REQUESTED)
                        Txt.PERM_CONTACT_REQUEST_PENDING
                    else Txt.PERM_CONTACT_REQUEST_REJECTED,
                    color = if (friend.membership == FriendRegistry.Membership.REQUESTED)
                        c.warning else c.textLow,
                    fontSize = FontSize.caption
                )
            }
            Text(
                text = AuthStore.mask(friend.userOpenId),
                color = c.textLow,
                fontSize = FontSize.caption,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = listOf(
                    Txt.PERM_CONTACT_FIRST_SEEN(timeFmt.format(Date(friend.firstSeenAt))),
                    Txt.PERM_CONTACT_LAST_SEEN(timeFmt.format(Date(friend.lastSeenAt)))
                ).joinToString(" · "),
                color = c.textLow,
                fontSize = FontSize.caption
            )
            if (error != null) {
                Text(
                    text = error,
                    color = c.danger,
                    fontSize = FontSize.caption
                )
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Column(horizontalAlignment = Alignment.End) {
            if (owner) {
                Text(
                    text = Txt.PERM_CONTACT_IS_OWNER,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            } else {
                SmallButton(
                    text = Txt.PERM_CONTACT_GRANT,
                    onClick = { onGrant(friend) }
                )
            }
            Spacer(Modifier.height(Spacing.xxs))
            SmallButton(
                text = Txt.PERM_CONTACT_ALIAS,
                onClick = { onAlias(friend) }
            )
        }
    }
}
