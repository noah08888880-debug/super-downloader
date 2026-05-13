package com.douyin.extractor.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun getVideoStorageDir(context: Context): File {
    val dir = File(context.getExternalFilesDir(null), VIDEO_STORAGE_DIR)
    dir.mkdirs()
    return dir
}

fun getTranscriptStorageDir(context: Context): File {
    val dir = File(context.getExternalFilesDir(null), TRANSCRIPT_STORAGE_DIR)
    dir.mkdirs()
    return dir
}

fun getAudioStorageDir(context: Context): File {
    val dir = File(context.getExternalFilesDir(null), AUDIO_STORAGE_DIR)
    dir.mkdirs()
    return dir
}

fun sanitizeFilename(name: String): String {
    return name.replace(Regex("""[\\/:*?"<>|]"""), "_")
        .replace(Regex("""[\r\n]+"""), " ")
        .take(40)
        .trim()
}

fun buildTranscriptMarkdown(videoId: String, title: String, url: String, text: String): String {
    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())
    return buildString {
        appendLine("# $title")
        appendLine()
        appendLine("| 属性 | 值 |")
        appendLine("|------|----|")
        appendLine("| 视频ID | `$videoId` |")
        appendLine("| 提取时间 | $dateStr |")
        appendLine("| 下载链接 | [点击下载]($url) |")
        appendLine()
        appendLine("---")
        appendLine()
        appendLine("## 文案内容")
        appendLine()
        appendLine(text)
    }
}

fun notifyMediaScanner(context: Context, filePath: String) {
    val intent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE)
    intent.data = Uri.fromFile(File(filePath))
    context.sendBroadcast(intent)
}
