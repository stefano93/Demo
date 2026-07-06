package xmlcompare;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Interfaccia a riga di comando per gli utenti tecnici.
 *
 * <pre>
 * java -jar xmlcompare.jar --vecchi cartella_vecchi --nuovi cartella_nuovi \
 *     --coppie coppie.csv --out report.html
 *
 * java -jar xmlcompare.jar --vecchi v/ --nuovi n/ \
 *     --id-path /Ordine/Testata/IdOrdine --out report.html --csv-out diff.csv
 *
 * java -jar xmlcompare.jar --server 8080     # avvia l'applicazione web
 * </pre>
 *
 * <p>Exit code: 0 se tutte le coppie sono OK, 1 se ci sono difformita' o
 * avvisi, 2 per errori d'uso.</p>
 */
public final class Cli {

    private Cli() {
    }

    public static void main(String[] argomenti) throws Exception {
        System.exit(esegui(argomenti));
    }

    static int esegui(String[] argomenti) throws Exception {
        List<String> vecchi = new ArrayList<>();
        List<String> nuovi = new ArrayList<>();
        String coppie = null;
        String idPath = "";
        String out = null;
        String csvOut = null;
        String jsonOut = null;

        for (int i = 0; i < argomenti.length; i++) {
            switch (argomenti[i]) {
                case "--server" -> {
                    int porta = i + 1 < argomenti.length ? Integer.parseInt(argomenti[i + 1]) : 8080;
                    xmlcompare.web.ServerWeb applicazione = new xmlcompare.web.ServerWeb(porta);
                    applicazione.avvia();
                    System.out.println("Server in ascolto su http://127.0.0.1:" + applicazione.porta());
                    Thread.currentThread().join(); // resta in ascolto
                    return 0;
                }
                case "--vecchi" -> i = raccogli(argomenti, i, vecchi);
                case "--nuovi" -> i = raccogli(argomenti, i, nuovi);
                case "--coppie" -> coppie = valore(argomenti, ++i);
                case "--id-path" -> idPath = valore(argomenti, ++i);
                case "--out" -> out = valore(argomenti, ++i);
                case "--csv-out" -> csvOut = valore(argomenti, ++i);
                case "--json-out" -> jsonOut = valore(argomenti, ++i);
                case "--help", "-h" -> {
                    stampaAiuto();
                    return 0;
                }
                default -> {
                    System.err.println("Argomento non riconosciuto: " + argomenti[i]);
                    stampaAiuto();
                    return 2;
                }
            }
        }

        if (vecchi.isEmpty() || nuovi.isEmpty()) {
            System.err.println("Errore: indicare --vecchi e --nuovi (file o cartelle)");
            stampaAiuto();
            return 2;
        }

        Map<String, byte[]> fileVecchi = caricaFile(vecchi);
        Map<String, byte[]> fileNuovi = caricaFile(nuovi);
        if (fileVecchi.isEmpty() || fileNuovi.isEmpty()) {
            System.err.println("Errore: nessun file XML trovato tra i vecchi o tra i nuovi");
            return 2;
        }

        byte[] csvCoppie = coppie != null ? Files.readAllBytes(Path.of(coppie)) : null;
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(fileVecchi, fileNuovi, csvCoppie, idPath);

        for (String avviso : esito.avvisi()) {
            System.err.println("AVVISO: " + avviso);
        }

        List<RisultatoCoppia> risultati = new ArrayList<>();
        for (Coppia coppia : esito.coppie()) {
            risultati.add(Confrontatore.confrontaFile(coppia.idCoppia(),
                    coppia.nomeVecchio(), fileVecchi.get(coppia.nomeVecchio()),
                    coppia.nomeNuovo(), fileNuovi.get(coppia.nomeNuovo())));
        }

        int difformi = 0;
        for (RisultatoCoppia r : risultati) {
            StringBuilder dettaglio = new StringBuilder();
            for (Map.Entry<Categoria, Integer> voce : r.conteggi().entrySet()) {
                if (voce.getKey() != Categoria.UGUALE && voce.getValue() > 0) {
                    if (dettaglio.length() > 0) {
                        dettaglio.append(", ");
                    }
                    dettaglio.append(voce.getKey().codice()).append(": ").append(voce.getValue());
                }
            }
            System.out.printf("[%-8s] %s: %s -> %s%s%s%n", r.esito(), r.idCoppia(),
                    r.fileVecchio(), r.fileNuovo(),
                    dettaglio.length() > 0 ? "  (" + dettaglio + ")" : "",
                    r.errore().isEmpty() ? "" : "  " + r.errore());
            if (!r.esito().equals("OK")) {
                difformi++;
            }
        }

        if (out != null) {
            Files.writeString(Path.of(out), GeneratoreReport.generaHtml(risultati, esito.avvisi(), null),
                    StandardCharsets.UTF_8);
            System.out.println("Report HTML scritto in " + out);
        }
        if (csvOut != null) {
            Files.writeString(Path.of(csvOut), GeneratoreReport.generaCsv(risultati),
                    StandardCharsets.UTF_8);
            System.out.println("CSV scritto in " + csvOut);
        }
        if (jsonOut != null) {
            Files.writeString(Path.of(jsonOut), GeneratoreReport.generaJson(risultati, esito.avvisi()),
                    StandardCharsets.UTF_8);
            System.out.println("JSON scritto in " + jsonOut);
        }

        System.out.printf("%nCoppie confrontate: %d - difformi: %d - avvisi: %d%n",
                risultati.size(), difformi, esito.avvisi().size());
        return (difformi > 0 || !esito.avvisi().isEmpty()) ? 1 : 0;
    }

