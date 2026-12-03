# Promemoria

Blocco note per Android con notifiche all'orario scelto.

## Funzioni
- Note con titolo e testo, segnabili come fatte (barrate)
- Promemoria con data e ora, più scorciatoie: *Tra 1 ora*, *Stasera 20:00*, *Domani 9:00*
- Promemoria ricorrenti: ogni giorno, giorni feriali (lun–ven), ogni settimana, ogni mese
- Notifica all'orario impostato con i pulsanti **Fatto** e **Rimanda 10 min**
- Tocca la notifica per aprire direttamente la nota
- I promemoria restano attivi dopo il riavvio del telefono
- Ordinamento: prima le cose da fare, per scadenza; promemoria scaduti in rosso
- Colori dinamici (Material You) e tema scuro automatico

## Tecnologie
Kotlin, Jetpack Compose (Material 3), AlarmManager con allarmi esatti, salvataggio
su file JSON locale (nessun database, nessun server). minSdk 26 (Android 8), targetSdk 35.

## Come compilarla

### Con Android Studio
1. *File → Open* e scegli la cartella `Promemoria`
2. Attendi la sincronizzazione Gradle (scarica Gradle 8.9 e le dipendenze)
3. Collega il telefono con il debug USB attivo e premi ▶ Run

### Con GitHub Actions (senza Android Studio)
1. Carica la cartella in un repository GitHub
2. Il workflow `Build APK` parte da solo a ogni push
3. Scarica l'APK dalla scheda *Actions → ultima esecuzione → Artifacts*
4. Installalo sul telefono (consenti l'installazione da origini sconosciute)

### Da riga di comando
`./gradlew assembleDebug` (serve l'Android SDK, con `ANDROID_HOME` impostato o un `local.properties`).
L'APK finisce in `app/build/outputs/apk/debug/app-debug.apk`.

## Note ricorrenti
- Alla notifica, la nota passa subito alla prossima occorrenza.
- **Fatto** (dalla notifica) o la spunta nella lista chiudono solo l'occorrenza attuale: la serie continua.
- **Rimanda 10 min** ripropone la notifica senza spostare la serie.
- Per interrompere la ripetizione: apri la nota e scegli *Ripeti → Mai*.
- Se il telefono era spento all'orario previsto, al riavvio si passa alla prossima occorrenza.

## Nota sulle notifiche
Sono notifiche *locali*: l'app pianifica la sveglia sul telefono stesso, quindi funziona
anche offline e non serve alcun server. Su alcuni telefoni (Xiaomi, Huawei, Samsung con
risparmio energetico aggressivo) conviene togliere l'app dall'ottimizzazione batteria.

## Struttura
```
app/src/main/java/it/bugnenno/promemoria/
├── MainActivity.kt        UI Compose: lista + editor
├── NotesViewModel.kt      collega UI, archivio e sveglie
├── NoteRepository.kt      modello Note + salvataggio JSON
├── Recurrence.kt          regole di ripetizione e utilità date
├── ReminderScheduler.kt   pianificazione allarmi e canale notifiche
├── ReminderReceiver.kt    mostra la notifica, gestisce Fatto / Rimanda
└── BootReceiver.kt        ripianifica dopo riavvio
```
