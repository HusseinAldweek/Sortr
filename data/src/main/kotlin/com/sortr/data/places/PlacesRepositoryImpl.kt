package com.sortr.data.places

import com.sortr.data.db.SortrDatabase
import com.sortr.domain.repository.CountryPlaces
import com.sortr.domain.repository.PlaceCount
import com.sortr.domain.repository.PlacesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.Collator
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlacesRepositoryImpl @Inject constructor(
    db: SortrDatabase,
    private val names: PlaceNames,
    private val indexer: LocationIndexer,
) : PlacesRepository {
    private val libraryDao = db.libraryDao()

    override fun observeCountries(): Flow<List<CountryPlaces>> = libraryDao.observePlaceCounts().map { rows ->
        val collator = Collator.getInstance()
        rows.groupBy { it.countryCode }.map { (country, cities) ->
            CountryPlaces(
                countryCode = country,
                name = names.countryName(country),
                count = cities.sumOf { it.count },
                toReview = cities.sumOf { it.toReview },
                cities = cities.map { row ->
                    val city = row.cityId?.let(names.index::city)
                    PlaceCount(
                        countryCode = country,
                        cityId = city?.id,
                        name = city?.let(names::cityName).orEmpty(),
                        count = row.count,
                        toReview = row.toReview,
                    )
                }
                    // Photos outside any city ("elsewhere") go last; the rest most photos first.
                    .sortedWith(compareBy<PlaceCount> { it.cityId == null }.thenByDescending { it.count }.thenComparator { a, b -> collator.compare(a.name, b.name) }),
            )
        }.sortedWith(compareByDescending<CountryPlaces> { it.count }.thenComparator { a, b -> collator.compare(a.name, b.name) })
    }.flowOn(Dispatchers.Default)

    override suspend fun placeName(countryCode: String, cityId: Int?): String =
        withContext(Dispatchers.Default) { names.placeName(countryCode, cityId) }

    override suspend fun pending(): Int = indexer.pending()
}
