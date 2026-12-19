# Turf Control

Gioco Android nativo a folle: ogni giocatore guida una gang che cattura per contatto gli NPC
bianchi; la gang più numerosa ruba membri a quelle più piccole. Ambientazione: una città
costiera ispirata a Miami (Art Déco pastello, spiaggia, neon), senza riferimenti a giochi
esistenti.

Stato attuale: **prototipo giocabile** — 10 gang (8 per partita), tre livelli di difficoltà,
reputazione, polizia e corpo speciale, bottino da 1 milione di dollari, due modi di vincere
(folla più numerosa o 667.000 $), classifica personale dei record. Renderer Filament con
personaggi instanziati, ombre e oggetti di scena.

## APK di prova

`dist/TurfControl-test-v0.3.1.apk` è una build per provare il gioco su altri dispositivi:

- ottimizzata come una release (R8, non debuggabile), firmata con la chiave di debug;
- package `com.manedev.turfcontrol.benchmark`: si installa accanto alla versione di sviluppo;
- Android 8.0 (API 26) o superiore, OpenGL ES 3.0; contiene le librerie per arm64, armv7, x86, x86_64;
- lingue: inglese e italiano (segue la lingua del telefono).

Installazione: copiare l'APK sul telefono e aprirlo (consentendo l'installazione da origini
sconosciute), oppure con un cavo o il debug wireless:

```bash
adb install -r dist/TurfControl-test-v0.3.1.apk
```

Per rigenerarlo: `./gradlew :app:assembleBenchmark` e copiare
`app/build/outputs/apk/benchmark/app-benchmark.apk` in `dist/`.

## Immagini

Gli originali sono in `store/originals`: illustrazioni senza titolo e `title.png`, il titolo trasparente
disegnato da `python3 scripts/draw-title.py`. `python3 scripts/prepare-art.py` genera da questi icona del
telefono, splash, banner del menu, schede della guida e immagini per Google Play (`store/icon-512.png`,
`store/feature-graphic-1024x500.png`, `store/key-art.jpg`).

## Moduli

| Modulo   | Contenuto |
|----------|-----------|
| `core`   | Kotlin puro: simulazione (`CrowdWorld`), città, spatial hash, logging. Testato con JUnit. |
| `render` | Filament: scena, materiali (`src/main/materials/*.mat`), personaggi instanziati, camera. |
| `app`    | Activity, UI Jetpack Compose (HUD, joystick), log su file e crash handler. |

## Requisiti

- JDK 17 o superiore (testato con 21)
- Android SDK con platform 36
- Strumenti host di Filament alla **stessa versione** della libreria (per `matc`)

## Setup

```bash
scripts/setup-filament-tools.sh
```

Scarica `filament-v<versione>-mac.tgz` (o `-linux`) dalla release ufficiale
`google/filament` in `.tools/filament/`. In alternativa imposta `filament.tools.dir`
in `gradle.properties` verso una cartella che contiene `bin/matc`.

## Build e test

```bash
./gradlew :core:test
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

## Log

L'app scrive in `files/logs/app.log` (rotazione a 1 MB, 3 archivi): livello, thread, tag,
messaggio e stack trace completo; i crash non gestiti vengono registrati come `FATAL`.
Da un dispositivo di debug:

```bash
adb exec-out run-as com.manedev.turfcontrol cat files/logs/app.log
```
