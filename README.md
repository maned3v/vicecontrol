# NPC Control (nome provvisorio)

Gioco Android nativo a folle: ogni giocatore cattura per contatto gli NPC bianchi e la folla
più grande ruba membri a quelle più piccole. Ambientazione: una città costiera ispirata a
Miami (Art Déco pastello, spiaggia, neon), senza riferimenti a giochi esistenti.

Stato attuale: **spike tecnico** — un renderer Filament con fino a 4096 personaggi
instanziati, ombre e simulazione delle folle, per misurare le prestazioni sui dispositivi.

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
adb exec-out run-as com.manedev.npccontrol cat files/logs/app.log
```
