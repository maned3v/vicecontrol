# Turf Control

Gioco Android nativo a folle: ogni giocatore guida una gang che cattura per contatto gli NPC
bianchi; la gang più numerosa ruba membri a quelle più piccole. Ambientazione: una città
costiera ispirata a Miami (Art Déco pastello, spiaggia, neon), senza riferimenti a giochi
esistenti.

Stato attuale: **prototipo giocabile** — 10 gang (8 per partita), tre livelli di difficoltà,
reputazione, polizia e corpo speciale, bottino da 1 milione di dollari, due modi di vincere
(folla più numerosa o 667.000 $), classifica personale dei record. Renderer Filament con
personaggi instanziati, ombre e oggetti di scena.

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
