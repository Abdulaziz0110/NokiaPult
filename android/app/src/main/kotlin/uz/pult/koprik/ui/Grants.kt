package uz.pult.koprik.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import uz.pult.koprik.BuildConfig
import uz.pult.koprik.bt.BridgeService
import uz.pult.koprik.control.ControlBridge
import uz.pult.koprik.notif.NotifStore

/** Oynani ochadi; ochib bo'lmasa false. */
fun open(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}

/** Telefonda yoqiladigan ruxsatlar. */
enum class Grant(val full: Boolean = false) {
    BLUETOOTH, NOTIFY, BATTERY, AUTOSTART, SCREEN(true), MESSAGES(true), PROBE(true), POPUP(true);

    companion object {
        /** Shu telefonda ma'nosi borlari. */
        fun here(): List<Grant> = entries.filter {
            (!it.full || BuildConfig.FULL) && when (it) {
                BLUETOOTH -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                NOTIFY -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                AUTOSTART, POPUP -> Grants.miui
                else -> true
            }
        }
    }
}

object Grants {
    val miui: Boolean = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    val bluetooth: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
    } else {
        emptyArray()
    }
    val probe = arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    val sms = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS)

    fun has(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** true - berilgan, false - berilmagan, null - telefon buni aytmaydi (Xiaomi ning o'z sozlamalari). */
    fun state(context: Context, g: Grant): Boolean? = when (g) {
        Grant.BLUETOOTH -> BridgeService.allowed(context)
        Grant.NOTIFY -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        Grant.BATTERY -> context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        Grant.SCREEN -> ControlBridge.control != null || listed(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        Grant.MESSAGES -> NotifStore.connected.value || listed(context, "enabled_notification_listeners")
        Grant.PROBE -> has(context, Manifest.permission.CAMERA) && has(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        Grant.AUTOSTART, Grant.POPUP -> null
    }

    private fun listed(context: Context, setting: String): Boolean =
        Settings.Secure.getString(context.contentResolver, setting).orEmpty().split(':').any { it.startsWith(context.packageName + "/") }

    fun missing(context: Context): Int = Grant.here().count { state(context, it) == false }

    private fun page(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    /** Ruxsat beriladigan tizim oynasi (so'rab olinadiganlari bundan mustasno). */
    @SuppressLint("BatteryLife") // Nokia kutib turadigan xizmat uxlatib qo'yilsa, ilovaning ma'nosi qolmaydi
    fun settings(context: Context, g: Grant) {
        val intents = when (g) {
            Grant.BATTERY -> listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null)),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
            Grant.SCREEN -> listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Grant.MESSAGES -> listOf(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            Grant.NOTIFY -> listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            Grant.AUTOSTART -> listOf(
                Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
            )
            Grant.POPUP -> listOf(
                Intent("miui.intent.action.APP_PERM_EDITOR")
                    .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                    .putExtra("extra_pkgname", context.packageName)
            )
            else -> emptyList()
        }
        if (intents.none { open(context, it) }) open(context, page(context))
    }

    fun appPage(context: Context) = open(context, page(context))
}

/** Telefonning o'z Bluetooth ma'lumotlari. */
object Radio {
    private fun adapter(context: Context): BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    /** Nokia shu nomni ko'radi. */
    @SuppressLint("MissingPermission")
    fun name(context: Context): String = try {
        if (BridgeService.allowed(context)) adapter(context)?.name else null
    } catch (e: SecurityException) {
        null
    } ?: Build.MODEL

    fun on(context: Context): Boolean = adapter(context)?.isEnabled == true

    /** Shu telefon bilan bog'langan (juftlangan) Nokia lar. */
    @SuppressLint("MissingPermission")
    fun paired(context: Context): List<String> = try {
        if (!BridgeService.allowed(context)) emptyList() else adapter(context)?.bondedDevices.orEmpty()
            .filter { it.name.orEmpty().contains("nokia", true) || it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.PHONE }
            .mapNotNull { it.name ?: it.address }
    } catch (e: SecurityException) {
        emptyList()
    }

    fun visible(seconds: Int): Intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, seconds)
    fun enable(): Intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
}

fun batteryPercent(context: Context): Int =
    context.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
