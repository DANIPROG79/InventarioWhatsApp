# Inventario WhatsApp — prototipo Android

Questa cartella contiene il **codice sorgente** e una procedura automatizzata per generare un APK di prova. Non contiene un APK già compilato.

## Funzioni del prototipo
- Fotocamera posteriore.
- Lettura barcode tramite Google ML Kit.
- OCR tramite Google ML Kit per riconoscere stringhe alfanumeriche.
- Campo codice modificabile e inserimento manuale.
- Quantità numerica.
- Messaggio nel formato `CODICE QUANTITA`.
- Memorizzazione locale del nome del gruppo preferito come promemoria.
- Condivisione del messaggio verso WhatsApp.

## Generare l'APK senza installare Android Studio
1. Crea un account GitHub, se non ne hai già uno.
2. Crea un nuovo repository GitHub vuoto.
3. Carica nel repository tutti i file e le cartelle contenuti in questo progetto (compresa la cartella `.github`).
4. Apri la scheda **Actions** del repository.
5. Seleziona **Build APK** e premi **Run workflow** (oppure attendi il build automatico dopo il push su `main`).
6. Al termine, apri il run completato e scarica l'artifact **InventarioWhatsApp-debug**.
7. Estrai lo ZIP dell'artifact e trasferisci `app-debug.apk` sul telefono Android.
8. Apri l'APK sul telefono e autorizza l'installazione da quella sorgente, se Android lo richiede.

## Limiti da conoscere prima del test
1. WhatsApp non offre alle normali app Android un metodo ufficiale per indirizzare automaticamente un messaggio a un gruppo privato specifico. Il nome salvato è un promemoria: l'operatore deve scegliere il gruppo e confermare in WhatsApp.
2. Il riconoscimento OCR è una prima euristica generica, non un modello addestrato sui vostri cartellini e cartigli. **Controllare sempre il codice** (in particolare O/0 e I/1) prima dell'invio.
3. Il lettore barcode usa ML Kit; i formati supportati dipendono dalla libreria. Il formato del barcode della foto fornita non è stato verificato con una decodifica strumentale.
4. Il prototipo non conserva le foto e non invia dati a un server. Il testo viene condiviso solo quando l'operatore preme il pulsante.
5. Questa è una build di prova non certificata per l'inventario di produzione. Va testata su diversi cartellini, cartigli e telefoni prima dell'uso operativo.

## Compilazione locale (alternativa)
Aprire il progetto in Android Studio, sincronizzare Gradle e scegliere **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Privacy
Il prototipo elabora localmente le immagini tramite ML Kit e non carica le fotografie su un server.
