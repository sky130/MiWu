package miwu.miot.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UtilsTest {
    @Test
    fun extractsJsonFromPassportMarkers() {
        assertEquals(
            "{\"code\":0}",
            "&&&START&&&{\"code\":0}&&&END&&&".removePrefix(),
        )
    }

    @Test
    fun acceptsPlainJson() {
        assertEquals("{\"code\":0}", " {\"code\":0} ".removePrefix())
    }

    @Test
    fun rejectsResponsesWithoutJsonObject() {
        assertFailsWith<IllegalArgumentException> { "login failed".removePrefix() }
    }
}
