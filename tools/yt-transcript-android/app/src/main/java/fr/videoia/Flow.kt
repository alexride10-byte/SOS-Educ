package fr.videoia

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** Ce que l'on demande à l'IA. La consigne est placée avant la transcription. */
enum class Mode(val label: String, val prompt: String) {
    SOURCES(
        "Vérifier les affirmations et les sources",
        "Voici la transcription d'une vidéo YouTube. Liste les principales affirmations qui y sont faites. " +
            "Pour chacune, dis si elle est vraie, fausse, exagérée, sortie de son contexte ou invérifiable, " +
            "et appuie-toi sur des sources fiables (études, institutions, médias reconnus) en donnant les liens. " +
            "Signale aussi ce que la vidéo omet ou présente de façon partiale."
    ),
    DEBAT(
        "Débattre : arguments pour et contre",
        "Voici la transcription d'une vidéo YouTube. Résume la thèse défendue en quelques phrases, " +
            "puis donne les meilleurs arguments pour et contre, avec des sources. " +
            "Distingue ce qui fait consensus de ce qui est réellement débattu. " +
            "Ensuite, prends la position opposée à la vidéo et débats avec moi."
    ),
    RESUME(
        "Résumer",
        "Voici la transcription d'une vidéo YouTube. Résume-la en points clés, puis en une phrase."
    ),
    BRUT("Transcription seule", ""),
}

object Flow {

    private const val PREFS = "reglages"
    private const val KEY_TIME = "minutages"

    fun timestamps(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_TIME, false)
    fun setTimestamps(ctx: Context, on: Boolean) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_TIME, on).apply()

    /** Choix du mode → récupération → copie + envoi à l'appli d'IA choisie. [done] est appelé à la fin. */
    fun start(a: Activity, videoId: String, done: () -> Unit) {
        val modes = Mode.values()
        AlertDialog.Builder(a)
            .setTitle("Que faire avec cette vidéo ?")
            .setItems(modes.map { it.label }.toTypedArray()) { _, i -> fetch(a, videoId, modes[i], done) }
            .setOnCancelListener { done() }
            .show()
    }

    private fun fetch(a: Activity, videoId: String, mode: Mode, done: () -> Unit) {
        var cancelled = false
        val wait = AlertDialog.Builder(a)
            .setMessage("Récupération de la transcription…")
            .setNegativeButton("Annuler") { _, _ -> cancelled = true; done() }
            .setCancelable(false)
            .show()
        val withTime = timestamps(a)
        Thread {
            val outcome = runCatching { YouTube.fetch(videoId) }
            a.runOnUiThread {
                if (cancelled || a.isFinishing) return@runOnUiThread
                wait.dismiss()
                outcome.onSuccess { r -> deliver(a, YouTube.format(r, mode.prompt, withTime), done) }
                outcome.onFailure { e ->
                    val msg = (e as? YouTube.Failure)?.message ?: "Erreur inattendue : ${e.javaClass.simpleName}"
                    AlertDialog.Builder(a)
                        .setTitle("Pas de transcription")
                        .setMessage(msg)
                        .setPositiveButton("OK") { _, _ -> done() }
                        .setOnCancelListener { done() }
                        .show()
                }
            }
        }.start()
    }

    private fun deliver(a: Activity, text: String, done: () -> Unit) {
        val cm = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Transcription YouTube", text))
        val words = text.split(Regex("\\s+")).size
        // Au-delà, le partage direct échoue sur Android : on se contente du presse-papiers.
        if (text.length > 200_000) {
            Toast.makeText(a, "Transcription copiée ($words mots). Colle-la dans ton IA.", Toast.LENGTH_LONG).show()
            done()
            return
        }
        Toast.makeText(a, "Copiée ($words mots). Choisis ton IA.", Toast.LENGTH_SHORT).show()
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        a.startActivity(Intent.createChooser(send, "Envoyer à quelle IA ?"))
        done()
    }
}
