package com.aiyu.ridelink.ui.settings

import com.aiyu.ridelink.ui.rememberCompanionLinker
import com.aiyu.ridelink.ui.companionSupported
import com.aiyu.ridelink.ui.companionLinked
import com.aiyu.ridelink.ui.analytics.RenameDialog
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.aiyu.ridelink.ui.account.AccountViewModel
import com.aiyu.ridelink.ui.account.AccountDialog
import com.aiyu.ridelink.ui.account.GoogleSignInButton
import com.aiyu.ridelink.ui.account.LoopMark
import com.aiyu.ridelink.ui.account.ProfileAvatar
import com.aiyu.ridelink.ui.backup.BackupViewModel
import com.aiyu.ridelink.ui.backup.when_
import com.aiyu.ridelink.ui.backup.ConfirmDialog
import com.aiyu.ridelink.core.backup.BackupMode
import androidx.compose.material.icons.rounded.CloudUpload
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiyu.ridelink.core.ble.LinkState
import com.aiyu.ridelink.core.display.DisplayTemplate
import com.aiyu.ridelink.core.phone.RejectMessage
import com.aiyu.ridelink.core.protocol.ClusterModel
import com.aiyu.ridelink.core.protocol.Series
import com.aiyu.ridelink.core.settings.AppLocale
import com.aiyu.ridelink.core.settings.Settings
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.aiyu.ridelink.ui.MainViewModel
import com.aiyu.ridelink.ui.R
import com.aiyu.ridelink.ui.hasBluetooth
import com.aiyu.ridelink.ui.hasSms
import com.aiyu.ridelink.ui.ride.PairSheet
import com.aiyu.ridelink.ui.nav.BottomBarSpacer
import com.aiyu.ridelink.ui.nav.LinkRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.aiyu.ridelink.ui.update.BackButton
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import com.aiyu.ridelink.core.notify.MessageAlert
import com.aiyu.ridelink.core.protocol.ClusterFamily
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.IconButton
import com.aiyu.ridelink.ui.smsPermissions
import com.aiyu.ridelink.ui.checkInPermissions
import com.aiyu.ridelink.ui.granted
import android.provider.ContactsContract
import com.aiyu.ridelink.ui.theme.Dimens
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import com.aiyu.ridelink.ui.nav.AdaptiveTopAppBar
import com.aiyu.ridelink.ui.nav.PaneRow
import com.aiyu.ridelink.ui.nav.isTwoPane
import com.aiyu.ridelink.ui.nav.adaptiveScrollBehavior

private val ClusterModel.label
    get() = when (this) {
        ClusterModel.NTORQ_SMARTXONNECT -> R.string.model_smartxonnect
        ClusterModel.NTORQ_U716 -> R.string.model_u716
        ClusterModel.NTORQ_U577_BASE -> R.string.model_u577_base
        ClusterModel.NTORQ_U577_PREMIUM -> R.string.model_u577_premium
        ClusterModel.NTORQ_U812 -> R.string.model_u812
        ClusterModel.NTORQ_N251 -> R.string.model_n251
        ClusterModel.NTORQ_U458 -> R.string.model_u458
        ClusterModel.NTORQ_U377 -> R.string.model_u377
        ClusterModel.NTORQ_SPP -> R.string.model_ntorq_spp
        ClusterModel.RAIDER -> R.string.model_raider
        ClusterModel.APACHE_RR310 -> R.string.model_apache_rr310
        ClusterModel.APACHE_RTR310 -> R.string.model_apache_rtr310
        ClusterModel.APACHE_U449 -> R.string.model_apache_u449
        ClusterModel.APACHE_U469 -> R.string.model_apache_u469
        ClusterModel.APACHE_U796 -> R.string.model_apache_u796
        ClusterModel.APACHE_U797 -> R.string.model_apache_u797
        ClusterModel.APACHE_N597 -> R.string.model_apache_n597
        ClusterModel.APACHE_U507 -> R.string.model_apache_u507
        ClusterModel.RONIN -> R.string.model_ronin
        ClusterModel.JUPITER_U279 -> R.string.model_jupiter_u279
        ClusterModel.JUPITER_U566 -> R.string.model_jupiter_u566
        ClusterModel.JUPITER_U745 -> R.string.model_jupiter_u745
        ClusterModel.ZEST_U714 -> R.string.model_zest
        ClusterModel.JUPITER_U408 -> R.string.model_jupiter_u408
        ClusterModel.JUPITER_U532 -> R.string.model_jupiter_u532
        ClusterModel.IQUBE_U347 -> R.string.model_iqube_u347
        ClusterModel.IQUBE_U829 -> R.string.model_iqube_u829
        ClusterModel.IQUBE_U546 -> R.string.model_iqube_u546
        ClusterModel.IQUBE_U467 -> R.string.model_iqube_u467
        ClusterModel.IQUBE_U467_PLUS -> R.string.model_iqube_u467_plus
    }

