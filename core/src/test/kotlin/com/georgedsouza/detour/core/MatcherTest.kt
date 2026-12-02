package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MatcherTest {

    private val work = Group(id = "work", blockedItems = listOf(BlockedItem.PresetItem(Preset.YOUTUBE)))

    @Test
    fun `a preset blocks both the app and its sites, with the matching rule`() {
        val app = Matcher.match(Target.App("com.google.android.youtube"), listOf(work))
        val site = Matcher.match(Target.Site("m.youtube.com"), listOf(work))

        assertEquals(Match(work, BlockedItem.PresetItem(Preset.YOUTUBE)), app)
        assertEquals(Match(work, BlockedItem.PresetItem(Preset.YOUTUBE)), site)
    }

    @Test
    fun `a custom domain covers its subdomains but not lookalike domains`() {
        val news = Group(id = "news", blockedItems = listOf(BlockedItem.Domain("ycombinator.com")))

        assertEquals("news", Matcher.match(Target.Site("news.ycombinator.com"), listOf(news))?.group?.id)
        assertNull(Matcher.match(Target.Site("notycombinator.com"), listOf(news)))
        assertNull(Matcher.match(Target.App("com.instagram.android"), listOf(news)))
    }
}