    /** Consuma i valori successivi finche' non incontra un'altra opzione. */
    private static int raccogli(String[] argomenti, int i, List<String> destinazione) {
        while (i + 1 < argomenti.length && !argomenti[i + 1].startsWith("--")) {
            destinazione.add(argomenti[++i]);
        }
        return i;
    }

    private static String valore(String[] argomenti, int i) {
        if (i >= argomenti.length) {
            throw new IllegalArgumentException("Valore mancante per l'opzione " + argomenti[i - 1]);
        }
        return argomenti[i];
    }

    private static Map<String, byte[]> caricaFile(List<String> percorsi) throws IOException {
        Map<String, byte[]> fileDati = new LinkedHashMap<>();
        for (String voce : percorsi) {
            Path percorso = Path.of(voce);
            if (Files.isDirectory(percorso)) {
                Map<String, byte[]> ordinati = new TreeMap<>();
                try (Stream<Path> flusso = Files.list(percorso)) {
                    for (Path xml : flusso.filter(p -> p.toString().toLowerCase().endsWith(".xml"))
                            .toList()) {
                        ordinati.put(xml.getFileName().toString(), Files.readAllBytes(xml));
                    }
                }
                fileDati.putAll(ordinati);
            } else if (Files.isRegularFile(percorso)) {
                fileDati.put(percorso.getFileName().toString(), Files.readAllBytes(percorso));
            } else {
                System.err.println("Attenzione: '" + voce + "' non trovato, ignorato");
            }
        }
        return fileDati;
    }

    private static void stampaAiuto() {
        System.out.println("""
            Confronta coppie di file XML (vecchio vs nuovo) e genera un report
            delle discrepanze di path e di contenuto.

            Uso:
              --vecchi <file|cartella>...   XML prodotti prima dell'upgrade
              --nuovi <file|cartella>...    XML prodotti dopo l'upgrade
              --coppie <file.csv>           CSV con le coppie da confrontare
              --id-path <path>              path del tag/attributo con l'ID univoco,
                                            es. /Ordine/Testata/IdOrdine
              --out <report.html>           report HTML da generare
              --csv-out <file.csv>          esporta le discrepanze in CSV
              --json-out <file.json>        esporta i risultati in JSON
              --server [porta]              avvia l'applicazione web (default 8080)
            """);
    }
}
