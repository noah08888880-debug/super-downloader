package com.douyin.extractor

sealed class DouyinException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidLink(message: String) : DouyinException(message)
    class ParseFailed(message: String) : DouyinException(message)
    class NetworkError(message: String) : DouyinException(message)
    class ApiKeyMissing : DouyinException("未配置 API Key，请在设置中配置硅基流动 API Key")
    class TranscriptionFailed(message: String) : DouyinException(message)
    class AudioExtractionFailed(message: String) : DouyinException(message)
    class StorageError(message: String) : DouyinException(message)
    class DownloadFailed(message: String) : DouyinException(message)
}
