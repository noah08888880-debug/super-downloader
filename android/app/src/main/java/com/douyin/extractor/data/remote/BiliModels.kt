package com.douyin.extractor.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Response from /x/player/pagelist */
@Serializable
data class BiliPageListResponse(
    val code: Int = 0,
    val message: String = "",
    val data: List<BiliPage> = emptyList(),
)

@Serializable
data class BiliPage(
    val cid: Long = 0,
    val page: Int = 0,
    val part: String = "",
    val duration: Long = 0,
)

/** Response from /x/web-interface/nav (just the wbi key parts) */
@Serializable
data class BiliNavResponse(
    val code: Int = 0,
    val data: BiliNavData? = null,
)

@Serializable
data class BiliNavData(
    @SerialName("wbi_img") val wbiImg: BiliWbiKeys? = null,
)

@Serializable
data class BiliWbiKeys(
    @SerialName("img_key") val imgKey: String = "",
    @SerialName("sub_key") val subKey: String = "",
)

/** Response from /x/player/wbi/playurl */
@Serializable
data class BiliPlayUrlResponse(
    val code: Int = 0,
    val message: String = "",
    val data: BiliPlayUrlData? = null,
)

@Serializable
data class BiliPlayUrlData(
    val dash: BiliDash? = null,
    @SerialName("accept_description") val acceptDescription: List<String> = emptyList(),
    @SerialName("accept_quality") val acceptQuality: List<Int> = emptyList(),
)

@Serializable
data class BiliDash(
    val video: List<BiliDashStream> = emptyList(),
    val audio: List<BiliDashStream> = emptyList(),
)

@Serializable
data class BiliDashStream(
    val id: Int = 0,
    @SerialName("base_url") val baseUrl: String = "",
    @SerialName("backup_url") val backupUrl: List<String> = emptyList(),
    @SerialName("mimeType") val mimeType: String = "",
    val codecs: String = "",
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("frameRate") val frameRate: String = "",
    val bandwidth: Long = 0,
    @SerialName("codecid") val codecId: Int = 0,
)

/** Result from resolving a Bilibili URL */
data class BiliVideoResult(
    val bvid: String,
    val title: String,
    val pages: List<BiliPage>,
    val videoStreams: List<BiliDashStream>,
    val audioStreams: List<BiliDashStream>,
) {
    val firstPage: BiliPage get() = pages.firstOrNull() ?: BiliPage()
    val bestVideo: BiliDashStream? get() = videoStreams.maxByOrNull { it.bandwidth }
    val bestAudio: BiliDashStream? get() = audioStreams.maxByOrNull { it.bandwidth }
}
