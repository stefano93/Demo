package xmlcompare;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Confronta gli elenchi di campi dei due file e classifica le differenze.
 *
 * <ol>
 *   <li>abbinamento per path identico → uguale / formato / valore</li>
 *   <li>campi orfani con stesso nome tag e stesso valore normalizzato →
 *       path cambiato (discrepanza di mappatura)</li>
 *   <li>campi orfani con solo lo stesso valore normalizzato (non generico) →
 *       path cambiato con tag rinominato</li>
 *   <li>il resto → presente solo nel vecchio / solo nel nuovo</li>
 * </ol>
 */
public final class Confrontatore {

    private Confrontatore() {
    }

    /** Valori troppo generici per dedurre uno spostamento dal solo valore. */
    private static final Set<String> VALORI_GENERICI =
            Set.of("", "0", "1", "true", "false", "num:0", "num:1");

    public static RisultatoCoppia confrontaFile(String idCoppia,
                                                String nomeVecchio, byte[] contenutoVecchio,
                                                String nomeNuovo, byte[] contenutoNuovo) {
        RisultatoCoppia risultato = new RisultatoCoppia(idCoppia, nomeVecchio, nomeNuovo);
        List<Campo> campiVecchio;
        List<Campo> campiNuovo;
        try {
            campiVecchio = Appiattitore.appiattisci(contenutoVecchio);
        } catch (Appiattitore.XmlNonValidoException e) {
            risultato.setErrore("XML non valido nel file vecchio '" + nomeVecchio + "': " + e.getMessage());
            return risultato;
        }
        try {
            campiNuovo = Appiattitore.appiattisci(contenutoNuovo);
        } catch (Appiattitore.XmlNonValidoException e) {
            risultato.setErrore("XML non valido nel file nuovo '" + nomeNuovo + "': " + e.getMessage());
            return risultato;
        }
        risultato.discrepanze().addAll(confrontaCampi(campiVecchio, campiNuovo));
        return risultato;
    }

    public static List<Discrepanza> confrontaCampi(List<Campo> campiVecchio, List<Campo> campiNuovo) {
        List<Discrepanza> risultati = new ArrayList<>();

        Map<String, List<Campo>> perPathVecchio = new LinkedHashMap<>();
        for (Campo c : campiVecchio) {
            perPathVecchio.computeIfAbsent(c.path(), k -> new ArrayList<>()).add(c);
        }
        Map<String, List<Campo>> perPathNuovo = new LinkedHashMap<>();
        for (Campo c : campiNuovo) {
            perPathNuovo.computeIfAbsent(c.path(), k -> new ArrayList<>()).add(c);
        }

        List<Campo> restoVecchio = new ArrayList<>();
        List<Campo> restoNuovo = new ArrayList<>();

        // 1) abbinamento per path identico
        for (Map.Entry<String, List<Campo>> voce : perPathVecchio.entrySet()) {
            List<Campo> listaVecchio = voce.getValue();
            List<Campo> listaNuovo = perPathNuovo.remove(voce.getKey());
            if (listaNuovo == null) {
                listaNuovo = List.of();
            }
            int comuni = Math.min(listaVecchio.size(), listaNuovo.size());
            for (int i = 0; i < comuni; i++) {
                risultati.add(confrontaValori(listaVecchio.get(i), listaNuovo.get(i)));
            }
            restoVecchio.addAll(listaVecchio.subList(comuni, listaVecchio.size()));
            restoNuovo.addAll(listaNuovo.subList(comuni, listaNuovo.size()));
        }
        for (List<Campo> lista : perPathNuovo.values()) {
            restoNuovo.addAll(lista);
        }

        // 2) mappatura cambiata: stesso nome tag + stesso valore normalizzato
        Resto dopoPasso2 = abbinaSpostati(risultati, restoVecchio, restoNuovo,
                c -> c.nome() + "\0" + Normalizzatore.normalizza(c.valore()), false);

        // 3) mappatura con tag rinominato: solo valore normalizzato (non generico)
        Resto dopoPasso3 = abbinaSpostati(risultati, dopoPasso2.vecchio, dopoPasso2.nuovo,
                c -> Normalizzatore.normalizza(c.valore()), true);

        // 4) tutto cio' che resta e' presente in un solo file
        for (Campo c : dopoPasso3.vecchio) {
            risultati.add(new Discrepanza(Categoria.SOLO_VECCHIO, c.path(), "", c.valore(), "",
                    "Campo presente solo nel file vecchio"));
        }
        for (Campo c : dopoPasso3.nuovo) {
            risultati.add(new Discrepanza(Categoria.SOLO_NUOVO, "", c.path(), "", c.valore(),
                    "Campo presente solo nel file nuovo"));
        }

        return risultati;
    }

    private static Discrepanza confrontaValori(Campo vecchio, Campo nuovo) {
        if (vecchio.valore().equals(nuovo.valore())) {
            return new Discrepanza(Categoria.UGUALE, vecchio.path(), nuovo.path(),
                    vecchio.valore(), nuovo.valore(), "");
        }
        if (Normalizzatore.normalizza(vecchio.valore()).equals(Normalizzatore.normalizza(nuovo.valore()))) {
            return new Discrepanza(Categoria.FORMATO, vecchio.path(), nuovo.path(),
                    vecchio.valore(), nuovo.valore(), "Stesso valore, formato diverso");
        }
        return new Discrepanza(Categoria.VALORE, vecchio.path(), nuovo.path(),
                vecchio.valore(), nuovo.valore(), "Valore diverso a parita' di path");
    }

    private record Resto(List<Campo> vecchio, List<Campo> nuovo) {
    }

    private static Resto abbinaSpostati(List<Discrepanza> risultati,
                                        List<Campo> restoVecchio, List<Campo> restoNuovo,
                                        Function<Campo, String> chiave, boolean saltaGenerici) {
        Map<String, List<Campo>> indiceNuovo = new HashMap<>();
        for (Campo c : restoNuovo) {
            indiceNuovo.computeIfAbsent(chiave.apply(c), k -> new ArrayList<>()).add(c);
        }

        List<Campo> ancoraVecchio = new ArrayList<>();
        Set<Campo> abbinatiNuovo = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (Campo vecchio : restoVecchio) {
            if (saltaGenerici && VALORI_GENERICI.contains(Normalizzatore.normalizza(vecchio.valore()))) {
                ancoraVecchio.add(vecchio);
                continue;
            }
            List<Campo> candidati = indiceNuovo.get(chiave.apply(vecchio));
            if (candidati == null || candidati.isEmpty()) {
                ancoraVecchio.add(vecchio);
                continue;
            }
            Campo scelto = candidati.remove(0);
            abbinatiNuovo.add(scelto);
            StringBuilder nota = new StringBuilder(
                    "Stesso valore trovato sotto un path diverso (mappatura cambiata)");
            if (!vecchio.nome().equals(scelto.nome())) {
                nota.append("; tag rinominato: ").append(vecchio.nome())
                        .append(" -> ").append(scelto.nome());
            }
            if (!vecchio.valore().equals(scelto.valore())) {
                nota.append("; anche il formato del valore e' cambiato");
            }
            risultati.add(new Discrepanza(Categoria.SPOSTATO, vecchio.path(), scelto.path(),
                    vecchio.valore(), scelto.valore(), nota.toString()));
        }
        List<Campo> ancoraNuovo = new ArrayList<>();
        for (Campo c : restoNuovo) {
            if (!abbinatiNuovo.contains(c)) {
                ancoraNuovo.add(c);
            }
        }
        return new Resto(ancoraVecchio, ancoraNuovo);
    }
}
