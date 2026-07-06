package xmlcompare;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Riduce un valore alla sua forma canonica per confrontare i formati: se due
 * valori normalizzati coincidono ma i valori grezzi no, la differenza e' solo
 * di formato (es. {@code 1.234,50} vs {@code 1234.50}, {@code 01/03/2026} vs
 * {@code 2026-03-01}, {@code si} vs {@code true}).
 */
public final class Normalizzatore {

    private Normalizzatore() {
    }

    private static final Map<String, String> BOOLEANI = new LinkedHashMap<>();

    static {
        BOOLEANI.put("true", "true");
        BOOLEANI.put("false", "false");
        BOOLEANI.put("si", "true");
        BOOLEANI.put("sì", "true");
        BOOLEANI.put("no", "false");
        BOOLEANI.put("y", "true");
        BOOLEANI.put("n", "false");
        BOOLEANI.put("yes", "true");
        BOOLEANI.put("s", "true");
    }

    // le date vengono provate prima dei numeri: i formati data sono piu'
    // restrittivi e cosi' "20260315" e' riconosciuto come data e non intero
    private static final List<DateTimeFormatter> FORMATI_DATA = List.of(
            rigido("uuuu-MM-dd"), rigido("dd/MM/uuuu"), rigido("dd-MM-uuuu"),
            rigido("uuuu/MM/dd"), rigido("dd.MM.uuuu"), rigido("uuuuMMdd"));

    private static final List<DateTimeFormatter> FORMATI_DATA_ORA = List.of(
            rigido("uuuu-MM-dd'T'HH:mm:ss"), rigido("uuuu-MM-dd HH:mm:ss"),
            rigido("dd/MM/uuuu HH:mm:ss"), rigido("dd/MM/uuuu HH:mm"),
            rigido("uuuu-MM-dd'T'HH:mm:ss.SSS"));

    private static DateTimeFormatter rigido(String schema) {
        return DateTimeFormatter.ofPattern(schema).withResolverStyle(ResolverStyle.STRICT);
    }

    private static final Pattern NUM_EU = Pattern.compile("[+-]?\\d{1,3}(\\.\\d{3})+(,\\d+)?");
    private static final Pattern NUM_US = Pattern.compile("[+-]?\\d{1,3}(,\\d{3})+(\\.\\d+)?");
    private static final Pattern NUM_SEMPLICE = Pattern.compile("[+-]?\\d+([.,]\\d+)?");

    public static String normalizza(String valore) {
        String v = valore.strip().replaceAll("\\s+", " ");
        if (v.isEmpty()) {
            return "";
        }

        String booleano = BOOLEANI.get(v.toLowerCase());
        if (booleano != null) {
            return booleano;
        }

        String data = normalizzaData(v);
        if (data != null) {
            return data;
        }

        String numero = normalizzaNumero(v);
        if (numero != null) {
            return numero;
        }

        return v;
    }

    private static String normalizzaData(String v) {
        for (DateTimeFormatter formato : FORMATI_DATA) {
            try {
                LocalDate data = LocalDate.parse(v, formato);
                return "data:" + data;
            } catch (DateTimeParseException ignorata) {
                // si prova il formato successivo
            }
        }
        for (DateTimeFormatter formato : FORMATI_DATA_ORA) {
            try {
                LocalDateTime dataOra = LocalDateTime.parse(v, formato);
                return "data:" + dataOra.format(DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss"));
            } catch (DateTimeParseException ignorata) {
                // si prova il formato successivo
            }
        }
        return null;
    }

    private static String normalizzaNumero(String v) {
        String candidato;
        if (NUM_EU.matcher(v).matches()) {
            candidato = v.replace(".", "").replace(',', '.');
        } else if (NUM_US.matcher(v).matches()) {
            candidato = v.replace(",", "");
        } else if (NUM_SEMPLICE.matcher(v).matches()) {
            candidato = v.replace(',', '.');
        } else {
            return null;
        }
        try {
            BigDecimal numero = new BigDecimal(candidato).stripTrailingZeros();
            return "num:" + numero.toPlainString();
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
