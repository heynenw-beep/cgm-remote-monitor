#!/usr/bin/env bash
# Installs the newest %USERPROFILE%\IPTVUnlocked-apk\iptv-unlocked-vN.apk on every phone / TV reachable by adb,
# over the version already there (playlists, profiles and settings are kept). Same way as MiGi / VinoFlow:
#  - phone (Android 11+): "Wireless debugging" on, same Wi-Fi as the PC → found by mDNS;
#  - Android TV / Google TV: "Network debugging" (or "Wireless debugging") on → give its address:
#        TV=192.168.1.50 bash install-apk.sh        (port 5555 by default)
#  - or plugged in by USB.
# Options: bash install-apk.sh [file.apk] [--replace]
#   --replace  uninstalls first (needed once when the installed app was signed with another key, e.g. an APK
#              built elsewhere). This deletes the app's data: save a backup first (Settings → Backup & restore).
set -euo pipefail
ADB="${ADB:-$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe}"
[ -x "$ADB" ] || ADB=adb
DIR="${APK_DIR:-$USERPROFILE/IPTVUnlocked-apk}"
PKG=com.iptvunlocked.app
replace=0; apk=""
for a in "$@"; do
  case "$a" in --replace) replace=1 ;; *) apk="$a" ;; esac
done
[ -n "$apk" ] || apk="$(ls "$DIR"/iptv-unlocked-v*.apk 2>/dev/null | sort -V | tail -1 || true)"
[ -f "$apk" ] || { echo "Aucun APK trouvé dans $DIR : lance d'abord .\\build-apk.ps1" >&2; exit 1; }

# Phones paired for wireless debugging (mDNS), then TVs given by address.
for addr in $("$ADB" mdns services 2>/dev/null | awk '/_adb-tls-connect/ {print $NF}'); do
  "$ADB" connect "$addr" >/dev/null 2>&1 || true
done
for tv in ${TV:-}; do
  case "$tv" in *:*) ;; *) tv="$tv:5555" ;; esac
  echo "Connexion à la TV $tv… (accepte l'autorisation sur l'écran de la TV la première fois)"
  "$ADB" connect "$tv" || true
done

devices=$("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}')
if [ -z "$devices" ]; then
  echo "Aucun appareil trouvé. Téléphone : active « Débogage sans fil » (même Wi-Fi que le PC)." >&2
  echo "TV : active « Débogage réseau » puis relance avec TV=<adresse IP de la TV> bash install-apk.sh" >&2
  "$ADB" devices >&2
  exit 1
fi

seen=" "
for d in $devices; do
  sn=$("$ADB" -s "$d" shell getprop ro.serialno | tr -d '\r')
  case "$seen" in *" $sn "*) continue ;; esac
  seen="$seen$sn "
  model=$("$ADB" -s "$d" shell getprop ro.product.model | tr -d '\r')
  echo "Installation de $(basename "$apk") sur $model ($d)…"
  if [ "$replace" = 1 ]; then "$ADB" -s "$d" uninstall "$PKG" >/dev/null 2>&1 || true; fi
  if ! out=$("$ADB" -s "$d" install -r "$apk" 2>&1); then
    echo "$out" >&2
    case "$out" in
      *INSTALL_FAILED_UPDATE_INCOMPATIBLE*|*signatures*)
        echo "→ L'app installée a été signée avec une autre clé. Fais une sauvegarde (Réglages → Sauvegarde)," >&2
        echo "  puis relance avec : bash install-apk.sh --replace   (une seule fois)" >&2 ;;
    esac
    continue
  fi
  # Opens the app (TV launcher or phone launcher).
  "$ADB" -s "$d" shell monkey -p "$PKG" -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1 ||
    "$ADB" -s "$d" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
  echo "OK sur $model."
done
