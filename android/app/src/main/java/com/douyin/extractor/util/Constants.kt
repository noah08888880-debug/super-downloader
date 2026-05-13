package com.douyin.extractor.util

import okhttp3.Headers

val DOUYIN_HEADERS = Headers.Builder()
    .add(
        "User-Agent",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_2 like Mac OS X) " +
            "AppleWebKit/605.1.15 (KHTML, like Gecko) EdgiOS/121.0.2277.107 " +
            "Version/17.0 Mobile/15E148 Safari/604.1"
    )
    .add("Referer", "https://www.douyin.com/")
    .add("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
    .add("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
    .add("Accept-Encoding", "gzip, deflate, br")
    .add("Cache-Control", "max-age=0")
    .add("Sec-Fetch-Site", "none")
    .add("Sec-Fetch-Mode", "navigate")
    .add("Sec-Fetch-Dest", "document")
    .add("Sec-Fetch-User", "?1")
    .add("Upgrade-Insecure-Requests", "1")
    .add("Connection", "keep-alive")
    .build()

const val SILICONFLOW_TRANSCRIBE_URL = "https://api.siliconflow.cn/v1/audio/transcriptions"
const val DEFAULT_MODEL = "FunAudioLLM/SenseVoiceSmall"

const val DOUYIN_VIDEO_PAGE = "https://www.iesdouyin.com/share/video/"

/** Max audio duration before splitting (seconds) */
const val MAX_AUDIO_DURATION_SEC = 3600L

/** Max audio file size before splitting (bytes) */
const val MAX_AUDIO_SIZE_BYTES = 50L * 1024 * 1024

/** Segment duration for split audio files (seconds) */
const val SEGMENT_DURATION_SEC = 540

const val VIDEO_STORAGE_DIR = "douyin_videos"
const val TRANSCRIPT_STORAGE_DIR = "douyin_transcripts"
const val AUDIO_STORAGE_DIR = "douyin_audio"

const val PREFS_NAME = "douyin_settings"
const val PREF_API_KEY = "api_key"
const val PREF_MODEL_NAME = "model_name"
