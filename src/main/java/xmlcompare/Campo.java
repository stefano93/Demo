package xmlcompare;

/**
 * Un singolo campo estratto dall'XML: testo di un elemento oppure attributo.
 *
 * @param path         path completo con indici, es. /Ordine/Righe/Riga[2]/Importo
 * @param pathCanonico path senza indici, es. /Ordine/Righe/Riga/Importo
 * @param nome         nome del tag foglia oppure @attributo
 * @param valore       valore testuale cosi' com'e' nel file
 * @param attributo    true se il campo e' un attributo
 */
public record Campo(String path, String pathCanonico, String nome, String valore, boolean attributo) {
}
