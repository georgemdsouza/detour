package com.georgedsouza.detour.share

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.georgedsouza.detour.DetourApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Receives "Share → Detour" from other apps. Saves the link for later and closes straight
 * away, without showing a screen.
 */
class ShareActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val url = Regex("https?://\\S+").find(text)?.value
        if (url == null) {
            Toast.makeText(this, "There's no link in that to save.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        // Many apps share "Title https://link"; use the words around the link as the title.
        val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            ?: text.replace(url, "").trim().trim('-', '|', ':').trim().ifEmpty { null }

        val app = DetourApp.from(this)
        app.appScope.launch {
            val saved = app.feed.saveLink(url, title)
            withContext(Dispatchers.Main) {
                Toast.makeText(this@ShareActivity, if (saved) "Saved to Detour" else "Already saved in Detour", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }
}
