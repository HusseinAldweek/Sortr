package com.sortr.app.ui.places

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.faces.FaceScanScheduler
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.GroupedCard
import com.sortr.app.ui.design.IconBadge
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.design.PillButton
import com.sortr.app.ui.design.ScreenPadding
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.library.countSummary
import com.sortr.app.ui.permission.MediaPermissions
import com.sortr.app.ui.theme.palette
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.repository.CountryPlaces
import com.sortr.domain.repository.PlacesRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class PlacesViewModel @Inject constructor(
    private val places: PlacesRepository,
    private val scanner: FaceScanScheduler,
) : ViewModel() {

    /** Null while loading. */
    val countries: StateFlow<List<CountryPlaces>?> =
        places.observeCountries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _pending = MutableStateFlow(0)

    /** Photos whose location is still to be read; refreshed while the page is open. */
    val pending: StateFlow<Int> = _pending.asStateFlow()

    fun watchPending() = viewModelScope.launch {
        while (true) {
            _pending.value = places.pending()
            delay(PENDING_REFRESH_MS)
        }
    }

    /** The location permission was just granted: read locations now. */
    fun onLocationAllowed() {
        viewModelScope.launch { scanner.schedule(restart = true) }
    }

    private companion object {
        const val PENDING_REFRESH_MS = 3_000L
    }
}

@Composable
fun PlacesScreen(
    onBack: () -> Unit,
    onOpenFilter: (filterKey: String) -> Unit,
    viewModel: PlacesViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val countries by viewModel.countries.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(MediaPermissions.hasLocationAccess(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        if (granted) viewModel.onLocationAllowed()
    }
    LifecycleResumeEffect(Unit) {
        allowed = MediaPermissions.hasLocationAccess(context)
        val job = viewModel.watchPending()
        onPauseOrDispose { job.cancel() }
    }
    // The first country starts open; the rest are folded.
    var expanded by rememberSaveable { mutableStateOf<List<String>?>(null) }

    LargeTitleScaffold(title = stringResource(R.string.places_title), onBack = onBack) { padding ->
        val list = countries
        LazyColumn(
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (!allowed) {
                item(key = "allow") { AllowCard(onAllow = { launcher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) }) }
            } else if (pending > 0) {
                item(key = "reading") { ReadingCard(pending) }
            }
            when {
                list == null -> item(key = "loading") {
                    Box(Modifier.fillParentMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                list.isEmpty() -> if (allowed && pending == 0) item(key = "empty") {
                    EmptyState(
                        modifier = Modifier.fillParentMaxHeight(0.7f),
                        icon = Icons.Rounded.Place,
                        iconColor = MaterialTheme.palette.green,
                        title = stringResource(R.string.places_empty_title),
                        body = stringResource(R.string.places_empty_body),
                    )
                }
                else -> {
                    val open = expanded ?: listOfNotNull(list.firstOrNull()?.countryCode)
                    items(list, key = { it.countryCode }) { country ->
                        CountryCard(
                            country = country,
                            isOpen = country.countryCode in open,
                            onToggle = {
                                expanded = if (country.countryCode in open) open - country.countryCode else open + country.countryCode
                            },
                            onOpenFilter = onOpenFilter,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllowCard(onAllow: () -> Unit) {
    GroupedCard {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Place, MaterialTheme.palette.green, size = 44.dp, shape = CircleShape)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.places_allow_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.places_allow_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            PillButton(text = stringResource(R.string.places_allow), onClick = onAllow, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ReadingCard(pending: Int) {
    GroupedCard {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.width(14.dp))
            Text(stringResource(R.string.places_reading, formatCount(pending)), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CountryCard(
    country: CountryPlaces,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onOpenFilter: (String) -> Unit,
) {
    val rotation by animateFloatAsState(if (isOpen) 180f else 0f, label = "chevron")
    val cities = country.cities.count { it.cityId != null }
    GroupedCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Text(flagOf(country.countryCode), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(country.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = countSummary(country.count, country.toReview) +
                        if (cities > 0) " · " + pluralStringResource(R.plurals.places_cities, cities, formatCount(cities)) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TintedButton(
                text = stringResource(R.string.action_view),
                onClick = { onOpenFilter(SessionFilter.Place(country.countryCode).key) },
                compact = true,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.rotate(rotation),
            )
        }
        AnimatedVisibility(visible = isOpen) {
            Column {
                country.cities.forEach { city ->
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.palette.separator, modifier = Modifier.padding(start = 16.dp))
                    ListRow(
                        title = city.name.ifEmpty { stringResource(R.string.places_elsewhere, country.name) },
                        subtitle = pluralStringResource(R.plurals.count_items, city.count, formatCount(city.count)),
                        value = if (city.toReview > 0) formatCount(city.toReview) else null,
                        trailing = if (city.toReview == 0) {
                            { Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.palette.green) }
                        } else {
                            null
                        },
                        onClick = {
                            onOpenFilter(SessionFilter.Place(country.countryCode, city.cityId ?: SessionFilter.Place.NO_CITY).key)
                        },
                    )
                }
            }
        }
    }
}

/** The country's flag, made from its two-letter code (regional indicator letters). */
private fun flagOf(code: String): String =
    if (code.length == 2 && code.all { it in 'A'..'Z' }) {
        code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    } else {
        "🌍"
    }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PlacesEntryPoint {
    fun places(): PlacesRepository
}

/** "Amman, Jordan" for a photo or a Places page, in the app's language; null until known. */
@Composable
fun rememberPlaceName(countryCode: String?, cityId: Int?): String? {
    val context = LocalContext.current.applicationContext
    val places = remember { EntryPointAccessors.fromApplication(context, PlacesEntryPoint::class.java).places() }
    val locale = LocalConfiguration.current.locales[0]
    return produceState<String?>(null, countryCode, cityId, locale) {
        value = countryCode?.let { places.placeName(it, cityId) }
    }.value
}
