package xmlcompare.web;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import xmlcompare.Abbinatore;
import xmlcompare.Confrontatore;
import xmlcompare.Coppia;
import xmlcompare.EsitoAbbinamento;
import xmlcompare.GeneratoreReport;
import xmlcompare.RisultatoCoppia;

/**
 * Applicazione web per il confronto di coppie di file XML, senza dipendenze
 * esterne (JDK {@code HttpServer}).
 *
 * <p>Avvio: {@code java -cp target/classes xmlcompare.web.ServerWeb [porta]}
 * oppure {@code java -jar target/xmlcompare.jar --server [porta]} — poi
 * aprire {@code http://127.0.0.1:8080}.</p>
 */
public final class ServerWeb {

    private static final int MASSIMO_CORPO = 200 * 1024 * 1024; // 200 MB per richiesta
    private static final int MASSIMO_SESSIONI = 20;

    private record Sessione(List<RisultatoCoppia> risultati, List<String> avvisi) {
    }

    // risultati recenti tenuti in memoria per i download (token -> sessione)
    private final Map<String, Sessione> sessioni =
            new LinkedHashMap<>(16, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Sessione> eldest) {
                    return size() > MASSIMO_SESSIONI;
                }
            };

    private final HttpServer server;

    public ServerWeb(int porta) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", porta), 0);
        server.createContext("/", this::gestisci);
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4));
    }

    public void avvia() {
        server.start();
    }

    public void ferma() {
        server.stop(0);
    }

    public int porta() {
        return server.getAddress().getPort();
    }

    public static void main(String[] argomenti) throws IOException {
        int porta = argomenti.length > 0 ? Integer.parseInt(argomenti[0]) : 8080;
        ServerWeb applicazione = new ServerWeb(porta);
        applicazione.avvia();
        System.out.println("Server in ascolto su http://127.0.0.1:" + applicazione.porta());
    }

    // ------------------------------------------------------------------
    // Routing
    // ------------------------------------------------------------------

    private void gestisci(HttpExchange scambio) throws IOException {
        try {
            String percorso = scambio.getRequestURI().getPath();
            String metodo = scambio.getRequestMethod();
            if (metodo.equals("GET") && percorso.equals("/")) {
                rispondi(scambio, 200, "text/html; charset=utf-8", paginaIndice(""));
            } else if (metodo.equals("POST") && percorso.equals("/confronta")) {
                gestisciConfronta(scambio);
            } else if (metodo.equals("GET") && percorso.startsWith("/scarica/")) {
                gestisciScarica(scambio, percorso);
            } else {
                rispondi(scambio, 404, "text/plain; charset=utf-8", "Pagina non trovata");
            }
        } catch (Exception e) {
            rispondi(scambio, 500, "text/plain; charset=utf-8",
                    "Errore interno: " + e.getMessage());
        } finally {
            scambio.close();
        }
    }

    private void gestisciConfronta(HttpExchange scambio) throws IOException {
        byte[] corpo = leggiCorpo(scambio);
        if (corpo == null) {
            rispondi(scambio, 413, "text/plain; charset=utf-8", "Richiesta troppo grande");
            return;
        }
        String contentType = scambio.getRequestHeaders().getFirst("Content-Type");
        List<Multipart.Parte> parti = Multipart.analizza(contentType, corpo);

        Map<String, byte[]> fileVecchi = new LinkedHashMap<>();
        Map<String, byte[]> fileNuovi = new LinkedHashMap<>();
        byte[] csvCoppie = null;
        String idPath = "";
        for (Multipart.Parte parte : parti) {
            switch (parte.nome()) {
                case "vecchi" -> aggiungiFile(fileVecchi, parte);
                case "nuovi" -> aggiungiFile(fileNuovi, parte);
                case "coppie" -> {
                    if (parte.eFile() && parte.contenuto().length > 0) {
                        csvCoppie = parte.contenuto();
                    }
                }
                case "id_path" -> idPath = parte.testo().strip();
                default -> {
                    // campo non riconosciuto: ignorato
                }
            }
        }

        if (fileVecchi.isEmpty() || fileNuovi.isEmpty()) {
            rispondi(scambio, 400, "text/html; charset=utf-8",
                    paginaIndice("Carica almeno un file XML vecchio e uno nuovo."));
            return;
        }

        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(fileVecchi, fileNuovi, csvCoppie, idPath);
        List<RisultatoCoppia> risultati = new ArrayList<>();
        for (Coppia coppia : esito.coppie()) {
            risultati.add(Confrontatore.confrontaFile(coppia.idCoppia(),
                    coppia.nomeVecchio(), fileVecchi.get(coppia.nomeVecchio()),
                    coppia.nomeNuovo(), fileNuovi.get(coppia.nomeNuovo())));
        }

        String token = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        synchronized (sessioni) {
            sessioni.put(token, new Sessione(risultati, esito.avvisi()));
        }
        rispondi(scambio, 200, "text/html; charset=utf-8",
                GeneratoreReport.generaHtml(risultati, esito.avvisi(), token));
    }

    private static void aggiungiFile(Map<String, byte[]> destinazione, Multipart.Parte parte) {
        if (!parte.eFile() || parte.contenuto().length == 0) {
            return;
        }
        // alcuni browser inviano il percorso completo: teniamo solo il nome
        String nome = parte.nomeFile().replace('\\', '/');
        int barra = nome.lastIndexOf('/');
        if (barra >= 0) {
            nome = nome.substring(barra + 1);
        }
        if (!nome.isEmpty()) {
            destinazione.put(nome, parte.contenuto());
        }
    }

    private void gestisciScarica(HttpExchange scambio, String percorso) throws IOException {
        String[] segmenti = percorso.split("/");
        if (segmenti.length != 4) {
            rispondi(scambio, 404, "text/plain; charset=utf-8", "Formato non disponibile.");
            return;
        }
        String token = segmenti[2];
        String nome = segmenti[3];
        Sessione sessione;
        synchronized (sessioni) {
            sessione = sessioni.get(token);
        }
        if (sessione == null) {
            rispondi(scambio, 404, "text/plain; charset=utf-8",
                    "Sessione scaduta: rilancia il confronto.");
            return;
        }
        String corpo;
        String mime;
        switch (nome) {
            case "report.html" -> {
                corpo = GeneratoreReport.generaHtml(sessione.risultati(), sessione.avvisi(), null);
                mime = "text/html; charset=utf-8";
            }
            case "discrepanze.csv" -> {
                corpo = GeneratoreReport.generaCsv(sessione.risultati());
                mime = "text/csv; charset=utf-8";
            }
            case "risultati.json" -> {
                corpo = GeneratoreReport.generaJson(sessione.risultati(), sessione.avvisi());
                mime = "application/json; charset=utf-8";
            }
            default -> {
                rispondi(scambio, 404, "text/plain; charset=utf-8", "Formato non disponibile.");
                return;
            }
        }
        scambio.getResponseHeaders().set("Content-Disposition",
                "attachment; filename=" + nome);
        rispondi(scambio, 200, mime, corpo);
    }

    // ------------------------------------------------------------------
    // Utility HTTP
    // ------------------------------------------------------------------

    private static byte[] leggiCorpo(HttpExchange scambio) throws IOException {
        var buffer = new java.io.ByteArrayOutputStream();
        byte[] blocco = new byte[64 * 1024];
        int letti;
        try (var flusso = scambio.getRequestBody()) {
            while ((letti = flusso.read(blocco)) != -1) {
                buffer.write(blocco, 0, letti);
                if (buffer.size() > MASSIMO_CORPO) {
                    return null;
                }
            }
        }
        return buffer.toByteArray();
    }

    private static void rispondi(HttpExchange scambio, int stato, String contentType,
                                 String corpo) throws IOException {
        byte[] dati = corpo.getBytes(StandardCharsets.UTF_8);
        scambio.getResponseHeaders().set("Content-Type", contentType);
        scambio.sendResponseHeaders(stato, dati.length);
        try (OutputStream uscita = scambio.getResponseBody()) {
            uscita.write(dati);
        }
    }

    // ------------------------------------------------------------------
    // Pagina di upload
    // ------------------------------------------------------------------

    private static String paginaIndice(String errore) {
        String riquadroErrore = errore.isEmpty() ? ""
                : "<div class=\"errore\">" + GeneratoreReport.escapeHtml(errore) + "</div>\n";
        return """
            <!DOCTYPE html>
            <html lang="it">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Confronto XML — Upload</title>
            <style>
              * { box-sizing: border-box; }
              body { margin: 0; font-family: "Segoe UI", system-ui, sans-serif; background: #f4f5f7; color: #1f2430; }
              header { background: #1e293b; color: #fff; padding: 18px 28px; }
              header h1 { margin: 0 0 4px; font-size: 21px; }
              header .sotto { color: #cbd5e1; font-size: 13px; }
              main { max-width: 860px; margin: 0 auto; padding: 24px 28px 60px; }
              .riquadro { background: #fff; border: 1px solid #e2e4e8; border-radius: 10px; padding: 20px 24px; margin-bottom: 18px; }
              h2 { font-size: 16px; margin: 0 0 6px; }
              p.descrizione { margin: 0 0 14px; font-size: 13.5px; color: #475569; }
              label.campo { display: block; font-weight: 600; font-size: 14px; margin: 14px 0 6px; }
              input[type="file"], input[type="text"] { width: 100%; padding: 9px 11px; border: 1px solid #cbd5e1; border-radius: 8px; background: #f8fafc; font-size: 13.5px; }
              .suggerimento { font-size: 12.5px; color: #64748b; margin-top: 4px; }
              button { margin-top: 20px; background: #1e293b; color: #fff; border: 0; border-radius: 8px; padding: 12px 26px; font-size: 15px; font-weight: 600; cursor: pointer; }
              button:hover { background: #334155; }
              .errore { border-left: 4px solid #dc2626; background: #fef2f2; color: #991b1b; padding: 12px 16px; border-radius: 8px; margin-bottom: 18px; font-size: 14px; }
              code { background: #eef0f3; padding: 1px 5px; border-radius: 4px; font-size: 12.5px; }
              details.aiuto { font-size: 13.5px; color: #334155; margin-top: 10px; }
              details.aiuto pre { background: #f1f5f9; padding: 10px 12px; border-radius: 8px; overflow-x: auto; font-size: 12.5px; }
            </style>
            </head>
            <body>
            <header>
              <h1>Confronto coppie di file XML</h1>
              <div class="sotto">Verifica delle mappature dopo un upgrade di sistema: path XML e contenuto dei tag</div>
            </header>
            <main>
              %%ERRORE%%
              <form method="post" action="/confronta" enctype="multipart/form-data">
                <div class="riquadro">
                  <h2>1. File XML</h2>
                  <p class="descrizione">Carica i file prodotti dal sistema <b>prima</b> dell'upgrade (vecchi) e quelli prodotti <b>dopo</b> (nuovi). Puoi selezionare piu' file per campo.</p>
                  <label class="campo" for="vecchi">File XML vecchi</label>
                  <input type="file" id="vecchi" name="vecchi" accept=".xml,text/xml" multiple required>
                  <label class="campo" for="nuovi">File XML nuovi</label>
                  <input type="file" id="nuovi" name="nuovi" accept=".xml,text/xml" multiple required>
                </div>
                <div class="riquadro">
                  <h2>2. Abbinamento delle coppie</h2>
                  <p class="descrizione">Indica come abbinare ogni file vecchio al corrispondente file nuovo.</p>
                  <label class="campo" for="coppie">File CSV delle coppie (opzionale)</label>
                  <input type="file" id="coppie" name="coppie" accept=".csv,text/csv">
                  <div class="suggerimento">Colonne <code>file_vecchio;file_nuovo</code> oppure <code>id</code> (con opzionale <code>id_path</code>). Separatore <code>;</code> o <code>,</code>.</div>
                  <label class="campo" for="id_path">Path identificativo (opzionale)</label>
                  <input type="text" id="id_path" name="id_path" placeholder="/Documento/Testata/IdFile">
                  <div class="suggerimento">Path del tag (o attributo, es. <code>/Documento/@id</code>) che contiene l'ID univoco del file: i file vecchi e nuovi con lo stesso ID vengono confrontati tra loro. Usato dal CSV in modalita' <code>id</code> o, senza CSV, per abbinare automaticamente tutti i file.</div>
                  <details class="aiuto">
                    <summary>Esempi di CSV</summary>
                    <pre>modalita' per nome file:
            file_vecchio;file_nuovo
            ordine_001_v1.xml;ordine_001_v2.xml

            modalita' per ID (con path nel CSV):
            id;id_path
            ORD-2026-001;/Ordine/Testata/IdOrdine

            modalita' per ID (path indicato nel campo qui sopra):
            id
            ORD-2026-001
            ORD-2026-002</pre>
                  </details>
                  <p class="descrizione" style="margin-top:12px">Senza CSV e senza path identificativo, i file vengono abbinati per <b>nome file identico</b>.</p>
                </div>
                <button type="submit">Confronta e genera report</button>
              </form>
            </main>
            </body>
            </html>
            """.replace("%%ERRORE%%", riquadroErrore);
    }
}
