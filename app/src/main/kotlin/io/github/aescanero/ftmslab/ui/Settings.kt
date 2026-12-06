package io.github.aescanero.ftmslab.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.aescanero.ftmslab.DeviceSettings
import io.github.aescanero.ftmslab.HealthConnectResult
import io.github.aescanero.ftmslab.HealthConnectStatus
import io.github.aescanero.ftmslab.SyncState
import java.text.DateFormat
import java.util.Date
import io.github.aescanero.ftmslab.R
import io.github.aescanero.ftmslab.protocol.HeartRateZone
import io.github.aescanero.ftmslab.protocol.HeartRateZones

@Composable
internal fun SettingsTab(
    settings: DeviceSettings,
    versionName: String,
    onDebug: (Boolean) -> Unit,
    onDemo: (Boolean) -> Unit,
    onCreateDemoSession: () -> Unit,
    onAge: (Int?) -> Unit,
    onMaxHeartRate: (Int?) -> Unit,
    onWeight: (Int?) -> Unit,
    onMale: (Boolean?) -> Unit,
    healthConnect: HealthConnectUi,
    onHealthConnectToggle: (Boolean) -> Unit,
    onHealthConnectSend: () -> Unit,
    onHealthConnectRefresh: () -> Unit,
    sync: SyncState,
    onSyncFile: (Uri) -> Unit,
    onSyncNow: () -> Unit,
    onSyncStop: () -> Unit,
    onSyncCheck: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // En pantallas anchas el contenido se reparte en dos columnas de lectura cómoda.
        if (maxWidth >= 900.dp) {
            Row(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                Column(Modifier.widthIn(max = 480.dp).weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ZonesSection(settings, onAge, onMaxHeartRate)
                    HorizontalDivider()
                    CaloriesSection(settings, onWeight, onMale)
                }
                Column(Modifier.widthIn(max = 560.dp).weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HealthConnectSection(healthConnect, onHealthConnectToggle, onHealthConnectSend, onHealthConnectRefresh)
                    HorizontalDivider()
                    SyncSection(sync, settings.debug, onSyncFile, onSyncNow, onSyncStop, onSyncCheck)
                    HorizontalDivider()
                    OptionsSection(settings, onDebug, onDemo, onCreateDemoSession)
                    HorizontalDivider()
                    PrivacySection(versionName)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZonesSection(settings, onAge, onMaxHeartRate)
                HorizontalDivider()
                CaloriesSection(settings, onWeight, onMale)
                HorizontalDivider()
                HealthConnectSection(healthConnect, onHealthConnectToggle, onHealthConnectSend, onHealthConnectRefresh)
                HorizontalDivider()
                SyncSection(sync, settings.debug, onSyncFile, onSyncNow, onSyncStop, onSyncCheck)
                HorizontalDivider()
                OptionsSection(settings, onDebug, onDemo, onCreateDemoSession)
                HorizontalDivider()
                PrivacySection(versionName)
            }
        }
    }
}

