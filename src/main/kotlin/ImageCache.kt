package com.bcz

import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.FileTime
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

internal class ImageCache(
    private val directory: File,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build(),
    private val retryDelaysMillis: List<Long> = listOf(500L, 1000L),
    private val warn: (String) -> Unit = {}
) {
    // Bounded locks prevent readers from seeing another request's unfinished cache file.
    private val locks = Array(64) { Any() }
    private fun lockFor(file: File) = locks[(file.name.hashCode() and Int.MAX_VALUE) % locks.size]

    // SHA-256 keys and legacy Steam SHA-1 avatar/icon filenames.
    private val cacheName = Regex("""(?:[a-f0-9]{64}|[a-f0-9]{40}(?:\.(?:jpg|png))?)\.png""")
    private val usageFile = directory.resolve(".image-hits.properties")
    private val hits by lazy {
        Properties().apply {
            if (Files.isRegularFile(usageFile.toPath(), NOFOLLOW_LINKS)) {
                try {
                    usageFile.inputStream().buffered().use { load(it) }
                } catch (e: Exception) {
                    clear()
                    warn("无法读取图片使用记录，将按文件修改时间清理: ${e.message}")
                }
            }
        }
    }

    init {
        require(retryDelaysMillis.size == 2 && retryDelaysMillis.all { it >= 0 })
    }

    internal fun cacheFile(url: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return directory.resolve("$hash.png")
    }

    fun getImage(url: String): BufferedImage? {
        if (url.isBlank()) return null
        val file = cacheFile(url)
        return synchronized(lockFor(file)) {
            readCache(file) ?: download(url, file)
        }
    }

    private fun reuseCount(file: File) = hits.getProperty(file.name)?.toIntOrNull()?.coerceIn(0, 5) ?: 0

    private fun recordHit(file: File) {
        hits.setProperty(file.name, (reuseCount(file) + 1).coerceAtMost(5).toString())
        try {
            Files.setLastModifiedTime(file.toPath(), FileTime.fromMillis(System.currentTimeMillis()))
        } catch (e: Exception) {
            warn("无法更新图片使用时间 ${file.name}: ${e.message}")
        }
    }

    @Synchronized
    fun cleanup(nowMillis: Long = System.currentTimeMillis()): Int {
        if (!Files.isDirectory(directory.toPath(), NOFOLLOW_LINKS)) return 0
        var removed = 0
        Files.newDirectoryStream(directory.toPath()).use { files ->
            for (path in files) {
                val file = path.toFile()
                if (!cacheName.matches(file.name)) continue
                synchronized(lockFor(file)) {
                    if (!Files.isRegularFile(path, NOFOLLOW_LINKS)) return@synchronized
                    try {
                        val days = when (reuseCount(file)) {
                            0 -> 7L
                            in 1..4 -> 30L
                            else -> 90L
                        }
                        val lastUsed = Files.getLastModifiedTime(path, NOFOLLOW_LINKS).toMillis()
                        if (lastUsed <= nowMillis - TimeUnit.DAYS.toMillis(days) && Files.deleteIfExists(path)) {
                            hits.remove(file.name)
                            removed++
                        }
                    } catch (e: Exception) {
                        warn("无法清理图片缓存 ${file.name}: ${e.message}")
                    }
                }
            }
        }
        saveUsage()
        return removed
    }

    @Synchronized
    fun saveUsage() {
        try {
            if (!Files.isDirectory(directory.toPath(), NOFOLLOW_LINKS)) return
            for (name in hits.stringPropertyNames()) {
                if (!cacheName.matches(name) || !Files.isRegularFile(directory.resolve(name).toPath(), NOFOLLOW_LINKS)) {
                    hits.remove(name)
                }
            }
            if (hits.isEmpty() && !usageFile.exists()) return
            replaceFile(usageFile) { path ->
                Files.newOutputStream(path).buffered().use { hits.store(it, null) }
            }
        } catch (e: Exception) {
            warn("无法保存图片使用记录: ${e.message}")
        }
    }

    private fun readCache(file: File): BufferedImage? {
        if (!Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS)) return null
        try {
            file.inputStream().use { ImageIO.read(it) }?.let {
                recordHit(file)
                return it
            }
            warn("图片缓存无法解码，将重新下载: ${file.name}")
        } catch (e: Exception) {
            warn("图片缓存读取失败，将重新下载: ${file.name}: ${e.message}")
        }
        try {
            Files.deleteIfExists(file.toPath())
        } catch (e: Exception) {
            warn("无法删除损坏的图片缓存 ${file.name}: ${e.message}")
        }
        return null
    }

    private fun download(url: String, file: File): BufferedImage? {
        for (attempt in 1..3) {
            var retryable = true
            val reason = try {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        retryable = response.code == 408 || response.code == 429 || response.code in 500..599
                        "HTTP ${response.code}"
                    } else {
                        val body = response.body ?: throw IOException("空响应")
                        val image = body.byteStream().use { ImageIO.read(it) }
                            ?: throw IOException("响应为空或无法解码为图片")
                        writeCache(file, image)
                        return image
                    }
                }
            } catch (e: IOException) {
                e.message ?: e.javaClass.simpleName
            } catch (e: IllegalArgumentException) {
                retryable = false
                e.message ?: "无效的图片 URL"
            }
            warn("图片下载失败: url=$url, 尝试=$attempt/3, 原因=$reason")
            if (!retryable || attempt == 3) return null
            Thread.sleep(retryDelaysMillis[attempt - 1])
        }
        return null
    }

    private fun writeCache(file: File, image: BufferedImage) {
        try {
            Files.createDirectories(directory.toPath())
            replaceFile(file) { temporary ->
                if (!ImageIO.write(image, "png", temporary.toFile())) throw IOException("PNG 编码失败")
            }
            hits.remove(file.name)
        } catch (e: Exception) {
            // A disk failure must not discard a successfully downloaded image.
            warn("图片缓存写入失败 ${file.name}: ${e.message}")
        }
    }

    private fun replaceFile(file: File, write: (Path) -> Unit) {
        val temporary = Files.createTempFile(directory.toPath(), file.nameWithoutExtension, ".tmp")
        try {
            write(temporary)
            try {
                Files.move(temporary, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
