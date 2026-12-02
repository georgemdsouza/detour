package com.georgedsouza.detour.core

/**
 * Well-known apps: ticking one blocks both its app package(s) and its sites.
 * Kept in code, not the database, so package or domain changes ship with an update.
 */
enum class Preset(val displayName: String, val packages: Set<String>, val domains: Set<String>) {
    INSTAGRAM("Instagram", setOf("com.instagram.android"), setOf("instagram.com")),
    FACEBOOK("Facebook", setOf("com.facebook.katana", "com.facebook.lite"), setOf("facebook.com", "fb.com", "fb.watch")),
    YOUTUBE("YouTube", setOf("com.google.android.youtube"), setOf("youtube.com", "youtu.be")),
    X("X", setOf("com.twitter.android"), setOf("x.com", "twitter.com")),
    REDDIT("Reddit", setOf("com.reddit.frontpage"), setOf("reddit.com", "redd.it")),
    TIKTOK("TikTok", setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), setOf("tiktok.com")),
    SNAPCHAT("Snapchat", setOf("com.snapchat.android"), setOf("snapchat.com")),
    LINKEDIN("LinkedIn", setOf("com.linkedin.android"), setOf("linkedin.com")),
}
