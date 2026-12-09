package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ajx.botforge.data.FriendRegistry
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.OpenIdText
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.RiskConfirmSheet
import com.ajx.botforge.ui.components.RiskConfirmSpec
import com.ajx.botforge.ui.components.RiskLevel
import com.ajx.botforge.ui.components.SearchField
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.components.StatusBadge
import com.ajx.botforge.ui.components.StatusTone
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.LineHeight
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FriendListScreen(
    botId: String,
    onBack: () -> Unit,
    onOpenHistory: (String, String) -> Unit = { _, _ -> }
) {
    val c = botColors
    val scope = rememberCoroutineScope()
    var friends by remember { mutableStateOf<List<FriendRegistry.SeenFriend>>(emptyList()) }
    var refreshing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(FriendSort.RECENT_ACTIVE) }
    var pendingRemove by remember { mutableStateOf<FriendRegistry.SeenFriend?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val keyword = query.trim()
    val matched = if (keyword.isEmpty()) friends else friends.filter {
        it.nickname.contains(keyword, ignoreCase = true) ||
            it.userOpenId.contains(keyword, ignoreCase = true)
    }
    val shown = when (sort) {
        FriendSort.RECENT_ACTIVE -> matched.sortedByDescending { it.lastSeenAt }
        FriendSort.NICKNAME -> matched.sortedWith(
            Comparator { a, b -> a.displayName().compareTo(b.displayName(), ignoreCase = true) }
        )
    }

    suspend fun load() {
        friends = withContext(Dispatchers.IO) { FriendRegistry.friendsOf(botId) }
    }

    fun removeRecord(f: FriendRegistry.SeenFriend) {
        scope.launch {
            withContext(Dispatchers.IO) { FriendRegistry.removeFriend(botId, f.userOpenId) }
            load()
        }
    }

    fun refresh() {
        scope.launch {
            refreshing = true
            load()
            refreshing = false
        }
    }

    LaunchedEffect(botId) {
        refreshing = true
        load()
        refreshing = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = Txt.FRIEND_LIST_TITLE,
            subtitle = if (friends.isEmpty()) null else
                String.format(Locale.US, Txt.FRIEND_LIST_SUBTITLE_FMT, friends.size),
            onBack = onBack,
            actions = {
                SmallButton(
                    text = if (refreshing) Txt.LOADING else Txt.REFRESH,
                    enabled = !refreshing,
                    onClick = { refresh() }
                )
            }
        )

        Text(
            text = Txt.FRIEND_LIST_DESC,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
        )

        if (friends.isEmpty()) {
            EmptyState(
                title = Txt.FRIEND_LIST_EMPTY_TITLE,
                description = Txt.FRIEND_LIST_EMPTY_DESC,
                icon = "☺",
                modifier = Modifier.weight(1f)
            )
        } else {
            Column(modifier = Modifier.padding(horizontal = Spacing.md)) {
                SearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = Txt.FRIEND_SEARCH_PLACEHOLDER
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = Txt.FRIEND_SORT_LABEL,
                    color = c.textMid,
                    fontSize = FontSize.caption,
                    modifier = Modifier.padding(start = Spacing.xs, bottom = Spacing.xs)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (option in FriendSort.values()) {
                        SmallButton(
                            text = friendSortLabel(option),
                            primary = option == sort,
                            onClick = { sort = option }
                        )
                    }
                }
                SectionHeader(
                    text = String.format(Locale.US, Txt.FRIEND_LIST_COUNT_FMT, matched.size)
                )
            }
            if (shown.isEmpty()) {
                Text(
                    text = Txt.FRIEND_SEARCH_NO_MATCH,
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    lineHeight = LineHeight.normal,
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs)
                ) {
                    items(shown, key = { it.userOpenId }) { f ->
                        FriendCard(
                            friend = f,
                            onRemove = { pendingRemove = f },
                            onOpenHistory = { onOpenHistory(f.userOpenId, f.displayName()) }
                        )
                        Spacer(Modifier.height(Spacing.sm))
                    }
                }
            }
        }
    }

    val removing = pendingRemove
    if (removing != null) {
        RiskConfirmSheet(
            spec = RiskConfirmSpec(
                level = RiskLevel.L3,
                action = Txt.FRIEND_REMOVE_TITLE,
                consequence = Txt.FRIEND_REMOVE_BODY,
                facts = listOf(
                    removing.displayName() + " · " + removing.userOpenId.takeLast(6),
                    "首次发现与最近活动记录一并消失"
                )
            ),
            onDismiss = { pendingRemove = null },
            onConfirm = {
                pendingRemove = null
                removeRecord(removing)
            }
        )
    }
}

