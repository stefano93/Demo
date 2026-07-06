package xmlcompare;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Determina le coppie (vecchio, nuovo) da confrontare.
 *
 * <p>Il CSV supporta due modalita', riconosciute dall'intestazione:</p>
 * <ol>
 *   <li><b>per nome file</b> — colonne {@code file_vecchio,file_nuovo}
 *       (alias: vecchio/nuovo, old/new);</li>
 *   <li><b>per ID estratto da un path</b> — colonna {@code id} con opzionale
 *       {@code id_path}: per ogni file caricato viene estratto il valore al
 *       path indicato e i file vecchio/nuovo con lo stesso ID formano la
 *       coppia. Se {@code id_path} manca si usa il path indicato nel form o
 *       via {@code --id-path}.</li>
 * </ol>
 *
 * <p>Senza CSV: con un {@code id_path} i file vengono abbinati per ID
 * estratto; altrimenti per nome file identico.</p>
 */
public final class Abbinatore {

    private Abbinatore() {
    }

    private static final Set<String> ALIAS_VECCHIO =
            Set.of("file_vecchio", "vecchio", "old", "old_file", "file_old");
    private static final Set<String> ALIAS_NUOVO =
            Set.of("file_nuovo", "nuovo", "new", "new_file", "file_new");
    private static final Set<String> ALIAS_ID = Set.of("id", "id_file", "identificativo");
    private static final Set<String> ALIAS_ID_PATH = Set.of("id_path", "path", "path_id", "xpath");

    public static EsitoAbbinamento abbinaCoppie(Map<String, byte[]> fileVecchi,
                                                Map<String, byte[]> fileNuovi,
                                                byte[] csvCoppie, String idPath) {
        EsitoAbbinamento esito = new EsitoAbbinamento();
        String idPathPulito = idPath == null ? "" : idPath.strip();

        if (csvCoppie != null && csvCoppie.length > 0) {
            LettoreCsv.TabellaCsv tabella = LettoreCsv.leggi(csvCoppie);
            String colVecchio = trovaColonna(tabella.intestazioni(), ALIAS_VECCHIO);
            String colNuovo = trovaColonna(tabella.intestazioni(), ALIAS_NUOVO);
            String colId = trovaColonna(tabella.intestazioni(), ALIAS_ID);
            String colIdPath = trovaColonna(tabella.intestazioni(), ALIAS_ID_PATH);

            if (colVecchio != null && colNuovo != null) {
                abbinaPerNomeCsv(esito, tabella.righe(), colVecchio, colNuovo, colId,
                        fileVecchi, fileNuovi);
                return esito;
            }
            if (colId != null) {
                abbinaPerIdCsv(esito, tabella.righe(), colId, colIdPath, idPathPulito,
                        fileVecchi, fileNuovi);
                return esito;
            }
            esito.avvisi().add("CSV non riconosciuto: servono le colonne "
                    + "'file_vecchio,file_nuovo' oppure 'id' (con opzionale 'id_path'). "
                    + "Intestazioni trovate: " + String.join(", ", tabella.intestazioni()));
            return esito;
        }

        if (!idPathPulito.isEmpty()) {
            abbinaPerIdEstratto(esito, idPathPulito, fileVecchi, fileNuovi);
            return esito;
        }

        abbinaPerNomeUguale(esito, fileVecchi, fileNuovi);
        return esito;
    }

    private static String trovaColonna(List<String> intestazioni, Set<String> alias) {
        for (String h : intestazioni) {
            if (alias.contains(h)) {
                return h;
            }
        }
        return null;
    }

    private static void abbinaPerNomeCsv(EsitoAbbinamento esito, List<Map<String, String>> righe,
                                         String colVecchio, String colNuovo, String colId,
                                         Map<String, byte[]> fileVecchi, Map<String, byte[]> fileNuovi) {
        int n = 1;
        for (Map<String, String> riga : righe) {
            n++;
            String nomeVecchio = riga.getOrDefault(colVecchio, "");
            String nomeNuovo = riga.getOrDefault(colNuovo, "");
            String idCoppia = colId != null ? riga.getOrDefault(colId, "") : "";
            if (nomeVecchio.isEmpty() || nomeNuovo.isEmpty()) {
                esito.avvisi().add("Riga " + n + " del CSV incompleta: ignorata");
                continue;
            }
            if (!fileVecchi.containsKey(nomeVecchio)) {
                esito.avvisi().add("Riga " + n + ": file vecchio '" + nomeVecchio + "' non caricato");
                continue;
            }
            if (!fileNuovi.containsKey(nomeNuovo)) {
                esito.avvisi().add("Riga " + n + ": file nuovo '" + nomeNuovo + "' non caricato");
                continue;
            }
            esito.coppie().add(new Coppia(idCoppia.isEmpty() ? nomeVecchio : idCoppia,
                    nomeVecchio, nomeNuovo));
        }
    }

    private static Map<String, String> indicizzaPerId(Map<String, byte[]> fileDati, String idPath,
                                                      String etichetta, List<String> avvisi) {
        Map<String, String> indice = new TreeMap<>();
        for (Map.Entry<String, byte[]> voce : new TreeMap<>(fileDati).entrySet()) {
            String valore = EstrattoreId.estraiValoreDaPath(voce.getValue(), idPath);
            if (valore == null) {
                avvisi.add("File " + etichetta + " '" + voce.getKey()
                        + "': nessun valore trovato al path '" + idPath + "'");
                continue;
            }
            if (indice.containsKey(valore)) {
                avvisi.add("File " + etichetta + " '" + voce.getKey() + "': ID '" + valore
                        + "' duplicato (gia' presente in '" + indice.get(valore)
                        + "'), file ignorato");
                continue;
            }
            indice.put(valore, voce.getKey());
        }
        return indice;
    }

