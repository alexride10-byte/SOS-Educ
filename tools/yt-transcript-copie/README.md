# YT Transcript Copie

Petit outil qui tourne en fond : **vous copiez un lien YouTube → le presse-papiers contient
la transcription de la vidéo**. Vous collez directement dans ChatGPT, Claude, Gemini…

Ce qui est collé :

```
Vidéo : <titre>
Lien : https://www.youtube.com/watch?v=...
Transcription (Français) :

Bonjour à tous et bienvenue...
```

## Installation (une fois)

Il faut Python 3.9 ou plus récent (<https://www.python.org/downloads/>, cocher « Add to PATH » sous Windows).

```bash
pip install -r requirements.txt
```

Linux : installer aussi `xclip` ou `wl-clipboard` (`sudo apt install xclip`).

## Lancer

```bash
python yt_transcript_copie.py
```

Options :

| Option | Effet |
|---|---|
| `--langues en,fr` | ordre de préférence des langues (défaut `fr,en`) ; sinon traduction automatique |
| `--horodatage` | ajoute `[mm:ss]` devant chaque phrase |
| `--consigne "Résume cette vidéo en 5 points :"` | texte mis en tête, prêt pour l'IA |
| `--une-fois URL` | teste un lien : affiche la transcription et quitte |

Seul un lien **seul** déclenche l'outil (pas un texte qui contient un lien). Si vous copiez autre chose
pendant le chargement, rien n'est écrasé.

## Démarrage automatique

- **Windows** : double-clic sur `demarrer-windows.pyw` (aucune fenêtre). Pour le lancer à chaque
  démarrage : `Win + R` → `shell:startup` → y mettre un raccourci vers `demarrer-windows.pyw`.
- **macOS** : `Réglages Système → Général → Ouverture` ou, en terminal :
  `nohup python3 yt_transcript_copie.py >/dev/null 2>&1 &`
- **Linux** : ajouter `python3 /chemin/yt_transcript_copie.py` aux applications au démarrage.

## Limites

- Fonctionne seulement si la vidéo a des sous-titres (manuels ou automatiques).
- YouTube bloque parfois les requêtes venant de serveurs/VPN ; depuis un ordinateur perso ça passe normalement.
