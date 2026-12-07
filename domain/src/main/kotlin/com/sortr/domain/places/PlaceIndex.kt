package com.sortr.domain.places

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sqrt

/** A town or city from the bundled list (GeoNames, places with 15,000+ people). */
class City(
    val id: Int,
    val latitude: Double,
    val longitude: Double,
    /** ISO 3166 two-letter country code, e.g. "JO". */
    val countryCode: String,
    val name: String,
    /** Arabic name, when GeoNames has one. */
    val arabicName: String?,
    val population: Int = 0,
) {
    /** Roughly how far the city reaches from its centre: big cities cover more ground. */
    val radiusKm: Double = (PlaceIndex.KM_PER_ROOT_PERSON * sqrt(population.toDouble())).coerceAtMost(PlaceIndex.MAX_RADIUS_KM)
}

/** Where a photo was taken: always a country; a city when one is close enough. */
data class PlaceMatch(val countryCode: String, val city: City?)

/**
 * Finds the city a point belongs to, fully offline. Distances are measured to each city's edge
 * rather than its centre, so the Eiffel Tower is in Paris, not in the smaller Neuilly next door,
 * whose centre is a little closer. Cities are kept in a 1° grid, so a lookup only looks at the
 * few cells around the point.
 */
class PlaceIndex(cities: List<City>) {
    private val byCell: Map<Long, List<City>> = cities.groupBy { cell(floor(it.latitude).toInt(), floor(it.longitude).toInt()) }
    private val byId: Map<Int, City> = cities.associateBy { it.id }

    val size: Int get() = byId.size

    fun city(id: Int): City? = byId[id]

    /**
     * The place for a point. Within [MAX_CITY_KM] of a city, that city; further out, only the
     * country of the nearest city found within [MAX_COUNTRY_KM]. Null in the open sea or for
     * a point that isn't a real location.
     */
    fun lookup(latitude: Double, longitude: Double): PlaceMatch? {
        if (!isValid(latitude, longitude)) return null
        val lat = floor(latitude).toInt()
        val lon = floor(longitude).toInt()
        var best: City? = null
        var bestScore = Double.MAX_VALUE
        var bestKm = Double.MAX_VALUE
        // Cells up to SEARCH_CELLS away: about 330 km at the equator, more than enough for MAX_COUNTRY_KM.
        for (dLat in -SEARCH_CELLS..SEARCH_CELLS) {
            for (dLon in -SEARCH_CELLS..SEARCH_CELLS) {
                val cellLat = lat + dLat
                if (cellLat !in -90..89) continue
                val cellLon = Math.floorMod(lon + dLon + 180, 360) - 180
                for (city in byCell[cell(cellLat, cellLon)].orEmpty()) {
                    val km = distanceKm(latitude, longitude, city.latitude, city.longitude)
                    val score = km - city.radiusKm
                    if (score < bestScore) {
                        bestScore = score
                        bestKm = km
                        best = city
                    }
                }
            }
        }
        val nearest = best ?: return null
        return when {
            bestKm <= MAX_CITY_KM -> PlaceMatch(nearest.countryCode, nearest)
            bestKm <= MAX_COUNTRY_KM -> PlaceMatch(nearest.countryCode, null)
            else -> null
        }
    }

    companion object {
        const val MAX_CITY_KM = 50.0
        const val MAX_COUNTRY_KM = 150.0

        /** Paris (2.1 million people) reaches about 7 km, a town of 60,000 about 1.2 km. */
        const val KM_PER_ROOT_PERSON = 0.005
        const val MAX_RADIUS_KM = 15.0
        private const val SEARCH_CELLS = 3
        private const val EARTH_KM = 6371.0

        /** Cameras write 0,0 when they had no fix; treat it as no location. */
        fun isValid(latitude: Double, longitude: Double): Boolean =
            latitude in -90.0..90.0 && longitude in -180.0..180.0 && !(latitude == 0.0 && longitude == 0.0) &&
                !latitude.isNaN() && !longitude.isNaN()

        fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val p1 = Math.toRadians(lat1)
            val p2 = Math.toRadians(lat2)
            val dp = p2 - p1
            val dl = Math.toRadians(lon2 - lon1)
            val h = sin2(dp / 2) + cos(p1) * cos(p2) * sin2(dl / 2)
            return 2 * EARTH_KM * asin(sqrt(h.coerceIn(0.0, 1.0)))
        }

        private fun sin2(x: Double): Double = kotlin.math.sin(x).let { it * it }

        private fun cell(lat: Int, lon: Int): Long = lat.toLong() * 1000 + lon

        /**
         * Reads the bundled list: one city per line, tab-separated: id, latitude, longitude
         * (both × 10,000), country code, name, Arabic name (may be empty), population.
         */
        fun parse(lines: Sequence<String>): List<City> = lines.mapNotNull { line ->
            val parts = line.trimEnd('\r').split('\t')
            if (parts.size < 5) return@mapNotNull null
            City(
                id = parts[0].toIntOrNull() ?: return@mapNotNull null,
                latitude = (parts[1].toIntOrNull() ?: return@mapNotNull null) / 10_000.0,
                longitude = (parts[2].toIntOrNull() ?: return@mapNotNull null) / 10_000.0,
                countryCode = parts[3],
                name = parts[4],
                arabicName = parts.getOrNull(5)?.takeIf { it.isNotBlank() },
                population = parts.getOrNull(6)?.toIntOrNull() ?: 0,
            )
        }.toList()
    }
}

/** Parses the location Android stores for videos, ISO 6709 like "+31.9539+035.9106/" or "+31.9539+035.9106+780.5/". */
object Iso6709 {
    private val pattern = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

    fun parse(text: String?): Pair<Double, Double>? {
        val match = pattern.find(text?.trim() ?: return null) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        return (lat to lon).takeIf { PlaceIndex.isValid(lat, lon) }
    }
}

/**
 * Place names as stored for searching: lower case, Arabic vowel marks removed and the forms of
 * alef made one, so "عمان" finds "عمّان" and "paris" finds "Paris".
 */
object PlaceText {
    private val MARKS = Regex("[ً-ْٰـ]")
    private val SPACES = Regex("""\s+""")
    private val WORD = Regex("""[\p{L}\p{N}]+""")

    fun normalize(text: String): String = text.lowercase(java.util.Locale.ROOT)
        .replace(MARKS, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace(SPACES, " ")
        .trim()

    /** What's stored for a photo: every word of [names], with a space before and after each. */
    fun searchText(names: List<String>): String =
        names.flatMap { name -> WORD.findAll(normalize(name)).map { it.value }.toList() }.distinct().joinToString(" ", prefix = " ", postfix = " ")

    /** The words of a search, normalised the same way; at most eight. */
    fun words(query: String): List<String> = WORD.findAll(normalize(query)).map { it.value }.take(8).toList()
}
