package com.nexapremium.data.download

import com.nexapremium.data.api.model.MediaSourceDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DirectMp4SizeResolver @Inject constructor(client: OkHttpClient) {
    private val probeClient = client.newBuilder()
        .callTimeout(6, TimeUnit.SECONDS)
        .build()
    private val permits = Semaphore(4)

    suspend fun resolveAll(
        sources: List<MediaSourceDto>,
        headersFor: (MediaSourceDto) -> Map<String, String>
    ): List<MediaSourceDto> = coroutineScope {
        sources.map { source ->
            async { resolve(source, headersFor(source)) }
        }.awaitAll()
    }

    suspend fun resolve(source: MediaSourceDto, headers: Map<String, String>): MediaSourceDto {
        if ((source.sizeBytes ?: 0L) > 0L) return source
        val url = source.url?.takeIf(String::isNotBlank) ?: return source

        val size = permits.withPermit {
            withContext(Dispatchers.IO) {
                val headSize = requestLength(url, headers, rangeRequest = false)
                currentCoroutineContext().ensureActive()
                headSize ?: requestLength(url, headers, rangeRequest = true)
            }
        }
        return if (size != null && size > 0L) source.copy(sizeBytes = size) else source
    }

    private fun requestLength(url: String, headers: Map<String, String>, rangeRequest: Boolean): Long? {
        return try {
            val builder = Request.Builder()
                .url(url)
                .header("Accept-Encoding", "identity")
            headers.forEach { (name, value) -> builder.header(name, value) }
            if (rangeRequest) builder.header("Range", "bytes=0-0")

            val request = if (rangeRequest) builder.get().build() else builder.head().build()
            probeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null

                if (rangeRequest && response.code == 206) {
                    response.header("Content-Range")
                        ?.substringAfterLast('/')
                        ?.toLongOrNull()
                        ?.takeIf { it > 0L }
                } else if (rangeRequest && response.code != 200) {
                    null
                } else {
                    response.header("Content-Length")
                        ?.toLongOrNull()
                        ?.takeIf { it > 0L }
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
