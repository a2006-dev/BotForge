package com.ajx.botforge.ui.components

import com.ajx.botforge.ui.text.Txt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Radius
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.botColors

enum class NavTab(
    val route: String,
    val label: String,
    val iconOn: ImageVector,
    val iconOff: ImageVector
) {
    DASHBOARD("dashboard", Txt.NAV_DASHBOARD, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    BOTS("bots", Txt.DASH_SECTION_BOTS, Icons.Filled.SmartToy, Icons.Outlined.SmartToy),
    CAPABILITIES("capabilities", Txt.NAV_CAPABILITIES, Icons.Filled.Extension, Icons.Outlined.Extension),
    LOGS("logs", Txt.NAV_LOGS, Icons.Filled.List, Icons.Outlined.List),
    SETTINGS("settings", Txt.NAV_SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings);

    companion object {
        fun indexOfRoute(route: String?): Int {
            if (route == null) return -1
            return entries.indexOfFirst { it.route == route }
        }
    }
}

@Composable
fun BotBottomBar(
    currentRoute: String?,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = botColors
    val current = NavTab.indexOfRoute(currentRoute)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.bg0)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Sizes.hairline)
                .background(c.line)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavTab.entries.forEachIndexed { index, tab ->
                val selected = index == current
                TabItem(
                    tab = tab,
                    selected = selected,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TabItem(
    tab: NavTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = botColors
    val tint = if (selected) c.brand else c.textLow
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(2.dp)
                    .background(
                        if (selected) c.brand else Color.Transparent,
                        RoundedCornerShape(Radius.full)
                    )
            )
            Spacer(Modifier.height(4.dp))
            Icon(
                imageVector = if (selected) tab.iconOn else tab.iconOff,
                contentDescription = tab.label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = tab.label,
                color = tint,
                fontSize = FontSize.caption,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
fun TopBarMoreAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = botColors
    Box(
        modifier = modifier
            .size(Sizes.touchTarget)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(c.textHigh, CircleShape)
                )
            }
        }
    }
}

data class MoreMenuItem(
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit
)
