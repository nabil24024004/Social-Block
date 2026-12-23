package com.neosparkx.socialblock.ui.adaptive

import com.neosparkx.socialblock.i18n.AppI18n

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neosparkx.socialblock.R
import com.neosparkx.socialblock.model.MainTab
import com.neosparkx.socialblock.ui.glass.LiquidGlassCard
import com.neosparkx.socialblock.ui.theme.SocialBlockColors

enum class WindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

@Immutable
data class AdaptiveWindowInfo(
    val widthClass: WindowWidthClass,
    val widthDp: Int,
    val heightDp: Int
) {
    /** True on unfolded foldables (600dp+) and tablets — replaces bottom bar with a floating glass side rail. */
    val useNavigationRail: Boolean get() = widthClass != WindowWidthClass.COMPACT

    /** True on wide 10-inch landscape tablets (960dp+) — expands the glass rail into a full sidebar with labels beside icons. */
    val useExpandedSidebar: Boolean get() = widthDp >= 960

    /** True on unfolded 4:3/1:1 foldables and tablets (700dp+ total, or 600dp+ content width) — enables 2-column dashboards. */
    val useTwoPaneLayout: Boolean get() = widthDp >= 700

    val horizontalPadding: Dp
        get() = when (widthClass) {
            WindowWidthClass.COMPACT -> 18.dp
            WindowWidthClass.MEDIUM -> 22.dp
            WindowWidthClass.EXPANDED -> 28.dp
        }

    val bottomClearance: Dp
        get() = if (useNavigationRail) 28.dp else 112.dp

    val sectionSpacing: Dp
        get() = if (useTwoPaneLayout) 18.dp else 16.dp

    val screenContentPadding: PaddingValues
        get() = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = if (useNavigationRail) 20.dp else 16.dp,
            bottom = bottomClearance
        )

    companion object {
        val DefaultCompact = AdaptiveWindowInfo(
            widthClass = WindowWidthClass.COMPACT,
            widthDp = 412,
            heightDp = 915
        )

        fun fromDimensions(widthDp: Int, heightDp: Int): AdaptiveWindowInfo {
            val wc = when {
                widthDp >= 840 -> WindowWidthClass.EXPANDED
                widthDp >= 600 -> WindowWidthClass.MEDIUM
                else -> WindowWidthClass.COMPACT
            }
            return AdaptiveWindowInfo(widthClass = wc, widthDp = widthDp, heightDp = heightDp)
        }
    }
}

val LocalAdaptiveWindowInfo = staticCompositionLocalOf { AdaptiveWindowInfo.DefaultCompact }

@Composable
fun ProvideAdaptiveWindowInfo(
    modifier: Modifier = Modifier,
    content: @Composable (AdaptiveWindowInfo) -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val info = AdaptiveWindowInfo.fromDimensions(
            widthDp = maxWidth.value.toInt(),
            heightDp = maxHeight.value.toInt()
        )
        CompositionLocalProvider(LocalAdaptiveWindowInfo provides info) {
            content(info)
        }
    }
}

/**
 * Renders two equal/weighted columns side-by-side on tablets & unfolded foldables,
 * and falls back to a clean vertical stack on compact phones & folded outer screens.
 */
@Composable
fun AdaptiveTwoPaneSection(
    modifier: Modifier = Modifier,
    leftWeight: Float = 1f,
    rightWeight: Float = 1f,
    columnGap: Dp = 18.dp,
    itemSpacing: Dp = 16.dp,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit
) {
    val adaptive = LocalAdaptiveWindowInfo.current
    if (adaptive.useTwoPaneLayout) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(columnGap),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(leftWeight),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                content = left
            )
            Column(
                modifier = Modifier.weight(rightWeight),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                content = right
            )
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(itemSpacing)
        ) {
            left()
            right()
        }
    }
}

/**
 * Floating Liquid Glass Navigation Rail (compact 88dp on unfolded foldables / 7" tablets,
 * expanded 224dp sidebar on 10" landscape tablets).
 */
@Composable
fun LiquidNavigationRail(
    tabs: List<MainTab>,
    selectedIndex: Int,
    expanded: Boolean,
    shieldActive: Boolean,
    shieldLabel: String,
    iconForTab: (MainTab) -> ImageVector,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVar = MaterialTheme.colorScheme.onSurfaceVariant
    val railWidth = if (expanded) 224.dp else 88.dp

    LiquidGlassCard(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight(),
        cornerRadius = 28.dp,
        elevated = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (expanded) 14.dp else 10.dp, vertical = 18.dp),
            horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Brand Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (expanded) 8.dp else 0.dp, vertical = 4.dp)
                ) {
                    val isDarkLogo = com.neosparkx.socialblock.ui.theme.LocalSocialBlockPalette.current.isDark
                    Image(
                        painter = painterResource(
                            if (isDarkLogo) R.drawable.sociallite_logo_dark else R.drawable.sociallite_logo
                        ),
                        contentDescription = "SocialBlock",
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    if (expanded) {
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "SocialBlock",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = AppI18n.tr("Focus Shield • Offline"),
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurfaceVar,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Destination Pills
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val selected = idx == selectedIndex
                        val pillBg = if (selected) {
                            SocialBlockColors.Accent.copy(alpha = 0.16f)
                        } else {
                            Color.Transparent
                        }
                        val pillBorder = if (selected) {
                            SocialBlockColors.Accent.copy(alpha = 0.45f)
                        } else {
                            Color.Transparent
                        }
                        val contentTint = if (selected) SocialBlockColors.Accent else onSurface.copy(alpha = 0.68f)

                        if (expanded) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, RoundedCornerShape(18.dp))
                                    .clickable { onSelectTab(idx) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = iconForTab(tab),
                                    contentDescription = AppI18n.tr(tab.label),
                                    tint = contentTint,
                                    modifier = Modifier.size(21.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = AppI18n.tr(tab.label),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) SocialBlockColors.Accent else onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, RoundedCornerShape(18.dp))
                                    .clickable { onSelectTab(idx) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = iconForTab(tab),
                                    contentDescription = AppI18n.tr(tab.label),
                                    tint = contentTint,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = AppI18n.tr(tab.label),
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = contentTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Live Shield Indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (shieldActive) SocialBlockColors.Accent.copy(alpha = 0.14f)
                        else onSurface.copy(alpha = 0.06f)
                    )
                    .padding(horizontal = if (expanded) 12.dp else 6.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (expanded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (shieldActive) SocialBlockColors.Accent.copy(alpha = 0.22f)
                                    else onSurface.copy(alpha = 0.08f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (shieldActive) SocialBlockColors.Accent else onSurfaceVar,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shieldLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (shieldActive) SocialBlockColors.Accent else onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = AppI18n.tr("100% On-Device"),
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurfaceVar,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = shieldLabel,
                        tint = if (shieldActive) SocialBlockColors.Accent else onSurfaceVar,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
