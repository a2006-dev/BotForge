package com.ajx.botforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ai.tool.BuiltinTools
import com.ajx.botforge.ai.tool.PackageRegistry
import com.ajx.botforge.ai.tool.ToolDef
import com.ajx.botforge.ai.tool.ToolPackage
import com.ajx.botforge.ai.tool.ToolPermission
import com.ajx.botforge.ui.components.SectionHeader
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.botColors

@Composable
fun ToolPackageScreen(onBack: () -> Unit) {
    val c = botColors
    var tick by remember { mutableIntStateOf(0) }

    remember { BuiltinTools.ensureRegistered(); tick }

    val packages = remember(tick) { PackageRegistry.all() }
    val enabledCount = remember(tick) { packages.count { PackageRegistry.isEnabled(it) } }
    val toolCount = remember(tick) { PackageRegistry.activeTools().size }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg0)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.md)
    ) {
        Spacer(Modifier.height(Spacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Txt.PKG_TITLE,
                color = c.textHigh,
                fontSize = FontSize.title,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            SmallButton(text = Txt.PKG_BACK, onClick = onBack)
        }

        Spacer(Modifier.height(Spacing.sm))

        Text(
            text = String.format(Txt.PKG_SUMMARY_FMT, enabledCount, packages.size, toolCount) +
                Txt.PKG_SUMMARY_NOTE,
            color = c.textLow,
            fontSize = FontSize.caption
        )

        Spacer(Modifier.height(Spacing.md))

        for (pkg in packages) {
            PackageBlock(
                pkg = pkg,
                onChanged = { tick++ }
            )
            Spacer(Modifier.height(Spacing.md))
        }

        Text(
            text = Txt.PKG_ASK_NOTE,
            color = c.textLow,
            fontSize = FontSize.caption
        )
        Spacer(Modifier.height(Spacing.xl))
    }
}

@Composable
private fun PackageBlock(pkg: ToolPackage, onChanged: () -> Unit) {
    val c = botColors
    val enabled = PackageRegistry.isEnabled(pkg)
    val locked = pkg.id in PackageRegistry.ALWAYS_ON
    var expanded by remember { mutableStateOf(false) }

    Column {
        SectionHeader(pkg.displayName)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bg2, RoundedCornerShape(Radius.lg))
                .border(Sizes.hairline, c.line, RoundedCornerShape(Radius.lg))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !locked) {
                        PackageRegistry.setEnabled(pkg.id, !enabled)
                        onChanged()
                    }
                    .padding(horizontal = Spacing.md, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pkg.displayName,
                        color = c.textHigh,
                        fontSize = FontSize.body,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (locked) pkg.description + Txt.PKG_CORE_LOCKED_SUFFIX
                        else pkg.description,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                }
                Spacer(Modifier.width(Spacing.md))
                if (locked) {
                    Text(
                        text = Txt.PKG_LOCKED,
                        color = c.textMid,
                        fontSize = FontSize.caption
                    )
                } else {
                    TrackSwitch(checked = enabled)
                }
            }

            if (!enabled) {
                SettingDivider()
                Text(
                    text = String.format(Txt.PKG_DISABLED_NOTE_FMT, pkg.defs.size),
                    color = c.textLow,
                    fontSize = FontSize.caption,
                    modifier = Modifier.padding(Spacing.md)
                )
                return@Column
            }

            SettingDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Txt.PKG_TOOLS_PERM_FMT, pkg.defs.size),
                    color = c.textMid,
                    fontSize = FontSize.caption
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (expanded) Txt.PKG_COLLAPSE else Txt.PKG_EXPAND,
                    color = c.brand,
                    fontSize = FontSize.caption
                )
            }

            if (expanded) {
                for (def in pkg.defs) {
                    SettingDivider()
                    ToolPermRow(
                        pkg = pkg,
                        def = def,
                        onChanged = onChanged
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolPermRow(pkg: ToolPackage, def: ToolDef, onChanged: () -> Unit) {
    val c = botColors
    val perm = PackageRegistry.permissionOf(pkg, def)
    val overridden = com.ajx.botforge.ai.tool.PackagePrefs
        .toolPermission(pkg.id, def.tool.name) != null

    val (label, tint) = when (perm) {
        ToolPermission.ALLOW -> Txt.CAP_PERM_ALLOW to c.brand
        ToolPermission.ASK -> Txt.CAP_PERM_ASK to c.warning
        ToolPermission.DENY -> Txt.DISABLE to c.textLow
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val next = when (perm) {
                    ToolPermission.ALLOW -> ToolPermission.ASK
                    ToolPermission.ASK -> ToolPermission.DENY
                    ToolPermission.DENY -> ToolPermission.ALLOW
                }
                PackageRegistry.setPermission(pkg.id, def.tool.name, next)
                onChanged()
            }
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = def.tool.name,
                    color = c.textHigh,
                    fontSize = FontSize.caption,
                    fontWeight = FontWeight.Medium
                )
                if (overridden) {
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = Txt.PKG_MODIFIED,
                        color = c.textLow,
                        fontSize = FontSize.caption
                    )
                }
            }
            if (def.note.isNotBlank()) {
                Text(
                    text = def.note,
                    color = c.textLow,
                    fontSize = FontSize.caption
                )
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Box(
            modifier = Modifier
                .background(tint.copy(alpha = 0.14f), RoundedCornerShape(Radius.sm))
                .border(Sizes.hairline, tint.copy(alpha = 0.5f), RoundedCornerShape(Radius.sm))
                .padding(horizontal = Spacing.sm, vertical = 3.dp)
        ) {
            Text(text = label, color = tint, fontSize = FontSize.caption)
        }
    }
}

@Composable
private fun SettingDivider() {
    val c = botColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.md)
            .height(Sizes.hairline)
            .background(c.line)
    )
}

@Composable
private fun TrackSwitch(checked: Boolean) {
    val c = botColors
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 26.dp)
            .background(
                if (checked) c.brand else c.bg4,
                RoundedCornerShape(Radius.full)
            )
            .border(
                Sizes.hairline,
                if (checked) c.brand else c.lineStrong,
                RoundedCornerShape(Radius.full)
            ),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .size(20.dp)
                .background(
                    if (checked) c.textInverse else c.textMid,
                    CircleShape
                )
        )
    }
}