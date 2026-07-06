package xmlcompare;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class LettoreCsvTest {

    private static LettoreCsv.TabellaCsv leggi(String testo) {
        return LettoreCsv.leggi(testo.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void separatorePuntoEVirgola() {
        LettoreCsv.TabellaCsv t = leggi("a;b\n1;2\n");
        assertEquals(java.util.List.of("a", "b"), t.intestazioni());
        assertEquals("1", t.righe().get(0).get("a"));
        assertEquals("2", t.righe().get(0).get("b"));
    }

    @Test
    void separatoreVirgola() {
        LettoreCsv.TabellaCsv t = leggi("a,b\n1,2\n");
        assertEquals("2", t.righe().get(0).get("b"));
    }

    @Test
    void campiTraVirgolette() {
        LettoreCsv.TabellaCsv t = leggi("a;b\n\"uno;due\";\"con \"\"apici\"\"\"\n");
        assertEquals("uno;due", t.righe().get(0).get("a"));
        assertEquals("con \"apici\"", t.righe().get(0).get("b"));
    }

    @Test
    void bomRimosso() {
        byte[] conBom = ("\uFEFF" + "a;b\n1;2\n").getBytes(StandardCharsets.UTF_8);
        LettoreCsv.TabellaCsv t = LettoreCsv.leggi(conBom);
        assertEquals(java.util.List.of("a", "b"), t.intestazioni());
    }

    @Test
    void righeVuoteIgnorate() {
        LettoreCsv.TabellaCsv t = leggi("a;b\n1;2\n\n3;4\n");
        assertEquals(2, t.righe().size());
    }

    @Test
    void intestazioniMinuscole() {
        LettoreCsv.TabellaCsv t = leggi("File_Vecchio;FILE_NUOVO\nx;y\n");
        assertEquals(java.util.List.of("file_vecchio", "file_nuovo"), t.intestazioni());
    }
}
