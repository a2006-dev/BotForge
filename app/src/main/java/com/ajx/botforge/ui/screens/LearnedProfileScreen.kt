package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.ajx.botforge.ai.LearnedProfile
import com.ajx.botforge.data.Config
import com.ajx.botforge.ui.components.AppTextField
import com.ajx.botforge.ui.components.ConfirmDialog
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors
import kotlinx.coroutines.launch

@Composable
fun LearnedProfileScreen(
    personaId: String,
    onBack: () -> Unit
) {
    val c = botColors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var entries by remember { mutableStateOf(emptyList<LearnedProfile.Entry>()) }
    var personaName by remember { mutableStateOf("") }
    var bump by remember { mutableStateOf(0) }

    var editingId by remember { mutableStateOf("") }
    var editContent by remember { mutableStateOf("") }
    var editKind by remember { mutableStateOf(LearnedProfile.KIND_PREFERENCE) }

    var adding by remember { mutableStateOf(false) }
    var newContent by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf(LearnedProfile.KIND_PREFERENCE) }

    var pendingRemoval by remember { mutableStateOf<LearnedProfile.Entry?>(null) }

    LaunchedEffect(personaId, bump) {
        entries = LearnedProfile.load(ctx, personaId)
            .sortedWith(
                compareBy(
                    { statusRank(it.status) },
                    { -it.updatedAt }
                )
            )
        personaName = Config.loadPersonas().firstOrNull { it.id == personaId }?.name.orEmpty()
    }

    fun refresh() {
        bump += 1
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = Txt.LEARNED_TITLE,
            subtitle = if (personaName.isBlank()) Txt.LEARNED_SUBTITLE_EMPTY else personaName,
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
        ) {
            val pending = entries.filter { it.status == LearnedProfile.STATUS_PENDING }
            val active = entries.filter { it.status == LearnedProfile.STATUS_ACTIVE }

            Card {
                Text(
                    text = String.format(Txt.LEARNED_SUMMARY_FMT, pending.size, active.size),
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = Txt.LEARNED_RULE,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }

            Spacer(Modifier.height(Spacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Txt.LEARNED_PENDING,
                    color = c.textHigh,
                    fontSize = FontSize.body,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (pending.size > 1) {
                    SmallButton(text = Txt.LEARNED_APPROVE_ALL) {
                        scope.launch {
                            pending.forEach { LearnedProfile.approve(ctx, personaId, it.id) }
                            refresh()
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            if (pending.isEmpty()) {
                EmptyHint(Txt.LEARNED_PENDING_EMPTY)
            } else {
                for (e in pending) {
                    EntryCard(
                        entry = e,
                        editable = false,
                        onApprove = {
                            LearnedProfile.approve(ctx, personaId, e.id)
                            refresh()
                        },
                        onReject = {
                            LearnedProfile.reject(ctx, personaId, e.id)
                            refresh()
                        },
                        onEdit = {},
                        onStartEdit = {}
                    )
                }
            }

            Spacer(Modifier.height(Spacing.lg))
            Text(
                text = Txt.LEARNED_ACTIVE,
                color = c.textHigh,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(Spacing.sm))
            if (active.isEmpty()) {
                EmptyHint(Txt.LEARNED_ACTIVE_EMPTY)
            } else {
                for (e in active) {
                    if (editingId == e.id) {
                        EditCard(
                            content = editContent,
                            kind = editKind,
                            onContent = { editContent = it },
                            onKind = { editKind = it },
                            onCancel = { editingId = "" },
                            onSave = {
                                LearnedProfile.update(ctx, personaId, e.id, editContent, editKind)
                                editingId = ""
                                refresh()
                            }
                        )
                    } else {
                        EntryCard(
                            entry = e,
                            editable = true,
                            onApprove = {},
                            onReject = {},
                            onEdit = { pendingRemoval = e },
                            onStartEdit = {
                                editingId = e.id
                                editContent = e.content
                                editKind = e.kind
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))
            if (adding) {
                SectionHeader(Txt.LEARNED_ADD_TITLE)
                Card {
                    KindPicker(current = newKind, onPick = { newKind = it })
                    Spacer(Modifier.height(Spacing.sm))
                    AppTextField(
                        value = newContent,
                        onValueChange = { newContent = it },
                        placeholder = Txt.LEARNED_ADD_HINT
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SmallButton(text = Txt.SAVE, primary = true) {
                            if (newContent.isNotBlank()) {
                                LearnedProfile.add(
                                    ctx,
                                    personaId,
                                    newKind,
                                    newContent,
                                    emptyList()
                                )
                                newContent = ""
                                adding = false
                                refresh()
                            }
                        }
                        SmallButton(text = Txt.CANCEL) {
                            newContent = ""
                            adding = false
                        }
                    }
                }
            } else {
                SmallButton(text = Txt.LEARNED_ADD, onClick = { adding = true })
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }

    val removal = pendingRemoval
    if (removal != null) {
        ConfirmDialog(
            title = Txt.LEARNED_REMOVE_TITLE,
            message = String.format(Txt.LEARNED_REMOVE_MSG, removal.content),
            confirmText = Txt.DELETE,
            onConfirm = {
                LearnedProfile.remove(ctx, personaId, removal.id)
                pendingRemoval = null
                refresh()
            },
            onDismiss = { pendingRemoval = null }
        )
    }
}

private fun statusRank(status: String): Int = when (status) {
    LearnedProfile.STATUS_PENDING -> 0
    LearnedProfile.STATUS_ACTIVE -> 1
    else -> 2
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.md)
    ) {
        content()
    }
}

@Composable
private fun EmptyHint(text: String) {
    val c = botColors
    Text(
        text = text,
        color = c.textLow,
        fontSize = FontSize.caption,
        modifier = Modifier.padding(vertical = Spacing.sm)
    )
}

@Composable
private fun EntryCard(
    entry: LearnedProfile.Entry,
    editable: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onEdit: () -> Unit,
    onStartEdit: () -> Unit
) {
    val c = botColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.sm)
            .background(c.bg2, RoundedCornerShape(Radius.lg))
            .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
            .padding(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.label(),
                color = c.brand,
                fontSize = FontSize.caption,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = if (entry.source == LearnedProfile.SOURCE_AUTO) {
                    Txt.LEARNED_SOURCE_AUTO
                } else {
                    Txt.LEARNED_SOURCE_MANUAL
                },
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            text = entry.content,
            color = c.textHigh,
            fontSize = FontSize.body
        )
        if (entry.evidence.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = String.format(Txt.LEARNED_EVIDENCE_FMT, entry.evidence.first()),
                color = c.textLow,
                fontSize = FontSize.caption
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (!editable) {
                SmallButton(text = Txt.LEARNED_APPROVE, primary = true, onClick = onApprove)
                SmallButton(text = Txt.LEARNED_REJECT, onClick = onReject)
            } else {
                SmallButton(text = Txt.EDIT, onClick = onStartEdit)
                SmallButton(text = Txt.DELETE, onClick = onEdit)
            }
        }
    }
}

@Composable
private fun EditCard(
    content: String,
    kind: String,
    onContent: (String) -> Unit,
    onKind: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.sm)
    ) {
        Card {
            KindPicker(current = kind, onPick = onKind)
            Spacer(Modifier.height(Spacing.sm))
            AppTextField(value = content, onValueChange = onContent)
            Spacer(Modifier.height(Spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SmallButton(text = Txt.SAVE, primary = true, onClick = onSave)
                SmallButton(text = Txt.CANCEL, onClick = onCancel)
            }
        }
    }
}

@Composable
private fun KindPicker(current: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        for (k in LearnedProfile.KINDS) {
            SmallButton(
                text = LearnedProfile.kindLabel(k),
                primary = k == current,
                onClick = { onPick(k) }
            )
        }
    }
}
