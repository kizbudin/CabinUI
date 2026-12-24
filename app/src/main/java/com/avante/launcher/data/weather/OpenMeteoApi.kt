package com.avante.launcher.data.weather

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class OpenMeteoResponse(
    val current: CurrentWeatherDto? = null,
    val hourly: HourlyWeatherDto? = null
)

@Serializable
data class CurrentWeatherDto(
    val time: String? = null,
    @SerialName("temperature_2m")
    val temperature2m: Double = 29.0,
    @SerialName("relative_humidity_2m")
    val relativeHumidity2m: Int = 70,
    @SerialName("weather_code")
    val weatherCode: Int = 1
)

@Serializable
data class HourlyWeatherDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m")
    val temperature2m: List<Double> = emptyList(),
    @SerialName("precipitation_probability")
    val precipitationProbability: List<Int> = emptyList(),
    @SerialName("weather_code")
    val weatherCode: List<Int> = emptyList()
)

/**
 * Retrofit client for Open-Meteo Forecast API (no API key required).
 */
interface OpenMeteoApi {

    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,weather_code",
        @Query("hourly") hourly: String = "temperature_2m,precipitation_probability,weather_code",
        @Query("forecast_hours") forecastHours: Int = 6,
        @Query("timezone") timezone: String = "Asia/Jakarta"
    ): OpenMeteoResponse

    companion object {
        private const val BASE_URL = "https://api.open-meteo.com/"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun create(okHttpClient: OkHttpClient): OpenMeteoApi {
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(OpenMeteoApi::class.java)
        }
    }
}
