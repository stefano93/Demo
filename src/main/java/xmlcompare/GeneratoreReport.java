package xmlcompare;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Genera il report di confronto in HTML (file autonomo con CSS e JavaScript
 * inline, condiviso tra web app e CLI), CSV per Excel e JSON.
 */
public final class GeneratoreReport {

    private GeneratoreReport() {
    }

    // ------------------------------------------------------------------
    // Utility
    // ------------------------------------------------------------------

    public static String escapeHtml(String testo) {
        return testo.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    public static Map<Categoria, Integer> totaliGlobali(List<RisultatoCoppia> risultati) {
        Map<Categoria, Integer> totali = new java.util.EnumMap<>(Categoria.class);
        for (Categoria cat : Categoria.values()) {
            totali.put(cat, 0);
        }
        for (RisultatoCoppia r : risultati) {
            for (Map.Entry<Categoria, Integer> voce : r.conteggi().entrySet()) {
                totali.merge(voce.getKey(), voce.getValue(), Integer::sum);
            }
        }
        return totali;
    }

    // ------------------------------------------------------------------
    // CSV
    // ------------------------------------------------------------------

    public static String generaCsv(List<RisultatoCoppia> risultati) {
        StringBuilder sb = new StringBuilder();
        rigaCsv(sb, "id_coppia", "file_vecchio", "file_nuovo", "categoria",
                "path_vecchio", "path_nuovo", "valore_vecchio", "valore_nuovo", "nota");
        for (RisultatoCoppia r : risultati) {
            if (!r.errore().isEmpty()) {
                rigaCsv(sb, r.idCoppia(), r.fileVecchio(), r.fileNuovo(), "errore",
                        "", "", "", "", r.errore());
                continue;
            }
            for (Discrepanza d : r.discrepanze()) {
                if (d.categoria() == Categoria.UGUALE) {
                    continue;
                }
                rigaCsv(sb, r.idCoppia(), r.fileVecchio(), r.fileNuovo(),
                        d.categoria().etichetta(), d.pathVecchio(), d.pathNuovo(),
                        d.valoreVecchio(), d.valoreNuovo(), d.nota());
            }
        }
        return sb.toString();
    }

    private static void rigaCsv(StringBuilder sb, String... campi) {
        for (int i = 0; i < campi.length; i++) {
            if (i > 0) {
                sb.append(';');
            }
            String campo = campi[i];
            if (campo.contains(";") || campo.contains("\"") || campo.contains("\n")) {
                sb.append('"').append(campo.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(campo);
            }
        }
        sb.append("\r\n");
    }

    // ------------------------------------------------------------------
    // JSON
    // ------------------------------------------------------------------

    public static String generaJson(List<RisultatoCoppia> risultati, List<String> avvisi) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"generato_il\": ").append(stringaJson(
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss"))));
        sb.append(",\n  \"totali\": {");
        Map<Categoria, Integer> totali = totaliGlobali(risultati);
        boolean primo = true;
        for (Categoria cat : Categoria.values()) {
            if (!primo) {
                sb.append(", ");
            }
            sb.append(stringaJson(cat.codice())).append(": ").append(totali.get(cat));
            primo = false;
        }
        sb.append("},\n  \"avvisi\": [");
        for (int i = 0; i < avvisi.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(stringaJson(avvisi.get(i)));
        }
        sb.append("],\n  \"coppie\": [\n");
        for (int i = 0; i < risultati.size(); i++) {
            RisultatoCoppia r = risultati.get(i);
            sb.append("    {\"id\": ").append(stringaJson(r.idCoppia()));
            sb.append(", \"file_vecchio\": ").append(stringaJson(r.fileVecchio()));
            sb.append(", \"file_nuovo\": ").append(stringaJson(r.fileNuovo()));
            sb.append(", \"esito\": ").append(stringaJson(r.esito()));
            sb.append(", \"errore\": ").append(stringaJson(r.errore()));
            sb.append(", \"conteggi\": {");
            Map<Categoria, Integer> conteggi = r.conteggi();
            boolean primaCategoria = true;
            for (Categoria cat : Categoria.values()) {
                if (!primaCategoria) {
                    sb.append(", ");
                }
                sb.append(stringaJson(cat.codice())).append(": ").append(conteggi.get(cat));
                primaCategoria = false;
            }
            sb.append("}, \"discrepanze\": [");
            List<Discrepanza> discrepanze = r.discrepanze();
            for (int j = 0; j < discrepanze.size(); j++) {
                Discrepanza d = discrepanze.get(j);
                if (j > 0) {
                    sb.append(",");
                }
                sb.append("\n      {\"categoria\": ").append(stringaJson(d.categoria().codice()));
                sb.append(", \"path_vecchio\": ").append(stringaJson(d.pathVecchio()));
                sb.append(", \"path_nuovo\": ").append(stringaJson(d.pathNuovo()));
                sb.append(", \"valore_vecchio\": ").append(stringaJson(d.valoreVecchio()));
                sb.append(", \"valore_nuovo\": ").append(stringaJson(d.valoreNuovo()));
                sb.append(", \"nota\": ").append(stringaJson(d.nota())).append("}");
            }
            sb.append(discrepanze.isEmpty() ? "]" : "\n    ]");
            sb.append("}");
            if (i < risultati.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append("  ]\n}\n");
        return sb.toString();
    }

    private static String stringaJson(String valore) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < valore.length(); i++) {
            char c = valore.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    // ------------------------------------------------------------------
    // HTML
    // ------------------------------------------------------------------

    private static final String STILE = """
      :root {
        --uguale: #6b7280; --formato: #b45309; --valore: #b91c1c;
        --spostato: #6d28d9; --solo_vecchio: #0e7490; --solo_nuovo: #15803d;
        --sfondo: #f4f5f7; --carta: #ffffff; --bordo: #e2e4e8; --testo: #1f2430;
      }
      * { box-sizing: border-box; }
      body { margin: 0; font-family: "Segoe UI", system-ui, sans-serif; background: var(--sfondo); color: var(--testo); }
      header { background: #1e293b; color: #fff; padding: 18px 28px; }
      header h1 { margin: 0 0 4px; font-size: 21px; }
      header .sotto { color: #cbd5e1; font-size: 13px; }
      main { max-width: 1280px; margin: 0 auto; padding: 20px 28px 60px; }
      .riquadro { background: var(--carta); border: 1px solid var(--bordo); border-radius: 10px; padding: 16px 20px; margin-bottom: 18px; }
      .totali { display: flex; flex-wrap: wrap; gap: 10px; }
      .badge { display: inline-flex; align-items: center; gap: 7px; padding: 6px 12px; border-radius: 999px; font-size: 13px; font-weight: 600; background: #eef0f3; }
      .pallino { width: 10px; height: 10px; border-radius: 50%; display: inline-block; }
      .avvisi { border-left: 4px solid #d97706; }
      .avvisi ul { margin: 6px 0 0 18px; padding: 0; font-size: 13.5px; }
      details.coppia { background: var(--carta); border: 1px solid var(--bordo); border-radius: 10px; margin-bottom: 14px; overflow: hidden; }
      details.coppia > summary { cursor: pointer; list-style: none; padding: 14px 20px; display: flex; flex-wrap: wrap; align-items: center; gap: 12px; }
      details.coppia > summary::-webkit-details-marker { display: none; }
      .esito { font-size: 12px; font-weight: 700; padding: 4px 10px; border-radius: 6px; letter-spacing: .04em; }
      .esito.OK { background: #dcfce7; color: #166534; }
      .esito.DIFFORME { background: #fee2e2; color: #991b1b; }
      .esito.ERRORE { background: #fef3c7; color: #92400e; }
      .nomi-file { font-size: 14px; }
      .nomi-file b { font-weight: 600; }
      .freccia { color: #94a3b8; }
      .mini-conteggi { margin-left: auto; display: flex; gap: 6px; flex-wrap: wrap; font-size: 12px; }
      .mini-conteggi span { padding: 3px 8px; border-radius: 6px; background: #f1f2f5; font-weight: 600; }
      .contenuto-coppia { border-top: 1px solid var(--bordo); padding: 14px 20px 20px; }
      .filtri { display: flex; flex-wrap: wrap; gap: 14px; align-items: center; margin-bottom: 12px; font-size: 13px; }
      .filtri label { display: inline-flex; align-items: center; gap: 5px; cursor: pointer; }
      .filtri input[type="search"] { padding: 6px 10px; border: 1px solid var(--bordo); border-radius: 7px; min-width: 230px; font-size: 13px; }
      .contenitore-tabella { overflow-x: auto; }
      table { border-collapse: collapse; width: 100%; font-size: 13px; }
      th, td { text-align: left; padding: 7px 10px; border-bottom: 1px solid var(--bordo); vertical-align: top; }
      th { background: #f8fafc; position: sticky; top: 0; font-size: 12px; text-transform: uppercase; letter-spacing: .03em; color: #475569; }
      td.categoria { white-space: nowrap; font-weight: 700; font-size: 12px; }
      td .path { font-family: ui-monospace, Consolas, monospace; font-size: 12px; word-break: break-all; }
      td .valore { font-family: ui-monospace, Consolas, monospace; font-size: 12px; word-break: break-all; background: #f6f7f9; padding: 1px 5px; border-radius: 4px; display: inline-block; }
      tr[data-cat="uguale"] td.categoria { color: var(--uguale); }
      tr[data-cat="formato"] td.categoria { color: var(--formato); }
      tr[data-cat="valore"] td.categoria { color: var(--valore); }
      tr[data-cat="spostato"] td.categoria { color: var(--spostato); }
      tr[data-cat="solo_vecchio"] td.categoria { color: var(--solo_vecchio); }
      tr[data-cat="solo_nuovo"] td.categoria { color: var(--solo_nuovo); }
      .errore-coppia { color: #92400e; background: #fef3c7; border-radius: 8px; padding: 10px 14px; font-size: 14px; }
      .nota { color: #64748b; font-size: 12px; }
      .vuoto { color: #94a3b8; font-style: italic; font-size: 12px; }
      .legenda { font-size: 12.5px; color: #475569; margin-top: 6px; }
      a.bottone { display: inline-block; padding: 8px 14px; border-radius: 8px; background: #1e293b; color: #fff; text-decoration: none; font-size: 13px; font-weight: 600; margin-right: 8px; }
      """;

    private static final String SCRIPT = """
      // filtri per categoria + ricerca testuale, indipendenti per ogni coppia
      document.querySelectorAll('details.coppia').forEach(function (blocco) {
        var filtri = blocco.querySelectorAll('.filtro-cat');
        var ricerca = blocco.querySelector('.ricerca');
        var righe = blocco.querySelectorAll('tbody tr');
        function applica() {
          var attive = {};
          filtri.forEach(function (f) { attive[f.dataset.cat] = f.checked; });
          var testo = ricerca ? ricerca.value.toLowerCase() : '';
          righe.forEach(function (riga) {
            var visibile = attive[riga.dataset.cat];
            if (visibile && testo) {
              visibile = riga.textContent.toLowerCase().indexOf(testo) !== -1;
            }
            riga.hidden = !visibile;
          });
        }
        filtri.forEach(function (f) { f.addEventListener('change', applica); });
        if (ricerca) ricerca.addEventListener('input', applica);
      });
      """;

    /**
     * Report HTML autonomo. {@code token} abilita i bottoni di download della
     * web app; con {@code null} (uso da CLI) i bottoni non vengono emessi.
     */
    public static String generaHtml(List<RisultatoCoppia> risultati, List<String> avvisi,
                                    String token) {
        StringBuilder sb = new StringBuilder(64 * 1024);
        String generatoIl = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss"));

        sb.append("<!DOCTYPE html>\n<html lang=\"it\">\n<head>\n<meta charset=\"utf-8\">\n")
          .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
          .append("<title>Report confronto XML</title>\n<style>\n").append(STILE)
          .append("</style>\n</head>\n<body>\n<header>\n")
          .append("<h1>Report confronto XML — Vecchio vs Nuovo</h1>\n")
          .append("<div class=\"sotto\">Generato il ").append(generatoIl).append(" · ")
          .append(risultati.size()).append(" coppie confrontate</div>\n</header>\n<main>\n");

        if (token != null && !token.isEmpty()) {
            sb.append("<div class=\"riquadro\">")
              .append("<a class=\"bottone\" href=\"/scarica/").append(token)
              .append("/report.html\">Scarica report HTML</a>")
              .append("<a class=\"bottone\" href=\"/scarica/").append(token)
              .append("/discrepanze.csv\">Esporta CSV</a>")
              .append("<a class=\"bottone\" href=\"/scarica/").append(token)
              .append("/risultati.json\">Esporta JSON</a>")
              .append("<a class=\"bottone\" style=\"background:#475569\" href=\"/\">Nuovo confronto</a>")
              .append("</div>\n");
        }

        // riepilogo complessivo
        sb.append("<div class=\"riquadro\">\n<h2 style=\"margin:0 0 10px;font-size:16px\">")
          .append("Riepilogo complessivo</h2>\n<div class=\"totali\">\n");
        Map<Categoria, Integer> totali = totaliGlobali(risultati);
        for (Categoria cat : Categoria.values()) {
            sb.append("<span class=\"badge\"><span class=\"pallino\" style=\"background:var(--")
              .append(cat.codice()).append(")\"></span>").append(cat.etichetta()).append(": ")
              .append(totali.get(cat)).append("</span>\n");
        }
        sb.append("</div>\n<div class=\"legenda\"><b>Formato diverso</b>: stesso valore logico ")
          .append("scritto diversamente (es. <code>1.234,50</code> vs <code>1234.50</code>, ")
          .append("<code>01/03/2026</code> vs <code>2026-03-01</code>). <b>Path cambiato</b>: ")
          .append("il valore esiste in entrambi i file ma la mappatura XML e' diversa.")
          .append("</div>\n</div>\n");

        if (!avvisi.isEmpty()) {
            sb.append("<div class=\"riquadro avvisi\"><b>Avvisi di abbinamento</b>\n<ul>");
            for (String avviso : avvisi) {
                sb.append("<li>").append(escapeHtml(avviso)).append("</li>");
            }
            sb.append("</ul>\n</div>\n");
        }

        if (risultati.isEmpty()) {
            sb.append("<div class=\"riquadro\">Nessuna coppia da confrontare: controlla gli ")
              .append("avvisi qui sopra.</div>\n");
        }
        for (RisultatoCoppia r : risultati) {
            emettiCoppia(sb, r);
        }

        sb.append("</main>\n<script>\n").append(SCRIPT).append("</script>\n</body>\n</html>\n");
        return sb.toString();
    }

    private static void emettiCoppia(StringBuilder sb, RisultatoCoppia r) {
        Map<Categoria, Integer> conteggi = r.conteggi();
        sb.append("<details class=\"coppia\"").append(r.esito().equals("OK") ? "" : " open")
          .append(">\n<summary>\n<span class=\"esito ").append(r.esito()).append("\">")
          .append(r.esito()).append("</span>\n<span class=\"nomi-file\"><b>")
          .append(escapeHtml(r.idCoppia())).append("</b> — ").append(escapeHtml(r.fileVecchio()))
          .append(" <span class=\"freccia\">→</span> ").append(escapeHtml(r.fileNuovo()))
          .append("</span>\n<span class=\"mini-conteggi\">\n");
        for (Categoria cat : Categoria.values()) {
            if (cat != Categoria.UGUALE && conteggi.get(cat) > 0) {
                sb.append("<span style=\"color:var(--").append(cat.codice()).append(")\">")
                  .append(cat.etichetta()).append(": ").append(conteggi.get(cat))
                  .append("</span>\n");
            }
        }
        sb.append("<span>Campi uguali: ").append(conteggi.get(Categoria.UGUALE))
          .append("</span>\n</span>\n</summary>\n<div class=\"contenuto-coppia\">\n");

        if (!r.errore().isEmpty()) {
            sb.append("<div class=\"errore-coppia\">").append(escapeHtml(r.errore()))
              .append("</div>\n");
        } else {
            sb.append("<div class=\"filtri\">\n<b>Filtra:</b>\n");
            for (Categoria cat : Categoria.values()) {
                sb.append("<label><input type=\"checkbox\" class=\"filtro-cat\" data-cat=\"")
                  .append(cat.codice()).append("\"")
                  .append(cat == Categoria.UGUALE ? "" : " checked")
                  .append("><span style=\"color:var(--").append(cat.codice())
                  .append(");font-weight:700\">").append(cat.etichetta())
                  .append("</span></label>\n");
            }
            sb.append("<input type=\"search\" class=\"ricerca\" ")
              .append("placeholder=\"Cerca path o valore…\">\n</div>\n")
              .append("<div class=\"contenitore-tabella\">\n<table>\n<thead>\n<tr>")
              .append("<th>Tipo</th><th>Path vecchio</th><th>Path nuovo</th>")
              .append("<th>Valore vecchio</th><th>Valore nuovo</th><th>Nota</th>")
              .append("</tr>\n</thead>\n<tbody>\n");
            for (Discrepanza d : r.discrepanze()) {
                emettiRiga(sb, d);
            }
            sb.append("</tbody>\n</table>\n</div>\n");
        }
        sb.append("</div>\n</details>\n");
    }

    private static void emettiRiga(StringBuilder sb, Discrepanza d) {
        sb.append("<tr data-cat=\"").append(d.categoria().codice()).append("\"")
          .append(d.categoria() == Categoria.UGUALE ? " hidden" : "").append(">")
          .append("<td class=\"categoria\">").append(d.categoria().etichetta()).append("</td>");
        emettiCellaPath(sb, d.pathVecchio());
        emettiCellaPath(sb, d.pathNuovo());
        emettiCellaValore(sb, d.valoreVecchio(), d.categoria() != Categoria.SOLO_NUOVO);
        emettiCellaValore(sb, d.valoreNuovo(), d.categoria() != Categoria.SOLO_VECCHIO);
        sb.append("<td class=\"nota\">").append(escapeHtml(d.nota())).append("</td></tr>\n");
    }

    private static void emettiCellaPath(StringBuilder sb, String path) {
        if (path.isEmpty()) {
            sb.append("<td><span class=\"vuoto\">—</span></td>");
        } else {
            sb.append("<td><span class=\"path\">").append(escapeHtml(path))
              .append("</span></td>");
        }
    }

    private static void emettiCellaValore(StringBuilder sb, String valore, boolean presente) {
        if (!presente) {
            sb.append("<td><span class=\"vuoto\">—</span></td>");
        } else {
            sb.append("<td><span class=\"valore\">")
              .append(valore.isEmpty() ? "(vuoto)" : escapeHtml(valore))
              .append("</span></td>");
        }
    }
}
