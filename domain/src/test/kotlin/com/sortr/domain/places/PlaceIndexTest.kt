package com.sortr.domain.places

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaceIndexTest {

    private val amman = City(250441, 31.9552, 35.9450, "JO", "Amman", "عمان", population = 1_275_857)
    private val zarqa = City(250090, 32.0728, 36.0880, "JO", "Zarqa", "الزرقاء", population = 792_665)
    private val paris = City(2988507, 48.8534, 2.3488, "FR", "Paris", "باريس", population = 2_138_551)
    private val neuilly = City(2990611, 48.8846, 2.2696, "FR", "Neuilly-sur-Seine", null, population = 61_300)
    private val edge = City(1, -16.8, 179.9, "FJ", "Edge", null)
    private val index = PlaceIndex(listOf(amman, zarqa, paris, neuilly, edge))

    @Test
    fun `a point in a city finds that city`() {
        assertEquals(amman, index.lookup(31.95, 35.93)?.city)
        assertEquals(zarqa, index.lookup(32.06, 36.09)?.city)
        assertEquals(paris, index.lookup(48.86, 2.29)?.city)
    }

    @Test
    fun `big cities reach further than the small towns next to them`() {
        // The Eiffel Tower is 3.4 km from Neuilly's centre and 4.2 km from Paris'.
        assertEquals(paris, index.lookup(48.8584, 2.2945)?.city)
        // Neuilly's own town hall is still Neuilly.
        assertEquals(neuilly, index.lookup(48.8848, 2.2690)?.city)
    }

    @Test
    fun `far from every city gives just the country, and the open sea nothing`() {
        // About 100 km east of Zarqa, in the desert.
        val desert = index.lookup(32.1, 37.15)
        assertEquals("JO", desert?.countryCode)
        assertNull(desert?.city)
        assertNull(index.lookup(40.0, -40.0))
    }

    @Test
    fun `lookups work across the date line`() {
        // Just across the line, at −179.95°, the city at +179.9° is 16 km away.
        assertEquals(edge, index.lookup(-16.8, -179.95)?.city)
    }

    @Test
    fun `no-fix locations are ignored`() {
        assertNull(index.lookup(0.0, 0.0))
        assertNull(index.lookup(95.0, 10.0))
    }

    @Test
    fun `distances are right`() {
        val km = PlaceIndex.distanceKm(amman.latitude, amman.longitude, paris.latitude, paris.longitude)
        assertTrue(km in 3300.0..3500.0, "Amman to Paris was $km km")
    }

    @Test
    fun `the bundled list parses`() {
        val cities = PlaceIndex.parse(sequenceOf("250441\t319552\t359450\tJO\tAmman\tعمان\t1275857", "1\t0\t0\tXX\tNowhere\t", "broken"))
        assertEquals(2, cities.size)
        assertEquals("عمان", cities[0].arabicName)
        assertNull(cities[1].arabicName)
        assertEquals(31.9552, cities[0].latitude)
        assertEquals(1_275_857, cities[0].population)
        assertEquals(0, cities[1].population)
    }

    @Test
    fun `video locations parse`() {
        assertEquals(31.9539 to 35.9106, Iso6709.parse("+31.9539+035.9106/"))
        assertEquals(-33.8688 to 151.2093, Iso6709.parse("-33.8688+151.2093+012.000/"))
        assertNull(Iso6709.parse("+00.0000+000.0000/"))
        assertNull(Iso6709.parse("nonsense"))
        assertNull(Iso6709.parse(null))
    }
}

class PlaceTextTest {
    @Test
    fun `search text ignores case and Arabic marks`() {
        assertEquals("عمان الاردن amman", PlaceText.normalize("عمّان  الأردن Amman"))
        assertEquals(listOf("عمان", "paris"), PlaceText.words("عمّان, Paris!"))
        assertEquals(" az zarqa jordan الزرقاء ", PlaceText.searchText(listOf("Az-Zarqa", "Jordan", "الزرقاء", "Jordan")))
    }
}
