package xmlcompare;

/** Classificazione di ogni campo confrontato tra file vecchio e nuovo. */
public enum Categoria {
    UGUALE("uguale", "Uguale"),
    FORMATO("formato", "Formato diverso"),
    VALORE("valore", "Valore diverso"),
    SPOSTATO("spostato", "Path cambiato"),
    SOLO_VECCHIO("solo_vecchio", "Solo nel vecchio"),
    SOLO_NUOVO("solo_nuovo", "Solo nel nuovo");

    private final String codice;
    private final String etichetta;

    Categoria(String codice, String etichetta) {
        this.codice = codice;
        this.etichetta = etichetta;
    }

    public String codice() {
        return codice;
    }

    public String etichetta() {
        return etichetta;
    }
}
