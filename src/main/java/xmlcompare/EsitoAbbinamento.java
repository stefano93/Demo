package xmlcompare;

import java.util.ArrayList;
import java.util.List;

/** Coppie individuate e avvisi per i file o gli ID senza corrispondenza. */
public final class EsitoAbbinamento {

    private final List<Coppia> coppie = new ArrayList<>();
    private final List<String> avvisi = new ArrayList<>();

    public List<Coppia> coppie() {
        return coppie;
    }

    public List<String> avvisi() {
        return avvisi;
    }
}
