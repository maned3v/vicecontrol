# Turf Control: dati per Google Play Console

Regole verificate sulle pagine ufficiali di Google il 19 dicembre 2026. I testi tra `[PARENTESI QUADRE]` vanno
completati da te. I nomi dei moduli nella console possono essere leggermente diversi.

## Prima di iniziare

| Cosa | Stato |
|---|---|
| Testi, icona, grafica in evidenza, screenshot | Pronti |
| Informativa sulla privacy su una pagina web pubblica | **Da pubblicare** (testo pronto) |
| Link all'informativa dentro l'app | **Da aggiungere**: Google lo chiede anche nell'app, non solo nella scheda |
| Chiave di firma e app bundle (`.aab`) | **Da creare**: l'APK in `dist/` è firmato con la chiave di prova |
| Test chiuso | Serve se l'account è personale e creato dopo il 13 novembre 2023: almeno 12 tester per 14 giorni consecutivi |
| Nome "Turf Control" | **Da verificare**: non ho controllato se è già usato o registrato come marchio |

## 1. Crea app

| Campo | Valore |
|---|---|
| Nome app | `Turf Control: Crowd Battle` |
| Nome pacchetto | `com.manedev.turfcontrol` (definitivo dopo il primo caricamento) |
| Lingua predefinita | Inglese (Stati Uniti), en-US |
| App o gioco | Gioco |
| Gratuita o a pagamento | [DA DECIDERE] I testi sono scritti per una versione gratuita |

## 2. Scheda dello store

Aggiungi la traduzione **Italiano (it-IT)**, poi copia i testi:

| Campo | Limite | Inglese | Italiano |
|---|---|---|---|
| Nome app | 30 | [nome-app](en-US/nome-app.txt) | [nome-app](it-IT/nome-app.txt) |
| Descrizione breve | 80 | [descrizione-breve](en-US/descrizione-breve.txt) | [descrizione-breve](it-IT/descrizione-breve.txt) |
| Descrizione completa | 4000 | [descrizione-completa](en-US/descrizione-completa.txt) | [descrizione-completa](it-IT/descrizione-completa.txt) |
| Testo alternativo della grafica | 140 | [testo-alternativo](en-US/testo-alternativo-grafica.txt) | [testo-alternativo](it-IT/testo-alternativo-grafica.txt) |

| Immagine | File | Formato |
|---|---|---|
| Icona | `store/icon-512.png` | 512×512 PNG, massimo 1 MB |
| Grafica in evidenza | `store/feature-graphic-1024x500.png` | 1024×500 PNG senza trasparenza |
| Screenshot del telefono | `it-IT/screenshot-telefono`, `en-US/screenshot-telefono` | 8 per lingua, 1080×1920 PNG senza trasparenza, meno di 8 MB l'uno |

Carica gli screenshot nell'ordine dei numeri: i primi sono quelli che si vedono di più. Sono partite vere, riprese su
telefono con la versione 0.3.1. Se cambi l'aspetto del gioco in modo evidente, vanno rifatti.

## 3. Impostazioni dello store

| Campo | Valore |
|---|---|
| Categoria | Arcade |
| Tag | Scegli tra quelli proposti i più vicini a: arcade, azione, casual, giocatore singolo, offline |
| Email di contatto | [EMAIL PUBBLICA] Obbligatoria e visibile a tutti |
| Sito web | [FACOLTATIVO] Consigliato da Google |
| Telefono | Facoltativo, puoi lasciarlo vuoto |

## 4. Contenuti dell'app

| Modulo | Risposta |
|---|---|
| Norme sulla privacy | [URL PUBBLICO]. Testi: [italiano](it-IT/privacy-policy.md), [inglese](en-US/privacy-policy.md). Pagina web https senza login, non un PDF |
| Annunci | No, l'app non contiene annunci |
| Accesso all'app | Tutte le funzioni sono disponibili senza accesso speciale |
| ID pubblicità | No, l'app non lo usa |
| App governativa, funzioni finanziarie, salute, notizie | No a tutte, se la console le chiede |
| Autorizzazioni sensibili | Nessuna |

### Sicurezza dei dati

Il modulo va compilato anche se non si raccolgono dati.

| Domanda | Risposta |
|---|---|
| L'app raccoglie o condivide dati utente? | **No** |

