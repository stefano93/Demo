package xmlcompare;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Trasforma un documento XML in un elenco piatto di campi {@link Campo} con
 * il proprio path. Gli indici {@code [n]} vengono aggiunti solo quando un
 * elemento ha piu' fratelli con lo stesso nome, cosi' i path restano stabili
 * anche se l'altro file ha un numero diverso di ripetizioni.
 */
public final class Appiattitore {

    private Appiattitore() {
    }

    /** Niente log su stderr: gli errori di parsing arrivano come eccezioni. */
    static final org.xml.sax.ErrorHandler GESTORE_SILENZIOSO = new org.xml.sax.ErrorHandler() {
        @Override
        public void warning(org.xml.sax.SAXParseException e) {
        }

        @Override
        public void error(org.xml.sax.SAXParseException e) throws SAXException {
            throw e;
        }

        @Override
        public void fatalError(org.xml.sax.SAXParseException e) throws SAXException {
            throw e;
        }
    };

    /** Lanciata quando il contenuto non e' XML valido. */
    public static class XmlNonValidoException extends Exception {
        public XmlNonValidoException(String messaggio, Throwable causa) {
            super(messaggio, causa);
        }
    }

    public static List<Campo> appiattisci(byte[] contenuto) throws XmlNonValidoException {
        Document documento = analizza(contenuto);
        List<Campo> campi = new ArrayList<>();
        visita(documento.getDocumentElement(), "", "", "", campi);
        return campi;
    }

    private static Document analizza(byte[] contenuto) throws XmlNonValidoException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setExpandEntityReferences(false);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(GESTORE_SILENZIOSO);
            return builder.parse(new ByteArrayInputStream(contenuto));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new XmlNonValidoException(e.getMessage(), e);
        }
    }

    /** Rimuove prefisso di namespace ({@code ns:Tag} → {@code Tag}). */
    static String nomeLocale(String nome) {
        int posizione = nome.indexOf(':');
        return posizione >= 0 ? nome.substring(posizione + 1) : nome;
    }

    private static void visita(Element elemento, String pathPadre, String canonicoPadre,
                               String suffisso, List<Campo> campi) {
        String nome = nomeLocale(elemento.getNodeName());
        String path = pathPadre + "/" + nome + suffisso;
        String canonico = canonicoPadre + "/" + nome;

        // attributi in ordine alfabetico, ignorando le dichiarazioni xmlns
        Map<String, String> attributi = new TreeMap<>();
        NamedNodeMap mappa = elemento.getAttributes();
        for (int i = 0; i < mappa.getLength(); i++) {
            Attr attr = (Attr) mappa.item(i);
            String nomeAttr = attr.getNodeName();
            if (nomeAttr.equals("xmlns") || nomeAttr.startsWith("xmlns:")) {
                continue;
            }
            attributi.put(nomeLocale(nomeAttr), attr.getValue());
        }
        for (Map.Entry<String, String> voce : attributi.entrySet()) {
            campi.add(new Campo(path + "/@" + voce.getKey(), canonico + "/@" + voce.getKey(),
                    "@" + voce.getKey(), voce.getValue(), true));
        }

        List<Element> figli = figliElemento(elemento);
        String testo = testoDiretto(elemento);
        if (!testo.isEmpty() || figli.isEmpty()) {
            // elemento foglia (anche vuoto) oppure elemento con testo proprio
            campi.add(new Campo(path, canonico, nome, testo, false));
        }

        Map<String, Integer> conteggi = new HashMap<>();
        for (Element figlio : figli) {
            conteggi.merge(nomeLocale(figlio.getNodeName()), 1, Integer::sum);
        }
        Map<String, Integer> progressivi = new HashMap<>();
        for (Element figlio : figli) {
            String nomeFiglio = nomeLocale(figlio.getNodeName());
            String suffissoFiglio = "";
            if (conteggi.get(nomeFiglio) > 1) {
                int n = progressivi.merge(nomeFiglio, 1, Integer::sum);
                suffissoFiglio = "[" + n + "]";
            }
            visita(figlio, path, canonico, suffissoFiglio, campi);
        }
    }

    private static List<Element> figliElemento(Element elemento) {
        List<Element> figli = new ArrayList<>();
        NodeList nodi = elemento.getChildNodes();
        for (int i = 0; i < nodi.getLength(); i++) {
            if (nodi.item(i).getNodeType() == Node.ELEMENT_NODE) {
                figli.add((Element) nodi.item(i));
            }
        }
        return figli;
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
}
