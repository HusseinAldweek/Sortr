package com.sortr.data.places

import android.content.Context
import android.util.Log
import com.sortr.domain.places.City
import com.sortr.domain.places.PlaceIndex
import com.sortr.domain.places.PlaceMatch
import com.sortr.domain.places.PlaceText
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The bundled list of cities (GeoNames, CC BY 4.0) and the names of places in the app's
 * language. Country names come from Android's own translations; city names are GeoNames'
 * English names, or their Arabic names in Arabic when GeoNames has one.
 */
@Singleton
class PlaceNames @Inject constructor(@ApplicationContext private val context: Context) {

    /** Loaded on first use (about 32,000 cities, a fraction of a second), off the main thread. */
    val index: PlaceIndex by lazy {
        val cities = runCatching {
            context.assets.open(ASSET).use { raw ->
                raw.bufferedReader(Charsets.UTF_8).useLines { PlaceIndex.parse(it) }
            }
        }.onFailure { Log.w(TAG, "Couldn't read the city list", it) }.getOrDefault(emptyList())
        PlaceIndex(cities)
    }

    fun lookup(latitude: Double, longitude: Double): PlaceMatch? = index.lookup(latitude, longitude)

    fun countryName(code: String, locale: Locale = Locale.getDefault()): String =
        runCatching { Locale.Builder().setRegion(code).build().getDisplayCountry(locale) }.getOrNull()
            ?.takeIf { it.isNotBlank() && it != code } ?: code

    fun cityName(city: City, locale: Locale = Locale.getDefault()): String =
        if (locale.language == "ar") city.arabicName ?: city.name else city.name

    /** "Amman, Jordan" (or "عمّان، الأردن"), "Jordan" without a city. */
    fun placeName(countryCode: String, cityId: Int?, locale: Locale = Locale.getDefault()): String {
        val country = countryName(countryCode, locale)
        val city = cityId?.let(index::city) ?: return country
        val separator = if (locale.language == "ar") "، " else ", "
        return cityName(city, locale) + separator + country
    }

    /** Every name a photo taken at [match] could be searched by, in English and Arabic. */
    fun searchText(match: PlaceMatch): String = PlaceText.searchText(
        listOfNotNull(
            match.city?.name,
            match.city?.arabicName,
            countryName(match.countryCode, Locale.ENGLISH),
            countryName(match.countryCode, ARABIC),
        ),
    )

    private companion object {
        const val TAG = "PlaceNames"
        const val ASSET = "places/cities.tsv"
        val ARABIC: Locale = Locale.forLanguageTag("ar")
    }
}
