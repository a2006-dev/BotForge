package com.ajx.botforge.ui.screens

import com.ajx.botforge.ui.text.Txt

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.ajx.botforge.data.MemberRegistry
import com.ajx.botforge.ui.components.BotDialog
import com.ajx.botforge.ui.components.EmptyState
import com.ajx.botforge.ui.components.FormField
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.PrimaryButton
import com.ajx.botforge.ui.components.SecondaryButton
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GroupMembersScreen(
    botId: String,
    groupOpenId: String,
    onBack: () -> Unit
) {
    val c = botColors
    val scope = rememberCoroutineScope()

    var members by remember { mutableStateOf<List<MemberRegistry.Member>>(emptyList()) }
    var editing by remember { mutableStateOf<MemberRegistry.Member?>(null) }
    var editNote by remember { mutableStateOf("") }

    suspend fun reload() {
        members = withContext(Dispatchers.IO) {
            MemberRegistry.membersOf(botId, groupOpenId)
        }
    }

    LaunchedEffect(botId, groupOpenId) { reload() }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = Txt.MEMBER_TITLE,
            subtitle = String.format(
                java.util.Locale.US,
                Txt.MEMBER_SUBTITLE_FMT,
                groupShortId(groupOpenId)
            ),
            onBack = onBack
        )

        Text(
            text = Txt.MEMBER_DESC,
            color = c.textMid,
            fontSize = FontSize.small,
            lineHeight = LineHeight.normal,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
        )

        if (members.isEmpty()) {
            EmptyState(
                title = Txt.MEMBER_EMPTY_TITLE,
                description = Txt.MEMBER_EMPTY_DESC,
                icon = "○",
                modifier = Modifier.weight(1f)
            )
        } else {
            Column(modifier = Modifier.padding(horizontal = Spacing.md)) {
                SectionHeader(
                    text = String.format(
                        java.util.Locale.US,
                        Txt.MEMBER_COUNT_FMT,
                        members.size
                    )
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = Spacing.md,
                    vertical = Spacing.xs
                )
            ) {
                items(members, key = { it.memberOpenId }) { m ->
                    MemberCard(
                        member = m,
                        onEditNote = {
                            editing = m
                            editNote = m.note
                        }
                    )
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
        }
    }

    val target = editing
    if (target != null) {
        BotDialog(
            onDismiss = { editing = null },
            title = Txt.MEMBER_NOTE_DIALOG_TITLE
        ) {
            Text(
                text = target.shortId(),
                color = c.textLow,
                fontSize = FontSize.caption,
                modifier = Modifier.padding(bottom = Spacing.sm)
            )
            FormField(
                label = Txt.MEMBER_NOTE_LABEL,
                value = editNote,
                onValueChange = { editNote = it },
                placeholder = Txt.MEMBER_NOTE_PLACEHOLDER,
                helper = Txt.MEMBER_NOTE_HELPER
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = Txt.CANCEL,
                    modifier = Modifier.weight(1f),
                    onClick = { editing = null }
                )
                Spacer(Modifier.width(Spacing.sm))
                PrimaryButton(
                    text = Txt.SAVE,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val note = editNote
                        editing = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                MemberRegistry.setNote(
                                    botId,
                                    groupOpenId,
                                    target.memberOpenId,
                                    note
                                )
                            }
                            reload()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun MemberCard(
    member: MemberRegistry.Member,
    onEditNote: () -> Unit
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
                    text = member.displayName(),
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = member.shortId(),
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
            if (member.note.isNotBlank()) {
                StatusBadge(text = Txt.MEMBER_NAMED, tone = StatusTone.Info)
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusBadge(
                text = String.format(
                    java.util.Locale.US,
                    Txt.MEMBER_MSG_COUNT_FMT,
                    member.messageCount
                ),
                tone = StatusTone.Neutral
            )
            Spacer(Modifier.width(Spacing.sm))
            StatusBadge(
                text = String.format(
                    java.util.Locale.US,
                    Txt.MEMBER_LAST_SEEN_FMT,
                    memberRelativeTime(member.lastSeenAt)
                ),
                tone = StatusTone.Neutral
            )
            Spacer(Modifier.weight(1f))
            SmallButton(text = Txt.MEMBER_NOTE_EDIT, onClick = onEditNote)
        }
    }
}

private fun groupShortId(groupOpenId: String): String = groupOpenId.takeLast(6)

private fun memberRelativeTime(at: Long): String {
    val diff = (System.currentTimeMillis() - at) / 1000L
    return when {
        diff < 60L -> "刚刚"
        diff < 3600L -> (diff / 60L).toString() + " 分钟前"
        diff < 86400L -> (diff / 3600L).toString() + " 小时前"
        else -> (diff / 86400L).toString() + " 天前"
    }
}