private val Series.label
    get() = when (this) {
        Series.NTORQ -> R.string.series_ntorq
        Series.RAIDER -> R.string.series_raider
        Series.RONIN -> R.string.series_ronin
        Series.APACHE -> R.string.series_apache
        Series.JUPITER -> R.string.series_jupiter
        Series.IQUBE -> R.string.series_iqube
    }

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    section: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    onBack: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenBackup: () -> Unit,
    accounts: AccountViewModel = hiltViewModel(),
    backups: BackupViewModel = hiltViewModel(),
) {
    val backupStatus by backups.status.collectAsStateWithLifecycle()
    var deleteCloud by remember { mutableStateOf(false) }
    var accountDialog by remember { mutableStateOf(false) }
    val s by vm.settings.collectAsStateWithLifecycle()
    val signedIn by accounts.account.collectAsStateWithLifecycle()
    val photo by accounts.photo.collectAsStateWithLifecycle()
    val detected by vm.detected.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    var rider by remember(s.riderName) { mutableStateOf(s.riderName) }
    var line1 by remember(s.displayLine1) { mutableStateOf(s.displayLine1) }
    var line2 by remember(s.displayLine2) { mutableStateOf(s.displayLine2) }
    // Which custom line the token chips add to; the previews refresh with the 2 s status tick.
    var editing by remember { mutableIntStateOf(1) }
    val tick by produceState(0) { while (true) { delay(2_000); value++ } }
    val link by vm.linkState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var smsText by remember(s.rejectSmsText) { mutableStateOf(s.rejectSmsText) }
    // Re-checked on every resume: both grants are given in system screens.
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val smsOk = remember(refresh) { context.hasSms() }
    val checkInOk = remember(refresh) { checkInPermissions.all { context.granted(it) } }
    val overlayOk = remember(refresh) { AndroidSettings.canDrawOverlays(context) }
    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val linkReady = link is LinkState.Ready
    val bikes by vm.bikes.collectAsStateWithLifecycle()
    val demoNav by vm.demoNav.collectAsStateWithLifecycle()
    val bluetoothOk = remember(refresh) { context.hasBluetooth() }
    var pairing by remember { mutableStateOf(false) }
    // Saved scooter being re-paired: the next scooter picked takes over its address and history.
    var repairing by remember { mutableStateOf<com.aiyu.ridelink.core.settings.Bike?>(null) }
    var renaming by remember { mutableStateOf<com.aiyu.ridelink.core.settings.Bike?>(null) }
    // Bumped after an export or delete so the saved-log summary re-reads the folder.
    var logTick by remember { mutableIntStateOf(0) }
    val exportLogs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val out = uri?.let { context.contentResolver.openOutputStream(it) } ?: return@rememberLauncherForActivityResult
        vm.exportLogs(out) { ok ->
            logTick++
            Toast.makeText(context, if (ok) R.string.settings_logs_exported else R.string.settings_logs_none, Toast.LENGTH_SHORT).show()
        }
    }

    val twoPane = isTwoPane()
    // Two panes: the section list stays on the start side and this one is open beside it.
    var openSection by rememberSaveable { mutableStateOf(section ?: SettingsSection.SCOOTER) }
    val title = section?.title?.takeUnless { twoPane } ?: R.string.tab_forwarding
    val scroll = adaptiveScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            AdaptiveTopAppBar(
                title = { Text(stringResource(title)) },
                navigationIcon = { if (section != null) BackButton(onBack) },
                scrollBehavior = scroll,
                large = section != null,
            )
        },
    ) { padding ->
        val homeItems: LazyListScope.(SettingsSection?, (SettingsSection) -> Unit) -> Unit = { current, open ->
                    if (accounts.available) item {
                        Group {
                            val a = signedIn
                            LinkRow(
                                null,
                                a?.name ?: stringResource(R.string.settings_account),
                                a?.email ?: stringResource(R.string.settings_account_signed_out),
                                leading = {
                                    if (a != null) ProfileAvatar(a, photo, 40.dp)
                                    else Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
                                },
                            ) { accountDialog = true }
                            val backupLine = when {
                                a == null -> stringResource(R.string.backup_row_desc)
                                backupStatus.conflict != null -> stringResource(R.string.backup_row_action)
                                backupStatus.deleted != null -> stringResource(R.string.backup_row_deleted)
                                else -> backupStatus.lastAt?.let { stringResource(R.string.backup_row_last, when_(context, it)) } ?: stringResource(R.string.backup_row_never)
                            }
                            LinkRow(Icons.Rounded.CloudUpload, stringResource(R.string.backup_title), backupLine, onClick = onOpenBackup)
                        }
                    }
                    item { Section(R.string.settings_group_ride) }
                    item { SectionGroup(listOf(SettingsSection.SCOOTER, SettingsSection.DISPLAY_TEXT, SettingsSection.ON_DISPLAY, SettingsSection.CALLS, SettingsSection.IN_APP, SettingsSection.FEEDBACK), current, open) }
                    item { Section(R.string.settings_about) }
                    item {
                        Group {
                            LinkRow(Icons.Rounded.SystemUpdate, stringResource(R.string.update_title), stringResource(R.string.settings_updates_desc), onClick = onOpenUpdates)
                            LinkRow(Icons.Rounded.Info, stringResource(R.string.about_title), stringResource(R.string.settings_about_desc), onClick = onOpenAbout)
                        }
                    }
                    item { Section(R.string.settings_developer) }
                    item { SectionGroup(listOf(SettingsSection.DEVELOPER), current, open) }
                    item { BottomBarSpacer() }
        }
        val pageItems: LazyListScope.(SettingsSection) -> Unit = { page ->
            when (page) {
                SettingsSection.DISPLAY_TEXT -> {
            item {
                DisplayTextField(rider, R.string.settings_rider, R.string.settings_rider_hint) { rider = it; vm.setRiderName(it) }
            }
            item {
                TemplateField(line1, R.string.settings_line1, vm.preview(line1, tick), onFocus = { editing = 1 }) {
                    line1 = it; vm.setDisplayLines(it, line2)
                }
            }
            item {
                TemplateField(line2, R.string.settings_line2, vm.preview(line2, tick), onFocus = { editing = 2 }) {
                    line2 = it; vm.setDisplayLines(line1, it)
                }
            }
            item {
                TokenChips { token ->
                    if (editing == 2) { line2 = (line2 + token).take(TEMPLATE_MAX); vm.setDisplayLines(line1, line2) }
                    else { line1 = (line1 + token).take(TEMPLATE_MAX); vm.setDisplayLines(line1, line2) }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter), horizontalArrangement = Arrangement.End) {
                    FilledTonalButton(onClick = vm::sendDisplayText, enabled = linkReady) { Text(stringResource(R.string.settings_send_text)) }
                }
            }

                }
                SettingsSection.ON_DISPLAY -> {
            item { SwitchRow(R.string.settings_nav, null, s.forwardNavigation, vm::setForwardNavigation) }
            item { SwitchRow(R.string.settings_overspeed, R.string.settings_overspeed_hint, s.overSpeedAlert, vm::setOverSpeedAlert) }
            if (s.overSpeedAlert) {
                item { OverSpeedSlider(s.overSpeedKmh, vm::setOverSpeedKmh) }
            }
            val caps = ClusterModel.resolve(s.model, detected).capabilities
            if (caps.socialCounts) item { SwitchRow(R.string.settings_social, R.string.settings_social_hint, s.showSocial, vm::setShowSocial) }
            item { SwitchRow(R.string.settings_message_alerts, R.string.settings_message_alerts_hint, s.messageAlerts, vm::setMessageAlerts) }
            if (s.messageAlerts) {
                item { SwitchRow(R.string.settings_message_text, R.string.settings_message_text_hint, s.messageText, vm::setMessageText) }
                item { SwitchRow(R.string.settings_message_groups, null, s.messageGroups, vm::setMessageGroups) }
                messageSources.forEach { (source, label) ->
                    item(key = "msg_${source.key}") {
                        SwitchRow(label, null, source.key !in s.messageMuted) { vm.setMessageSource(source.key, it) }
                    }
                }
            }
            if (caps.weather) item { SwitchRow(R.string.settings_weather, R.string.settings_weather_hint, s.showWeather, vm::setShowWeather) }
            if (caps.location) item { SwitchRow(R.string.settings_location, R.string.settings_location_hint, s.showLocation, vm::setShowLocation) }
            if (caps.music) item { SwitchRow(R.string.settings_music, R.string.settings_music_hint, s.showMusic, vm::setShowMusic) }
            if (caps.findMe) item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter), horizontalArrangement = Arrangement.End) {
                    FilledTonalButton(onClick = vm::findMe, enabled = linkReady) { Text(stringResource(R.string.settings_find_me)) }
                }
            }
            if (caps.headlampTimer) item { HeadlampTimerRow(linkReady, vm::setHeadlampTimer) }
            if (caps.smsSender) item { SwitchRow(R.string.settings_sms_alerts, R.string.settings_sms_alerts_hint, s.smsAlerts, vm::setSmsAlerts) }
            // Only the SmartXonnect LCD (Race XP) has these.
            if ((s.model ?: detected)?.family == ClusterFamily.SMARTXONNECT) {
                item { Section(R.string.settings_sx_title) }
                item { BrightnessSlider(s.displayBrightness, vm::setDisplayBrightness) }
                item { DateRow(R.string.settings_birthday, s.birthday, vm::setBirthday) }
                item { DateRow(R.string.settings_purchase_date, s.purchaseDate, vm::setPurchaseDate) }
                item { Section(R.string.settings_experimental) }
                item { SwitchRow(R.string.settings_led_clear, R.string.settings_led_clear_hint, s.ledClear, vm::setLedClear) }
                item { SwitchRow(R.string.settings_delivery, R.string.settings_delivery_hint, s.deliveryAlerts, vm::setDeliveryAlerts) }
                if (s.deliveryAlerts) item { DeliveryCodeSlider(s.deliveryCode, vm::setDeliveryCode) }
                item { SwitchRow(R.string.settings_carbon, R.string.settings_carbon_hint, s.carbon, vm::setCarbon) }
            }

                }
                SettingsSection.CALLS -> {
            item { SwitchRow(R.string.settings_calls, null, s.forwardCalls, vm::setForwardCalls) }
            item {
                SwitchRow(R.string.settings_auto_reply, R.string.settings_auto_reply_hint, s.autoReply) { on ->
                    if (on && !context.hasSms()) askSms.launch(smsPermissions)
                    vm.setAutoReply(on)
                }
            }
            item { SwitchRow(R.string.settings_call_buttons, R.string.settings_call_buttons_hint, s.callButtons, vm::setCallButtons) }
            if (s.callButtons) {
                item {
                    SwitchRow(R.string.settings_reject_sms, R.string.settings_reject_sms_hint, s.rejectSms) { on ->
                        if (on && !context.hasSms()) askSms.launch(smsPermissions)
                        vm.setRejectSms(on)
                    }
                }
            }
            item { SwitchRow(R.string.settings_voice_button, R.string.settings_voice_button_hint, s.voiceButton, vm::setVoiceButton) }
            if (s.voiceButton && !overlayOk) {
                item {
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
            }
            item { SwitchRow(R.string.settings_missed_calls, R.string.settings_missed_calls_hint, s.missedCalls, vm::setMissedCalls) }
            item { Section(R.string.settings_messages) }
            item { SwitchRow(R.string.settings_chat_reply, R.string.settings_chat_reply_hint, s.chatAutoReply, vm::setChatAutoReply) }
            item {
                SwitchRow(R.string.settings_check_in, R.string.settings_check_in_hint, s.checkIn) { on ->
                    if (on && !checkInOk) askSms.launch(checkInPermissions)
                    vm.setCheckIn(on)
                }
            }
            if (s.checkIn) item { CheckInContact(s.checkInNumber, s.checkInName, checkInOk, vm::setCheckInContact) }
            // One message for every automatic reply.
            if (s.rejectSms || s.autoReply || s.chatAutoReply) {
                item {
                    OutlinedTextField(
                        value = smsText,
                        onValueChange = { smsText = it.take(RejectMessage.MAX); vm.setRejectSmsText(smsText) },
                        label = { Text(stringResource(R.string.settings_riding_message)) },
                        placeholder = { Text(RejectMessage.DEFAULT) },
                        supportingText = {
                            if ((s.rejectSms || s.autoReply) && !smsOk) Text(stringResource(R.string.settings_reject_sms_perm), color = MaterialTheme.colorScheme.error)
                            else Text(stringResource(R.string.settings_riding_message_hint))
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter),
                    )
                }
            }
                }
                SettingsSection.IN_APP -> {
            item {
                LanguageRow(
                    selectedTag = s.languageTag,
                    onSelect = { tag ->
                        AppLocale.apply(context, tag)
                        vm.setLanguageTag(tag)
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            context.findActivity()?.recreate()
                        }
                    },
                )
            }
            item { SwitchRow(R.string.settings_ride_data, R.string.settings_ride_data_hint, s.showRideData, vm::setShowRideData) }
            item { SwitchRow(R.string.settings_vehicle, R.string.settings_vehicle_hint, s.showVehicle, vm::setShowVehicle) }
            item { SwitchRow(R.string.settings_record_rides, R.string.settings_record_rides_hint, s.recordRides, vm::setRecordRides) }

                }
                SettingsSection.FEEDBACK -> {
            item { SwitchRow(R.string.settings_usage_stats, R.string.settings_usage_stats_desc, s.usageStats, vm::setUsageStats) }
            item { Section(R.string.feedback_title) }
            item { FeedbackForm() }
                }
                SettingsSection.SCOOTER -> {
            if (android.os.Build.VERSION.SDK_INT >= 33) item {
                val context = androidx.compose.ui.platform.LocalContext.current
                val label = stringResource(R.string.app_name)
                Group {
                    LinkRow(Icons.Rounded.TwoWheeler, stringResource(R.string.tile_add), stringResource(R.string.tile_add_desc)) {
                        context.getSystemService(android.app.StatusBarManager::class.java)?.requestAddTileService(
                            android.content.ComponentName(context, "com.aiyu.ridelink.service.ConnectionTileService"),
                            label,
                            android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_ridelink),
                            context.mainExecutor,
                        ) { }
                    }
                }
            }
            val address = s.deviceAddress
            if (address != null && context.companionSupported()) item {
                var linked by remember(address) { mutableStateOf(context.companionLinked(address)) }
                val link = rememberCompanionLinker { linked = context.companionLinked(address) && it }
                Group {
                    LinkRow(
                        Icons.Rounded.TwoWheeler,
                        stringResource(if (linked) R.string.companion_linked else R.string.companion_link),
                        stringResource(if (linked) R.string.companion_linked_desc else R.string.companion_link_desc),
                        enabled = !linked && bluetoothOk,
                    ) { link(address) }
                }
            }
            items(bikes, key = { it.address }) { b ->
                val active = b.address == s.deviceAddress
                val label = b.name ?: b.address
                ListItem(
                    headlineContent = { Text(label) },
                    supportingContent = { Text(if (active) stringResource(R.string.settings_bike_active, b.address) else b.address) },
                    leadingContent = { RadioButton(selected = active, onClick = null) },
                    trailingContent = {
                        Row {
                        IconButton(onClick = { renaming = b }) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.settings_rename_scooter, label))
                        }
                        IconButton(onClick = { repairing = b }, enabled = bluetoothOk) {
                            Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, contentDescription = stringResource(R.string.settings_repair_scooter, label))
                        }
                        IconButton(onClick = { vm.remove(b) }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.settings_remove_scooter, label),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        }
                    },
                    modifier = Modifier.selectable(selected = active, role = Role.RadioButton) { vm.select(b) },
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter), horizontalArrangement = Arrangement.End) {
                    FilledTonalButton(onClick = { pairing = true }, enabled = bluetoothOk) {
                        Text(stringResource(R.string.settings_add_scooter))
                    }
                }
            }
            val gaugeModel = ClusterModel.resolve(s.model, detected)
            if (gaugeModel.capabilities.fuel && !gaugeModel.fuelPercent) item {
                FuelGaugePicker(s.fuelGaugeBars, gaugeModel.fuelGaugeBars, vm::setFuelGaugeBars)
            }
            gaugeModel.tankLitres?.let { modelTank ->
                item { TankSlider(s.tankDecilitres, (modelTank * 10).roundToInt(), vm::setTankDecilitres) }
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_model)) },
                    supportingContent = { Text(stringResource(R.string.settings_model_hint)) },
                )
            }
            item {
                val auto = s.model == null
                ListItem(
                    headlineContent = { Text(stringResource(R.string.model_auto)) },
                    supportingContent = {
                        Column {
                            Text(stringResource(R.string.model_auto_using, stringResource((detected ?: ClusterModel.DEFAULT).label)))
                            // Auto never XORs (issue #22): these two displays need the frame key their pick brings.
                            Text(stringResource(R.string.model_auto_xor_hint), color = MaterialTheme.colorScheme.tertiary)
                            // Raw 5A 11 bytes, to match against the TVS VehicleId table (38 = U577 premium, 39 = U812).
                            val code = telemetry.vehicleModel
                            if (code != null) {
                                Text(
                                    stringResource(R.string.model_reported, code, telemetry.softwareVersion ?: 0),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    },
                    leadingContent = { RadioButton(selected = auto, onClick = null) },
                    modifier = Modifier.selectable(selected = auto, role = Role.RadioButton) { vm.setModel(null) },
                )
            }
            ClusterModel.entries.groupBy { it.series }.forEach { (series, models) ->
                item(key = "series_${series.name}") { Section(series.label) }
                items(models, key = { it.name }) { m ->
                ListItem(
                    headlineContent = { Text(stringResource(m.label)) },
                    leadingContent = { RadioButton(selected = s.model == m, onClick = null) },
                    modifier = Modifier.selectable(selected = s.model == m, role = Role.RadioButton) { vm.setModel(m) },
                )
                }
            }

                }
                SettingsSection.DEVELOPER -> {
            item { SwitchRow(R.string.settings_developer_mode, R.string.settings_developer_mode_hint, s.developerMode, vm::setDeveloperMode) }
            if (s.developerMode) {
                item { LinkRow(Icons.Rounded.Terminal, stringResource(R.string.tab_console), stringResource(R.string.settings_console_desc), onClick = onOpenConsole) }
                item { SwitchRow(R.string.settings_demo_nav, R.string.settings_demo_nav_hint, demoNav, vm::setDemoNav) }
                item { SwitchRow(R.string.settings_save_logs, R.string.settings_save_logs_hint, s.saveLogs, vm::setSaveLogs) }
                item {
                    val saved = remember(logTick) { vm.savedLogs() }
                    LinkRow(
                        Icons.Rounded.Download,
                        stringResource(R.string.settings_export_logs),
                        if (saved.isEmpty()) stringResource(R.string.settings_logs_none)
                        else stringResource(R.string.settings_logs_saved, saved.size, saved.sumOf { it.length() } / 1024.0),
                        enabled = saved.isNotEmpty(),
                    ) { exportLogs.launch("ridelink-log-${java.time.LocalDate.now()}.txt") }
                }
                item {
                    LinkRow(Icons.Rounded.DeleteSweep, stringResource(R.string.settings_clear_logs), stringResource(R.string.settings_clear_logs_desc)) {
                        vm.clearLogs { logTick++ }
                    }
                }
            }
                }
            }
        }
        if (twoPane) {
            PaneRow(Modifier.padding(padding)) {
                LazyColumn(Modifier.weight(2f).fillMaxHeight()) {
                    homeItems(openSection) { openSection = it }
                    item { Spacer(Modifier.height(Dimens.xl)) }
                }
                key(openSection) {
                    LazyColumn(Modifier.weight(3f).fillMaxHeight()) {
                        item { Section(openSection.title) }
                        pageItems(openSection)
                        item { Spacer(Modifier.height(Dimens.xl)) }
                        item { BottomBarSpacer() }
                    }
                }
            }
        } else LazyColumn(Modifier.padding(padding)) {
            if (section == null) homeItems(null, onOpenSection) else pageItems(section)
            item { Spacer(Modifier.height(Dimens.xl)) }
        }
    }

    if (pairing) PairSheet(vm) { pairing = false }
    renaming?.let { bike ->
        RenameDialog(
            bike.name,
            // An empty name changes nothing.
            onSave = { name -> name?.let { vm.rename(bike, it) }; renaming = null },
            onDismiss = { renaming = null },
            title = R.string.scooter_rename,
            label = R.string.scooter_name,
            hint = R.string.scooter_name_hint,
        )
    }
    repairing?.let { old ->
        PairSheet(
            vm,
            title = stringResource(R.string.repair_title, old.name ?: old.address),
            hint = stringResource(R.string.repair_hint),
            onPick = { vm.repair(old, it) },
        ) { repairing = null }
    }
    if (accountDialog) AccountDialog(
        accounts = accounts,
        backupLine = when {
            backupStatus.conflict != null -> stringResource(R.string.backup_row_action)
            backupStatus.deleted != null -> stringResource(R.string.backup_row_deleted)
            else -> backupStatus.lastAt?.let { stringResource(R.string.backup_row_last, when_(context, it)) } ?: stringResource(R.string.backup_row_never)
        },
        onOpenBackup = { accountDialog = false; onOpenBackup() },
        onDeleteCloud = { accountDialog = false; deleteCloud = true },
        onDismiss = { accountDialog = false },
    )
    if (deleteCloud) ConfirmDialog(BackupMode.DELETE_CLOUD, backupStatus, onDismiss = { deleteCloud = false }) {
        backups.run(BackupMode.DELETE_CLOUD)
        deleteCloud = false
    }
}

