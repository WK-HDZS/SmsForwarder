package cn.ppps.forwarder.database.repository

import cn.ppps.forwarder.database.ext.ConvertersSenderList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SenderRepositoryOrderingTest {
    @Test
    fun orderUsesCompleteIdsInsteadOfSubstringMatches() {
        val order = SenderRepository.orderIds(listOf(1, 11, 2))

        assertEquals(0, order[1L])
        assertEquals(1, order[11L])
        assertEquals(2, order[2L])
    }

    @Test
    fun malformedListRejectsAllTokens() {
        assertNull(ConvertersSenderList.parseIds("1, nope, 11"))
        assertNull(ConvertersSenderList.parseIds("1,,11"))
        assertNull(ConvertersSenderList.parseIds("1,0,11"))
        assertEquals(listOf(1L, 1L), ConvertersSenderList.parseIds("1,1"))
        assertEquals(emptyList<Long>(), ConvertersSenderList.parseIds("  "))
        assertEquals(listOf(1L, 11L), ConvertersSenderList.parseIds("1, 11"))
    }
}
