package xmlcompare;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lettore CSV minimale per il file delle coppie: rileva automaticamente il
 * separatore ({@code ;} {@code ,} o tab), gestisce i campi tra virgolette e
 * normalizza le intestazioni in minuscolo.
 */
public final class LettoreCsv {

    private LettoreCsv() {
    }

    public record TabellaCsv(List<String> intestazioni, List<Map<String, String>> righe) {
    }

    public static TabellaCsv leggi(byte[] dati) {
        String testo = decodifica(dati);
        // rimuove l'eventuale BOM
        if (!testo.isEmpty() && testo.charAt(0) == '\uFEFF') {
            testo = testo.substring(1);
        }
        List<List<String>> record = analizza(testo);
        List<String> intestazioni = new ArrayList<>();
        List<Map<String, String>> righe = new ArrayList<>();
        if (record.isEmpty()) {
            return new TabellaCsv(intestazioni, righe);
        }
        for (String h : record.get(0)) {
            intestazioni.add(h.strip().toLowerCase());
        }
        for (int i = 1; i < record.size(); i++) {
            List<String> valori = record.get(i);
            if (valori.size() == 1 && valori.get(0).isBlank()) {
                continue; // riga vuota
            }
            Map<String, String> riga = new LinkedHashMap<>();
            for (int j = 0; j < intestazioni.size(); j++) {
                riga.put(intestazioni.get(j), j < valori.size() ? valori.get(j).strip() : "");
            }
            righe.add(riga);
        }
        return new TabellaCsv(intestazioni, righe);
    }

    private static String decodifica(byte[] dati) {
        return new String(dati, StandardCharsets.UTF_8);
    }

    private static char rilevaSeparatore(String testo) {
        String primaRiga = testo.lines().findFirst().orElse("");
        int puntiEVirgola = conta(primaRiga, ';');
        int virgole = conta(primaRiga, ',');
        int tab = conta(primaRiga, '\t');
        if (puntiEVirgola >= virgole && puntiEVirgola >= tab && puntiEVirgola > 0) {
            return ';';
        }
        if (tab > virgole) {
            return '\t';
        }
        return ',';
    }

    private static int conta(String s, char c) {
        int n = 0;
        boolean traVirgolette = false;
        for (char ch : s.toCharArray()) {
            if (ch == '"') {
                traVirgolette = !traVirgolette;
            } else if (ch == c && !traVirgolette) {
                n++;
            }
        }
        return n;
    }

    private static List<List<String>> analizza(String testo) {
        char separatore = rilevaSeparatore(testo);
        List<List<String>> record = new ArrayList<>();
        List<String> campoCorrente = new ArrayList<>();
        StringBuilder valore = new StringBuilder();
        boolean traVirgolette = false;
        int i = 0;
        while (i < testo.length()) {
            char c = testo.charAt(i);
            if (traVirgolette) {
                if (c == '"') {
                    if (i + 1 < testo.length() && testo.charAt(i + 1) == '"') {
                        valore.append('"');
                        i++;
                    } else {
                        traVirgolette = false;
                    }
                } else {
                    valore.append(c);
                }
            } else if (c == '"') {
                traVirgolette = true;
            } else if (c == separatore) {
                campoCorrente.add(valore.toString());
                valore.setLength(0);
            } else if (c == '\r') {
                // ignorato: il fine riga e' gestito da \n
            } else if (c == '\n') {
                campoCorrente.add(valore.toString());
                valore.setLength(0);
                record.add(campoCorrente);
                campoCorrente = new ArrayList<>();
            } else {
                valore.append(c);
            }
            i++;
        }
        if (valore.length() > 0 || !campoCorrente.isEmpty()) {
            campoCorrente.add(valore.toString());
            record.add(campoCorrente);
        }
        return record;
    }
}
