package uz.pult.koprik.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import uz.pult.koprik.BuildConfig
import uz.pult.koprik.R
import uz.pult.koprik.bt.BridgeService
import uz.pult.koprik.control.ControlBridge
import uz.pult.koprik.notif.NotifStore
import uz.pult.koprik.data.LogEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun btPermissions(): Array<String> {
    val list = ArrayList<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        list.add(Manifest.permission.BLUETOOTH_CONNECT)
        list.add(Manifest.permission.BLUETOOTH_ADVERTISE)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        list.add(Manifest.permission.POST_NOTIFICATIONS)
    }
    return list.toTypedArray()
}

private val SMS_PERMISSIONS = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS)

private val PROBE_PERMISSIONS = arrayOf(
    Manifest.permission.CAMERA,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.ACCESS_FINE_LOCATION,
)

/** Taxminiy joylashuv ham yetarli. */
private val PROBE_REQUIRED = arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun hasAll(context: Context, perms: Array<String>): Boolean =
    perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val check by vm.checkState.collectAsStateWithLifecycle()
    val btOn by BridgeService.isRunning.collectAsStateWithLifecycle()
    val control by ControlBridge.connected.collectAsStateWithLifecycle()
    val notifOn by NotifStore.connected.collectAsStateWithLifecycle()
    val msgNoTermux = stringResource(R.string.msg_no_termux)

    var url by rememberSaveable { mutableStateOf(settings.serverUrl) }
    var pin by rememberSaveable { mutableStateOf(settings.pin) }
    var phones by rememberSaveable { mutableStateOf(settings.allowedPhones) }
    var taxi by rememberSaveable { mutableStateOf(settings.taxiPlaces) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val btPerms = remember { btPermissions() }
    val msgDenied = stringResource(R.string.msg_permission_denied)
    val msgSaved = stringResource(R.string.msg_saved)
    val msgNoBt = stringResource(R.string.msg_no_bluetooth)
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) {
            BridgeService.start(context)
        } else {
            scope.launch { snackbar.showSnackbar(msgDenied) }
        }
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) {
            vm.setSms(true)
        } else {
            scope.launch { snackbar.showSnackbar(msgDenied) }
        }
    }
    var probeOk by remember { mutableStateOf(hasAll(context, PROBE_REQUIRED)) }
    val probeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        probeOk = hasAll(context, PROBE_REQUIRED)
        if (!probeOk) scope.launch { snackbar.showSnackbar(msgDenied) }
    }
    val discoverLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    val onBtToggle: (Boolean) -> Unit = { on ->
        if (!on) {
            BridgeService.stop(context)
        } else if (hasAll(context, btPerms)) {
            BridgeService.start(context)
        } else {
            btLauncher.launch(btPerms)
        }
    }
    val onSmsToggle: (Boolean) -> Unit = { on ->
        if (!on) {
            vm.setSms(false)
        } else if (hasAll(context, SMS_PERMISSIONS)) {
            vm.setSms(true)
        } else {
            smsLauncher.launch(SMS_PERMISSIONS)
        }
    }
    val onDiscoverable: () -> Unit = {
        if (!hasAll(context, btPerms)) {
            btLauncher.launch(btPerms)
        } else {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            try {
                discoverLauncher.launch(intent)
            } catch (e: ActivityNotFoundException) {
                scope.launch { snackbar.showSnackbar(msgNoBt) }
            } catch (e: SecurityException) {
                scope.launch { snackbar.showSnackbar(msgDenied) }
            }
        }
    }

    val openSettings: (Intent) -> Unit = { intent ->
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(msgDenied) }
        }
    }

    val openTermux: () -> Unit = {
        val i = context.packageManager.getLaunchIntentForPackage(BridgeService.TERMUX)
        if (i == null) {
            scope.launch { snackbar.showSnackbar(msgNoTermux) }
        } else {
            openSettings(i)
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "server") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_server_title), style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            label = { Text(stringResource(R.string.field_url)) },
                            supportingText = { Text(stringResource(R.string.field_url_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it },
                            label = { Text(stringResource(R.string.field_pin)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = phones,
                            onValueChange = { phones = it },
                            label = { Text(stringResource(R.string.field_phones)) },
                            supportingText = { Text(stringResource(R.string.field_phones_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = {
                                vm.save(url, pin, phones)
                                scope.launch { snackbar.showSnackbar(msgSaved) }
                            }) { Text(stringResource(R.string.btn_save)) }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { vm.checkServer() },
                                enabled = check != CheckState.Running,
                            ) { Text(stringResource(R.string.btn_check)) }
                        }
                        when (val c = check) {
                            CheckState.Idle -> Unit
                            CheckState.Running -> Text(stringResource(R.string.check_running))
                            is CheckState.Ok -> Text(
                                if (c.commands >= 0) {
                                    stringResource(R.string.check_ok_cmds, c.info, c.commands)
                                } else {
                                    stringResource(R.string.check_ok, c.info)
                                },
                                color = MaterialTheme.colorScheme.primary,
                            )
                            is CheckState.Failed -> Text(
                                stringResource(R.string.check_failed, c.text),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            item(key = "bt") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_bt_title), style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.bt_switch), Modifier.weight(1f))
                            Switch(checked = btOn, onCheckedChange = onBtToggle)
                        }
                        Text(stringResource(R.string.bt_hint), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = onDiscoverable) { Text(stringResource(R.string.btn_discoverable)) }
                    }
                }
            }
            item(key = "auto") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_auto_title), style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.auto_start_switch), Modifier.weight(1f))
                            Switch(checked = settings.autoStart, onCheckedChange = { vm.setAutoStart(it) })
                        }
                        if (BuildConfig.CONTROL_ENABLED) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.auto_termux_switch), Modifier.weight(1f))
                                Switch(checked = settings.autoTermux, onCheckedChange = { vm.setAutoTermux(it) })
                            }
                        }
                        Text(stringResource(R.string.auto_hint), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = openTermux) { Text(stringResource(R.string.btn_open_termux)) }
                    }
                }
            }
            if (BuildConfig.CONTROL_ENABLED) item(key = "notif") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_notif_title), style = MaterialTheme.typography.titleMedium)
                        if (notifOn) {
                            Text(stringResource(R.string.notif_on), color = MaterialTheme.colorScheme.primary)
                        } else {
                            Text(stringResource(R.string.notif_off), color = MaterialTheme.colorScheme.error)
                        }
                        Text(stringResource(R.string.notif_hint), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = {
                            openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }) { Text(stringResource(R.string.btn_open_notif_access)) }
                    }
                }
            }
            if (BuildConfig.CONTROL_ENABLED) item(key = "control") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_control_title), style = MaterialTheme.typography.titleMedium)
                        if (control != null) {
                            Text(stringResource(R.string.control_on), color = MaterialTheme.colorScheme.primary)
                        } else {
                            Text(stringResource(R.string.control_off), color = MaterialTheme.colorScheme.error)
                        }
                        Text(stringResource(R.string.control_hint), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                            Text(stringResource(R.string.btn_open_accessibility))
                        }
                        OutlinedButton(onClick = {
                            openSettings(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                            )
                        }) { Text(stringResource(R.string.btn_open_app_info)) }
                    }
                }
            }
            if (BuildConfig.CONTROL_ENABLED) item(key = "probe") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_probe_title), style = MaterialTheme.typography.titleMedium)
                        if (probeOk) {
                            Text(stringResource(R.string.probe_on), color = MaterialTheme.colorScheme.primary)
                        } else {
                            Text(stringResource(R.string.probe_off), color = MaterialTheme.colorScheme.error)
                        }
                        Text(stringResource(R.string.probe_hint), style = MaterialTheme.typography.bodySmall)
                        if (!probeOk) {
                            Button(onClick = { probeLauncher.launch(PROBE_PERMISSIONS) }) {
                                Text(stringResource(R.string.btn_probe_grant))
                            }
                        }
                    }
                }
            }
            if (BuildConfig.CONTROL_ENABLED) item(key = "taxi") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_taxi_title), style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = taxi,
                            onValueChange = { taxi = it },
                            label = { Text(stringResource(R.string.field_taxi)) },
                            supportingText = { Text(stringResource(R.string.field_taxi_hint)) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(onClick = {
                            vm.saveTaxi(taxi)
                            scope.launch { snackbar.showSnackbar(msgSaved) }
                        }) { Text(stringResource(R.string.btn_save)) }
                    }
                }
            }
            if (BuildConfig.SMS_ENABLED) item(key = "sms") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.card_sms_title), style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.sms_switch), Modifier.weight(1f))
                            Switch(checked = settings.smsEnabled, onCheckedChange = onSmsToggle)
                        }
                        Text(stringResource(R.string.sms_counter, settings.lastCounter))
                        Text(stringResource(R.string.sms_hint), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { vm.resetCounter() }) { Text(stringResource(R.string.btn_reset_counter)) }
                    }
                }
            }
            item(key = "logHeader") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.log_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.clearLog() }) { Text(stringResource(R.string.btn_clear)) }
                }
            }
            if (log.isEmpty()) {
                item(key = "logEmpty") { Text(stringResource(R.string.log_empty)) }
            }
            items(log, key = { it.id }) { e -> LogRow(e, timeFormat) }
        }
    }
}

@Composable
private fun LogRow(e: LogEntry, format: SimpleDateFormat) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            format.format(Date(e.time)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Spacer(Modifier.width(8.dp))
        Text(e.text, style = MaterialTheme.typography.bodySmall)
    }
}
