package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LogAnonymiserTest {

    @Test
    fun `sites and apps get stable placeholders, everything else stays`() {
        val anonymiser = LogAnonymiser(keepPrefixes = listOf("com.georgedsouza.detour"))
        val lines = listOf(
            "2026-12-04 10:58:50.190 INFO  Blocker    BLOCKED com.google.android.youtube (Test · preset YouTube) until 2026-12-04T11:03:41",
            "2026-12-04 11:00:18.859 INFO  Blocker    BLOCKED www.example.com in com.android.chrome (Test · domain example.com)",
            "2026-12-04 11:00:19.000 INFO  Blocker    allowed com.google.android.youtube",
            "2026-12-04 11:00:20.000 WARN  Browser    Address bar not found in com.android.chrome v131.0",
            "    at com.georgedsouza.detour.blocking.BlockActivity.onCreate(BlockActivity.kt:42)",
        )

        val result = lines.map(anonymiser::anonymise)

        assertEquals("2026-12-04 10:58:50.190 INFO  Blocker    BLOCKED app#1 (Test · preset YouTube) until 2026-12-04T11:03:41", result[0])
        assertEquals("2026-12-04 11:00:18.859 INFO  Blocker    BLOCKED site#1 in app#2 (Test · domain site#2)", result[1])
        assertEquals("2026-12-04 11:00:19.000 INFO  Blocker    allowed app#1", result[2])
        assertEquals("2026-12-04 11:00:20.000 WARN  Browser    Address bar not found in app#2 v131.0", result[3])
        assertEquals(lines[4], result[4])
    }
}
