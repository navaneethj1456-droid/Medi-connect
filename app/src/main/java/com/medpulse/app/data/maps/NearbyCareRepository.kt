package com.medpulse.app.data.maps

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class CarePlaceType {
    MEDICAL_SHOP,
    HOSPITAL
}

data class NearbyCarePlace(
    val id: String,
    val name: String,
    val type: CarePlaceType,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val phone: String?,
    val openingHours: String?,
    val distanceKm: Double
)

data class GeocodedArea(
    val latitude: Double,
    val longitude: Double,
    val label: String
)

object NearbyCareRepository {

    private val jsonParser = Json { ignoreUnknownKeys = true }

    suspend fun geocodeArea(query: String): Result<GeocodedArea> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            // Try Photon first (fast), fall back to Nominatim
            val photonAttempt = runCatching {
                val body = httpGet("https://photon.komoot.io/api/?q=$encoded&limit=1")
                val root = jsonParser.parseToJsonElement(body).jsonObject
                val features = root["features"]?.jsonArray ?: error("No results")
                require(features.isNotEmpty()) { "Location '$query' not found." }
                val first = features[0].jsonObject
                val coords = first["geometry"]?.jsonObject?.get("coordinates")?.jsonArray
                    ?: error("Missing coordinates")
                val props = first["properties"]?.jsonObject
                val labelParts = listOfNotNull(
                    props?.stringField("name")?.takeIf { it.isNotBlank() },
                    props?.stringField("city")?.takeIf { it.isNotBlank() },
                    props?.stringField("state")?.takeIf { it.isNotBlank() }
                ).distinct()
                GeocodedArea(
                    latitude = coords[1].jsonPrimitive.doubleOrNull ?: error("Bad lat"),
                    longitude = coords[0].jsonPrimitive.doubleOrNull ?: error("Bad lon"),
                    label = labelParts.joinToString(", ").ifBlank { query }
                )
            }
            if (photonAttempt.isSuccess) return@runCatching photonAttempt.getOrThrow()

