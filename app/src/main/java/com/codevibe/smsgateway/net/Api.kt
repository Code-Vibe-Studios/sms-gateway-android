package com.codevibe.smsgateway.net

import com.codevibe.smsgateway.data.ConfigStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@Serializable data class RegisterRequest(val fcmToken: String)

@Serializable
data class JobDto(val messageId: String, val to: String, val body: String, val expiresAt: Long)

@Serializable
data class ResultRequest(val status: String, val reason: String? = null, val at: Long)

@Serializable
data class HeartbeatRequest(
    val battery: Int,
    val charging: Boolean,
    val signal: Int,
    val simState: String,
    val appVersion: String,
    val at: Long,
)

@Serializable data class HeartbeatReply(val pendingMessageIds: List<String> = emptyList())

/** Payload of the pairing QR code shown on the admin page. */
@Serializable data class PairingPayload(val server: String, val deviceId: String, val secret: String)

interface GatewayApi {
    @POST("api/device/register")
    suspend fun register(@Body body: RegisterRequest): Response<Unit>

    @POST("api/device/jobs/{id}/ack")
    suspend fun ack(@Path("id") id: String): Response<Unit>

    @GET("api/device/jobs/{id}")
    suspend fun job(@Path("id") id: String): Response<JobDto>

    @POST("api/device/jobs/{id}/result")
    suspend fun result(@Path("id") id: String, @Body body: ResultRequest): Response<Unit>

    @POST("api/device/heartbeat")
    suspend fun heartbeat(@Body body: HeartbeatRequest): Response<HeartbeatReply>
}

val AppJson = Json { ignoreUnknownKeys = true }

/** Builds the API client for the paired server; rebuilt if the address changes. HTTPS only. */
class ApiProvider(private val config: ConfigStore) {
    private var cachedUrl: String? = null
    private var cachedApi: GatewayApi? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("X-Device-Id", config.deviceId.orEmpty())
                .header("X-Device-Secret", config.deviceSecret.orEmpty())
                .build()
            chain.proceed(req)
        }
        .build()

    @Synchronized
    fun api(): GatewayApi? {
        val url = config.serverUrl?.takeIf { it.isNotBlank() && config.isPaired } ?: return null
        if (url != cachedUrl) {
            cachedApi = Retrofit.Builder()
                .baseUrl(url)
                .client(client)
                .addConverterFactory(AppJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(GatewayApi::class.java)
            cachedUrl = url
        }
        return cachedApi
    }
}
