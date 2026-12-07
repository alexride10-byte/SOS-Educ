package fr.videoia

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Récupère la transcription (sous-titres) d'une vidéo YouTube, directement depuis le téléphone :
 * pas de serveur intermédiaire, pas de clé d'API.
 * Même méthode que la bibliothèque Python youtube-transcript-api.
 * Aucune dépendance Android ici (testable sur un PC).
 */
object YouTube {

    class Failure(message: String) : Exception(message)

    data class Track(
        val baseUrl: String,
        val lang: String,
        val name: String,
        val auto: Boolean,
        val translatable: Boolean,
    )

    data class Segment(val start: Double, val text: String)

    data class Result(
        val videoId: String,
        val title: String?,
        val channel: String?,
        val language: String,
        val segments: List<Segment>,
    )

    private val ID_RE = Regex(
        """(?:youtube\.com/(?:watch\?(?:[^\s#]*&)?v=|shorts/|live/|embed/|v/)|youtu\.be/)([A-Za-z0-9_-]{11})"""
    )

    /** Identifiant de la vidéo trouvé dans un texte partagé (lien seul ou « titre + lien »). */
    fun videoId(text: String?): String? = text?.let { ID_RE.find(it)?.groupValues?.get(1) }

    // ---------------------------------------------------------------- réseau

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    private fun request(url: String, cookies: MutableMap<String, String>, body: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.8")
            if (cookies.isNotEmpty()) {
                c.setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            }
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            c.headerFields["Set-Cookie"]?.forEach { h ->
                val kv = h.substringBefore(';')
                val k = kv.substringBefore('=', "").trim()
                if (k.isNotEmpty()) cookies[k] = kv.substringAfter('=')
            }
            if (code == 429) throw Failure("YouTube limite les demandes en ce moment. Réessaie dans quelques minutes.")
            if (code !in 200..299) throw Failure("YouTube a répondu une erreur ($code).")
            return c.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Failure) {
            throw e
        } catch (e: java.io.IOException) {
            throw Failure("Pas de connexion à YouTube. Vérifie ta connexion internet.")
        } finally {
            c.disconnect()
        }
    }

    // ---------------------------------------------------------------- récupération

    fun fetch(videoId: String, langs: List<String> = listOf("fr", "en")): Result {
        val cookies = mutableMapOf<String, String>()
        val watch = "https://www.youtube.com/watch?v=$videoId"
        var html = request(watch, cookies)
        if (html.contains("action=\"https://consent.youtube.com/s\"")) {
            val v = Regex("name=\"v\" value=\"(.*?)\"").find(html)?.groupValues?.get(1)
                ?: throw Failure("YouTube demande d'accepter les cookies et la page n'a pas pu être lue.")
            cookies["CONSENT"] = "YES+$v"
            html = request(watch, cookies)
        }
        val key = Regex("\"INNERTUBE_API_KEY\":\\s*\"([a-zA-Z0-9_-]+)\"").find(html)?.groupValues?.get(1)
            ?: throw Failure(
                if (html.contains("class=\"g-recaptcha\""))
                    "YouTube demande un captcha (trop de demandes). Réessaie plus tard."
                else "Impossible de lire la page de la vidéo."
            )

        val body = JSONObject()
            .put("context", JSONObject().put("client",
                JSONObject().put("clientName", "ANDROID").put("clientVersion", "20.10.38")))
            .put("videoId", videoId)
        val player = JSONObject(request("https://www.youtube.com/youtubei/v1/player?key=$key", cookies, body.toString()))
        checkPlayable(player)

        val details = player.optJSONObject("videoDetails")
        val tracks = parseTracks(player)
        if (tracks.isEmpty()) throw Failure("Cette vidéo n'a pas de sous-titres : pas de transcription possible.")
        val (track, tlang) = choose(tracks, langs)

        var url = track.baseUrl.replace("&fmt=srv3", "")
        if (url.contains("&exp=xpe")) {
            throw Failure("YouTube bloque la lecture des sous-titres de cette vidéo pour les applis.")
        }
        if (tlang != null) url += "&tlang=$tlang"
        val segments = parseXml(request(url, cookies))
        if (segments.isEmpty()) throw Failure("La transcription est vide (YouTube a peut-être bloqué la demande).")

        return Result(
            videoId = videoId,
            title = details?.optString("title")?.takeIf { it.isNotBlank() },
            channel = details?.optString("author")?.takeIf { it.isNotBlank() },
            language = if (tlang != null) "${track.name}, traduit en $tlang" else track.name,
            segments = segments,
        )
    }

    private fun checkPlayable(player: JSONObject) {
        val ps = player.optJSONObject("playabilityStatus") ?: return
        val status = ps.optString("status", "OK")
        if (status == "OK") return
        val reason = ps.optString("reason", "")
        throw Failure(
            when {
                status == "LOGIN_REQUIRED" && reason.contains("bot", true) ->
                    "YouTube croit que c'est un robot. Réessaie plus tard (ou coupe le VPN)."
                status == "LOGIN_REQUIRED" -> "Vidéo réservée (âge ou connexion) : transcription impossible."
                reason.isNotBlank() -> "Vidéo indisponible : $reason"
                else -> "Vidéo indisponible."
            }
        )
    }

    // ---------------------------------------------------------------- analyse (testée)

    fun parseTracks(player: JSONObject): List<Track> {
        val arr = player.optJSONObject("captions")
            ?.optJSONObject("playerCaptionsTracklistRenderer")
            ?.optJSONArray("captionTracks") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val t = arr.optJSONObject(i) ?: return@mapNotNull null
            val lang = t.optString("languageCode")
            val nameObj = t.optJSONObject("name")
            val name = nameObj?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                ?: nameObj?.optString("simpleText") ?: lang
            Track(
                baseUrl = t.optString("baseUrl"),
                lang = lang,
                name = name,
                auto = t.optString("kind") == "asr",
                translatable = t.optBoolean("isTranslatable", false),
            )
        }.filter { it.baseUrl.isNotEmpty() }
    }

    /** Sous-titres manuels avant automatiques, dans l'ordre des langues ; sinon traduction automatique. */
    fun choose(tracks: List<Track>, langs: List<String>): Pair<Track, String?> {
        fun matches(t: Track, l: String) = t.lang.equals(l, true) || t.lang.startsWith("$l-", true)
        for (l in langs) {
            tracks.firstOrNull { !it.auto && matches(it, l) }?.let { return it to null }
            tracks.firstOrNull { it.auto && matches(it, l) }?.let { return it to null }
        }
        val first = tracks.firstOrNull { !it.auto } ?: tracks.first()
        val tlang = if (first.translatable) langs.firstOrNull() else null
        return first to tlang
    }

    private val TEXT_RE = Regex("""<text\b([^>]*)>(.*?)</text>""", RegexOption.DOT_MATCHES_ALL)
    private val P_RE = Regex("""<p\b([^>]*)>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL)
    private val START_RE = Regex("""\bstart="([\d.]+)"""")
    private val T_RE = Regex("""\bt="(\d+)"""")
    private val TAG_RE = Regex("<[^>]*>")

    fun parseXml(xml: String): List<Segment> {
        val old = TEXT_RE.findAll(xml).map { m ->
            Segment(START_RE.find(m.groupValues[1])?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0, clean(m.groupValues[2]))
        }.toList()
        val segs = old.ifEmpty {
            P_RE.findAll(xml).map { m ->
                Segment((T_RE.find(m.groupValues[1])?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0) / 1000, clean(m.groupValues[2]))
            }.toList()
        }
        return segs.filter { it.text.isNotBlank() }
    }

    /** Le texte est échappé deux fois (XML puis HTML) et peut contenir des balises de mise en forme. */
    private fun clean(raw: String): String {
        val once = unescape(raw.replace(TAG_RE, ""))
        return unescape(once).replace(TAG_RE, "").replace(Regex("\\s+"), " ").trim()
    }

    private val ENTITY_RE = Regex("&(#x[0-9a-fA-F]+|#\\d+|amp|lt|gt|quot|apos|nbsp);")

    fun unescape(s: String): String = ENTITY_RE.replace(s) { m ->
        val e = m.groupValues[1]
        when {
            e.startsWith("#x") -> e.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
            e.startsWith("#") -> e.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
            e == "amp" -> "&"
            e == "lt" -> "<"
            e == "gt" -> ">"
            e == "quot" -> "\""
            e == "apos" -> "'"
            else -> " "
        }
    }

    // ---------------------------------------------------------------- mise en forme

    fun timecode(seconds: Double): String {
        var s = seconds.toInt()
        val h = s / 3600; s %= 3600
        val m = s / 60; s %= 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun format(r: Result, prompt: String, timestamps: Boolean): String {
        val body = if (timestamps) {
            r.segments.joinToString("\n") { "[${timecode(it.start)}] ${it.text}" }
        } else {
            r.segments.joinToString(" ") { it.text }
        }
        return buildString {
            if (prompt.isNotBlank()) append(prompt.trim()).append("\n\n")
            append("Vidéo : ").append(r.title ?: "(titre inconnu)")
            r.channel?.let { append("\nChaîne : ").append(it) }
            append("\nLien : https://www.youtube.com/watch?v=").append(r.videoId)
            append("\nTranscription (").append(r.language).append(") :\n\n")
            append(body)
        }
    }
}
