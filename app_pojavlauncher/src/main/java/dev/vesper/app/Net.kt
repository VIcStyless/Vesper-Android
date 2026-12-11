package dev.vesper.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kdt.pojavlaunch.Tools
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/** Small HTTP client for Mojang's manifest, Fabric/Quilt meta and Modrinth. */
object Net {
    private const val UA = "VesperAndroid (github.com/VIcStyless/Vesper-Android)"

    suspend fun text(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", UA)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} from ${URL(url).host}")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    suspend fun obj(url: String) = JSONObject(text(url))
    suspend fun arr(url: String) = JSONArray(text(url))

    /** Downloads to [dest] through a temporary file, checking the SHA-1 when one is given. */
    suspend fun download(url: String, dest: File, sha1: String?, onProgress: (Float) -> Unit = {}) = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, dest.name + ".part")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 60000
        c.setRequestProperty("User-Agent", UA)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} downloading ${dest.name}")
            val total = c.contentLengthLong.takeIf { it > 0 }
            val md = MessageDigest.getInstance("SHA-1")
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        if (total != null) onProgress(done.toFloat() / total)
                    }
                }
            }
            val got = md.digest().joinToString("") { "%02x".format(it) }
            if (sha1 != null && !sha1.equals(got, ignoreCase = true)) {
                tmp.delete()
                throw IOException("${dest.name} failed its integrity check")
            }
            if (!tmp.renameTo(dest)) throw IOException("couldn't save ${dest.name}")
        } finally {
            c.disconnect()
            if (tmp.exists() && !dest.exists()) tmp.delete()
        }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

/** Minecraft versions from Mojang's official manifest. */
object Versions {
    data class Version(val id: String, val type: String)

    suspend fun list(): List<Version> {
        val json = Net.obj("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json").getJSONArray("versions")
        return (0 until json.length()).map { json.getJSONObject(it).let { v -> Version(v.getString("id"), v.getString("type")) } }
    }

    /**
     * Installs Fabric or Quilt for [minecraft] by writing the loader's version file next to the
     * game's versions; the engine downloads everything it inherits on first launch.
     * Returns the version id to put in the instance.
     */
    suspend fun installLoader(loader: Engine.Loader, minecraft: String): String {
        val meta = when (loader) {
            Engine.Loader.FABRIC -> "https://meta.fabricmc.net/v2"
            Engine.Loader.QUILT -> "https://meta.quiltmc.org/v3"
            else -> return minecraft
        }
        val loaders = Net.arr("$meta/versions/loader/${Net.enc(minecraft)}")
        if (loaders.length() == 0) throw IOException("${loader.label} isn't available for Minecraft $minecraft")
        // Prefer the newest stable loader (Quilt's list has no "stable" flag: skip betas by name).
        val pick = (0 until loaders.length()).map { loaders.getJSONObject(it).getJSONObject("loader") }
            .firstOrNull { it.optBoolean("stable", !it.getString("version").contains("beta")) } ?: loaders.getJSONObject(0).getJSONObject("loader")
        val profile = Net.obj("$meta/versions/loader/${Net.enc(minecraft)}/${Net.enc(pick.getString("version"))}/profile/json")
        val id = profile.getString("id")
        val dir = File(Tools.DIR_HOME_VERSION, id)
        dir.mkdirs()
        File(dir, "$id.json").writeText(profile.toString())
        return id
    }
}
