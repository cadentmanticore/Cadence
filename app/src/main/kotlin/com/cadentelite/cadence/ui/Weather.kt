package com.cadentelite.cadence.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.resume

data class Weather(
    val cloud: Float = 0.25f,
    val rain: Boolean = false,
    val snow: Boolean = false,
    val thunder: Boolean = false,
    val fog: Boolean = false,
    val temperature: Float? = null,
    val isDay: Boolean? = null,
    val place: String = "",
) {
    val summary: String
        get() = when {
            temperature == null -> "Waiting for weather"
            else -> {
                val sky = when {
                    thunder -> "Thunderstorm"
                    snow -> "Snow"
                    rain -> "Rain"
                    fog -> "Fog"
                    cloud > 0.7f -> "Cloudy"
                    cloud > 0.3f -> "Partly cloudy"
                    else -> "Clear"
                }
                listOf(place, "${temperature.toInt()}°C", sky).filter { it.isNotBlank() }.joinToString(" • ")
            }
        }
}

/** Current conditions from Open-Meteo (no key). Uses the phone's approximate location, or a typed city. */
class WeatherSource(private val context: Context, private val http: OkHttpClient) {
    private val mutable = MutableStateFlow(Weather())
    val state: StateFlow<Weather> = mutable

    private fun get(url: String): JsonElement =
        http.newCall(Request.Builder().url(url).build()).execute().use { Json.parseToJsonElement(it.body!!.string()) }

    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private suspend fun location(): Location? {
        if (!hasPermission()) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val providers = manager.getProviders(true)
        val last = providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 3_600_000) return last
        val provider = listOf(LocationManager.NETWORK_PROVIDER, "fused", LocationManager.GPS_PROVIDER).firstOrNull { it in providers }
        if (Build.VERSION.SDK_INT < 30 || provider == null) return last
        return withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine { done ->
                manager.getCurrentLocation(provider, null, context.mainExecutor) { if (done.isActive) done.resume(it) }
            }
        } ?: last
    }

    @Suppress("DEPRECATION")
    suspend fun refresh(city: String = "") = withContext(Dispatchers.IO) {
        runCatching {
            val here = location()
            val (lat, lon, name) = if (here != null) {
                val name = runCatching { Geocoder(context).getFromLocation(here.latitude, here.longitude, 1)?.firstOrNull()?.locality }.getOrNull()
                Triple(here.latitude, here.longitude, name.orEmpty())
            } else {
                if (city.isBlank()) return@runCatching
                val url = "https://geocoding-api.open-meteo.com/v1/search?count=1".toHttpUrl().newBuilder().addQueryParameter("name", city).build()
                val found = get(url.toString()).jsonObject["results"]!!.jsonArray.first().jsonObject
                Triple(found["latitude"]!!.jsonPrimitive.content.toDouble(), found["longitude"]!!.jsonPrimitive.content.toDouble(), city)
            }
            val now = get(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,is_day,weather_code,cloud_cover,rain,showers,snowfall",
            ).jsonObject["current"]!!.jsonObject
            fun value(key: String) = now[key]?.jsonPrimitive?.content?.toFloatOrNull() ?: 0f
            val code = value("weather_code").toInt()
            mutable.value = Weather(
                cloud = value("cloud_cover") / 100f,
                rain = value("rain") + value("showers") > 0f || code in 51..67 || code in 80..82 || code >= 95,
                snow = value("snowfall") > 0f || code in 71..77 || code in 85..86,
                thunder = code >= 95,
                fog = code == 45 || code == 48,
                temperature = value("temperature_2m"),
                isDay = value("is_day") > 0f,
                place = name,
            )
        }
        Unit
    }
}
