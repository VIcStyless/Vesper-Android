package dev.vesper.app

import android.content.Context
import android.content.Intent
import net.kdt.pojavlaunch.LauncherActivity
import net.kdt.pojavlaunch.PojavProfile
import net.kdt.pojavlaunch.Tools
import net.kdt.pojavlaunch.prefs.LauncherPreferences
import net.kdt.pojavlaunch.value.MinecraftAccount
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile
import java.io.File

/**
 * Vesper's bridge to the game engine (Amethyst). The new UI reads and writes the engine's own
 * data (launcher_profiles.json, account files, preferences), so everything stays compatible
 * with it, and hands launching, sign-in and advanced settings to the engine's tested screens.
 */
object Engine {
    enum class Loader(val label: String) { VANILLA("Vanilla"), FABRIC("Fabric"), QUILT("Quilt"), FORGE("Forge"), NEOFORGE("NeoForge") }

    data class Instance(
        val key: String,
        val name: String,
        val versionId: String,
        val minecraft: String,
        val loader: Loader,
        val gameDir: File,
        val lastUsed: String?,
    ) {
        val modsDir get() = File(gameDir, "mods")
    }

    data class Account(val file: String, val username: String, val microsoft: Boolean, val demo: Boolean, val local: Boolean)

    /** What a version id says about its loader and Minecraft version (e.g. "fabric-loader-0.16.10-1.21.1"). */
    fun describe(versionId: String): Pair<Loader, String> {
        val id = versionId.lowercase()
        return when {
            id.startsWith("fabric-loader-") -> Loader.FABRIC to versionId.substringAfterLast('-')
            id.startsWith("quilt-loader-") -> Loader.QUILT to versionId.substringAfterLast('-')
            id.contains("neoforge") -> Loader.NEOFORGE to versionId.substringBefore("-neoforge").ifEmpty { versionId }
            id.contains("forge") -> Loader.FORGE to versionId.substringBefore("-forge")
            else -> Loader.VANILLA to versionId
        }
    }

    fun instances(): List<Instance> {
        LauncherProfiles.load()
        return LauncherProfiles.mainProfileJson.profiles.map { (key, p) ->
            val version = resolveVersion(p.lastVersionId)
            val (loader, mc) = describe(version)
            Instance(key, p.name?.takeIf { it.isNotBlank() } ?: mc, version, mc, loader, Tools.getGameDirPath(p), p.lastUsed)
        }.sortedByDescending { it.lastUsed ?: "" }
    }

    private fun resolveVersion(id: String?): String = when (id) {
        null, MinecraftProfile.LATEST_RELEASE -> "latest release"
        MinecraftProfile.LATEST_SNAPSHOT -> "latest snapshot"
        else -> id
    }

    fun currentKey(): String = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "") ?: ""

    fun current(): Instance? = instances().let { list -> list.firstOrNull { it.key == currentKey() } ?: list.firstOrNull() }

    fun select(key: String) {
        LauncherPreferences.DEFAULT_PREF.edit().putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, key).apply()
    }

    /** A new instance with its own game folder, so its mods, worlds and settings never mix with others. */
    fun create(name: String, versionId: String): String {
        LauncherProfiles.load()
        val profile = MinecraftProfile.createTemplate()
        profile.name = name
        profile.lastVersionId = versionId
        profile.gameDir = Tools.LAUNCHERPROFILES_RTPREFIX + "instances/" + safeFolder(name)
        val key = LauncherProfiles.getFreeProfileKey()
        LauncherProfiles.mainProfileJson.profiles[key] = profile
        LauncherProfiles.write()
        select(key)
        return key
    }

    fun rename(key: String, name: String) {
        LauncherProfiles.load()
        LauncherProfiles.mainProfileJson.profiles[key]?.let { it.name = name; LauncherProfiles.write() }
    }

    /** Removes the instance from the list; its game folder is kept unless [deleteFiles]. */
    fun delete(key: String, deleteFiles: Boolean) {
        LauncherProfiles.load()
        val p = LauncherProfiles.mainProfileJson.profiles.remove(key) ?: return
        if (deleteFiles && p.gameDir != null) {
            val dir = Tools.getGameDirPath(p)
            // Only ever delete a folder of its own under instances/, never the shared default folder.
            if (dir.canonicalPath.startsWith(File(Tools.DIR_GAME_HOME, "instances").canonicalPath + File.separator)) dir.deleteRecursively()
        }
        if (LauncherProfiles.mainProfileJson.profiles.isEmpty()) LauncherProfiles.load() // recreates a default instance
        LauncherProfiles.write()
        if (currentKey() == key) instances().firstOrNull()?.let { select(it.key) }
    }

    private fun safeFolder(name: String): String {
        val base = name.trim().replace(Regex("[^A-Za-z0-9._ -]"), "_").replace(' ', '-').trim('.', '-').ifEmpty { "instance" }.take(40)
        var candidate = base
        var n = 2
        while (File(Tools.DIR_GAME_HOME, "instances/$candidate").exists()) candidate = "$base-${n++}"
        return candidate
    }

    // ------------------------------------------------------------------ accounts

    fun accounts(): List<Account> {
        val dir = File(Tools.DIR_ACCOUNT_NEW)
        return (dir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray()).mapNotNull { f ->
            val name = f.name.removeSuffix(".json")
            val acc = runCatching { MinecraftAccount.load(name) }.getOrNull() ?: return@mapNotNull null
            Account(name, acc.username.removePrefix("Demo."), acc.isMicrosoft, acc.isDemo, acc.isLocal)
        }.sortedBy { it.username.lowercase() }
    }

    fun currentAccount(ctx: Context): String? = PojavProfile.getCurrentProfileName(ctx)?.takeIf { it.isNotEmpty() }

    fun selectAccount(ctx: Context, file: String) = PojavProfile.setCurrentProfile(ctx, file)

    fun removeAccount(ctx: Context, file: String) {
        val f = File(Tools.DIR_ACCOUNT_NEW, "$file.json")
        if (f.canonicalFile.parentFile == File(Tools.DIR_ACCOUNT_NEW).canonicalFile) f.delete()
        if (currentAccount(ctx) == file) PojavProfile.setCurrentProfile(ctx, accounts().firstOrNull()?.file)
    }

    // ------------------------------------------------------------------ memory

    fun totalRamMb(ctx: Context): Int = Tools.getTotalDeviceMemory(ctx)

    fun ramMb(): Int = LauncherPreferences.PREF_RAM_ALLOCATION

    fun setRamMb(mb: Int) {
        LauncherPreferences.PREF_RAM_ALLOCATION = mb
        LauncherPreferences.DEFAULT_PREF.edit().putInt("allocation", mb).apply()
    }

    // ------------------------------------------------------------------ hand-offs to the engine

    const val EXTRA_ACTION = "dev.vesper.action"
    const val ACTION_PLAY = "play"
    const val ACTION_ADD_ACCOUNT = "add-account"
    const val ACTION_SETTINGS = "settings"
    const val ACTION_CONTROLS = "controls"

    fun open(ctx: Context, action: String) {
        ctx.startActivity(Intent(ctx, LauncherActivity::class.java).putExtra(EXTRA_ACTION, action))
    }
}
