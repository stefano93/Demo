package xmlcompare.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class MultipartTest {

    private static final String BOUNDARY = "----confine123";
    private static final String CONTENT_TYPE = "multipart/form-data; boundary=" + BOUNDARY;

    private static byte[] corpo(String testo) {
        return testo.replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void campoTestoEFile() {
        byte[] corpo = corpo("""
                ------confine123
                Content-Disposition: form-data; name="id_path"

                /Ordine/Testata/Id
                ------confine123
                Content-Disposition: form-data; name="vecchi"; filename="a.xml"
                Content-Type: text/xml

                <r>uno</r>
                ------confine123--
                """);
        List<Multipart.Parte> parti = Multipart.analizza(CONTENT_TYPE, corpo);
        assertEquals(2, parti.size());

        assertEquals("id_path", parti.get(0).nome());
        assertNull(parti.get(0).nomeFile());
        assertEquals("/Ordine/Testata/Id", parti.get(0).testo());

        assertEquals("vecchi", parti.get(1).nome());
        assertEquals("a.xml", parti.get(1).nomeFile());
        assertEquals("<r>uno</r>", parti.get(1).testo());
    }

    @Test
    void piuFileConLoStessoNomeCampo() {
        byte[] corpo = corpo("""
                ------confine123
                Content-Disposition: form-data; name="vecchi"; filename="a.xml"

                <a/>
                ------confine123
                Content-Disposition: form-data; name="vecchi"; filename="b.xml"

                <b/>
                ------confine123--
                """);
        List<Multipart.Parte> parti = Multipart.analizza(CONTENT_TYPE, corpo);
        assertEquals(2, parti.size());
        assertEquals("a.xml", parti.get(0).nomeFile());
        assertEquals("b.xml", parti.get(1).nomeFile());
    }

    @Test
    void contenutoBinarioConCrLf() {
        byte[] contenuto = new byte[]{'<', 'r', '>', '\r', '\n', 'x', '<', '/', 'r', '>'};
        byte[] prima = corpo("""
                ------confine123
                Content-Disposition: form-data; name="vecchi"; filename="bin.xml"

                """);
        byte[] dopo = corpo("""

                ------confine123--
                """);
        byte[] corpo = new byte[prima.length + contenuto.length + dopo.length];
        System.arraycopy(prima, 0, corpo, 0, prima.length);
        System.arraycopy(contenuto, 0, corpo, prima.length, contenuto.length);
        System.arraycopy(dopo, 0, corpo, prima.length + contenuto.length, dopo.length);

        List<Multipart.Parte> parti = Multipart.analizza(CONTENT_TYPE, corpo);
        assertEquals(1, parti.size());
        assertArrayEquals(contenuto, parti.get(0).contenuto());
    }

    @Test
    void boundaryTraVirgolette() {
        byte[] corpo = corpo("""
                ------confine123
                Content-Disposition: form-data; name="x"

                y
                ------confine123--
                """);
        List<Multipart.Parte> parti = Multipart.analizza(
                "multipart/form-data; boundary=\"----confine123\"", corpo);
        assertEquals(1, parti.size());
        assertEquals("y", parti.get(0).testo());
    }

    @Test
    void corpoNonMultipart() {
        assertTrue(Multipart.analizza("text/plain", "ciao".getBytes(StandardCharsets.UTF_8))
                .isEmpty());
        assertTrue(Multipart.analizza(null, new byte[0]).isEmpty());
    }
}
