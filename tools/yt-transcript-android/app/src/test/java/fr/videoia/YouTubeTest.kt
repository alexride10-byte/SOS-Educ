package fr.videoia

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeTest {

    @Test fun reconnaitLesLiens() {
        val id = "dQw4w9WgXcQ"
        listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://youtu.be/$id?si=abc",
            "https://youtube.com/shorts/$id",
            "https://m.youtube.com/watch?feature=x&v=$id&t=3",
            "https://www.youtube.com/live/$id",
            "Regarde cette vidéo https://youtu.be/$id",
        ).forEach { assertEquals(it, id, YouTube.videoId(it)) }
        assertNull(YouTube.videoId("https://example.com/watch?v=$id"))
        assertNull(YouTube.videoId(null))
    }

    @Test fun litLeFormatXml() {
        val xml = """<?xml version="1.0" encoding="utf-8" ?><transcript>
            <text start="0.5" dur="2">C&amp;#39;est &lt;b&gt;vrai&lt;/b&gt;</text>
            <text start="65.2" dur="1">et
            bienvenue</text><text start="70" dur="1"></text></transcript>"""
        val s = YouTube.parseXml(xml)
        assertEquals(2, s.size)
        assertEquals("C'est vrai", s[0].text)
        assertEquals("et bienvenue", s[1].text)
        assertEquals("01:05", YouTube.timecode(s[1].start))
    }

    @Test fun litLeFormatSrv3() {
        val s = YouTube.parseXml("""<timedtext><body><p t="1500" d="900"><s>Salut</s><s> tout</s></p></body></timedtext>""")
        assertEquals(1, s.size)
        assertEquals(1.5, s[0].start, 0.001)
        assertEquals("Salut tout", s[0].text)
    }

    private fun track(lang: String, auto: Boolean, tr: Boolean = true) =
        YouTube.Track("u-$lang-$auto", lang, lang, auto, tr)

    @Test fun choisitLaBonneLangue() {
        val t = listOf(track("en", false), track("fr", true), track("fr", false))
        assertEquals(track("fr", false) to null, YouTube.choose(t, listOf("fr", "en")))
        val enUs = track("en-US", false)
        assertEquals(enUs to null, YouTube.choose(listOf(track("de", false), enUs), listOf("fr", "en")))
        assertEquals(track("de", false) to "fr", YouTube.choose(listOf(track("de", false)), listOf("fr", "en")))
        assertEquals(track("de", false, tr = false) to null,
            YouTube.choose(listOf(track("de", false, tr = false)), listOf("fr")))
    }

    @Test fun litLesPistes() {
        val player = JSONObject("""{"captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[
            {"baseUrl":"https://x/api/timedtext?v=1&fmt=srv3","languageCode":"fr","kind":"asr",
             "name":{"runs":[{"text":"Français (générés automatiquement)"}]},"isTranslatable":true}]}}}""")
        val t = YouTube.parseTracks(player).single()
        assertEquals("fr", t.lang)
        assertEquals(true, t.auto)
        assertEquals("Français (générés automatiquement)", t.name)
    }

    @Test fun metEnForme() {
        val r = YouTube.Result("abc", "Titre", "Chaîne", "Français", listOf(YouTube.Segment(0.0, "a"), YouTube.Segment(61.0, "b")))
        val txt = YouTube.format(r, "Vérifie :", timestamps = true)
        assertEquals(
            "Vérifie :\n\nVidéo : Titre\nChaîne : Chaîne\nLien : https://www.youtube.com/watch?v=abc\n" +
                "Transcription (Français) :\n\n[00:00] a\n[01:01] b",
            txt
        )
    }
}
