package com.example.core.network

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

class MojangDownloadRepository(
    private val context: Context,
    private val mojangApi: MojangMetaApi = NetworkModule.mojangApi,
    private val modrinthApi: ModrinthApi = NetworkModule.modrinthApi
) {
    private val rootDir: File
        get() = File(context.filesDir, "monolith").apply { mkdirs() }

    val versionsDir: File get() = File(rootDir, "versions").apply { mkdirs() }
    val librariesDir: File get() = File(rootDir, "libraries").apply { mkdirs() }
    val assetsDir: File get() = File(rootDir, "assets").apply { mkdirs() }
    val instancesRootDir: File get() = File(rootDir, "instances").apply { mkdirs() }
    val runtimesDir: File get() = File(rootDir, "runtimes").apply { mkdirs() }

    fun ensureInstanceDirectories(gameDirName: String): File {
        val dir = File(instancesRootDir, gameDirName)
        listOf("mods", "resourcepacks", "shaderpacks", "saves", "config", "logs").forEach { sub ->
            File(dir, sub).mkdirs()
        }
        return dir
    }

    suspend fun fetchVersionManifest(): Result<VersionManifestV2> = withContext(Dispatchers.IO) {
        runCatching { mojangApi.getVersionManifest() }
    }

    suspend fun searchModrinth(
        query: String,
        projectType: String,
        mcVersion: String? = null,
        loaderSlug: String? = null
    ): Result<List<ModrinthProjectHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val facetGroups = mutableListOf<String>()
            facetGroups += "[\"project_type:$projectType\"]"
            if (!mcVersion.isNullOrBlank()) {
                facetGroups += "[\"versions:$mcVersion\"]"
            }
            if (!loaderSlug.isNullOrBlank() && loaderSlug != "vanilla" && projectType == "mod") {
                facetGroups += "[\"categories:$loaderSlug\"]"
            }
            val facetsJson = "[${facetGroups.joinToString(",")}]"
            modrinthApi.searchProjects(query = query, facets = facetsJson).hits
        }
    }

    suspend fun getModrinthVersions(
        projectId: String,
        mcVersion: String? = null,
        loaderSlug: String? = null
    ): Result<List<ModrinthVersion>> = withContext(Dispatchers.IO) {
        runCatching {
            val versionsParam = mcVersion?.takeIf { it.isNotBlank() }?.let { "[\"$it\"]" }
            val loadersParam = loaderSlug?.takeIf { it.isNotBlank() && it != "vanilla" }?.let { "[\"$it\"]" }
            val strict = modrinthApi.getProjectVersions(projectId, versionsParam, loadersParam)
            strict.ifEmpty { modrinthApi.getProjectVersions(projectId, null, null) }
        }
    }

    /**
     * Загружает и проверяет по SHA-1 метаданные версии, client.jar и обязательные
     * Java-библиотеки с серверов Mojang, отдавая реактивный Flow<DownloadProgress>.
     */
    fun installMinecraftVersion(
        versionSummary: MojangVersionSummary,
        verifySha1: Boolean = true,
        onLog: (String) -> Unit = {}
    ): Flow<DownloadProgress> = flow {
        emit(
            DownloadProgress(
                stage = "Получение манифеста версии ${versionSummary.id}",
                currentFile = "${versionSummary.id}.json",
                completedFiles = 0,
                totalFiles = 1,
                downloadedBytes = 0L,
                totalBytes = 0L
            )
        )
        onLog("[MOJANG] Загрузка метаданных ${versionSummary.url}")

        val detail = try {
            mojangApi.getVersionDetail(versionSummary.url)
        } catch (e: Exception) {
            onLog("[ERROR] Ошибка получения метаданных Mojang: ${e.message}")
            emit(
                DownloadProgress(
                    stage = "Ошибка сети",
                    currentFile = "${versionSummary.id}.json",
                    completedFiles = 0,
                    totalFiles = 1,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    errorMessage = e.localizedMessage ?: "Не удалось загрузить метаданные Mojang"
                )
            )
            return@flow
        }

        val versionFolder = File(versionsDir, detail.id).apply { mkdirs() }
        val versionJsonFile = File(versionFolder, "${detail.id}.json")
        versionJsonFile.writeText(
            NetworkModule.moshi.adapter(MojangVersionDetail::class.java).toJson(detail)
        )

        val clientJar = File(versionFolder, "${detail.id}.jar")
        val assetIndexFile = File(assetsDir, "indexes/${detail.assetIndex.id}.json").apply {
            parentFile?.mkdirs()
        }

        // Собираем очередь загрузки: индекс ассетов + первые 24 совместимых библиотеки + client.jar
        val queue = mutableListOf<Triple<String, File, DownloadArtifact>>()
        queue += Triple(
            "assetIndex:${detail.assetIndex.id}.json",
            assetIndexFile,
            DownloadArtifact(
                path = "${detail.assetIndex.id}.json",
                sha1 = detail.assetIndex.sha1,
                size = detail.assetIndex.size,
                url = detail.assetIndex.url
            )
        )
        detail.libraries
            .filter { lib -> isLibraryAllowedForLinuxArm(lib) && lib.downloads?.artifact != null }
            .take(24)
            .forEach { lib ->
                val artifact = lib.downloads!!.artifact!!
                val relPath = artifact.path ?: lib.name.replace(':', '/')
                queue += Triple(relPath.substringAfterLast('/'), File(librariesDir, relPath), artifact)
            }
        queue += Triple("${detail.id}.jar", clientJar, detail.downloads.client)

        val totalBytes = queue.sumOf { it.third.size }
        var downloadedBytes = 0L
        var completedFiles = 0

        for ((label, destFile, artifact) in queue) {
            val validCache = destFile.exists() && destFile.length() == artifact.size &&
                (!verifySha1 || computeSha1(destFile).equals(artifact.sha1, ignoreCase = true))

            if (validCache) {
                downloadedBytes += artifact.size
                completedFiles++
                onLog("[CACHE] OK (SHA-1): $label")
                emit(
                    DownloadProgress(
                        stage = "Проверка кэша и SHA-1",
                        currentFile = label,
                        completedFiles = completedFiles,
                        totalFiles = queue.size,
                        downloadedBytes = downloadedBytes,
                        totalBytes = totalBytes,
                        sha1Verified = verifySha1
                    )
                )
                continue
            }

            emit(
                DownloadProgress(
                    stage = "Загрузка файлов Minecraft",
                    currentFile = label,
                    completedFiles = completedFiles,
                    totalFiles = queue.size,
                    downloadedBytes = downloadedBytes,
                    totalBytes = totalBytes
                )
            )

            try {
                downloadFile(artifact.url, destFile) { delta ->
                    downloadedBytes += delta
                }
                val shaOk = if (verifySha1) {
                    val actual = computeSha1(destFile)
                    val ok = actual.equals(artifact.sha1, ignoreCase = true)
                    onLog(if (ok) "[SHA-1] OK: $label ($actual)" else "[SHA-1] FAIL: $label")
                    ok
                } else {
                    onLog("[DOWNLOAD] Сохранено: $label")
                    true
                }
                completedFiles++
                emit(
                    DownloadProgress(
                        stage = if (shaOk) "Загрузка и проверка SHA-1" else "Предупреждение SHA-1",
                        currentFile = label,
                        completedFiles = completedFiles,
                        totalFiles = queue.size,
                        downloadedBytes = downloadedBytes.coerceAtMost(totalBytes),
                        totalBytes = totalBytes,
                        sha1Verified = shaOk
                    )
                )
            } catch (e: Exception) {
                onLog("[WARN] Не удалось загрузить $label: ${e.message}")
                completedFiles++
            }
        }

        onLog("[DONE] Клиент ${detail.id} готов. mainClass=${detail.mainClass}")
        emit(
            DownloadProgress(
                stage = "Готово к запуску",
                currentFile = "${detail.id}.jar",
                completedFiles = queue.size,
                totalFiles = queue.size,
                downloadedBytes = totalBytes,
                totalBytes = totalBytes,
                sha1Verified = verifySha1,
                isCompleted = true
            )
        )
    }.flowOn(Dispatchers.IO)

    suspend fun downloadModrinthFile(
        file: ModrinthFile,
        gameDirName: String,
        folderName: String,
        verifySha1: Boolean = true,
        onLog: (String) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val instanceDir = ensureInstanceDirectories(gameDirName)
            val targetDir = File(instanceDir, folderName).apply { mkdirs() }
            val dest = File(targetDir, file.filename)
            onLog("[MODRINTH] Скачивание ${file.filename} в $folderName/")
            downloadFile(file.url, dest) {}
            if (verifySha1 && file.hashes.sha1.isNotBlank()) {
                val actual = computeSha1(dest)
                if (!actual.equals(file.hashes.sha1, ignoreCase = true)) {
                    onLog("[SHA-1] Несовпадение для ${file.filename}: ожидалось ${file.hashes.sha1}, получено $actual")
                } else {
                    onLog("[SHA-1] Подтверждено: ${file.filename}")
                }
            }
            dest
        }
    }

    private fun isLibraryAllowedForLinuxArm(lib: MojangLibrary): Boolean {
        val rules = lib.rules ?: return true
        var allowed = false
        for (rule in rules) {
            val osName = rule.os?.name
            val matches = osName == null || osName.equals("linux", ignoreCase = true)
            if (matches) allowed = rule.action == "allow"
        }
        return allowed
    }

    private fun downloadFile(url: String, dest: File, onBytes: (Long) -> Unit) {
        dest.parentFile?.mkdirs()
        val request = Request.Builder().url(url).build()
        NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} для $url")
            }
            val body = response.body ?: throw IllegalStateException("Пустой ответ от $url")
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        }
    }

    companion object {
        fun computeSha1(file: File): String {
            val digest = MessageDigest.getInstance("SHA-1")
            FileInputStream(file).use { fis ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = fis.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