    private static void abbinaPerIdCsv(EsitoAbbinamento esito, List<Map<String, String>> righe,
                                       String colId, String colIdPath, String idPathDefault,
                                       Map<String, byte[]> fileVecchi, Map<String, byte[]> fileNuovi) {
        // se ogni riga puo' avere un proprio id_path, estraiamo riga per riga;
        // altrimenti indicizziamo una volta sola con il path comune
        Set<String> paths = new LinkedHashSet<>();
        if (colIdPath != null) {
            for (Map<String, String> riga : righe) {
                String p = riga.getOrDefault(colIdPath, "").strip();
                if (!p.isEmpty()) {
                    paths.add(p);
                }
            }
        }
        String pathComune = null;
        if (paths.isEmpty()) {
            pathComune = idPathDefault;
            if (pathComune.isEmpty()) {
                esito.avvisi().add("Il CSV contiene solo la colonna 'id' ma non e' stato "
                        + "indicato il path identificativo (colonna 'id_path' o campo del form)");
                return;
            }
        } else if (paths.size() == 1) {
            pathComune = paths.iterator().next();
        }

        Map<String, String> indiceVecchio = null;
        Map<String, String> indiceNuovo = null;
        if (pathComune != null) {
            indiceVecchio = indicizzaPerId(fileVecchi, pathComune, "vecchio", esito.avvisi());
            indiceNuovo = indicizzaPerId(fileNuovi, pathComune, "nuovo", esito.avvisi());
        }

        int n = 1;
        for (Map<String, String> riga : righe) {
            n++;
            String idCoppia = riga.getOrDefault(colId, "");
            if (idCoppia.isEmpty()) {
                esito.avvisi().add("Riga " + n + " del CSV senza ID: ignorata");
                continue;
            }
            String nomeVecchio;
            String nomeNuovo;
            if (indiceVecchio != null) {
                nomeVecchio = indiceVecchio.get(idCoppia);
                nomeNuovo = indiceNuovo.get(idCoppia);
            } else {
                String pathRiga = riga.getOrDefault(colIdPath, "").strip();
                if (pathRiga.isEmpty()) {
                    pathRiga = idPathDefault;
                }
                nomeVecchio = cercaFileConId(fileVecchi, pathRiga, idCoppia);
                nomeNuovo = cercaFileConId(fileNuovi, pathRiga, idCoppia);
            }
            if (nomeVecchio == null) {
                esito.avvisi().add("ID '" + idCoppia + "': nessun file vecchio corrispondente");
                continue;
            }
            if (nomeNuovo == null) {
                esito.avvisi().add("ID '" + idCoppia + "': nessun file nuovo corrispondente");
                continue;
            }
            esito.coppie().add(new Coppia(idCoppia, nomeVecchio, nomeNuovo));
        }
    }

    private static String cercaFileConId(Map<String, byte[]> fileDati, String idPath, String idCercato) {
        if (idPath.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, byte[]> voce : new TreeMap<>(fileDati).entrySet()) {
            if (idCercato.equals(EstrattoreId.estraiValoreDaPath(voce.getValue(), idPath))) {
                return voce.getKey();
            }
        }
        return null;
    }

    private static void abbinaPerIdEstratto(EsitoAbbinamento esito, String idPath,
                                            Map<String, byte[]> fileVecchi,
                                            Map<String, byte[]> fileNuovi) {
        Map<String, String> indiceVecchio = indicizzaPerId(fileVecchi, idPath, "vecchio", esito.avvisi());
        Map<String, String> indiceNuovo = indicizzaPerId(fileNuovi, idPath, "nuovo", esito.avvisi());
        for (Map.Entry<String, String> voce : indiceVecchio.entrySet()) {
            String nomeNuovo = indiceNuovo.remove(voce.getKey());
            if (nomeNuovo == null) {
                esito.avvisi().add("ID '" + voce.getKey() + "' (file vecchio '" + voce.getValue()
                        + "'): nessun file nuovo corrispondente");
                continue;
            }
            esito.coppie().add(new Coppia(voce.getKey(), voce.getValue(), nomeNuovo));
        }
        for (Map.Entry<String, String> voce : indiceNuovo.entrySet()) {
            esito.avvisi().add("ID '" + voce.getKey() + "' (file nuovo '" + voce.getValue()
                    + "'): nessun file vecchio corrispondente");
        }
    }

    private static void abbinaPerNomeUguale(EsitoAbbinamento esito,
                                            Map<String, byte[]> fileVecchi,
                                            Map<String, byte[]> fileNuovi) {
        Set<String> nomiNuovi = new TreeSet<>(fileNuovi.keySet());
        for (String nome : new TreeSet<>(fileVecchi.keySet())) {
            if (nomiNuovi.contains(nome)) {
                esito.coppie().add(new Coppia(nome, nome, nome));
            } else {
                esito.avvisi().add("File vecchio '" + nome + "' senza corrispondente tra i nuovi");
            }
        }
        Set<String> soloNuovi = new TreeSet<>(nomiNuovi);
        soloNuovi.removeAll(new HashSet<>(fileVecchi.keySet()));
        for (String nome : soloNuovi) {
            esito.avvisi().add("File nuovo '" + nome + "' senza corrispondente tra i vecchi");
        }
    }
}
