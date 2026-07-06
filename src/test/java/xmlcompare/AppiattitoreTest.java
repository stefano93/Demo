package xmlcompare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AppiattitoreTest {

    private static Map<String, String> perPath(String xml) throws Exception {
        List<Campo> campi = Appiattitore.appiattisci(xml.getBytes(StandardCharsets.UTF_8));
        Map<String, String> mappa = new HashMap<>();
        for (Campo c : campi) {
            mappa.put(c.path(), c.valore());
        }
        return mappa;
    }

    @Test
    void pathIndiciEAttributi() throws Exception {
        Map<String, String> paths = perPath("<r><a x='1'>v</a><b>1</b><b>2</b></r>");
        assertEquals("v", paths.get("/r/a"));
        assertEquals("1", paths.get("/r/a/@x"));
        assertEquals("1", paths.get("/r/b[1]"));
        assertEquals("2", paths.get("/r/b[2]"));
    }

    @Test
    void namespaceRimossi() throws Exception {
        List<Campo> campi = Appiattitore.appiattisci(
                "<ns:r xmlns:ns='http://x'><ns:a>v</ns:a></ns:r>".getBytes(StandardCharsets.UTF_8));
        assertEquals("/r/a", campi.get(0).path());
        assertEquals("v", campi.get(0).valore());
    }

    @Test
    void fogliaVuotaPresente() throws Exception {
        Map<String, String> paths = perPath("<r><vuota/></r>");
        assertEquals("", paths.get("/r/vuota"));
    }

    @Test
    void xmlNonValido() {
        assertThrows(Appiattitore.XmlNonValidoException.class,
                () -> Appiattitore.appiattisci("<r>".getBytes(StandardCharsets.UTF_8)));
    }
}
