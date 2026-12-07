# Vidéo → IA (Android)

Pour **vérifier les sources** d'une vidéo YouTube ou **en débattre** avec une IA, sans copier-coller à la main.

1. Dans YouTube : **Partager** → **Vidéo → IA**.
2. Choisir : *Vérifier les affirmations et les sources*, *Débattre*, *Résumer* ou *Transcription seule*.
3. Choisir son IA (ChatGPT, Claude, Gemini…) : la consigne et la transcription y sont déjà.
   La transcription est aussi copiée dans le presse-papiers.

Option sur l'écran d'accueil : ajouter les minutages `[mm:ss]` pour retrouver un passage.

## Installer

Releases du dépôt → la plus récente `Vidéo → IA …` → télécharger le `.apk` sur le téléphone → l'ouvrir
(autoriser « installer des applis inconnues » pour le navigateur si Android le demande).

## Comment ça marche

La transcription (sous-titres de la vidéo) est lue directement depuis le téléphone : pas de serveur, pas de
compte, pas de clé d'API. Si la vidéo n'a pas de sous-titres, il n'y a pas de transcription.

## Développement

```bash
gradle testDebugUnitTest assembleRelease   # Android SDK requis
```

Le workflow `.github/workflows/video-ia-apk.yml` construit et publie l'APK à chaque modification de ce dossier.
