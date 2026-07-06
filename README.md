# Confronto coppie di file XML (upgrade di sistema)

Strumento **Java** per confrontare coppie di file XML prodotti **prima**
("vecchio") e **dopo** ("nuovo") un upgrade di sistema, pensato sia per
utenti tecnici XML sia per utenti funzionali. Confronta **tutti i campi**
dei due file (elementi, testi e attributi) e genera un report che evidenzia
le discrepanze di **mappatura** (path XML diversi) e di **contenuto** dei tag.

## Cosa rileva

| Categoria | Significato |
|---|---|
| **Uguale** | stesso path e stesso valore |
| **Formato diverso** | stesso valore logico ma scritto diversamente: numeri (`1.234,50` vs `1234.50`), date (`01/03/2026` vs `2026-03-01` vs `20260301`), booleani (`si` vs `true`), spazi |
| **Valore diverso** | stesso path XML ma contenuto diverso |
| **Path cambiato** | stesso valore presente in entrambi i file ma sotto un path diverso (mappatura cambiata); segnala anche i tag rinominati e i valori spostati da elemento ad attributo |
| **Solo nel vecchio / Solo nel nuovo** | campo presente in uno solo dei due file |

## Architettura

- `src/main/java/xmlcompare/` — libreria di analisi
  - `Appiattitore` — appiattimento dell'XML in campi `(path, valore)`
  - `Normalizzatore` — forma canonica di numeri, date, booleani e spazi
  - `Confrontatore` — abbinamento dei campi e classificazione delle discrepanze
  - `Abbinatore`, `EstrattoreId`, `LettoreCsv` — abbinamento delle coppie
    tramite CSV e/o estrazione dell'ID da un path
  - `GeneratoreReport` — export HTML / CSV / JSON
  - `Cli` — interfaccia a riga di comando
- `src/main/java/xmlcompare/web/` — applicazione web (JDK `HttpServer`,
  **zero dipendenze esterne a runtime**): upload + report interattivo
- `samples/` — file di esempio per provare subito il tool
- `src/test/java/` — test JUnit 5, incluso un test di integrazione
  end-to-end del server web

## Requisiti e build

Java 21+ e Maven.

```bash
mvn package          # compila, esegue i test e produce target/xmlcompare.jar
```

## Uso — applicazione web

```bash
java -jar target/xmlcompare.jar --server 8080
# poi apri http://127.0.0.1:8080
```

1. Carica i file XML **vecchi** e **nuovi** (selezione multipla).
2. Indica come abbinare le coppie (vedi sotto).
3. Il report si apre nel browser: sezioni per coppia, filtri per categoria,
   ricerca su path/valori, e download in **HTML**, **CSV** (per Excel) e **JSON**.

## Uso — riga di comando

```bash
java -jar target/xmlcompare.jar \
  --vecchi samples/vecchi --nuovi samples/nuovi \
  --coppie samples/coppie_per_id.csv \
  --out report.html --csv-out discrepanze.csv --json-out risultati.json
```

Exit code: `0` se tutte le coppie sono OK, `1` se ci sono difformita' o
avvisi, `2` per errori d'uso — comodo per pipeline automatiche.

## Abbinamento delle coppie

Il CSV delle coppie supporta due modalita', riconosciute dall'intestazione
(separatore `;`, `,` o tab):

**1. Per nome file**

```csv
file_vecchio;file_nuovo
export_A.xml;out_novo_sistema_01.xml
```

**2. Per ID univoco estratto da un path** — utile quando i nomi file cambiano
tra i due sistemi: l'ID viene letto dentro ogni XML al path indicato.

```csv
id;id_path
ORD-2026-001;/Ordine/Testata/IdOrdine
```

La colonna `id_path` e' opzionale: se manca, il path va indicato nel campo
"Path identificativo" del form (o `--id-path` da CLI). Il path accetta anche
attributi (`/Documento/@id`) e indici (`/Doc/Righe/Riga[2]/Id`); i namespace
vengono ignorati.

**Senza CSV**: con un path identificativo i file vengono abbinati
automaticamente per ID; altrimenti per nome file identico.

Ogni file/ID senza corrispondenza viene elencato negli **avvisi di
abbinamento** del report, cosi' nessuna coppia si perde in silenzio.

## Test

```bash
mvn test
```

## Prova rapida con i file di esempio

```bash
mvn package
java -jar target/xmlcompare.jar --server 8080
# carica samples/vecchi/*.xml, samples/nuovi/*.xml e samples/coppie_per_id.csv
```

I file di esempio simulano un upgrade reale: date in formato diverso, numeri
con separatori diversi, campi spostati (`Cliente/Codice` →
`CodiceCliente`), valori migrati da elemento ad attributo
(`CodiceValuta` → `Valuta/@codice`) e campi aggiunti/rimossi.
