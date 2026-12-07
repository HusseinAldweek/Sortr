package com.sortr.domain.repository

import kotlinx.coroutines.flow.Flow

/** A city (or "elsewhere in the country" when [cityId] is null) and how many photos were taken there. */
data class PlaceCount(val countryCode: String, val cityId: Int?, val name: String, val count: Int, val toReview: Int)

/** A country with its photo count and its cities, most photos first. */
data class CountryPlaces(
    val countryCode: String,
    val name: String,
    val count: Int,
    val toReview: Int,
    val cities: List<PlaceCount>,
)

/** Where photos were taken, worked out on the phone from the locations saved in them. */
interface PlacesRepository {
    /** Countries, most photos first. Photos in the Trash or the vault aren't counted. */
    fun observeCountries(): Flow<List<CountryPlaces>>

    /** "Amman, Jordan", "Jordan", in the app's language. */
    suspend fun placeName(countryCode: String, cityId: Int?): String

    /** Photos and videos whose location hasn't been read yet. */
    suspend fun pending(): Int
}
