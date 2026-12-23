#!/usr/bin/env bash
# Essai réel sur émulateur : installation, tri des fichiers, réglages, puis mise à jour sans perte.
set -uo pipefail
APP=ma.bendi.music; PREF=/data/data/$APP/shared_prefs/bendi.xml; M=/sdcard; mkdir -p s
ko() { echo "::error::ÉCHEC : $1"; adb logcat -d -b crash | tail -40; vue; cat s/t; exit 1; }
ok() { echo "OK : $1"; }
vue() { for _ in 1 2 3; do adb shell uiautomator dump /sdcard/v.xml >/dev/null 2>&1 && adb pull /sdcard/v.xml s/v.xml >/dev/null 2>&1 && { grep -q "responding" s/v.xml && ! grep -q "BendiMusic isn" s/v.xml && { adb shell input keyevent BACK; adb shell am start -n $APP/.ui.MainActivity >/dev/null 2>&1; sleep 4; continue; }; break; }; sleep 2; done
  python3 - <<'P' > s/t
import xml.etree.ElementTree as E,re
for n in E.parse('s/v.xml').iter('node'):
    t=n.get('text') or n.get('content-desc')
    if t: a=list(map(int,re.findall(r'\d+',n.get('bounds')))); print(f"{(a[0]+a[2])//2} {(a[1]+a[3])//2} {t}")
P
}
voit() { for _ in $(seq 15); do vue; grep -qF -- "$1" s/t && return 0; sleep 2; done; return 1; }
touche() { voit "$1" || ko "« $1 » introuvable"; read -r x y _ < <(grep -F -- "$1" s/t | tail -1); adb shell input tap "$x" "$y"; sleep 2; }
cherche() { for _ in 1 2 3 4 5 6; do vue; grep -qF -- "$1" s/t && return 0; adb shell input swipe 500 1700 500 900 500; sleep 1; done; return 1; }
photo() { adb exec-out screencap -p > s/p.png; ffmpeg -loglevel error -y -i s/p.png -vf scale=360:-1 -q:v 8 s/p.jpg; echo "PHOTO $1 $(base64 -w0 s/p.jpg)"; }
son() { ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$2:duration=150" -b:a 48k "${@:3}" "s/$1"; adb shell mkdir -p "'$M/$DOS'"; adb push "s/$1" "$M/$DOS/" >/dev/null || ko "copie $1"; }
adb root >/dev/null; sleep 5; adb wait-for-device
DOS=Music;             son "Enta Omri.mp3" 300; son "Aicha.m4a" 320; son "Voix 001.m4a" 330
DOS=Music/Raï;         son "Didi.mp3" 340 -metadata artist=Khaled -metadata title=Didi
DOS=TCCallRecordings;  son "Karim.m4a" 350; son "Sara.mp3" 360
DOS="Telegram/Telegram Audio"; son "audio_2026-01-02_10-11-12.ogg" 370; son "Fairuz - Kifak Inta.mp3" 380
DOS="Recordings/Voice Recorder"; son "Réunion.m4a" 390
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null; sleep 8
adb install out/100.apk >/dev/null || ko "installation"; ok "version 100 installée"
for p in READ_MEDIA_AUDIO POST_NOTIFICATIONS; do adb shell pm grant $APP android.permission.$p; done
adb shell am start -W -n $APP/.ui.MainActivity >/dev/null
voit "4 morceaux" || ko "4 morceaux attendus (Enta Omri, Aicha, Didi, Kifak Inta)"; ok "4 vrais morceaux affichés, 5 enregistrements écartés"; photo accueil
touche "Réglages"; cherche "Dossiers exclus" || ko "rubrique Dossiers exclus"; touche "Dossiers exclus"
voit "TCCallRecordings" || ko "TCCallRecordings absent de la liste"; ok "TCCallRecordings listé comme exclu"; photo dossiers
touche "Exclure un dossier"; voit "Raï" || ko "liste des dossiers"
read -r _ y _ < <(grep -F "Raï" s/t | head -1); read -r x y _ < <(awk -v y="$y" '$3=="Exclure" && NF==3 {d=$2-y; if(d<0)d=-d; print d,$1,$2}' s/t | sort -n | head -1 | cut -d' ' -f2-); adb shell input tap "$x" "$y"; sleep 2
adb shell input keyevent BACK; sleep 1; voit "Raï" || ko "exclusion manuelle"; adb shell input keyevent BACK; sleep 1
cherche "Sombre" || ko "choix du thème"; touche "Sombre"; touche "Accueil"; voit "3 morceaux" || ko "3 morceaux après exclusion de Raï"; ok "exclusion manuelle appliquée"
sleep 3; adb shell cat $PREF | grep -E 'name="(theme|exclF)"' | sort > s/avant; cat s/avant; [ "$(wc -l < s/avant)" = 2 ] || ko "réglages non enregistrés"
adb install -r out/101.apk || ko "mise à jour refusée"
adb shell dumpsys package $APP | grep -m1 versionCode | grep -q "versionCode=101" || ko "version 101 attendue"
adb shell cat $PREF | grep -E 'name="(theme|exclF)"' | sort > s/apres; cmp s/avant s/apres || ko "réglages perdus"
adb shell am start -W -n $APP/.ui.MainActivity >/dev/null; voit "3 morceaux" || ko "bibliothèque après mise à jour"; ok "mise à jour 100 vers 101 : réglages et exclusions gardés"; photo apres
cherche "Enta Omri" >/dev/null; touche "Bibliothèque"; touche "Titres"; voit "Enta Omri" || ko "titre"; read -r x y _ < <(grep -E " Enta Omri$" s/t | grep -v Actions | head -1); adb shell input tap "$x" "$y"; sleep 5
adb shell dumpsys media_session | grep -qE "state=PlaybackState \{state=(PLAYING\(3\)|3)" || ko "lecture"; ok "lecture en cours"; photo lecteur
adb shell pidof $APP >/dev/null || ko "application arrêtée"; adb logcat -d -b crash | grep -q "$APP" && ko "plantage"; ok "aucun plantage"
