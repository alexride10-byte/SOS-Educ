# Double-cliquez sur ce fichier pour lancer l'outil sans fenêtre noire (Windows).
import runpy, os
os.chdir(os.path.dirname(os.path.abspath(__file__)))
runpy.run_path("yt_transcript_copie.py", run_name="__main__")