@Composable
private fun FriendCard(
    friend: FriendRegistry.SeenFriend,
    onRemove: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.md))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.md))
            .padding(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friend.displayName(),
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                OpenIdText(
                    raw = friend.userOpenId,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
            StatusBadge(
                text = friendStatusLabel(friend.membership),
                tone = friendStatusTone(friend.membership)
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = String.format(
                Locale.US,
                Txt.FRIEND_FIRST_SEEN_FMT,
                friendRelativeTime(friend.firstSeenAt)
            ),
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Text(
            text = String.format(
                Locale.US,
                Txt.FRIEND_ACTIVITY_FMT,
                friend.messageCount,
                friendRelativeTime(friend.lastSeenAt)
            ),
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Text(
            text = String.format(Locale.US, Txt.FRIEND_SOURCE_FMT, friendSourceText(friend.source)),
            color = c.textLow,
            fontSize = FontSize.caption
        )

        val warn = friendWarning(friend.membership)
        if (warn != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = warn,
                color = c.warning,
                fontSize = FontSize.caption,
                lineHeight = LineHeight.normal
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        SmallButton(text = Txt.FRIEND_REMOVE_ACTION, onClick = onRemove)
        Spacer(Modifier.height(Spacing.xs))
        SmallButton(text = Txt.CHAT_HISTORY_ENTER, onClick = onOpenHistory)
    }
}

private enum class FriendSort {
    RECENT_ACTIVE,
    NICKNAME
}

private fun friendSortLabel(sort: FriendSort): String = when (sort) {
    FriendSort.RECENT_ACTIVE -> Txt.FRIEND_SORT_RECENT_ACTIVE
    FriendSort.NICKNAME -> Txt.FRIEND_SORT_NICKNAME
}

private fun friendStatusLabel(m: FriendRegistry.Membership): String = when (m) {
    FriendRegistry.Membership.FRIEND -> Txt.FRIEND_BADGE_FRIEND
    FriendRegistry.Membership.UNFRIENDED -> Txt.FRIEND_BADGE_UNFRIENDED
    FriendRegistry.Membership.UNKNOWN -> Txt.FRIEND_BADGE_UNKNOWN
    FriendRegistry.Membership.REQUESTED -> Txt.PERM_CONTACT_REQUEST_PENDING
    FriendRegistry.Membership.REJECTED -> Txt.PERM_CONTACT_REQUEST_REJECTED
}

private fun friendStatusTone(m: FriendRegistry.Membership): StatusTone = when (m) {
    FriendRegistry.Membership.FRIEND -> StatusTone.Success
    FriendRegistry.Membership.UNFRIENDED -> StatusTone.Warning
    FriendRegistry.Membership.UNKNOWN -> StatusTone.Neutral
    FriendRegistry.Membership.REQUESTED -> StatusTone.Info
    FriendRegistry.Membership.REJECTED -> StatusTone.Danger
}

private fun friendWarning(m: FriendRegistry.Membership): String? = when (m) {
    FriendRegistry.Membership.UNFRIENDED -> Txt.FRIEND_UNFRIENDED_WARN
    FriendRegistry.Membership.UNKNOWN -> Txt.FRIEND_UNKNOWN_WARN
    FriendRegistry.Membership.FRIEND -> null
    FriendRegistry.Membership.REQUESTED -> null
    FriendRegistry.Membership.REJECTED -> null
}

private fun friendSourceText(s: FriendRegistry.Source): String = when (s) {
    FriendRegistry.Source.FRIEND_ADD -> Txt.FRIEND_SOURCE_ADD
    FriendRegistry.Source.FRIEND_DEL -> Txt.FRIEND_SOURCE_DEL
    FriendRegistry.Source.C2C_MESSAGE -> Txt.FRIEND_SOURCE_C2C
    FriendRegistry.Source.UNKNOWN -> Txt.FRIEND_SOURCE_UNKNOWN
}

private fun friendRelativeTime(at: Long): String {
    if (at <= 0L) return Txt.FRIEND_NO_TIME
    val diff = (System.currentTimeMillis() - at) / 1000L
    return when {
        diff < 60L -> Txt.FRIEND_TIME_JUST_NOW
        diff < 3600L -> String.format(Locale.US, Txt.FRIEND_TIME_MINUTES_FMT, diff / 60L)
        diff < 86400L -> String.format(Locale.US, Txt.FRIEND_TIME_HOURS_FMT, diff / 3600L)
        else -> String.format(Locale.US, Txt.FRIEND_TIME_DAYS_FMT, diff / 86400L)
    }
}
