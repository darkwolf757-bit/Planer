package com.example.shift

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder

data class Poi(
    val id: Long, val name: String, val category: String, val icon: String,
    val lat: Double, val lon: Double, val address: String = "",
    val hours: String = "", val phone: String = "", val website: String = ""
)

data class PlaceInfo(
    val title: String,
    val subtitle: String,
    val postcode: String,
    val address: String,
    val pois: List<Poi>
)

object PoiCache {
    private val mem = mutableMapOf<String, PlaceInfo>()
    fun get(key: String) = mem[key]
    fun put(key: String, info: PlaceInfo) { mem[key] = info }
    fun key(lat: Double, lon: Double) = "%.4f,%.4f".format(lat, lon)
}

private fun categoryOf(tags: JSONObject): Pair<String, String> = when {
    tags.has("amenity") -> tags.getString("amenity") to when (tags.getString("amenity")) {
        "cafe" -> "☕"; "restaurant" -> "🍽"; "fast_food" -> "🍔"; "bar", "pub" -> "🍺"
        "pharmacy" -> "💊"; "hospital", "clinic", "doctors" -> "🏥"; "bank" -> "🏦"
        "atm" -> "💳"; "fuel" -> "⛽"; "parking" -> "🅿️"; "school", "university", "kindergarten" -> "🎓"
        "post_office" -> "📮"; "police" -> "🚓"; "library" -> "📚"; "cinema", "theatre" -> "🎭"
        else -> "📍"
    }
    tags.has("shop") -> tags.getString("shop") to when (tags.getString("shop")) {
        "supermarket", "convenience", "grocery" -> "🛒"; "bakery" -> "🥖"; "clothes" -> "👕"
        "electronics" -> "📱"; "hardware", "doityourself" -> "🔧"; "beauty", "hairdresser" -> "💇"
        "car_repair" -> "🔧"; "books" -> "📖"; "florist" -> "💐"; "alcohol", "wine" -> "🍷"
        else -> "🛍"
    }
    tags.has("tourism") -> tags.getString("tourism") to when (tags.getString("tourism")) {
        "hotel", "hostel", "guest_house" -> "🏨"; "museum" -> "🏛"; "attraction" -> "🎡"
        "viewpoint" -> "👀"; "monument" -> "🗿"; else -> "🧭"
    }
    tags.has("healthcare") -> tags.getString("healthcare") to "🏥"
    tags.has("leisure") -> tags.getString("leisure") to when (tags.getString("leisure")) {
        "fitness_centre", "sports_centre" -> "🏋️"; "park" -> "🌳"; "garden" -> "🌿"
        "playground" -> "🛝"; "nature_reserve" -> "🌲"; else -> "⚽"
    }
    tags.has("landuse") -> tags.getString("landuse") to when (tags.getString("landuse")) {
        "forest", "grass", "recreation_ground", "village_green" -> "🌳"; else -> "🌍"
    }
    tags.has("natural") -> tags.getString("natural") to when (tags.getString("natural")) {
        "wood", "scrub", "heath" -> "🌲"; "water", "pond", "lake" -> "💧"; else -> "🌿"
    }
    tags.has("place") -> tags.getString("place") to when (tags.getString("place")) {
        "square" -> "⛲"; "neighbourhood", "suburb", "quarter" -> "🏘"; else -> "📍"
    }
    tags.has("office") -> tags.getString("office") to "🏢"
    tags.has("craft") -> tags.getString("craft") to "🛠"
    tags.has("historic") -> tags.getString("historic") to "🏺"
    tags.has("public_transport") -> tags.getString("public_transport") to "🚏"
    tags.has("highway") -> tags.getString("highway") to "🛣"
    tags.has("building") -> "building" to "🏠"
    else -> "" to "📍"
}

private fun isPoi(tags: JSONObject): Boolean =
    listOf("amenity", "shop", "tourism", "healthcare", "leisure", "office", "craft", "historic", "public_transport")
        .any { tags.has(it) } && tags.optString("name").isNotBlank()

private fun parsePoi(o: JSONObject): Poi? {
    val tags = o.optJSONObject("tags") ?: return null
    val name = tags.optString("name").ifBlank { return null }
    val (cat, icon) = categoryOf(tags)
    val lat = o.optDouble("lat", o.optJSONObject("center")?.optDouble("lat", Double.NaN) ?: Double.NaN)
    val lon = o.optDouble("lon", o.optJSONObject("center")?.optDouble("lon", Double.NaN) ?: Double.NaN)
    if (lat.isNaN() || lon.isNaN()) return null
    val addr = listOf(tags.optString("addr:street"), tags.optString("addr:housenumber"))
        .filter { it.isNotEmpty() }.joinToString(" ")
    return Poi(
        id = o.optLong("id", System.nanoTime()),
        name = name, category = cat, icon = icon, lat = lat, lon = lon,
        address = addr, hours = tags.optString("opening_hours"),
        phone = tags.optString("phone").ifBlank { tags.optString("contact:phone") },
        website = tags.optString("website").ifBlank { tags.optString("contact:website") }
    )
}

