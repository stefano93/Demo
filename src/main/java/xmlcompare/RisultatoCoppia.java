package xmlcompare;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Risultato del confronto di una coppia di file XML. */
public final class RisultatoCoppia {

    private final String idCoppia;
    private final String fileVecchio;
    private final String fileNuovo;
    private final List<Discrepanza> discrepanze = new ArrayList<>();
    private String errore = "";

    public RisultatoCoppia(String idCoppia, String fileVecchio, String fileNuovo) {
        this.idCoppia = idCoppia;
        this.fileVecchio = fileVecchio;
        this.fileNuovo = fileNuovo;
    }

    public String idCoppia() {
        return idCoppia;
    }

    public String fileVecchio() {
        return fileVecchio;
    }

    public String fileNuovo() {
        return fileNuovo;
    }

    public List<Discrepanza> discrepanze() {
        return discrepanze;
    }

    public String errore() {
        return errore;
    }

    public void setErrore(String errore) {
        this.errore = errore;
    }

    public Map<Categoria, Integer> conteggi() {
        Map<Categoria, Integer> conta = new EnumMap<>(Categoria.class);
        for (Categoria cat : Categoria.values()) {
            conta.put(cat, 0);
        }
        for (Discrepanza d : discrepanze) {
            conta.merge(d.categoria(), 1, Integer::sum);
        }
        return conta;
    }

    public String esito() {
        if (!errore.isEmpty()) {
            return "ERRORE";
        }
        for (Discrepanza d : discrepanze) {
            if (d.categoria() != Categoria.UGUALE) {
                return "DIFFORME";
            }
        }
        return "OK";
    }
}
