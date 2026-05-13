package com.douyin.extractor.domain.model

enum class WorkflowStep(val displayName: String) {
    IDLE(""),
    PARSING("解析分享链接"),
    DOWNLOADING("下载视频"),
    DOWNLOADING_IMAGES("下载图集"),
    EXTRACTING_AUDIO("提取音频"),
    SPLITTING_AUDIO("分割音频"),
    TRANSCRIBING("识别语音"),
    TRANSCRIBING_SEGMENT("识别语音分段"),
    COMPLETE("完成"),
    ERROR("出错"),
}
