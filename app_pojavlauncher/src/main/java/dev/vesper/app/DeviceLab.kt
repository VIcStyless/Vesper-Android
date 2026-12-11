package dev.vesper.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.view.WindowManager
import net.kdt.pojavlaunch.Tools
import java.io.File

/**
 * What Vesper can honestly read about the device (no special permissions), and Minecraft
 * recommendations derived from it. Values Android doesn't expose are left null, never guessed.
 */
object DeviceLab {
    data class Report(
        val model: String,
        val android: String,
        val abi: String,
        val cores: Int,
        val totalRamMb: Int,
        val availRamMb: Int,
        val lowMemory: Boolean,
        val storageFreeMb: Long?,
        val storageTotalMb: Long?,
        val batteryPercent: Int?,
        val charging: Boolean?,
        val batteryTempC: Float?,
        val thermal: String?,
        val powerSave: Boolean,
        val screen: String,
        val refreshHz: Int?,
    )

    data class Advice(val title: String, val body: String, val warning: Boolean)

    fun read(ctx: Context): Report {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val gameDir = runCatching { File(Tools.DIR_GAME_HOME) }.getOrNull()
        val stat = runCatching { StatFs((gameDir?.takeIf { it.exists() } ?: ctx.filesDir).absolutePath) }.getOrNull()
        val battery = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = if (Build.VERSION.SDK_INT >= 29) when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
            else -> null
        } else null
        val metrics = ctx.resources.displayMetrics
        @Suppress("DEPRECATION")
        val display = (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        return Report(
            model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            cores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = (mem.totalMem / 1048576).toInt(),
            availRamMb = (mem.availMem / 1048576).toInt(),
            lowMemory = mem.lowMemory,
            storageFreeMb = stat?.availableBytes?.div(1048576),
            storageTotalMb = stat?.totalBytes?.div(1048576),
            batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            charging = if (status >= 0) status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL else null,
            batteryTempC = if (temp != Int.MIN_VALUE) temp / 10f else null,
            thermal = thermal,
            powerSave = pm.isPowerSaveMode,
            screen = "${metrics.widthPixels} × ${metrics.heightPixels} px · ${metrics.densityDpi} dpi",
            refreshHz = display?.refreshRate?.toInt(),
        )
    }

    /** Memory to give Minecraft: about half the RAM, leaving room for Android, capped at 6 GB. */
    fun recommendedRamMb(r: Report): Int {
        val half = r.totalRamMb / 2
        return (half / 256 * 256).coerceIn(1024, 6144).coerceAtMost((r.totalRamMb * 0.7).toInt() / 256 * 256)
    }

    fun advice(r: Report, currentRamMb: Int): List<Advice> = buildList {
        val rec = recommendedRamMb(r)
        add(Advice("Memory: $rec MB recommended", "This device has ${r.totalRamMb} MB of RAM; Minecraft is set to $currentRamMb MB. " +
            if (currentRamMb > r.totalRamMb * 0.7) "That leaves too little for Android, which may close the game." else if (currentRamMb < 1024) "Modern versions need at least 1.5–2 GB." else "That's a reasonable setting.",
            currentRamMb > r.totalRamMb * 0.7 || currentRamMb < 1024))
        if (r.totalRamMb < 3072) add(Advice("Low-RAM device", "Prefer older versions (1.12 and earlier) or lightweight mods such as Sodium-style performance mods where the engine supports them. Avoid large modpacks.", true))
        if (!r.abi.contains("64")) add(Advice("32-bit device", "Newer Minecraft versions need a 64-bit Java runtime; on a 32-bit system stick to older versions.", true))
        r.storageFreeMb?.let { if (it < 3072) add(Advice("Storage almost full", "Only ${it} MB free where games are stored. A modern version with assets takes 1–2 GB; modpacks more.", true)) }
        if (r.thermal != null && r.thermal !in setOf("Normal", "Light")) add(Advice("Device is hot (${r.thermal})", "Android may slow the processor. Let it cool down, lower render distance, or play while not charging.", true))
        if (r.powerSave) add(Advice("Battery saver is on", "Battery saver limits performance. Turn it off in Android's settings for smoother gameplay (Vesper can't change it for you).", true))
        if (r.batteryPercent != null && r.batteryPercent < 20 && r.charging == false) add(Advice("Battery low (${r.batteryPercent}%)", "Minecraft uses a lot of power; plug in for long sessions.", true))
        if ((r.refreshHz ?: 60) > 60) add(Advice("${r.refreshHz} Hz screen", "High refresh rates use more power. Capping Minecraft's frame rate in its video settings saves battery and heat.", false))
    }
}
