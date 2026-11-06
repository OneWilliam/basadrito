package org.basadrito.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import basadrito.app.shared.generated.resources.*
import org.basadrito.app.designsystem.BasadritoColors
import org.basadrito.app.designsystem.LocalDarkAppearance
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Navigation presentation and system insets are independent of routes and stack policy. */
@Composable
internal fun MainNavigationScaffold(selected: AppDestination, onSelect: (MainSection) -> Unit, content: @Composable () -> Unit) {
    val statusColor = if (LocalDarkAppearance.current) Color(0xFF43171C) else Color(0xFFFFDDD9)
    BoxWithConstraints(Modifier.fillMaxSize().background(statusColor)) {
        val wide = maxWidth >= 840.dp
        val backdrop = if (LocalDarkAppearance.current) listOf(Color(0xFF310F13), Color(0xFF0C0C0C))
            else listOf(Color(0xFFFFEAE7), Color(0xFFF5F5F5))
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            bottomBar = { if (!wide) MainBottomBar(selected, onSelect) },
        ) { padding ->
            Row(Modifier.fillMaxSize().then(if (wide) Modifier.background(Brush.verticalGradient(backdrop)) else Modifier)
                .padding(padding).consumeWindowInsets(padding)) {
                if (wide) MainSideBar(selected, onSelect)
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        }
    }
}

@Composable
private fun MainSideBar(selected: AppDestination, onSelect: (MainSection) -> Unit) {
    Box(Modifier.fillMaxHeight().padding(horizontal = 12.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(40.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.width(64.dp).selectableGroup().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MainSection.entries.forEach { section ->
                val enabled = section.destination != null
                val isSelected = section.destination == selected ||
                    (section == MainSection.COURSES && selected is AppDestination.CourseDetail)
                Column(Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .selectable(isSelected, enabled = enabled, role = Role.Tab, onClick = { onSelect(section) })
                    .semantics { contentDescription = if (enabled) section.label else "${section.label}, próximamente" }
                    .padding(vertical = 8.dp).alpha(if (enabled) 1f else 0.45f),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (section == MainSection.TOOLS) ToolsGridIcon(isSelected) else {
                        val color = if (isSelected) BasadritoColors.coral else MaterialTheme.colorScheme.onSurface
                        Icon(painterResource(section.icon()), null, Modifier.size(20.dp), tint = color)
                        Spacer(Modifier.height(4.dp))
                        Text(section.label, fontSize = 11.sp, lineHeight = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, color = color, maxLines = 1)
                    }
                }
            }
        }
    }
    }
}

/** Figma 445:1182. Real system insets replace the mockup's home indicator. */
@Composable
private fun MainBottomBar(selected: AppDestination, onSelect: (MainSection) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                MainSection.entries.forEach { section ->
                    val enabled = section.destination != null
                    val isSelected = section.destination == selected ||
                        (section == MainSection.COURSES && selected is AppDestination.CourseDetail)
                    Column(
                        Modifier.weight(1f).heightIn(min = 64.dp)
                            .selectable(isSelected, enabled = enabled, role = Role.Tab, onClick = { onSelect(section) })
                            .semantics { contentDescription = if (enabled) section.label else "${section.label}, próximamente" }
                            .padding(vertical = 8.dp).alpha(if (enabled) 1f else 0.45f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (section == MainSection.TOOLS) ToolsGridIcon(isSelected) else {
                            val selectedColor = if (isSelected) BasadritoColors.coral else MaterialTheme.colorScheme.onSurface
                            Icon(painterResource(section.icon()), null, Modifier.size(15.dp), tint = selectedColor)
                            Spacer(Modifier.height(3.dp))
                            Text(section.label, fontSize = 11.sp, lineHeight = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = selectedColor, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Native Compose shapes: 44 px circle and four 8 px squares from Figma. */
@Composable
private fun ToolsGridIcon(selected: Boolean) {
    Column(Modifier.size(44.dp).background(if (selected) BasadritoColors.coral else BasadritoColors.navigationButton, CircleShape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { Box(Modifier.size(8.dp).background(BasadritoColors.white, RoundedCornerShape(1.5.dp))) }
            }
        }
    }
}

private fun MainSection.icon(): DrawableResource = when (this) {
    MainSection.HOME -> Res.drawable.nav_home
    MainSection.COURSES -> Res.drawable.nav_courses
    MainSection.CALENDAR -> Res.drawable.nav_calendar
    MainSection.SETTINGS -> Res.drawable.nav_settings
    MainSection.TOOLS -> error("Tools uses native grid shapes")
}
