package xmlcompare.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Test di integrazione end-to-end: upload multipart reale e download. */
class ServerWebTest {

    private static ServerWeb applicazione;
    private static HttpClient client;
    private static String base;

    private static final String XML_VECCHIO = """
            <?xml version="1.0"?>
            <Ordine><Testata><Id>ORD-1</Id><Data>01/03/2026</Data>
            <Cliente><Codice>CL-7</Codice></Cliente></Testata></Ordine>
            """;
    private static final String XML_NUOVO = """
            <?xml version="1.0"?>
            <Ordine><Testata><Id>ORD-1</Id><Data>2026-03-01</Data>
            <CodiceCliente>CL-7</CodiceCliente></Testata></Ordine>
            """;

    @BeforeAll
    static void avvia() throws Exception {
        applicazione = new ServerWeb(0); // porta effimera
        applicazione.avvia();
        base = "http://127.0.0.1:" + applicazione.porta();
        client = HttpClient.newHttpClient();
    }

    @AfterAll
    static void ferma() {
        applicazione.ferma();
    }

    @Test
    void paginaIndice() throws Exception {
        HttpResponse<String> risposta = client.send(
                HttpRequest.newBuilder(URI.create(base + "/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, risposta.statusCode());
        assertTrue(risposta.body().contains("Confronto coppie di file XML"));
    }

    @Test
    void flussoCompletoConfrontoEDownload() throws Exception {
        String boundary = "----giunzioneTest42";
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        aggiungiFile(corpo, boundary, "vecchi", "vecchio.xml", XML_VECCHIO);
        aggiungiFile(corpo, boundary, "nuovi", "nuovo.xml", XML_NUOVO);
        aggiungiCampo(corpo, boundary, "id_path", "/Ordine/Testata/Id");
        corpo.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpResponse<String> report = client.send(
                HttpRequest.newBuilder(URI.create(base + "/confronta"))
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(corpo.toByteArray()))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, report.statusCode());
        assertTrue(report.body().contains("DIFFORME"), "la coppia deve risultare difforme");
        assertTrue(report.body().contains("Formato diverso"), "deve rilevare la data riformattata");
        assertTrue(report.body().contains("Path cambiato"), "deve rilevare la mappatura cambiata");

        Matcher m = Pattern.compile("/scarica/([a-f0-9]+)/").matcher(report.body());
        assertTrue(m.find(), "il report deve contenere i link di download");
        String token = m.group(1);

        HttpResponse<String> csv = client.send(
                HttpRequest.newBuilder(URI.create(base + "/scarica/" + token + "/discrepanze.csv"))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, csv.statusCode());
        assertTrue(csv.body().contains("Path cambiato"));
        assertTrue(csv.body().contains("/Ordine/Testata/CodiceCliente"));

        HttpResponse<String> json = client.send(
                HttpRequest.newBuilder(URI.create(base + "/scarica/" + token + "/risultati.json"))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, json.statusCode());
        assertTrue(json.body().contains("\"esito\": \"DIFFORME\""));

        HttpResponse<String> html = client.send(
                HttpRequest.newBuilder(URI.create(base + "/scarica/" + token + "/report.html"))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, html.statusCode());
        assertTrue(html.body().contains("Report confronto XML"));
    }

    @Test
    void confrontoSenzaFileRestituisce400() throws Exception {
        String boundary = "----giunzioneVuota";
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        aggiungiCampo(corpo, boundary, "id_path", "");
        corpo.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpResponse<String> risposta = client.send(
                HttpRequest.newBuilder(URI.create(base + "/confronta"))
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(corpo.toByteArray()))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(400, risposta.statusCode());
    }

    @Test
    void tokenInesistenteRestituisce404() throws Exception {
        HttpResponse<String> risposta = client.send(
                HttpRequest.newBuilder(URI.create(base + "/scarica/000000000000/report.html"))
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(404, risposta.statusCode());
    }

    private static void aggiungiFile(ByteArrayOutputStream corpo, String boundary,
                                     String nome, String nomeFile, String contenuto)
            throws Exception {
        corpo.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + nome + "\"; filename=\""
                + nomeFile + "\"\r\nContent-Type: text/xml\r\n\r\n"
                + contenuto + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private static void aggiungiCampo(ByteArrayOutputStream corpo, String boundary,
                                      String nome, String valore) throws Exception {
        corpo.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + nome + "\"\r\n\r\n"
                + valore + "\r\n").getBytes(StandardCharsets.UTF_8));
    }
}