@Composable
private fun ZonesSection(settings: DeviceSettings, onAge: (Int?) -> Unit, onMaxHeartRate: (Int?) -> Unit) {
    Text(stringResource(R.string.settings_zones), style = MaterialTheme.typography.titleMedium)
    var ageText by rememberSaveable { mutableStateOf(settings.age?.toString().orEmpty()) }
    var maxText by rememberSaveable { mutableStateOf(settings.measuredMaxHeartRate?.toString().orEmpty()) }
    OutlinedTextField(
        value = ageText,
        onValueChange = { text ->
            ageText = text.filter(Char::isDigit).take(3)
            onAge(ageText.toIntOrNull())
        },
        label = { Text(stringResource(R.string.settings_age)) },
        suffix = { Text(stringResource(R.string.unit_years)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(160.dp),
    )
    OutlinedTextField(
        value = maxText,
        onValueChange = { text ->
            maxText = text.filter(Char::isDigit).take(3)
            onMaxHeartRate(maxText.toIntOrNull())
        },
        label = { Text(stringResource(R.string.settings_max_hr)) },
        suffix = { Text(stringResource(R.string.unit_bpm)) },
        supportingText = { Text(stringResource(R.string.settings_max_hr_help)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(260.dp),
    )
    val max = settings.maxHeartRate
    if (max == null) {
        Text(
            stringResource(R.string.settings_zones_missing),
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        val zones = HeartRateZones(max)
        val dark = isSystemInDarkTheme()
        val origin = if (settings.measuredMaxHeartRate != null) {
            stringResource(R.string.settings_max_hr_measured)
        } else {
            stringResource(R.string.settings_max_hr_estimated)
        }
        Text(stringResource(R.string.settings_max_hr_value, max, origin), style = MaterialTheme.typography.bodyLarge)
        HeartRateZone.entries.forEach { zone ->
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.zone_name, zone.number, stringResource(zoneLabelRes(zone))),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = zoneColor(zone, dark),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.settings_zone_range, zones.lowerBound(zone), zones.upperBound(zone)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun CaloriesSection(settings: DeviceSettings, onWeight: (Int?) -> Unit, onMale: (Boolean?) -> Unit) {
    Text(stringResource(R.string.settings_calories), style = MaterialTheme.typography.titleMedium)
    var weightText by rememberSaveable { mutableStateOf(settings.weightKg?.toString().orEmpty()) }
    OutlinedTextField(
        value = weightText,
        onValueChange = { text ->
            weightText = text.filter(Char::isDigit).take(3)
            onWeight(weightText.toIntOrNull())
        },
        label = { Text(stringResource(R.string.settings_weight)) },
        suffix = { Text("kg") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(160.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.settings_sex), style = MaterialTheme.typography.bodyMedium)
        FilterChip(selected = settings.male == true, onClick = { onMale(true) }, label = { Text(stringResource(R.string.settings_male)) })
        FilterChip(selected = settings.male == false, onClick = { onMale(false) }, label = { Text(stringResource(R.string.settings_female)) })
    }
    Text(
        if (settings.calorieEstimator != null) {
            stringResource(R.string.settings_calories_on)
        } else {
            stringResource(R.string.settings_calories_off)
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Estado de Health Connect que necesita la pantalla de ajustes. */
data class HealthConnectUi(
    val status: HealthConnectStatus,
    val enabled: Boolean,
    val pending: Int?,
    val busy: Boolean,
    val permissions: Set<String>,
    val result: HealthConnectResult? = null,
)

@Composable
private fun HealthConnectSection(
    state: HealthConnectUi,
    onToggle: (Boolean) -> Unit,
    onSend: () -> Unit,
    onRefresh: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefresh() }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        onRefresh()
    }
    Text(stringResource(R.string.hc_title), style = MaterialTheme.typography.titleMedium)
    when (state.status) {
        HealthConnectStatus.UNAVAILABLE -> Text(stringResource(R.string.hc_unavailable), style = MaterialTheme.typography.bodyMedium)
        HealthConnectStatus.UPDATE_REQUIRED -> Text(stringResource(R.string.hc_update), style = MaterialTheme.typography.bodyMedium)
        HealthConnectStatus.NOT_GRANTED -> {
            Text(stringResource(R.string.hc_not_granted), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { launcher.launch(state.permissions) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.hc_grant))
            }
        }
        HealthConnectStatus.GRANTED -> {
            SwitchRow(
                title = stringResource(R.string.hc_auto),
                description = stringResource(R.string.hc_auto_help),
                checked = state.enabled,
                onChange = onToggle,
            )
            val pending = state.pending
            when {
                state.busy -> Text(stringResource(R.string.hc_sending), style = MaterialTheme.typography.bodyMedium)
                pending != null && pending > 0 -> OutlinedButton(
                    onClick = onSend,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.hc_send_pending, pending)) }
                pending == 0 -> Text(stringResource(R.string.hc_all_sent), style = MaterialTheme.typography.bodySmall)
            }
            // Resultado del último envío manual: sin él, un fallo pasaba desapercibido.
            state.result?.takeIf { !state.busy }?.let { result ->
                Text(
                    stringResource(R.string.hc_send_result, result.sent, result.failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.failed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                result.error?.let {
                    Text(
                        stringResource(R.string.hc_send_error, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncSection(
    state: SyncState,
    debug: Boolean,
    onFile: (Uri) -> Unit,
    onSyncNow: () -> Unit,
    onStop: () -> Unit,
    onCheck: () -> Unit,
) {
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let(onFile)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onFile) }
    Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.titleMedium)
    val fileName = state.fileName
    if (fileName == null) {
        Text(stringResource(R.string.sync_help), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { create.launch(SYNC_FILE_NAME) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.sync_create))
        }
        OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.sync_open))
        }
        return
    }
    Text(stringResource(R.string.sync_file, fileName), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    val last = state.lastSyncAtMs
    Text(
        when {
            state.running -> stringResource(R.string.sync_running)
            last == null -> stringResource(R.string.sync_never)
            else -> stringResource(
                R.string.sync_last,
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last)),
            ) + " · " + stringResource(R.string.sync_result, state.received, state.sent, state.fileSessions)
        },
        style = MaterialTheme.typography.bodySmall,
    )
    state.error?.let {
        Text(stringResource(R.string.sync_error, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onSyncNow, enabled = !state.running, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.sync_now))
        }
        OutlinedButton(onClick = onStop, enabled = !state.running, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.sync_stop))
        }
    }
    // Depuración: compara la base local con el fichero sin escribir en ninguno.
    if (debug) {
        OutlinedButton(
            onClick = onCheck,
            enabled = !state.running && !state.checking,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(if (state.checking) R.string.sync_checking else R.string.sync_check)) }
        state.report?.let { report ->
            SelectionContainer {
                Text(report, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

private const val SYNC_FILE_NAME = "ftmslab.db"

@Composable
private fun OptionsSection(
    settings: DeviceSettings,
    onDebug: (Boolean) -> Unit,
    onDemo: (Boolean) -> Unit,
    onCreateDemoSession: () -> Unit,
) {
    SwitchRow(
        title = stringResource(R.string.settings_debug),
        description = stringResource(R.string.settings_debug_help),
        checked = settings.debug,
        onChange = onDebug,
    )
    if (settings.debug) {
        SwitchRow(
            title = stringResource(R.string.settings_demo),
            description = stringResource(R.string.settings_demo_help),
            checked = settings.demo,
            onChange = onDemo,
        )
        OutlinedButton(onClick = onCreateDemoSession, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.settings_demo_create))
        }
    }
}

/** Toda la fila conmuta el interruptor, no solo el propio control. */
@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun PrivacySection(versionName: String) {
    Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.privacy_local),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        stringResource(R.string.privacy_bluetooth),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        stringResource(R.string.privacy_storage),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(stringResource(R.string.privacy_health_connect), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.privacy_sync), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.settings_version, versionName), style = MaterialTheme.typography.bodySmall)
}