/**
 * Who gets the check-in texts: typed, or picked from Contacts. The phone-number picker grants a one-time read of
 * the picked row, so no contacts permission is needed.
 */
@Composable
private fun CheckInContact(number: String, name: String, permsOk: Boolean, onChange: (String, String) -> Unit) {
    val context = LocalContext.current
    var typed by remember(number) { mutableStateOf(number) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
                null, null, null,
            )?.use { c -> if (c.moveToFirst()) onChange(c.getString(0).orEmpty(), c.getString(1).orEmpty()) }
        }
    }
    Column(Modifier.padding(horizontal = Dimens.gutter)) {
        OutlinedTextField(
            value = typed,
            onValueChange = { v -> typed = v.filter { it.isDigit() || it in "+ -" }.take(20); onChange(typed, "") },
            label = { Text(stringResource(R.string.settings_check_in_number)) },
            supportingText = {
                if (!permsOk) Text(stringResource(R.string.settings_check_in_perm), color = MaterialTheme.colorScheme.error)
                else if (name.isNotBlank()) Text(name)
            },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = {
                runCatching { pick.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
            }) { Text(stringResource(R.string.settings_check_in_pick)) }
        }
    }
}

/** 17 characters max, the display's text frame width; the counter shows what is left. */
@Composable
private fun DisplayTextField(value: String, label: Int, hint: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(TEXT_MAX)) },
        label = { Text(stringResource(label)) },
        supportingText = {
            Row {
                Text(stringResource(hint), modifier = Modifier.weight(1f))
                Text("${value.length}/$TEXT_MAX")
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter),
    )
}

