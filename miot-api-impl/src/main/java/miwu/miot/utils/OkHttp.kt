package miwu.miot.utils

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import miwu.miot.exception.MiotHttpException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit


fun OkHttpClient.Builder.userAgent(ua: String): OkHttpClient.Builder = addInterceptor { chain ->
    chain.proceed(
        chain.request()
            .newBuilder()
            .removeHeader("User-Agent")
            .addHeader("User-Agent", ua)
            .build()
    )
}

fun OkHttpClient(block: OkHttpClient.Builder.() -> Unit = {}): OkHttpClient =
    OkHttpClient.Builder().apply(block).build()

fun OkHttpClient.Builder.miotTimeouts(): OkHttpClient.Builder =
    connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)

fun OkHttpClient.close() {
    dispatcher.executorService.shutdown()
    connectionPool.evictAll()
    cache?.close()
}

internal suspend inline fun <reified T> OkHttpClient.get(
    url: String,
    body: RequestBody? = null,
    headers: Map<String, String> = emptyMap(),
    dispatcher: CoroutineDispatcher,
): Result<T> = request(url, body, headers, dispatcher) { response ->
    val text = response.body.string()
    if (T::class == String::class) text as T else text.to<T>().getOrThrow()
}

internal suspend fun <T> OkHttpClient.request(
    url: String,
    body: RequestBody? = null,
    headers: Map<String, String> = emptyMap(),
    dispatcher: CoroutineDispatcher,
    read: (Response) -> T,
): Result<T> = withContext(dispatcher) {
    runCatchingSuspend {
        val request = Request.Builder()
            .url(url)
            .apply { if (body != null) post(body) }
            .apply { headers.forEach(::addHeader) }
            .build()
        suspendCancellableCoroutine { continuation ->
            val call = newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching {
                        response.use {
                            if (!it.isSuccessful) throw MiotHttpException("HTTP ${it.code}")
                            read(it)
                        }
                    })
                }
            })
        }
    }
}

fun FormBody(block: FormBody.Builder.() -> Unit): FormBody = FormBody.Builder().apply(block).build()

fun RequestBody.readToString(): String {
    Buffer().apply {
        writeTo(this)
        val contentType = contentType()
        if (contentType != null) {
            return readString(
                contentType.charset(
                    Charset.forName("UTF-8")
                )!!
            )
        }
    }
    throw RuntimeException("data of requestBody is empty")
}

fun Request.Builder.addHeaders(vararg headers: Pair<String, String>): Request.Builder {
    for ((k, v) in headers) {
        addHeader(k, v)
    }
    return this
}
