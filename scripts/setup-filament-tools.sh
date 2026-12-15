#!/usr/bin/env bash
# Scarica gli strumenti host di Filament (matc, cmgen, ...) dalla release GitHub ufficiale
# google/filament, alla stessa versione della libreria Android dichiarata in
# gradle/libs.versions.toml. I .filamat devono essere compilati con la stessa versione
# del runtime, altrimenti il caricamento del materiale fallisce.
#
# Uso: scripts/setup-filament-tools.sh
# Risultato: .tools/filament/bin/matc
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="$(grep -E '^filament *= *"' "$ROOT/gradle/libs.versions.toml" | sed -E 's/.*"([^"]+)".*/\1/')"
DEST="$ROOT/.tools/filament"

case "$(uname -s)" in
  Darwin) PLATFORM=mac ;;
  Linux) PLATFORM=linux ;;
  *) echo "Sistema non supportato da questo script: $(uname -s). Scarica a mano filament-v$VERSION-<os>.tgz" >&2; exit 1 ;;
esac

if [[ -x "$DEST/bin/matc" ]] && [[ "$(cat "$DEST/VERSION" 2>/dev/null)" == "$VERSION" ]]; then
  echo "Filament tools $VERSION già presenti in $DEST"
  exit 0
fi

ARCHIVE="filament-v$VERSION-$PLATFORM.tgz"
URL="https://github.com/google/filament/releases/download/v$VERSION/$ARCHIVE"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "Scarico $URL"
curl -fL --retry 3 -o "$TMP/$ARCHIVE" "$URL"
mkdir -p "$TMP/x"
tar -xzf "$TMP/$ARCHIVE" -C "$TMP/x"

rm -rf "$DEST"
mkdir -p "$(dirname "$DEST")"
mv "$TMP/x/filament" "$DEST"
echo "$VERSION" > "$DEST/VERSION"
"$DEST/bin/matc" --version || true
echo "Fatto: $DEST/bin/matc"
