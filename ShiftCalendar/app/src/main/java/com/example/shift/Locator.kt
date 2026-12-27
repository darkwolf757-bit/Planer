package com.example.shift

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder

data class Address(
    val display: String,      // «улица Ленина, 5, Калининград»
    val street: String,
    val house: String,
    val city: String,
    val postcode: String,
    val full: String          // всё вместе
)

private suspend fun nominatim(url: String): JSONObject? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(url).openConnection()
        c.connectTimeout = 6000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Renardesk/3.4 (+https://github.com/darkwolf757-bit/Planer)")
        JSONObject(c.getInputStream().bufferedReader().readText())
    }.getOrNull()
}

/** Обратный геокодер: координаты → адрес (улица, дом, населённый пункт, индекс). */
suspend fun reverseAddress(lat: Double, lon: Double): Address? {
    val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lon&accept-language=ru&addressdetails=1"
    val o = nominatim(url) ?: return null
    val a = o.optJSONObject("address") ?: return null
    val street = a.optString("road").ifBlank { a.optString("pedestrian") }
    val house = a.optString("house_number")
    val city = a.optString("city").ifBlank { a.optString("town") }.ifBlank { a.optString("village") }.ifBlank { a.optString("municipality") }
    val postcode = a.optString("postcode")
    val display = o.optString("display_name")
    val parts = listOf(street, house, city).filter { it.isNotBlank() }
    val full = listOf(
        listOf(street, house).filter { it.isNotBlank() }.joinToString(" "),
        city,
        postcode
    ).filter { it.isNotBlank() }.joinToString(", ")
    return Address(display, street, house, city, postcode, full.ifBlank { display })
}

/** Поиск населённого пункта по названию (для голосового ответа «где я»). */
suspend fun geocodePlace(query: String): Pair<Double, Double>? {
    val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&accept-language=ru&q=" +
        URLEncoder.encode(query, "UTF-8")
    val arr = runCatching {
        val c = URL(url).openConnection()
        c.connectTimeout = 6000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Renardesk/3.4 (+https://github.com/darkwolf757-bit/Planer)")
        org.json.JSONArray(c.getInputStream().bufferedReader().readText())
    }.getOrNull() ?: return null
    if (arr.length() == 0) return null
    val o = arr.getJSONObject(0)
    return o.getDouble("lat") to o.getDouble("lon")
}