private suspend fun overpass(query: String): JSONArray = withContext(Dispatchers.IO) {
    val c = URL("https://overpass-api.de/api/interpreter").openConnection()
    c.doOutput = true
    c.connectTimeout = 8000; c.readTimeout = 9000
    c.setRequestProperty("User-Agent", "Renardesk/3.2 (+https://github.com/darkwolf757-bit/Planer)")
    c.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
    JSONObject(c.getInputStream().bufferedReader().readText()).optJSONArray("elements") ?: JSONArray()
}

private fun addrOf(tags: JSONObject): String =
    listOf(tags.optString("addr:street"), tags.optString("addr:housenumber"))
        .filter { it.isNotEmpty() }.joinToString(" ")

suspend fun placeHere(lat: Double, lon: Double): PlaceInfo {
    val key = PoiCache.key(lat, lon)
    PoiCache.get(key)?.let { return it }

    val query = """
        [out:json][timeout:8];
        (
          nwr(around:18,$lat,$lon)["building"];
          nwr(around:30,$lat,$lon)["place"];
          nwr(around:30,$lat,$lon)["highway"~"pedestrian|footway|square"];
          nwr(around:30,$lat,$lon)["leisure"~"park|garden|nature_reserve|playground"];
          nwr(around:30,$lat,$lon)["landuse"~"forest|grass|recreation_ground|village_green"];
          nwr(around:30,$lat,$lon)["natural"~"wood|scrub|water"];
          nwr(around:18,$lat,$lon)["amenity"];
          nwr(around:18,$lat,$lon)["shop"];
          nwr(around:18,$lat,$lon)["tourism"];
          nwr(around:18,$lat,$lon)["healthcare"];
          nwr(around:18,$lat,$lon)["leisure"];
          nwr(around:18,$lat,$lon)["office"];
          nwr(around:18,$lat,$lon)["craft"];
          nwr(around:18,$lat,$lon)["historic"];
          nwr(around:18,$lat,$lon)["public_transport"];
        );
        out center tags 120;
    """.trimIndent()
    val els = overpass(query)

    var title = ""
    var subtitle = ""
    var bestDist = Double.MAX_VALUE
    var houseLat = lat
    var houseLon = lon
    val pois = mutableListOf<Poi>()

    for (i in 0 until els.length()) {
        val o = els.getJSONObject(i)
        val tags = o.optJSONObject("tags") ?: continue
        val nLat = o.optDouble("lat", o.optJSONObject("center")?.optDouble("lat", Double.NaN) ?: Double.NaN)
        val nLon = o.optDouble("lon", o.optJSONObject("center")?.optDouble("lon", Double.NaN) ?: Double.NaN)
        if (nLat.isNaN() || nLon.isNaN()) continue
        val d = Math.hypot(nLat - lat, nLon - lon)
        val name = tags.optString("name")
        val addr = addrOf(tags)

        if (isPoi(tags)) parsePoi(o)?.let { pois += it }

        val kind = when {
            tags.has("place") -> tags.optString("place")
            tags.has("highway") -> tags.optString("highway")
            tags.has("leisure") -> tags.optString("leisure")
            tags.has("landuse") -> tags.optString("landuse")
            tags.has("natural") -> tags.optString("natural")
            tags.has("building") -> "дом"
            tags.has("amenity") -> tags.optString("amenity")
            tags.has("shop") -> tags.optString("shop")
            tags.has("tourism") -> tags.optString("tourism")
            else -> ""
        }
        val candidate = when {
            name.isNotBlank() -> name
            addr.isNotBlank() -> addr
            else -> ""
        }
        if (candidate.isNotBlank() && d < bestDist) {
            bestDist = d
            title = candidate
            subtitle = when (kind) {
                "square" -> "площадь"
                "pedestrian" -> "пешеходная зона"
                "park" -> "парк"
                "garden" -> "сад"
                "nature_reserve" -> "заказник"
                "forest", "wood" -> "лес"
                "grass", "recreation_ground", "village_green" -> "зелёная зона"
                "water", "pond", "lake" -> "водоём"
                "house" -> "дом"
                else -> kind.ifBlank { "здание" }
            }
            houseLat = nLat; houseLon = nLon
            if (name.isNotBlank() && addr.isNotBlank()) title = "$name — $addr"
        }
    }

    var postcode = ""
    runCatching { reverseAddress(lat, lon) }.getOrNull()?.let { a ->
        if (title.isBlank()) title = a.full.ifBlank { a.display }
        if (postcode.isBlank()) postcode = a.postcode
        if (a.street.isNotBlank() && a.house.isNotBlank() && !title.contains(a.house)) {
            title = "${title.ifBlank { "Дом" }} · ${a.street}, ${a.house}"
        }
    }
    if (title.isBlank()) title = "Точка на карте"
    if (subtitle.isBlank()) subtitle = "место"

    if (pois.isEmpty()) {
        pois += Poi(
            id = System.nanoTime(),
            name = title,
            category = subtitle,
            icon = "🏠",
            lat = houseLat,
            lon = houseLon,
            address = title
        )
    }

    val info = PlaceInfo(title, subtitle, postcode, title,
        pois.distinctBy { it.name to it.category }.sortedBy { it.name })
    PoiCache.put(key, info)
    return info
}

suspend fun poisHere(lat: Double, lon: Double): List<Poi> = placeHere(lat, lon).pois

suspend fun buildingsNear(lat: Double, lon: Double): List<Pair<Long, String>> = emptyList()