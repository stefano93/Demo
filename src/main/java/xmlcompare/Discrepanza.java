package xmlcompare;

/** Esito del confronto di un singolo campo tra file vecchio e nuovo. */
public record Discrepanza(Categoria categoria, String pathVecchio, String pathNuovo,
                          String valoreVecchio, String valoreNuovo, String nota) {
}
