package com.sortr.data.db

import com.sortr.domain.model.SessionFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoreLikeThisQueryTest {

    @Test
    fun `photos come most alike first`() {
        val sql = SessionQueries.browse(SessionFilter.MoreLikeThis(7, listOf(7, 31, 12))).sql
        assertTrue("mediaStoreId IN (7,31,12)" in sql, sql)
        assertTrue(sql.endsWith("ORDER BY CASE mediaStoreId WHEN 7 THEN 0 WHEN 31 THEN 1 WHEN 12 THEN 2 END"), sql)
        assertFalse(SessionQueries.isDateOrdered(SessionFilter.MoreLikeThis(7, listOf(7, 31))))
    }

    @Test
    fun `nothing is shown before the matches are worked out`() {
        val query = SessionQueries.browse(SessionFilter.MoreLikeThis(7))
        assertTrue("AND (0)" in query.sql, query.sql)
        assertEquals(0, query.argCount)
    }
}
