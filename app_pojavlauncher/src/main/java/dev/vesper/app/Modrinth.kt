package dev.vesper.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException

/** Modrinth search and installs, filtered to what fits an instance (Minecraft version + loader). */
object Modrinth {
    private const val API = "https://api.modrinth.com/v2"

    data class Project(
        val id: String, val slug: String, val title: String, val description: String, val author: String,
        val iconUrl: String?, val downloads: Long, val categories: List<String>,
    )

    data class InstalledMod(val file: File, val enabled: Boolean) {
        val displayName get() = file.name.removeSuffix(".disabled").removeSuffix(".jar")
    }

    private fun loaderFacet(loader: Engine.Loader): String? = when (loader) {
        Engine.Loader.FABRIC -> "fabric"
        Engine.Loader.QUILT -> "quilt"
        Engine.Loader.FORGE -> "forge"
        Engine.Loader.NEOFORGE -> "neoforge"
        Engine.Loader.VANILLA -> null
    }

    /** Loaders whose mods can run on [loader] (Quilt also runs most Fabric mods). */
    private fun compatibleLoaders(loader: Engine.Loader): List<String> = when (loader) {
        Engine.Loader.QUILT -> listOf("quilt", "fabric")
        else -> listOfNotNull(loaderFacet(loader))
    }

    suspend fun search(query: String, instance: Engine.Instance, sort: String = "relevance"): List<Project> {
        val facets = JSONArray().apply {
            put(JSONArray().put("project_type:mod"))
            put(JSONArray().put("versions:${instance.minecraft}"))
            val loaders = compatibleLoaders(instance.loader)
            if (loaders.isNotEmpty()) put(JSONArray().apply { loaders.forEach { put("categories:$it") } })
        }
        val url = "$API/search?limit=40&index=${Net.enc(sort)}&query=${Net.enc(query)}&facets=${Net.enc(facets.toString())}"
        val hits = Net.obj(url).getJSONArray("hits")
        return (0 until hits.length()).map { i ->
            val h = hits.getJSONObject(i)
            Project(
                h.getString("project_id"), h.getString("slug"), h.getString("title"), h.optString("description"), h.optString("author"),
                h.optString("icon_url").takeIf { it.isNotBlank() }, h.optLong("downloads"),
                h.optJSONArray("display_categories")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            )
        }
    }

    private data class FileRef(val url: String, val name: String, val sha1: String?, val projectId: String, val requires: List<String>)

    /** The newest version of a project that fits the instance. */
    private suspend fun bestFile(projectId: String, instance: Engine.Instance): FileRef? {
        val loaders = JSONArray().apply { compatibleLoaders(instance.loader).forEach { put(it) } }
        val url = "$API/project/${Net.enc(projectId)}/version?game_versions=${Net.enc(JSONArray().put(instance.minecraft).toString())}" +
            if (loaders.length() > 0) "&loaders=${Net.enc(loaders.toString())}" else ""
        val versions = Net.arr(url)
        if (versions.length() == 0) return null
        val v = versions.getJSONObject(0)
        val files = v.getJSONArray("files")
        val file = (0 until files.length()).map { files.getJSONObject(it) }.let { list -> list.firstOrNull { it.optBoolean("primary") } ?: list.first() }
        val deps = v.optJSONArray("dependencies") ?: JSONArray()
        val requires = (0 until deps.length()).map { deps.getJSONObject(it) }
            .filter { it.optString("dependency_type") == "required" && it.optString("project_id").isNotBlank() }
            .map { it.getString("project_id") }
        return FileRef(file.getString("url"), file.getString("filename"), file.optJSONObject("hashes")?.optString("sha1"), v.getString("project_id"), requires)
    }

    /**
     * Installs a mod and its required dependencies into the instance's mods folder.
     * Returns the names of the files added. Files already present are left alone.
     */
    suspend fun install(projectId: String, instance: Engine.Instance, onStatus: (String) -> Unit): List<String> {
        val added = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        val queue = ArrayDeque(listOf(projectId))
        val installed = installedNames(instance)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (!seen.add(id)) continue
            val ref = bestFile(id, instance)
                ?: if (id == projectId) throw IOException("No version of this mod fits Minecraft ${instance.minecraft} with ${instance.loader.label}") else continue
            queue.addAll(ref.requires)
            if (ref.name in installed || ref.name + ".disabled" in installed) continue
            onStatus("Downloading ${ref.name}")
            Net.download(ref.url, File(instance.modsDir, safeName(ref.name)), ref.sha1)
            added += ref.name
        }
        return added
    }

    private fun safeName(name: String): String {
        val n = File(name).name
        if (n.isBlank() || n.startsWith(".") || !n.endsWith(".jar")) throw IOException("unexpected file name $name")
        return n
    }

    private fun installedNames(instance: Engine.Instance) = instance.modsDir.list()?.toSet() ?: emptySet()

    suspend fun installed(instance: Engine.Instance): List<InstalledMod> = withContext(Dispatchers.IO) {
        (instance.modsDir.listFiles() ?: emptyArray())
            .filter { it.isFile && (it.name.endsWith(".jar") || it.name.endsWith(".jar.disabled")) }
            .map { InstalledMod(it, it.name.endsWith(".jar")) }
            .sortedBy { it.displayName.lowercase() }
    }

    /** Enables or disables a mod by renaming it, the way most launchers do. */
    fun setEnabled(mod: InstalledMod, enabled: Boolean): Boolean {
        val target = if (enabled) File(mod.file.parentFile, mod.file.name.removeSuffix(".disabled")) else File(mod.file.parentFile, mod.file.name + ".disabled")
        return mod.file.renameTo(target)
    }

    fun projectUrl(p: Project) = "https://modrinth.com/mod/${p.slug}"
}