private const val TEXT_MAX = 17

/** Templates can be longer than the 17 characters the display shows; the rendered text is cut, not the template. */
private const val TEMPLATE_MAX = 60

/** A custom-line template with the live result underneath, exactly as the display will show it. */
@Composable
private fun TemplateField(value: String, label: Int, preview: String, onFocus: () -> Unit, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(TEMPLATE_MAX)) },
        label = { Text(stringResource(label)) },
        supportingText = {
            Text(
                if (value.isBlank()) stringResource(R.string.settings_line_off) else stringResource(R.string.settings_line_preview, preview),
            )
        },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.gutter)
            .onFocusChanged { if (it.isFocused) onFocus() },
    )
}

/** Tap to insert a live value into the line being edited. */
@Composable
private fun TokenChips(onPick: (String) -> Unit) {
    Column(Modifier.padding(horizontal = Dimens.gutter)) {
        Text(
            stringResource(R.string.settings_tokens_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            SuggestionChip(onClick = { onPick("{caller|rider}") }, label = { Text("{caller|rider}") })
            DisplayTemplate.Token.entries.forEach { t ->
                SuggestionChip(onClick = { onPick("{${t.key}}") }, label = { Text("{${t.key}}") })
            }
        }
    }
}

/** Limit in 5 km/h steps; saved when the finger lifts so DataStore is not written on every frame. */
@Composable
private fun OverSpeedSlider(saved: Int, onSave: (Int) -> Unit) {
    var value by remember(saved) { mutableFloatStateOf(saved.toFloat()) }
    val range = Settings.OVERSPEED_RANGE
    Column(Modifier.padding(horizontal = Dimens.gutter)) {
        Text(
            stringResource(R.string.settings_overspeed_limit, value.roundToInt()),
            style = MaterialTheme.typography.bodyLarge,
        )
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onSave(value.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / 5 - 1,
        )
    }
}

/** Bars on the rider's fuel gauge: Auto (the model's count from its manual) or what the display really draws. */
@Composable
private fun FuelGaugePicker(saved: Int?, auto: Int, onPick: (Int?) -> Unit) {
    val choices = listOf<Int?>(null) + FUEL_GAUGE_CHOICES
    Column {
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_fuel_gauge)) },
            supportingContent = { Text(stringResource(R.string.settings_fuel_gauge_hint)) },
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.gutter),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            choices.forEachIndexed { i, bars ->
                ToggleButton(
                    checked = bars == saved,
                    onCheckedChange = { onPick(bars) },
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        choices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                ) {
                    Text(bars?.toString() ?: stringResource(R.string.settings_fuel_gauge_auto, auto), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Fuel tank size for the estimated range; starts at the model's spec, Reset returns to it. Saved when the finger lifts. */
@Composable
private fun TankSlider(saved: Int?, modelDl: Int, onSave: (Int?) -> Unit) {
    val range = Settings.TANK_DL_RANGE
    var value by remember(saved, modelDl) { mutableFloatStateOf((saved ?: modelDl).toFloat()) }
    Column(Modifier.padding(horizontal = Dimens.gutter)) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_tank, value.roundToInt() / 10.0)) },
            supportingContent = { Text(stringResource(R.string.settings_tank_hint)) },
            trailingContent = if (saved != null) {
                { TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.settings_tank_reset)) } }
            } else null,
        )
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onSave(value.roundToInt().takeIf { it != modelDl }) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

