package com.douyin.extractor.data.remote

import android.content.Context
import android.util.Log
import com.douyin.extractor.domain.model.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 通过 Go 静态二进制执行平台解析。
 *
 * 二进制从 assets 解压到 filesDir，通过 ProcessBuilder 调用 stdin/stdout JSON 通信。
 * 替换原有的 PythonRunner（节省 ~30MB Python 运行时）。
 */
class GoRunner(private val context: Context) {

    companion object {
        private const val TAG = "GoRunner"
        private const val BINARY_NAME = "douyin-parser"
        private const val TIMEOUT_SECONDS = 25L
    }

    private var binaryPath: String? = null
    var isReady: Boolean = false
        private set

    /** 解压并准备 Go 二进制 */
    fun initialize() {
        try {
            val abi = getAbi()
            val assetName = "${BINARY_NAME}-$abi"
            val outFile = File(context.filesDir, BINARY_NAME)

            // 列出 assets 中的可用文件
            val assets = context.assets.list("") ?: emptyArray()
            Log.d(TAG, "Available assets: ${assets.joinToString()}")

            if (assetName in assets) {
                context.assets.open(assetName).use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                outFile.setExecutable(true)
                binaryPath = outFile.absolutePath
                isReady = true
                Log.d(TAG, "Go binary loaded: $assetName (${outFile.length()} bytes)")
            } else {
                Log.w(TAG, "Go binary not found for ABI: $abi (looking for $assetName)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Go binary", e)
        }
    }

    /** 解析单个分享链接，返回 VideoInfo */
    suspend fun parse(shareText: String): VideoInfo? = withContext(Dispatchers.IO) {
        if (!isReady || binaryPath == null) return@withContext null

        try {
            val resultJson = runCommand("parse", shareText)
            if (resultJson == null) return@withContext null

            val root = JSONObject(resultJson)
            if (root.optString("status") != "ok") {
                Log.w(TAG, "Parse failed: ${root.optString("error")}")
                return@withContext null
            }
            val info = root.optJSONObject("info") ?: return@withContext null
            return@withContext parseVideoInfo(info)
        } catch (e: Exception) {
            Log.e(TAG, "Go parse error", e)
            null
        }
    }

    /** 批量解析多个链接 */
    suspend fun parseBatch(links: List<String>): List<VideoInfo?> = withContext(Dispatchers.IO) {
        if (!isReady || binaryPath == null) return@withContext emptyList()

        try {
            val input = links.joinToString("\n")
            val resultJson = runCommand("batch", input)
            if (resultJson == null) return@withContext emptyList()

            val root = JSONObject(resultJson)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()

            val list = mutableListOf<VideoInfo?>()
            for (i in 0 until results.length()) {
                val r = results.getJSONObject(i)
                if (r.optString("status") == "ok") {
                    val info = r.optJSONObject("info")
                    list.add(if (info != null) parseVideoInfo(info) else null)
                } else {
                    list.add(null)
                }
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Go batch parse error", e)
            emptyList()
        }
    }

    // ---------------- private ----------------

    private fun runCommand(command: String, stdin: String): String? {
        val pb = ProcessBuilder(binaryPath, command)
            .directory(context.filesDir)
            .redirectErrorStream(true)

        val process = pb.start()
        process.outputStream.use { it.write(stdin.toByteArray()); it.flush() }

        val output = process.inputStream.bufferedReader().readText()

        val exited = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!exited) {
            process.destroyForcibly()
            Log.w(TAG, "Go process timed out")
            return null
        }

        return output.ifBlank { null }
    }

    private fun parseVideoInfo(json: JSONObject): VideoInfo {
        val animated = mutableMapOf<Int, String>()
        val animObj = json.optJSONObject("animated")
        if (animObj != null) {
            val keys = animObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                animated[k.toInt()] = animObj.getString(k)
            }
        }

        val imageArr = json.optJSONArray("image_urls")
        val imageUrls = mutableListOf<String>()
        if (imageArr != null) {
            for (i in 0 until imageArr.length()) imageUrls.add(imageArr.getString(i))
        }

        return VideoInfo(
            url = json.optString("url", ""),
            title = json.optString("title", ""),
            videoId = json.optString("video_id", ""),
            platform = json.optString("platform", "douyin"),
            contentType = json.optString("content_type", "video"),
            imageUrls = imageUrls,
            animatedImageVideoUrls = animated,
            coverUrl = json.optString("cover_url", "").ifBlank { null },
            videoQuality = json.optString("quality", "").ifBlank { null },
            description = json.optString("description", "").ifBlank { null },
        )
    }

    private fun getAbi(): String {
        val abis = android.os.Build.SUPPORTED_ABIS
        for (abi in abis) {
            when {
                abi.startsWith("arm64") -> return "arm64"
                abi.startsWith("armeabi") -> return "armv7"
                abi.startsWith("x86_64") -> return "x86_64"
                abi == "x86" -> return "x86"
            }
        }
        return "arm64" // fallback
    }
}
