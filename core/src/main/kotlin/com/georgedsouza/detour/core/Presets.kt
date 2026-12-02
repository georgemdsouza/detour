package com.georgedsouza.detour.core

/**
 * Well-known apps: ticking one blocks both its app package(s) and its sites.
 * Kept in code, not the database, so package or domain changes ship with an update.
 */
enum class Preset(val packages: Set<String>, val domains: Set<String>) {
    INSTAGRAM(setOf("com.instagram.android"), setOf("instagram.com")),
    FACEBOOK(setOf("com.facebook.katana", "com.facebook.lite"), setOf("facebook.com", "fb.com", "fb.watch")),
    YOUTUBE(setOf("com.google.android.youtube"), setOf("youtube.com", "youtu.be")),
    X(setOf("com.twitter.android"), setOf("x.com", "twitter.com")),
    REDDIT(setOf("com.reddit.frontpage"), setOf("reddit.com", "redd.it")),
    TIKTOK(setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), setOf("tiktok.com")),
    SNAPCHAT(setOf("com.snapchat.android"), setOf("snapchat.com")),
    LINKEDIN(setOf("com.linkedin.android"), setOf("linkedin.com")),
}
