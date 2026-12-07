package fr.videoia

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** Ouverte depuis YouTube → Partager → « Vidéo → IA ». Invisible : seulement des boîtes de dialogue. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) { finish(); return }
        val text = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
        } else null
        val id = YouTube.videoId(text)
        if (id == null) {
            Toast.makeText(this, "Ce n'est pas un lien de vidéo YouTube.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        Flow.start(this, id) { finish() }
    }
}