            val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=$encoded"
            val body = httpGet(url)
            val arr = jsonParser.parseToJsonElement(body).jsonArray
            require(arr.isNotEmpty()) { "Location '$query' not found." }
            val first = arr[0].jsonObject
            GeocodedArea(
                latitude = first.stringField("lat").toDouble(),
                longitude = first.stringField("lon").toDouble(),
                label = first.stringField("display_name").ifBlank { query }
            )
        }
    }

    suspend fun reverseGeocodeArea(latitude: Double, longitude: Double): String? = withContext(Dispatchers.IO) {
        runCatching {
            val body = httpGet("https://photon.komoot.io/reverse?lat=$latitude&lon=$longitude")
            val root = jsonParser.parseToJsonElement(body).jsonObject
            val first = root["features"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
            val props = first["properties"]?.jsonObject ?: return@runCatching null
            listOf(
                props.stringField("district"),
                props.stringField("locality"),
                props.stringField("city"),
                props.stringField("county")
            ).firstOrNull { it.isNotBlank() }
                ?.let { area ->
                    val city = props.stringField("city")
                    if (city.isNotBlank() && !area.equals(city, ignoreCase = true)) "$area, $city"
                    else area
                }
        }.getOrNull()
    }

    suspend fun fetchNearbyPlaces(
        latitude: Double,
        longitude: Double
    ): Result<List<NearbyCarePlace>> = withContext(Dispatchers.IO) {
        runCatching {
            val initial = queryFastSources(latitude, longitude, deltaDeg = 0.08)
            val combined = if (initial.size < 6) {
                val wider = queryFastSources(latitude, longitude, deltaDeg = 0.18)
                (initial + wider)
            } else {
                initial
            }
            deduplicateAndSort(combined)
        }
    }

    private suspend fun queryFastSources(
        latitude: Double,
        longitude: Double,
        deltaDeg: Double
    ): List<NearbyCarePlace> = coroutineScope {
        val minLon = longitude - deltaDeg
        val maxLon = longitude + deltaDeg
        val minLat = latitude - deltaDeg
        val maxLat = latitude + deltaDeg

        val photonBbox = "$minLon,$minLat,$maxLon,$maxLat"
        val nominatimViewbox = "$minLon,$maxLat,$maxLon,$minLat"

        val photonPharmDeferred = async {
            runCatching {
                val url = "https://photon.komoot.io/api/?q=pharmacy&osm_tag=amenity:pharmacy&lat=$latitude&lon=$longitude&bbox=$photonBbox&limit=25"
                parsePhotonResponse(httpGet(url), CarePlaceType.MEDICAL_SHOP, latitude, longitude)
            }.getOrDefault(emptyList())
        }
        val photonMedDeferred = async {
            runCatching {
                val url = "https://photon.komoot.io/api/?q=medical&osm_tag=amenity:pharmacy&lat=$latitude&lon=$longitude&bbox=$photonBbox&limit=25"
                parsePhotonResponse(httpGet(url), CarePlaceType.MEDICAL_SHOP, latitude, longitude)
            }.getOrDefault(emptyList())
        }
        val photonHospDeferred = async {
            runCatching {
                val url = "https://photon.komoot.io/api/?q=hospital&osm_tag=amenity:hospital&lat=$latitude&lon=$longitude&bbox=$photonBbox&limit=25"
                parsePhotonResponse(httpGet(url), CarePlaceType.HOSPITAL, latitude, longitude)
            }.getOrDefault(emptyList())
        }
        val photonClinicDeferred = async {
            runCatching {
                val url = "https://photon.komoot.io/api/?q=clinic&osm_tag=amenity:clinic&lat=$latitude&lon=$longitude&bbox=$photonBbox&limit=20"
                parsePhotonResponse(httpGet(url), CarePlaceType.HOSPITAL, latitude, longitude)
            }.getOrDefault(emptyList())
        }
        val nomPharmDeferred = async {
            runCatching {
                val url = "https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&limit=25&bounded=1&viewbox=$nominatimViewbox&q=pharmacy"
                parseNominatimSearchPlaces(httpGet(url), CarePlaceType.MEDICAL_SHOP, latitude, longitude)
            }.getOrDefault(emptyList())
        }
        val nomHospDeferred = async {
            runCatching {
                val url = "https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&limit=25&bounded=1&viewbox=$nominatimViewbox&q=hospital"
                parseNominatimSearchPlaces(httpGet(url), CarePlaceType.HOSPITAL, latitude, longitude)
            }.getOrDefault(emptyList())
        }

        val all = photonPharmDeferred.await() +
            photonMedDeferred.await() +
            photonHospDeferred.await() +
            photonClinicDeferred.await() +
            nomPharmDeferred.await() +
            nomHospDeferred.await()

        deduplicateAndSort(all)
    }

    fun parsePhotonResponse(
        rawJson: String,
        fallbackType: CarePlaceType,
        originLat: Double,
        originLon: Double
    ): List<NearbyCarePlace> {
        val root = jsonParser.parseToJsonElement(rawJson).jsonObject
        val features = root["features"]?.jsonArray ?: return emptyList()
        val results = mutableListOf<NearbyCarePlace>()

        for (i in features.indices) {
            val feat = features[i].jsonObject
            val props = feat["properties"]?.jsonObject ?: continue
            val coords = feat["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: continue
            if (coords.size < 2) continue

            val lon = coords[0].jsonPrimitive.doubleOrNull ?: continue
            val lat = coords[1].jsonPrimitive.doubleOrNull ?: continue
            val osmVal = props.stringField("osm_value").lowercase()

            val placeType = when (osmVal) {
                "pharmacy", "chemist" -> CarePlaceType.MEDICAL_SHOP
                "hospital", "clinic", "doctors" -> CarePlaceType.HOSPITAL
                else -> fallbackType
            }

            val defaultName = if (placeType == CarePlaceType.MEDICAL_SHOP) {
                "Medical Shop / Pharmacy"
            } else {
                "Hospital / Clinic"
            }
            val name = props.stringField("name").ifBlank { defaultName }

            val addressParts = listOf(
                props.stringField("street"),
                props.stringField("locality"),
                props.stringField("district"),
                props.stringField("city")
            ).filter { it.isNotBlank() }.distinct()
            val address = addressParts.joinToString(", ").ifBlank {
                if (placeType == CarePlaceType.MEDICAL_SHOP) "Pharmacy" else "Hospital"
            }

            val osmType = props.stringField("osm_type").ifBlank { "N" }
            val osmId = props["osm_id"]?.jsonPrimitive?.longOrNull ?: i.toLong()
            val distKm = haversineKm(originLat, originLon, lat, lon)

            results.add(
                NearbyCarePlace(
                    id = "ph_${osmType}_$osmId",
                    name = name,
                    type = placeType,
                    latitude = lat,
                    longitude = lon,
                    address = address,
                    phone = null,
                    openingHours = null,
                    distanceKm = distKm
                )
            )
        }
        return results
    }

    fun parseNominatimSearchPlaces(
        rawJson: String,
        type: CarePlaceType,
        originLat: Double,
        originLon: Double
    ): List<NearbyCarePlace> {
        val arr = jsonParser.parseToJsonElement(rawJson).jsonArray
        val results = mutableListOf<NearbyCarePlace>()
        for (i in arr.indices) {
            val obj = arr[i].jsonObject
            val lat = obj.stringField("lat").toDoubleOrNull() ?: continue
            val lon = obj.stringField("lon").toDoubleOrNull() ?: continue
            val displayName = obj.stringField("display_name")
            val name = obj.stringField("name").ifBlank {
                displayName.substringBefore(",").trim().ifBlank {
                    if (type == CarePlaceType.MEDICAL_SHOP) "Medical Shop / Pharmacy" else "Hospital / Clinic"
                }
            }
            val address = displayName.substringAfter(",", "")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(3)
                .joinToString(", ")
                .ifBlank { displayName }
            val distKm = haversineKm(originLat, originLon, lat, lon)
            val idVal = obj["place_id"]?.jsonPrimitive?.longOrNull ?: i.toLong()
            results.add(
                NearbyCarePlace(
                    id = "nom_${type.name}_$idVal",
                    name = name,
                    type = type,
                    latitude = lat,
                    longitude = lon,
                    address = address,
                    phone = null,
                    openingHours = null,
                    distanceKm = distKm
                )
            )
        }
        return results
    }

    fun parseOverpassResponse(
        rawJson: String,
        originLat: Double,
        originLon: Double
    ): List<NearbyCarePlace> {
        val root = jsonParser.parseToJsonElement(rawJson).jsonObject
        val elements = root["elements"]?.jsonArray ?: return emptyList()
        val results = mutableListOf<NearbyCarePlace>()

        for (i in elements.indices) {
            val el = elements[i].jsonObject
            val tags = el["tags"]?.jsonObject ?: continue
            val amenity = tags.stringField("amenity").lowercase()
            val shop = tags.stringField("shop").lowercase()
            val placeType = when {
                amenity == "pharmacy" || shop == "chemist" || shop == "pharmacy" -> CarePlaceType.MEDICAL_SHOP
                amenity == "hospital" || amenity == "clinic" || amenity == "doctors" -> CarePlaceType.HOSPITAL
                else -> continue
            }

            val center = el["center"]?.jsonObject
            val lat = el.doubleField("lat") ?: center?.doubleField("lat") ?: continue
            val lon = el.doubleField("lon") ?: center?.doubleField("lon") ?: continue

            val defaultName = if (placeType == CarePlaceType.MEDICAL_SHOP) {
                "Medical Shop / Pharmacy"
            } else {
                "Hospital / Clinic"
            }
            val name = tags.stringField("name").ifBlank { defaultName }

            val addressParts = listOf(
                tags.stringField("addr:housename"),
                tags.stringField("addr:street"),
                tags.stringField("addr:suburb"),
                tags.stringField("addr:city")
            ).filter { it.isNotBlank() }
            val fullAddr = tags.stringField("addr:full")
                .ifBlank { addressParts.joinToString(", ") }
                .ifBlank {
                    when {
                        amenity.isNotBlank() -> amenity.replaceFirstChar { it.uppercase() }
                        else -> "Medical Store"
                    }
                }

            val phone = tags.stringField("phone")
                .ifBlank { tags.stringField("contact:phone") }
                .ifBlank { null }

            val hours = tags.stringField("opening_hours").ifBlank { null }
            val distKm = haversineKm(originLat, originLon, lat, lon)
            val idVal = el["id"]?.jsonPrimitive?.longOrNull ?: i.toLong()

            results.add(
                NearbyCarePlace(
                    id = "${el.stringField("type").ifBlank { "node" }}_$idVal",
                    name = name,
                    type = placeType,
                    latitude = lat,
                    longitude = lon,
                    address = fullAddr,
                    phone = phone,
                    openingHours = hours,
                    distanceKm = distKm
                )
            )
        }

        return deduplicateAndSort(results)
    }

    private fun deduplicateAndSort(items: List<NearbyCarePlace>): List<NearbyCarePlace> {
        return items
            .distinctBy { "${it.name.lowercase().trim()}_${"%.3f".format(it.latitude)}_${"%.3f".format(it.longitude)}" }
            .sortedBy { it.distanceKm }
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    private fun JsonObject.stringField(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.doubleField(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "MediConnectAndroid/1.0")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("HTTP $code: ${text.take(120)}")
            }
            text
        } finally {
            conn.disconnect()
        }
    }
}
