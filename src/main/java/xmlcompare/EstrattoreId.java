package xmlcompare;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Estrae il valore identificativo di un file XML dato un path del tipo
 * {@code /Documento/Testata/IdFile} oppure {@code /Documento/@id}.
 *
 * <p>Il path e' una sequenza di tag separati da {@code /}; l'ultimo segmento
 * puo' essere un attributo ({@code @nome}). Gli indici {@code [n]} sono
 * ammessi e i namespace vengono ignorati (si confrontano i nomi locali).
 * Il primo segmento puo' essere il tag radice oppure essere omesso.</p>
 */
public final class EstrattoreId {

    private EstrattoreId() {
    }

    private static final Pattern INDICE = Pattern.compile("\\[(\\d+)]$");

    public static String estraiValoreDaPath(byte[] contenuto, String idPath) {
        Element radice;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setExpandEntityReferences(false);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(Appiattitore.GESTORE_SILENZIOSO);
            Document documento = builder.parse(new ByteArrayInputStream(contenuto));
            radice = documento.getDocumentElement();
        } catch (Exception e) {
            return null;
        }

        List<String> segmenti = new ArrayList<>();
        for (String s : idPath.strip().replaceAll("^/+|/+$", "").split("/")) {
            if (!s.isEmpty()) {
                segmenti.add(s);
            }
        }
        if (segmenti.isEmpty()) {
            return null;
        }

        // il primo segmento puo' coincidere con la radice
        String primo = INDICE.matcher(segmenti.get(0)).replaceAll("");
        if (primo.startsWith("@")) {
            primo = primo.substring(1);
        }
        if (primo.equals(Appiattitore.nomeLocale(radice.getNodeName()))
                && !segmenti.get(0).startsWith("@")) {
            segmenti.remove(0);
            if (segmenti.isEmpty()) {
                return vuotoANull(testoDiretto(radice));
            }
        }

        Element corrente = radice;
        for (int i = 0; i < segmenti.size(); i++) {
            String segmento = segmenti.get(i);
            if (segmento.startsWith("@")) {
                if (i != segmenti.size() - 1) {
                    return null; // un attributo puo' stare solo in fondo al path
                }
                String nomeAttributo = segmento.substring(1);
                NamedNodeMap attributi = corrente.getAttributes();
                for (int j = 0; j < attributi.getLength(); j++) {
                    Attr attr = (Attr) attributi.item(j);
                    if (Appiattitore.nomeLocale(attr.getNodeName()).equals(nomeAttributo)) {
                        return vuotoANull(attr.getValue().strip());
                    }
                }
                return null;
            }
            int indiceCercato = 1;
            String nome = segmento;
            Matcher m = INDICE.matcher(segmento);
            if (m.find()) {
                indiceCercato = Integer.parseInt(m.group(1));
                nome = segmento.substring(0, m.start());
            }
            Element trovato = null;
            int visti = 0;
            NodeList figli = corrente.getChildNodes();
            for (int j = 0; j < figli.getLength(); j++) {
                Node nodo = figli.item(j);
                if (nodo.getNodeType() == Node.ELEMENT_NODE
                        && Appiattitore.nomeLocale(nodo.getNodeName()).equals(nome)) {
                    visti++;
                    if (visti == indiceCercato) {
                        trovato = (Element) nodo;
                        break;
                    }
                }
            }
            if (trovato == null) {
                return null;
            }
            corrente = trovato;
        }
        return vuotoANull(testoDiretto(corrente));
    }

    private static String testoDiretto(Element elemento) {
        StringBuilder testo = new StringBuilder();
        NodeList nodi = elemento.getChildNodes();
        for (int i = 0; i < nodi.getLength(); i++) {
            Node nodo = nodi.item(i);
            if (nodo.getNodeType() == Node.TEXT_NODE || nodo.getNodeType() == Node.CDATA_SECTION_NODE) {
                testo.append(nodo.getNodeValue());
            }
        }
        return testo.toString().strip();
    }

    private static String vuotoANull(String valore) {
        return valore == null || valore.isEmpty() ? null : valore;
    }
}
