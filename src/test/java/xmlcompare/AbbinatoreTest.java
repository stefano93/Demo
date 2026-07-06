package xmlcompare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AbbinatoreTest {

    private static final byte[] XML_V1 = xml("ORD-1");
    private static final byte[] XML_V2 = xml("ORD-2");

    private static byte[] xml(String id) {
        return ("<Ordine><Testata><IdOrdine>" + id + "</IdOrdine></Testata></Ordine>")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] csv(String contenuto) {
        return contenuto.getBytes(StandardCharsets.UTF_8);
    }

    private static Map<String, byte[]> mappa(Object... coppie) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        for (int i = 0; i < coppie.length; i += 2) {
            m.put((String) coppie[i], (byte[]) coppie[i + 1]);
        }
        return m;
    }

    @Test
    void estraiValoreConRadice() {
        assertEquals("ORD-1", EstrattoreId.estraiValoreDaPath(XML_V1, "/Ordine/Testata/IdOrdine"));
    }

    @Test
    void estraiValoreSenzaRadice() {
        assertEquals("ORD-1", EstrattoreId.estraiValoreDaPath(XML_V1, "Testata/IdOrdine"));
    }

    @Test
    void estraiAttributo() {
        byte[] doc = "<Doc id='ABC'><X/></Doc>".getBytes(StandardCharsets.UTF_8);
        assertEquals("ABC", EstrattoreId.estraiValoreDaPath(doc, "/Doc/@id"));
    }

    @Test
    void estraiConIndice() {
        byte[] doc = "<r><k>a</k><k>b</k></r>".getBytes(StandardCharsets.UTF_8);
        assertEquals("b", EstrattoreId.estraiValoreDaPath(doc, "/r/k[2]"));
    }

    @Test
    void estraiPathInesistente() {
        assertNull(EstrattoreId.estraiValoreDaPath(XML_V1, "/Ordine/Niente"));
    }

    @Test
    void csvPerNome() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("v1.xml", XML_V1, "v2.xml", XML_V2),
                mappa("n1.xml", XML_V1, "n2.xml", XML_V2),
                csv("file_vecchio;file_nuovo\nv1.xml;n1.xml\nv2.xml;n2.xml\n"), "");
        assertEquals(2, esito.coppie().size());
        assertEquals(new Coppia("v1.xml", "v1.xml", "n1.xml"), esito.coppie().get(0));
        assertTrue(esito.avvisi().isEmpty());
    }

    @Test
    void csvPerNomeFileMancante() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("v1.xml", XML_V1), mappa("n1.xml", XML_V1),
                csv("file_vecchio,file_nuovo\nv1.xml,manca.xml\n"), "");
        assertTrue(esito.coppie().isEmpty());
        assertEquals(1, esito.avvisi().size());
    }

    @Test
    void csvPerIdConPathNelCsv() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("a.xml", XML_V1, "b.xml", XML_V2),
                mappa("c.xml", XML_V2, "d.xml", XML_V1),
                csv("id;id_path\nORD-1;/Ordine/Testata/IdOrdine\nORD-2;/Ordine/Testata/IdOrdine\n"),
                "");
        assertEquals(2, esito.coppie().size());
        assertEquals(new Coppia("ORD-1", "a.xml", "d.xml"), esito.coppie().get(0));
        assertEquals(new Coppia("ORD-2", "b.xml", "c.xml"), esito.coppie().get(1));
    }

    @Test
    void csvPerIdConPathDalForm() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("a.xml", XML_V1), mappa("d.xml", XML_V1),
                csv("id\nORD-1\n"), "/Ordine/Testata/IdOrdine");
        assertEquals(1, esito.coppie().size());
        assertEquals("ORD-1", esito.coppie().get(0).idCoppia());
    }

    @Test
    void csvPerIdSenzaPath() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("a.xml", XML_V1), mappa("d.xml", XML_V1), csv("id\nORD-1\n"), "");
        assertTrue(esito.coppie().isEmpty());
        assertTrue(esito.avvisi().stream().anyMatch(a -> a.contains("path")));
    }

    @Test
    void senzaCsvConIdPath() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("a.xml", XML_V1, "b.xml", XML_V2),
                mappa("c.xml", XML_V2, "d.xml", XML_V1),
                null, "/Ordine/Testata/IdOrdine");
        assertEquals(2, esito.coppie().size());
        assertTrue(esito.coppie().contains(new Coppia("ORD-1", "a.xml", "d.xml")));
        assertTrue(esito.coppie().contains(new Coppia("ORD-2", "b.xml", "c.xml")));
    }

    @Test
    void senzaCsvPerNomeUguale() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("x.xml", XML_V1, "solo_v.xml", XML_V2),
                mappa("x.xml", XML_V1), null, "");
        assertEquals(1, esito.coppie().size());
        assertEquals("x.xml", esito.coppie().get(0).nomeVecchio());
        assertEquals(1, esito.avvisi().size());
    }

    @Test
    void idDuplicato() {
        EsitoAbbinamento esito = Abbinatore.abbinaCoppie(
                mappa("a.xml", XML_V1, "b.xml", XML_V1),
                mappa("c.xml", XML_V1), null, "/Ordine/Testata/IdOrdine");
        assertEquals(1, esito.coppie().size());
        assertTrue(esito.avvisi().stream().anyMatch(a -> a.contains("duplicato")));
    }
}
