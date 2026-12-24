package com.avante.launcher.data.weather

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

@Serializable
data class BmkgResponse(
    val lokasi: BmkgLocationDto? = null,
    val data: List<BmkgDataBlock> = emptyList()
)

@Serializable
data class BmkgDataBlock(
    val lokasi: BmkgLocationDto? = null,
    val cuaca: List<List<BmkgWeatherItem>> = emptyList()
)

@Serializable
data class BmkgLocationDto(
    val adm4: String? = null,
    val provinsi: String? = null,
    val kotkab: String? = null,
    val kecamatan: String? = null,
    val desa: String? = null
)

@Serializable
data class BmkgWeatherItem(
    val datetime: String? = null,
    @SerialName("utc_datetime")
    val utcDatetime: String? = null,
    @SerialName("local_datetime")
    val localDatetime: String? = null,
    val t: Double? = null,
    val hu: Int? = null,
    val weather: Int? = null,
    @SerialName("weather_desc")
    val weatherDesc: String? = null,
    @SerialName("weather_desc_en")
    val weatherDescEn: String? = null,
    val tcc: Int? = null,
    val ws: Double? = null,
    val wd: String? = null
)

/**
 * Retrofit client for BMKG Public Weather Forecast API (Indonesia).
 * Endpoint: https://api.bmkg.go.id/publik/prakiraan-cuaca?adm4={kode_wilayah_tingkat_iv}
 */
interface BmkgWeatherApi {

    @GET("publik/prakiraan-cuaca")
    suspend fun getForecast(
        @Query("adm4") adm4: String,
        @Header("User-Agent") userAgent: String = USER_AGENT
    ): BmkgResponse

    companion object {
        const val BASE_URL = "https://api.bmkg.go.id/"
        const val USER_AGENT = "CabinUI/1.1 (Android HeadUnit)"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        fun create(okHttpClient: OkHttpClient): BmkgWeatherApi {
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(BmkgWeatherApi::class.java)
        }
    }
}