/** Gauge sizes TVS displays draw (owner's manuals): 5, 6, 8 (Apache TFT), 9 (Ronin). */
private val FUEL_GAUGE_CHOICES = listOf(5, 6, 8, 9)

/** SmartXonnect backlight, stock levels 2 (low) to 5 (high); saved when the finger lifts. */
@Composable
private fun BrightnessSlider(saved: Int, onSave: (Int) -> Unit) {
    var value by remember(saved) { mutableFloatStateOf(saved.toFloat()) }
    val range = Settings.BRIGHTNESS_RANGE
    Column(Modifier.padding(horizontal = Dimens.gutter)) {
        Text(stringResource(R.string.settings_brightness, value.roundToInt() - range.first + 1, range.last - range.first + 1), style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onSave(value.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
        )
    }
}

/** Follow-me headlamp: sent on tap only, since the display never reports its current value. */
@Composable
private fun HeadlampTimerRow(linkReady: Boolean, onPick: (Int) -> Unit) {
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    val options = com.aiyu.ridelink.core.protocol.ClusterProtocol.HEADLAMP_TIMER_SECONDS
    Column(Modifier.padding(horizontal = Dimens.gutter)) {
        Text(stringResource(R.string.settings_headlamp), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.settings_headlamp_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = Dimens.sm)) {
            options.forEachIndexed { i, sec ->
                SegmentedButton(
                    selected = picked == sec,
                    onClick = { picked = sec; onPick(sec) },
                    enabled = linkReady,
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(stringResource(R.string.settings_headlamp_seconds, sec)) }
            }
        }
    }
}

