package com.aiyu.ridelink.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiyu.ridelink.core.ClusterController.ButtonAction
import com.aiyu.ridelink.core.ClusterController.ButtonGesture
import com.aiyu.ridelink.ui.MainViewModel
import com.aiyu.ridelink.ui.R
import com.aiyu.ridelink.ui.nav.AdaptiveTopAppBar
import com.aiyu.ridelink.ui.nav.BottomBarSpacer
import com.aiyu.ridelink.ui.theme.Dimens
import com.aiyu.ridelink.ui.update.BackButton

@Composable
fun ButtonMappingScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val overlayOk = remember(refresh) { AndroidSettings.canDrawOverlays(context) }
    val needsOverlay = ButtonGesture.entries.any { s.actionFor(it) == ButtonAction.ASSISTANT }

    Scaffold(
        topBar = {
            AdaptiveTopAppBar(
                title = { Text("Button mapping") },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.gutter),
        ) {
            Spacer(Modifier.height(Dimens.md))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column {
                    Row(
                        modifier = Modifier.padding(horizontal = Dimens.lg, vertical = Dimens.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    ) {
                        Icon(
                            Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            "GESTURES",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ButtonGesture.entries.forEachIndexed { index, gesture ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = Dimens.lg),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                        GestureDropdownRow(
                            gesture = gesture,
                            selected = s.actionFor(gesture),
                            onSelect = { vm.setButtonAction(gesture, it) },
                        )
                    }
                }
            }
            Text(
                text = "While a call is ringing or active, button actions pause so answering and rejecting keep working from the cluster.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimens.md, start = Dimens.xs, end = Dimens.xs),
            )
            if (needsOverlay && !overlayOk) {
                Spacer(Modifier.height(Dimens.md))
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_voice_overlay)) },
                    trailingContent = {
                        FilledTonalButton(onClick = {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                            )
                        }) { Text(stringResource(R.string.perm_grant)) }
                    },
                )
            }
            Spacer(Modifier.height(Dimens.xl))
            BottomBarSpacer()
        }
    }
}

@Composable
private fun GestureDropdownRow(
    gesture: ButtonGesture,
    selected: ButtonAction,
    onSelect: (ButtonAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = Dimens.lg, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = gesture.label(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                Text(
                    text = selected.label(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ButtonAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label()) },
                    onClick = {
                        expanded = false
                        onSelect(action)
                    },
                )
            }
        }
    }
}

private fun ButtonGesture.label(): String = when (this) {
    ButtonGesture.SINGLE -> "Single press"
    ButtonGesture.DOUBLE -> "Double press"
    ButtonGesture.TRIPLE -> "Triple press"
    ButtonGesture.LONG -> "Long press"
    ButtonGesture.DOUBLE_HOLD -> "Double press + hold"
    ButtonGesture.TRIPLE_HOLD -> "Triple press + hold"
}

private fun ButtonAction.label(): String = when (this) {
    ButtonAction.NONE -> "Do nothing"
    ButtonAction.ASSISTANT -> "Open voice assistant"
    ButtonAction.MEDIA_PLAY_PAUSE -> "Play / Pause music"
    ButtonAction.MEDIA_NEXT -> "Next track"
    ButtonAction.MEDIA_PREVIOUS -> "Previous track"
    ButtonAction.FLASH_FUEL_RANGE -> "Show fuel & range on cluster"
    ButtonAction.END_NAVIGATION -> "End navigation"
    ButtonAction.SAVE_PARKED -> "Save parked location"
    ButtonAction.FIND_MY_SCOOTER -> "Find my scooter"
}