Motivo: l'app non ha il permesso di accedere a internet. Preferenze, punteggi e registro tecnico restano solo sul
dispositivo, e per Google i dati elaborati solo sul dispositivo non sono "raccolti".

### Pubblico di destinazione

Proposta: **13-15, 16-17 e 18 o più**, senza fasce sotto i 13 anni. Includere i bambini farebbe scattare le norme
per le famiglie, poco adatte a un gioco su gang e polizia.

Attenzione: lo stile a cartoni può far pensare a Google che il gioco attiri i bambini. Se la console lo chiede,
rispondi che non è pensato per loro. Se la classificazione per età risultasse più alta, togli le fasce inferiori.

### Classificazione dei contenuti (questionario IARC)

Email: [EMAIL DI CONTATTO]. Categoria: gioco. Le domande esatte si vedono solo nella console; rispondi in base a
questi fatti, senza minimizzarli:

| Argomento | Cosa c'è nel gioco |
|---|---|
| Violenza | Lieve e stilizzata. Le gang si rubano membri per contatto e la polizia arresta. Niente sangue, ferite o morti |
| Armi | Non si usano in partita. Nelle illustrazioni si vedono mazze, manganelli, scudi e agenti con fucili |
| Crimine | **Sì, è il tema**: gang rivali, furto di denaro, inseguimenti della polizia |
| Droghe, alcol, tabacco | Nessun uso o immagine. Una gang è descritta come "Trafficanti del porto", senza dire di cosa |
| Gioco d'azzardo | Nessuno, neanche simulato. La parola "casinò" compare solo nella descrizione di una gang |
| Sesso, nudità, linguaggio volgare | Assenti |
| Interazione tra utenti, chat, contenuti degli utenti | Assenti |
| Posizione, acquisti digitali | Assenti |

## 5. Versione

| Campo | Valore |
|---|---|
| File | App bundle firmato con la tua chiave di caricamento, con Firma dell'app di Google Play attiva |
| Versione attuale | 0.3.1, codice 4. Il codice deve aumentare a ogni caricamento |
| Livello API di destinazione | 36 (Android 16): rispetta il minimo richiesto dal 31 agosto 2026 |
| Android minimo | 8.0 (API 26) |
| Note di rilascio | Copia il blocco qui sotto (massimo 500 caratteri per lingua) |

```
<en-US>
First release of Turf Control.
• 10 gangs, 3 difficulty levels and matches from 1 to 10 minutes
• Loot, reputation, police and a special unit
• Illustrated guide and personal leaderboard
• Available in English and Italian
</en-US>
<it-IT>
Prima versione di Turf Control.
• 10 gang, 3 livelli di difficoltà e partite da 1 a 10 minuti
• Bottini, reputazione, polizia e corpo speciale
• Guida illustrata e classifica personale
• In italiano e in inglese
</it-IT>
```

## 6. Paesi

[DA DECIDERE] I testi sono in inglese e italiano: puoi distribuire ovunque, e fuori dall'Italia si vedrà l'inglese.

## Punti da valutare

- **"Trafficanti del porto" e "Banda giovanile di periferia"**: sono le due descrizioni che più facilmente alzano la
  classificazione per età. Si possono ammorbidire senza toccare il gioco.
- **Nota sull'AI**: è in fondo a entrambe le descrizioni, come richiesto, e parla solo delle illustrazioni.
- **Licenze open source**: il gioco usa Filament e le librerie AndroidX, con licenza Apache 2.0. Conviene aggiungere
  nell'app una schermata con le licenze.

## Fonti

- [Creare e configurare l'app](https://support.google.com/googleplay/android-developer/answer/9859152)
- [Norme sui metadati](https://support.google.com/googleplay/android-developer/answer/9898842)
- [Immagini della scheda](https://support.google.com/googleplay/android-developer/answer/9866151)
- [Preparare l'app per la revisione](https://support.google.com/googleplay/android-developer/answer/9859455)
- [Sicurezza dei dati](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Classificazione dei contenuti](https://support.google.com/googleplay/android-developer/answer/9859655)
- [Pubblico di destinazione](https://support.google.com/googleplay/android-developer/answer/9867159)
- [Livello API di destinazione](https://support.google.com/googleplay/android-developer/answer/11926878)
- [Test per i nuovi account personali](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Versioni e note di rilascio](https://support.google.com/googleplay/android-developer/answer/9859348)
