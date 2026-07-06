package xmlcompare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ConfrontatoreTest {

    private static Map<Categoria, List<Discrepanza>> gruppi(String xmlVecchio, String xmlNuovo)
            throws Exception {
        List<Campo> vecchio = Appiattitore.appiattisci(xmlVecchio.getBytes(StandardCharsets.UTF_8));
        List<Campo> nuovo = Appiattitore.appiattisci(xmlNuovo.getBytes(StandardCharsets.UTF_8));
        Map<Categoria, List<Discrepanza>> raggruppate = new EnumMap<>(Categoria.class);
        for (Discrepanza d : Confrontatore.confrontaCampi(vecchio, nuovo)) {
            raggruppate.computeIfAbsent(d.categoria(), k -> new java.util.ArrayList<>()).add(d);
        }
        return raggruppate;
    }

    @Test
    void ugualeFormatoValore() throws Exception {
        Map<Categoria, List<Discrepanza>> g = gruppi(
                "<r><d>01/03/2026</d><p>1.234,50</p><q>2</q><n>x</n></r>",
                "<r><d>2026-03-01</d><p>1234.50</p><q>3</q><n>x</n></r>");
        assertEquals(2, g.get(Categoria.FORMATO).size());
        assertEquals(1, g.get(Categoria.VALORE).size());
        assertEquals(1, g.get(Categoria.UGUALE).size());
    }

    @Test
    void pathSpostato() throws Exception {
        Map<Categoria, List<Discrepanza>> g = gruppi(
                "<r><a><Codice>CL-778</Codice></a></r>",
                "<r><b><Codice>CL-778</Codice></b></r>");
        assertEquals(1, g.get(Categoria.SPOSTATO).size());
        Discrepanza d = g.get(Categoria.SPOSTATO).get(0);
        assertEquals("/r/a/Codice", d.pathVecchio());
        assertEquals("/r/b/Codice", d.pathNuovo());
    }

    @Test
    void pathSpostatoERinominato() throws Exception {
        Map<Categoria, List<Discrepanza>> g = gruppi(
                "<r><Cliente><Codice>CL-778</Codice></Cliente></r>",
                "<r><Testata><CodiceCliente>CL-778</CodiceCliente></Testata></r>");
        assertEquals(1, g.get(Categoria.SPOSTATO).size());
        assertTrue(g.get(Categoria.SPOSTATO).get(0).nota().contains("rinominato"));
    }

    @Test
    void valoreSpostatoDaElementoAdAttributo() throws Exception {
        Map<Categoria, List<Discrepanza>> g = gruppi(
                "<r><CodiceValuta>EUR</CodiceValuta></r>",
                "<r><Valuta codice='EUR'/></r>");
        assertEquals(1, g.get(Categoria.SPOSTATO).size());
        assertEquals("/r/Valuta/@codice", g.get(Categoria.SPOSTATO).get(0).pathNuovo());
    }

    @Test
    void soloVecchioSoloNuovo() throws Exception {
        Map<Categoria, List<Discrepanza>> g = gruppi(
                "<r><a>x</a><vecchio>1z9</vecchio></r>",
                "<r><a>x</a><nuovo>2k7</nuovo></r>");
        assertEquals(1, g.get(Categoria.SOLO_VECCHIO).size());
        assertEquals(1, g.get(Categoria.SOLO_NUOVO).size());
    }

    @Test
    void valoriGenericiNonAbbinatiPerSoloValore() throws Exception {
        // "0" e' troppo generico per dedurre uno spostamento senza nome tag
        Map<Categoria, List<Discrepanza>> g = gruppi("<r><a>0</a></r>", "<r><b>0</b></r>");
        assertFalse(g.containsKey(Categoria.SPOSTATO));
        assertEquals(1, g.get(Categoria.SOLO_VECCHIO).size());
        assertEquals(1, g.get(Categoria.SOLO_NUOVO).size());
    }

    @Test
    void xmlNonValido() {
        RisultatoCoppia r = Confrontatore.confrontaFile("X", "v.xml",
                "<r>".getBytes(StandardCharsets.UTF_8), "n.xml",
                "<r/>".getBytes(StandardCharsets.UTF_8));
        assertEquals("ERRORE", r.esito());
        assertTrue(r.errore().contains("v.xml"));
    }

    @Test
    void esitoOk() {
        RisultatoCoppia r = Confrontatore.confrontaFile("X", "v.xml",
                "<r><a>1</a></r>".getBytes(StandardCharsets.UTF_8), "n.xml",
                "<r><a>1</a></r>".getBytes(StandardCharsets.UTF_8));
        assertEquals("OK", r.esito());
    }
}
