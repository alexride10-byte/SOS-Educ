#!/usr/bin/env python3
"""
YT Transcript Copie — tourne en fond et surveille le presse-papiers.

Quand vous copiez un lien YouTube, le script récupère la transcription de la
vidéo et la met à la place du lien dans le presse-papiers. Il suffit ensuite
de coller (Ctrl+V / Cmd+V) dans ChatGPT, Claude, etc.

Utilisation :
    python yt_transcript_copie.py                  # langues : fr puis en
    python yt_transcript_copie.py --langues en,fr  # ordre de préférence
    python yt_transcript_copie.py --horodatage     # ajoute [mm:ss] à chaque ligne
    python yt_transcript_copie.py --consigne "Résume cette vidéo en 5 points :"
    python yt_transcript_copie.py --une-fois URL   # test : affiche la transcription et quitte
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import time
import urllib.parse
import urllib.request

try:
    import pyperclip
except ImportError:  # pragma: no cover
    sys.exit("Il manque pyperclip : pip install -r requirements.txt")

try:
    from youtube_transcript_api import YouTubeTranscriptApi
except ImportError:  # pragma: no cover
    sys.exit("Il manque youtube-transcript-api : pip install -r requirements.txt")

# Lien YouTube seul dans le presse-papiers (watch, youtu.be, shorts, live, embed, music).
_ID = r"(?P<id>[A-Za-z0-9_-]{11})"
_LIEN_YT = re.compile(
    r"^\s*(?:https?://)?(?:www\.|m\.|music\.)?"
    r"(?:youtube\.com/(?:watch\?(?:.*&)?v=|shorts/|live/|embed/|v/)|youtu\.be/)"
    + _ID
    + r"[^\s]*\s*$"
)


def id_video(texte: str) -> str | None:
    """Renvoie l'identifiant de la vidéo si le texte est uniquement un lien YouTube."""
    if not texte or len(texte) > 500:
        return None
    m = _LIEN_YT.match(texte)
    return m.group("id") if m else None


def titre_video(video_id: str) -> str | None:
    """Titre de la vidéo via oEmbed (pas de clé d'API nécessaire)."""
    url = "https://www.youtube.com/oembed?format=json&url=" + urllib.parse.quote(
        f"https://www.youtube.com/watch?v={video_id}"
    )
    try:
        with urllib.request.urlopen(url, timeout=8) as r:
            return json.load(r).get("title")
    except Exception:
        return None


def _mmss(secondes: float) -> str:
    s = int(secondes)
    h, s = divmod(s, 3600)
    m, s = divmod(s, 60)
    return f"{h}:{m:02d}:{s:02d}" if h else f"{m:02d}:{s:02d}"


def recuperer_transcription(video_id: str, langues: list[str]):
    """Cherche la meilleure transcription : langue préférée, sinon une autre traduite, sinon n'importe laquelle."""
    api = YouTubeTranscriptApi()
    liste = api.list(video_id)
    try:
        t = liste.find_transcript(langues)
    except Exception:
        t = next(iter(liste))
        if t.is_translatable and langues:
            try:
                t = t.translate(langues[0])
            except Exception:
                pass
    return t.fetch(), t.language


def mettre_en_forme(video_id, morceaux, langue, horodatage, consigne):
    titre = titre_video(video_id)
    if horodatage:
        corps = "\n".join(f"[{_mmss(m.start)}] {m.text.replace(chr(10), ' ')}" for m in morceaux)
    else:
        corps = " ".join(m.text.replace("\n", " ") for m in morceaux)
        corps = re.sub(r"\s+", " ", corps).strip()
    entete = []
    if consigne:
        entete.append(consigne.strip())
        entete.append("")
    entete.append(f"Vidéo : {titre}" if titre else "Vidéo YouTube")
    entete.append(f"Lien : https://www.youtube.com/watch?v={video_id}")
    entete.append(f"Transcription ({langue}) :")
    entete.append("")
    return "\n".join(entete) + "\n" + corps


def notifier(message: str) -> None:
    print(time.strftime("[%H:%M:%S] ") + message, flush=True)
    try:
        from plyer import notification  # facultatif

        notification.notify(title="YT Transcript Copie", message=message[:250], timeout=4)
    except Exception:
        pass


def traiter(video_id: str, args) -> str | None:
    try:
        morceaux, langue = recuperer_transcription(video_id, args.langues)
    except Exception as e:
        nom = type(e).__name__
        if nom in ("TranscriptsDisabled", "NoTranscriptFound"):
            notifier(f"Pas de transcription disponible pour cette vidéo ({video_id}).")
        else:
            notifier(f"Échec pour {video_id} : {nom}")
        return None
    return mettre_en_forme(video_id, morceaux, langue, args.horodatage, args.consigne)


def boucle(args) -> None:
    notifier("En marche. Copiez un lien YouTube… (Ctrl+C pour arrêter)")
    dernier = None
    try:
        dernier = pyperclip.paste()
    except Exception:
        pass
    while True:
        time.sleep(args.intervalle)
        try:
            contenu = pyperclip.paste()
        except Exception:
            continue
        if contenu == dernier:
            continue
        dernier = contenu
        vid = id_video(contenu)
        if not vid:
            continue
        notifier("Lien YouTube détecté, récupération de la transcription…")
        texte = traiter(vid, args)
        if texte is None:
            continue
        # Si l'utilisateur a recopié autre chose pendant le chargement, on ne l'écrase pas.
        try:
            if pyperclip.paste() != contenu:
                notifier("Presse-papiers modifié entre-temps : transcription ignorée.")
                continue
        except Exception:
            pass
        pyperclip.copy(texte)
        dernier = texte
        notifier(f"Transcription copiée ({len(texte.split())} mots). Collez-la dans votre IA.")


def main() -> None:
    p = argparse.ArgumentParser(description="Copie la transcription quand vous copiez un lien YouTube.")
    p.add_argument("--langues", default="fr,en", help="ordre de préférence, ex. fr,en (défaut)")
    p.add_argument("--horodatage", action="store_true", help="ajoute [mm:ss] devant chaque ligne")
    p.add_argument("--consigne", default="", help="texte ajouté en tête, ex. « Résume cette vidéo : »")
    p.add_argument("--intervalle", type=float, default=0.5, help="secondes entre deux vérifications")
    p.add_argument("--une-fois", metavar="URL", help="traite un seul lien, affiche le résultat et quitte")
    args = p.parse_args()
    args.langues = [l.strip() for l in args.langues.split(",") if l.strip()]

    if args.une_fois:
        vid = id_video(args.une_fois)
        if not vid:
            sys.exit("Ce n'est pas un lien YouTube reconnu.")
        texte = traiter(vid, args)
        if texte is None:
            sys.exit(1)
        print(texte)
        return

    try:
        boucle(args)
    except KeyboardInterrupt:
        print("\nArrêté.")


if __name__ == "__main__":
    main()
