package com.aiyu.ridelink.ui.nav

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.aiyu.ridelink.ui.theme.Dimens

/** Shared geometry for [FloatingNavBar] expanded and scrolled-compact states (excluding system nav-bar inset). */
internal object FloatingNavBarSpec {
    val ExpandedBottomMargin = Dimens.md          // 12.dp
    val ExpandedContainerPadding = Dimens.xs      // 4.dp
    val ExpandedItemHeight = Dimens.minTouch      // 48.dp
    val ExpandedItemHorizontalPadding = Dimens.md // 12.dp (12 + 24 + 12 = 48.dp)
    val ExpandedIconSize = Dimens.xl              // 24.dp
    val ExpandedElevation = 6.dp

    // ~92% of the expanded size (44.dp tabs stay close to the 48.dp touch target); sits 4.dp from the bottom.
    val CompactBottomMargin = Dimens.xs           // 4.dp
    val CompactContainerPadding = 4.dp
    val CompactItemHeight = 44.dp
    val CompactItemHorizontalPadding = 11.dp      // 11 + 22 + 11 = 44.dp circular highlight
    val CompactIconSize = 22.dp
    val CompactElevation = 4.dp

    val ExpandedTotalHeight = ExpandedBottomMargin + ExpandedContainerPadding * 2 + ExpandedItemHeight // 68.dp
    val CompactTotalHeight = CompactBottomMargin + CompactContainerPadding * 2 + CompactItemHeight     // 56.dp
}

/** One bottom-bar destination. */
data class NavTab(val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

/** Height the floating pill covers at the bottom; tab screens end their scroll content with this much space. */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/** Space at the end of a tab screen's scroll content so the floating pill never covers the last item. */
@Composable
fun BottomBarSpacer() = Spacer(Modifier.height(LocalBottomBarInset.current))

/**
 * Floating pill (same design and collapse logic as Worth). At rest the selected tab shows icon + label and the others
 * stay icon-only. When [collapsed] (content scrolled down) the label hides, the pill and icons scale down into a
 * compact bar with a circular active highlight, and the bar shifts closer to the bottom edge.
 */
@Composable
fun FloatingNavBar(tabs: List<NavTab>, selected: Int, collapsed: Boolean, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val progressSpec: FiniteAnimationSpec<Float> = if (reduced) snap() else MaterialTheme.motionScheme.defaultSpatialSpec()
    val progress by animateFloatAsState(if (collapsed) 1f else 0f, progressSpec, label = "navCollapse")

    val bottomMargin = lerp(FloatingNavBarSpec.ExpandedBottomMargin, FloatingNavBarSpec.CompactBottomMargin, progress).coerceAtLeast(0.dp)
    val containerPadding = lerp(FloatingNavBarSpec.ExpandedContainerPadding, FloatingNavBarSpec.CompactContainerPadding, progress).coerceAtLeast(0.dp)
    val itemHeight = lerp(FloatingNavBarSpec.ExpandedItemHeight, FloatingNavBarSpec.CompactItemHeight, progress).coerceAtLeast(1.dp)
    val itemHorizontalPadding = lerp(FloatingNavBarSpec.ExpandedItemHorizontalPadding, FloatingNavBarSpec.CompactItemHorizontalPadding, progress).coerceAtLeast(0.dp)
    val iconSize = lerp(FloatingNavBarSpec.ExpandedIconSize, FloatingNavBarSpec.CompactIconSize, progress).coerceAtLeast(1.dp)
    val elevation = lerp(FloatingNavBarSpec.ExpandedElevation, FloatingNavBarSpec.CompactElevation, progress).coerceAtLeast(0.dp)

    val spatialSize = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val labelEnter = if (reduced) EnterTransition.None else expandHorizontally(spatialSize, expandFrom = Alignment.Start) + fadeIn(effects)
    val labelExit = if (reduced) ExitTransition.None else shrinkHorizontally(spatialSize, shrinkTowards = Alignment.Start) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = Dimens.sm, end = Dimens.sm, bottom = bottomMargin),
        contentAlignment = Alignment.Center,
    ) {
        // Below this the selected label would squeeze the last tab off the pill, so all stay icon-only.
        val labelFits = maxWidth >= MinLabelWidth
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = elevation) {
            Row(Modifier.padding(containerPadding).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { i, t ->
                    val isSelected = i == selected
                    // The selected tab is measured last, so a long label ellipsizes instead of shrinking other tabs.
                    Box(Modifier.then(if (isSelected) Modifier.weight(1f, fill = false) else Modifier).padding(horizontal = Dimens.xxs / 2)) {
                        PillItem(
                            t = t,
                            selected = isSelected,
                            showLabel = isSelected && !collapsed && labelFits,
                            itemHeight = itemHeight,
                            horizontalPadding = itemHorizontalPadding,
                            iconSize = iconSize,
                            labelEnter = labelEnter,
                            labelExit = labelExit,
                            onClick = { onSelect(i) },
                        )
                    }
                }
            }
        }
    }
}

/** Narrowest content width that shows the label (value kept from Worth). */
private val MinLabelWidth = 336.dp

/** The same pill standing upright at the start edge for two-pane windows, where a bottom bar would cover the panes. */
@Composable
fun FloatingNavRail(tabs: List<NavTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .padding(start = Dimens.md),
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
            Column(Modifier.padding(6.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                tabs.forEachIndexed { i, t ->
                    PillItem(
                        t = t,
                        selected = i == selected,
                        showLabel = false,
                        itemHeight = Dimens.minTouch,
                        horizontalPadding = Dimens.lg,
                        iconSize = Dimens.xl,
                        labelEnter = EnterTransition.None,
                        labelExit = ExitTransition.None,
                        onClick = { onSelect(i) },
                    )
                }
            }
        }
    }
}

/** System bars and camera cutout on the side the rail stands on; the panes beside it must not pad for them again. */
val NavRailStartInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Start)

@Composable
private fun PillItem(
    t: NavTab,
    selected: Boolean,
    showLabel: Boolean,
    itemHeight: Dp,
    horizontalPadding: Dp,
    iconSize: Dp,
    labelEnter: EnterTransition,
    labelExit: ExitTransition,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val bg by animateColorAsState(if (selected) c.primaryContainer else Color.Transparent, effects, label = "pillBg")
    val fg by animateColorAsState(if (selected) c.onPrimaryContainer else c.onSurfaceVariant, effects, label = "pillFg")
    val label = stringResource(t.label)
    Row(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .selectable(selected, onClick = onClick, role = Role.Tab)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .heightIn(min = itemHeight)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavIcon(t, selected, fg, iconSize)
        AnimatedVisibility(visible = showLabel, enter = labelEnter, exit = labelExit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(Dimens.sm))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 96.dp),
                )
            }
        }
    }
}

@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Tab icon that pops in with a small bouncy twist when its tab gets selected (not on first show, not with animations off). */
@Composable
private fun NavIcon(t: NavTab, selected: Boolean, tint: Color, size: Dp) {
    val reduced = rememberReducedMotion()
    val pop = remember { Animatable(1f) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        if (selected && shown && !reduced) {
            pop.snapTo(0.6f)
            // shortcut: a spring by design (the bounce is the point); motionScheme has no high-bounce spec.
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow))
        } else {
            pop.snapTo(1f) // a fast tab switch cancels the pop mid-way; never leave the icon shrunk
        }
        shown = true
    }
    Icon(
        if (selected) t.selectedIcon else t.icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                rotationZ = (1f - pop.value) * -40f
            },
    )
}