/** Delivery alert code 1..20; which one the display shows is found with the Console alert sweep. */
@Composable
private fun DeliveryCodeSlider(saved: Int, onSave: (Int) -> Unit) {
    var value by remember(saved) { mutableFloatStateOf(saved.toFloat().coerceIn(1f, 20f)) }
    Column(Modifier.padding(horizontal = Dimens.gutter)) {
        Text(stringResource(R.string.settings_delivery_code, value.roundToInt()), style = MaterialTheme.typography.bodyLarge)
        Slider(value = value, onValueChange = { value = it }, onValueChangeFinished = { onSave(value.roundToInt()) }, valueRange = 1f..20f, steps = 18)
    }
}

/** A date the display greets on; tap to pick, "Clear" to stop sending it. Stored as yyyy-MM-dd. */
@Composable
private fun DateRow(title: Int, iso: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val date = remember(iso) { runCatching { java.time.LocalDate.parse(iso) }.getOrNull() }
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(date?.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)) ?: stringResource(R.string.settings_date_none)) },
        modifier = Modifier.clickable { open = true },
    )
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(java.time.ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onPick(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString())
                    }
                    open = false
                }) { Text(stringResource(R.string.settings_date_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { onPick(""); open = false }) { Text(stringResource(R.string.settings_date_clear)) }
            },
        ) { DatePicker(state) }
    }
}

