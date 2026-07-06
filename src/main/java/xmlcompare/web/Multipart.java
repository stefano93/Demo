package xmlcompare.web;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser minimale per richieste {@code multipart/form-data}: sufficiente per
 * il form di upload (campi testo e file, anche multipli con lo stesso nome).
 */
public final class Multipart {

    private Multipart() {
    }

    /** Una parte del corpo multipart: campo testo o file caricato. */
    public record Parte(String nome, String nomeFile, byte[] contenuto) {
        public boolean eFile() {
            return nomeFile != null;
        }

        public String testo() {
            return new String(contenuto, StandardCharsets.UTF_8);
        }
    }

    private static final Pattern BOUNDARY =
            Pattern.compile("boundary=(?:\"([^\"]+)\"|([^;\\s]+))");
    private static final Pattern NOME = Pattern.compile("name=\"([^\"]*)\"");
    private static final Pattern NOME_FILE = Pattern.compile("filename=\"([^\"]*)\"");

    public static List<Parte> analizza(String contentType, byte[] corpo) {
        List<Parte> parti = new ArrayList<>();
        if (contentType == null) {
            return parti;
        }
        Matcher m = BOUNDARY.matcher(contentType);
        if (!m.find()) {
            return parti;
        }
        String boundary = m.group(1) != null ? m.group(1) : m.group(2);
        byte[] delimitatore = ("--" + boundary).getBytes(StandardCharsets.UTF_8);

        int posizione = indiceDi(corpo, delimitatore, 0);
        while (posizione >= 0) {
            int inizioParte = posizione + delimitatore.length;
            // dopo il delimitatore: "--" chiude il multipart, CRLF apre una parte
            if (inizioParte + 1 < corpo.length
                    && corpo[inizioParte] == '-' && corpo[inizioParte + 1] == '-') {
                break;
            }
            inizioParte = saltaFineRiga(corpo, inizioParte);
            int fineIntestazioni = indiceDi(corpo, "\r\n\r\n".getBytes(StandardCharsets.UTF_8),
                    inizioParte);
            if (fineIntestazioni < 0) {
                break;
            }
            String intestazioni = new String(corpo, inizioParte,
                    fineIntestazioni - inizioParte, StandardCharsets.UTF_8);
            int inizioContenuto = fineIntestazioni + 4;
            int prossimoDelimitatore = indiceDi(corpo, delimitatore, inizioContenuto);
            if (prossimoDelimitatore < 0) {
                break;
            }
            int fineContenuto = prossimoDelimitatore;
            // il contenuto termina prima del CRLF che precede il delimitatore
            if (fineContenuto >= 2 && corpo[fineContenuto - 2] == '\r'
                    && corpo[fineContenuto - 1] == '\n') {
                fineContenuto -= 2;
            }
            String nome = estrai(NOME, intestazioni);
            String nomeFile = estrai(NOME_FILE, intestazioni);
            if (nome != null) {
                byte[] contenuto = new byte[fineContenuto - inizioContenuto];
                System.arraycopy(corpo, inizioContenuto, contenuto, 0, contenuto.length);
                parti.add(new Parte(nome, nomeFile, contenuto));
            }
            posizione = prossimoDelimitatore;
        }
        return parti;
    }

    private static String estrai(Pattern schema, String intestazioni) {
        Matcher m = schema.matcher(intestazioni);
        return m.find() ? m.group(1) : null;
    }

    private static int saltaFineRiga(byte[] dati, int posizione) {
        if (posizione + 1 < dati.length && dati[posizione] == '\r' && dati[posizione + 1] == '\n') {
            return posizione + 2;
        }
        return posizione;
    }

    /** Prima occorrenza di {@code cercato} in {@code dati} a partire da {@code da}. */
    static int indiceDi(byte[] dati, byte[] cercato, int da) {
        if (cercato.length == 0 || da < 0) {
            return -1;
        }
        esterno:
        for (int i = Math.max(da, 0); i <= dati.length - cercato.length; i++) {
            for (int j = 0; j < cercato.length; j++) {
                if (dati[i + j] != cercato[j]) {
                    continue esterno;
                }
            }
            return i;
        }
        return -1;
    }
}
