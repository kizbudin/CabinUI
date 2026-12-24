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
data class MetNoResponse(
    val properties: MetPropertiesDto? = null
)

@Serializable
data class MetPropertiesDto(
    val timeseries: List<MetTimeseriesEntry> = emptyList()
)

@Serializable
data class MetTimeseriesEntry(
    val time: String = "",
    val data: MetDataDto? = null
)

@Serializable
data class MetDataDto(
    val instant: MetInstantDto? = null,
    @SerialName("next_1_hours")
    val next1Hours: MetPeriodDto? = null,
    @SerialName("next_6_hours")
    val next6Hours: MetPeriodDto? = null
)

@Serializable
data class MetInstantDto(
    val details: MetInstantDetailsDto? = null
)

@Serializable
data class MetInstantDetailsDto(
    @SerialName("air_temperature")
    val airTemperature: Double? = null,
    @SerialName("relative_humidity")
    val relativeHumidity: Double? = null
)

@Serializable
data class MetPeriodDto(
    val summary: MetSummaryDto? = null,
    val details: MetPeriodDetailsDto? = null
)

@Serializable
data class MetSummaryDto(
    @SerialName("symbol_code")
    val symbolCode: String? = null
)

@Serializable
data class MetPeriodDetailsDto(
    @SerialName("precipitation_amount")
    val precipitationAmount: Double? = null
)

/**
 * Retrofit client for MET Norway Locationforecast 2.0 compact GeoJSON API.
 */
interface MetNoWeatherApi {

    @GET("weatherapi/locationforecast/2.0/compact")
    suspend fun getForecast(
        @Header("User-Agent") userAgent: String = USER_AGENT,
        @Query("lat") lat: Double,
        @Query("lon") lon: Double
    ): MetNoResponse

    companion object {
        private const val BASE_URL = "https://api.met.no/"
        const val USER_AGENT = "CabinUI/1.0 (AC8257 Android HeadUnit)"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun create(okHttpClient: OkHttpClient): MetNoWeatherApi {
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(MetNoWeatherApi::class.java)
        }
    }
}
