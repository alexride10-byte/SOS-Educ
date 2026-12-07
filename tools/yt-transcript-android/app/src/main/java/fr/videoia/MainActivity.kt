package fr.videoia

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Écran d'accueil : mode d'emploi, réglage des minutages, et lien à coller à la main. */
class MainActivity : Activity() {

    private lateinit var field: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dp(20)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        fun text(s: String, size: Float, bold: Boolean = false) = TextView(this).apply {
            this.text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, dp(12))
        }

        col.addView(text("Vidéo → IA", 28f, bold = true))
        col.addView(text(
            "Pour vérifier les sources d'une vidéo ou en débattre avec une IA :\n\n" +
                "1. Dans YouTube, touche « Partager » sous la vidéo.\n" +
                "2. Choisis « Vidéo → IA » (touche « Plus » si tu ne la vois pas).\n" +
                "3. Choisis : vérifier les sources, débattre, résumer…\n" +
                "4. Choisis ton IA (ChatGPT, Claude, Gemini…) : la transcription et la consigne y sont déjà.\n\n" +
                "La transcription est aussi copiée : tu peux la coller n'importe où.",
            16f
        ))

        col.addView(CheckBox(this).apply {
            text = "Ajouter les minutages [mm:ss] (pour retrouver un passage)"
            isChecked = Flow.timestamps(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Flow.setTimestamps(this@MainActivity, on) }
        })

        col.addView(text("\nOu colle un lien ici :", 16f, bold = true))
        field = EditText(this).apply {
            hint = "https://youtu.be/…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
        }
        col.addView(field)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        row.addView(Button(this).apply {
            text = "Coller"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                field.setText(cm.primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity) ?: "")
            }
        })
        row.addView(Button(this).apply {
            text = "Lancer"
            setOnClickListener { go() }
        })
        col.addView(row)

        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun go() {
        val id = YouTube.videoId(field.text.toString())
        if (id == null) {
            Toast.makeText(this, "Ce n'est pas un lien de vidéo YouTube.", Toast.LENGTH_LONG).show()
            return
        }
        Flow.start(this, id) {}
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