@Composable
private fun Section(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Dimens.gutter, top = Dimens.xl, bottom = Dimens.sm),
    )
}

/** Pop-up filters, one switch per source. */
private val messageSources = listOf(
    MessageAlert.Source.WHATSAPP to R.string.settings_message_whatsapp,
    MessageAlert.Source.INSTAGRAM to R.string.settings_message_instagram,
    MessageAlert.Source.FACEBOOK to R.string.settings_message_facebook,
    MessageAlert.Source.SMS to R.string.settings_message_sms,
    MessageAlert.Source.OTHER to R.string.settings_message_other,
    MessageAlert.Source.CALL to R.string.settings_message_missed_calls,
    MessageAlert.Source.DELIVERY to R.string.settings_message_delivery,
)

@Composable
private fun SwitchRow(title: Int, hint: Int?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = hint?.let { { Text(stringResource(it)) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

/** Settings home groups these; each opens as its own page. */
enum class SettingsSection(val title: Int, val summary: Int, val icon: ImageVector) {
    SCOOTER(R.string.settings_scooter, R.string.settings_scooter_desc, Icons.Rounded.TwoWheeler),
    DISPLAY_TEXT(R.string.settings_display_text, R.string.settings_display_text_desc, Icons.Rounded.TextFields),
    ON_DISPLAY(R.string.settings_forwarding, R.string.settings_forwarding_desc, Icons.Rounded.Navigation),
    CALLS(R.string.settings_calls_section, R.string.settings_calls_section_desc, Icons.Rounded.Call),
    IN_APP(R.string.settings_in_app, R.string.settings_in_app_desc, Icons.Rounded.PhoneAndroid),
    FEEDBACK(R.string.settings_feedback, R.string.settings_feedback_desc, Icons.Rounded.Insights),
    DEVELOPER(R.string.settings_developer, R.string.settings_developer_desc, Icons.Rounded.Code),
}

@Composable
private fun SectionGroup(sections: List<SettingsSection>, current: SettingsSection?, onOpen: (SettingsSection) -> Unit) = Group {
    sections.forEach { sec ->
        LinkRow(sec.icon, stringResource(sec.title), stringResource(sec.summary), selected = current?.let { it == sec }) { onOpen(sec) }
    }
}

@Composable
private fun LanguageRow(selectedTag: String?, onSelect: (String?) -> Unit) {
    val context = LocalContext.current
    val effectiveTag = remember(selectedTag) { AppLocale.getTag(context) ?: selectedTag }
    val active = remember(effectiveTag) { AppLocale.findLanguage(effectiveTag) }
    var open by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_language)) },
        supportingContent = { Text(active?.nativeName ?: stringResource(R.string.settings_language_system)) },
        modifier = Modifier.clickable { open = true },
    )
    if (open) {
        val dialogItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.settings_language_dialog_title)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        val isSystem = active == null
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.settings_language_system)) },
                            leadingContent = { RadioButton(selected = isSystem, onClick = null) },
                            colors = dialogItemColors,
                            modifier = Modifier.selectable(selected = isSystem, role = Role.RadioButton) {
                                open = false
                                onSelect(null)
                            },
                        )
                    }
                    items(AppLocale.SUPPORTED_LANGUAGES, key = { it.tag }) { lang ->
                        val selected = active?.tag == lang.tag
                        ListItem(
                            headlineContent = { Text(lang.nativeName) },
                            supportingContent = if (lang.nativeName != lang.englishName) {
                                { Text(lang.englishName) }
                            } else null,
                            leadingContent = { RadioButton(selected = selected, onClick = null) },
                            colors = dialogItemColors,
                            modifier = Modifier.selectable(selected = selected, role = Role.RadioButton) {
                                open = false
                                onSelect(lang.tag)
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Rounded card holding a run of rows, like Rewire's Profile and About. */
@Composable
private fun Group(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) { Column { content() } }
}
