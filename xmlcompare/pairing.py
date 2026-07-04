"""Abbinamento delle coppie di file XML da confrontare.

Le coppie sono definite da un file CSV che supporta due modalita',
riconosciute automaticamente dall'intestazione:

1. **Per nome file** — colonne ``file_vecchio,file_nuovo`` (alias accettati:
   ``vecchio,nuovo`` / ``old,new``). Ogni riga indica esplicitamente i due
   file da confrontare.

2. **Per ID estratto da un path** — colonna ``id`` con opzionale colonna
   ``id_path``. Per ogni file caricato il tool estrae il valore che si trova
   al path indicato (es. ``/Documento/Testata/IdFile`` oppure
   ``/Documento/@id``) e abbina il file vecchio e il file nuovo che hanno lo
   stesso ID della riga. Se la colonna ``id_path`` manca, viene usato il path
   indicato nel form di upload (o via ``--id-path`` da CLI).

Se il CSV non viene fornito, i file vengono abbinati per nome identico
oppure, se e' indicato un ``id_path``, per ID estratto.
"""

from __future__ import annotations

import csv
import io
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field

from .comparator import _nome_locale

_ALIAS_VECCHIO = {"file_vecchio", "vecchio", "old", "old_file", "file_old"}
_ALIAS_NUOVO = {"file_nuovo", "nuovo", "new", "new_file", "file_new"}
_ALIAS_ID = {"id", "id_file", "identificativo"}
_ALIAS_ID_PATH = {"id_path", "path", "path_id", "xpath"}


@dataclass
class Coppia:
    id_coppia: str
    nome_vecchio: str
    nome_nuovo: str


@dataclass
class EsitoAbbinamento:
    coppie: list[Coppia] = field(default_factory=list)
    avvisi: list[str] = field(default_factory=list)


# ---------------------------------------------------------------------------
# Estrazione dell'ID da un file XML tramite path
# ---------------------------------------------------------------------------

_RE_INDICE = re.compile(r"\[\d+\]$")


def estrai_valore_da_path(contenuto: bytes, id_path: str) -> str | None:
    """Estrae il valore al ``id_path`` indicato, es. ``/Doc/Testata/IdFile``.

    Il path e' una sequenza di tag separati da ``/``; l'ultimo segmento puo'
    essere un attributo (``@nome``). Gli indici ``[n]`` sono ammessi e i
    namespace vengono ignorati (si confrontano i nomi locali). Il primo
    segmento puo' essere il tag radice oppure essere omesso.
    """
    try:
        radice = ET.fromstring(contenuto)
    except ET.ParseError:
        return None

    segmenti = [s for s in id_path.strip().strip("/").split("/") if s]
    if not segmenti:
        return None

    # il primo segmento puo' coincidere con la radice
    if _RE_INDICE.sub("", segmenti[0]).lstrip("@") == _nome_locale(radice.tag):
        segmenti = segmenti[1:]
        if not segmenti:
            return (radice.text or "").strip() or None

    corrente = radice
    for i, segmento in enumerate(segmenti):
        if segmento.startswith("@"):
            if i != len(segmenti) - 1:
                return None  # un attributo puo' stare solo in fondo al path
            nome_attr = segmento[1:]
            for attr, val in corrente.attrib.items():
                if _nome_locale(attr) == nome_attr:
                    return val.strip() or None
            return None
        indice = 1
        m = _RE_INDICE.search(segmento)
        nome = segmento
        if m:
            indice = int(m.group(0)[1:-1])
            nome = segmento[:m.start()]
        visti = 0
        trovato = None
        for figlio in corrente:
            if _nome_locale(figlio.tag) == nome:
                visti += 1
                if visti == indice:
                    trovato = figlio
                    break
        if trovato is None:
            return None
        corrente = trovato
    return (corrente.text or "").strip() or None


# ---------------------------------------------------------------------------
# Lettura del CSV delle coppie
# ---------------------------------------------------------------------------


def _decodifica_csv(dati: bytes) -> str:
    for codifica in ("utf-8-sig", "utf-8", "latin-1"):
        try:
            return dati.decode(codifica)
        except UnicodeDecodeError:
            continue
    return dati.decode("utf-8", errors="replace")


def _leggi_righe_csv(dati: bytes) -> tuple[list[dict[str, str]], list[str]]:
    testo = _decodifica_csv(dati)
    try:
        dialetto = csv.Sniffer().sniff(testo.splitlines()[0], delimiters=",;\t")
    except (csv.Error, IndexError):
        dialetto = csv.excel
    lettore = csv.DictReader(io.StringIO(testo), dialect=dialetto)
    intestazioni = [h.strip().lower() for h in (lettore.fieldnames or [])]
    righe = []
    for riga in lettore:
        righe.append({(k or "").strip().lower(): (v or "").strip()
                      for k, v in riga.items()})
    return righe, intestazioni


def _trova_colonna(intestazioni: list[str], alias: set[str]) -> str | None:
    for h in intestazioni:
        if h in alias:
            return h
    return None


# ---------------------------------------------------------------------------
# Abbinamento
# ---------------------------------------------------------------------------


def abbina_coppie(file_vecchi: dict[str, bytes], file_nuovi: dict[str, bytes],
                  csv_coppie: bytes | None = None,
                  id_path: str = "") -> EsitoAbbinamento:
    """Determina le coppie (vecchio, nuovo) da confrontare.

    ``file_vecchi`` e ``file_nuovi`` mappano il nome del file caricato al suo
    contenuto. Restituisce le coppie trovate e gli avvisi per i file o gli ID
    senza corrispondenza.
    """
    esito = EsitoAbbinamento()

    if csv_coppie:
        righe, intestazioni = _leggi_righe_csv(csv_coppie)
        col_vecchio = _trova_colonna(intestazioni, _ALIAS_VECCHIO)
        col_nuovo = _trova_colonna(intestazioni, _ALIAS_NUOVO)
        col_id = _trova_colonna(intestazioni, _ALIAS_ID)
        col_id_path = _trova_colonna(intestazioni, _ALIAS_ID_PATH)

        if col_vecchio and col_nuovo:
            _abbina_per_nome_csv(esito, righe, col_vecchio, col_nuovo, col_id,
                                 file_vecchi, file_nuovi)
            return esito
        if col_id:
            _abbina_per_id_csv(esito, righe, col_id, col_id_path, id_path,
                               file_vecchi, file_nuovi)
            return esito
        esito.avvisi.append(
            "CSV non riconosciuto: servono le colonne 'file_vecchio,file_nuovo' "
            "oppure 'id' (con opzionale 'id_path'). Intestazioni trovate: "
            + ", ".join(intestazioni))
        return esito

    if id_path.strip():
        _abbina_per_id_estratto(esito, id_path.strip(), file_vecchi, file_nuovi)
        return esito

    _abbina_per_nome_uguale(esito, file_vecchi, file_nuovi)
    return esito


def _abbina_per_nome_csv(esito, righe, col_vecchio, col_nuovo, col_id,
                         file_vecchi, file_nuovi):
    for n, riga in enumerate(righe, start=2):
        nome_v = riga.get(col_vecchio, "")
        nome_n = riga.get(col_nuovo, "")
        id_coppia = riga.get(col_id, "") if col_id else ""
        if not nome_v or not nome_n:
            esito.avvisi.append(f"Riga {n} del CSV incompleta: ignorata")
            continue
        if nome_v not in file_vecchi:
            esito.avvisi.append(f"Riga {n}: file vecchio '{nome_v}' non caricato")
            continue
        if nome_n not in file_nuovi:
            esito.avvisi.append(f"Riga {n}: file nuovo '{nome_n}' non caricato")
            continue
        esito.coppie.append(Coppia(id_coppia or nome_v, nome_v, nome_n))


def _indicizza_per_id(file_dati: dict[str, bytes], id_path: str,
                      etichetta: str, avvisi: list[str]) -> dict[str, str]:
    indice: dict[str, str] = {}
    for nome, dati in sorted(file_dati.items()):
        valore = estrai_valore_da_path(dati, id_path)
        if valore is None:
            avvisi.append(
                f"File {etichetta} '{nome}': nessun valore trovato al path '{id_path}'")
            continue
        if valore in indice:
            avvisi.append(
                f"File {etichetta} '{nome}': ID '{valore}' duplicato "
                f"(gia' presente in '{indice[valore]}'), file ignorato")
            continue
        indice[valore] = nome
    return indice


def _abbina_per_id_csv(esito, righe, col_id, col_id_path, id_path_default,
                       file_vecchi, file_nuovi):
    # se ogni riga puo' avere un proprio id_path, estraiamo riga per riga;
    # altrimenti indicizziamo una volta sola con il path comune
    paths = {riga.get(col_id_path, "").strip() for riga in righe} if col_id_path else set()
    paths.discard("")
    path_comune = None
    if not paths:
        path_comune = id_path_default.strip()
        if not path_comune:
            esito.avvisi.append(
                "Il CSV contiene solo la colonna 'id' ma non e' stato indicato "
                "il path identificativo (colonna 'id_path' o campo del form)")
            return
    elif len(paths) == 1:
        path_comune = paths.pop()

    if path_comune:
        indice_v = _indicizza_per_id(file_vecchi, path_comune, "vecchio", esito.avvisi)
        indice_n = _indicizza_per_id(file_nuovi, path_comune, "nuovo", esito.avvisi)
    else:
        indice_v = indice_n = None  # path diverso per riga: estrazione puntuale

    for n, riga in enumerate(righe, start=2):
        id_coppia = riga.get(col_id, "")
        if not id_coppia:
            esito.avvisi.append(f"Riga {n} del CSV senza ID: ignorata")
            continue
        if indice_v is not None:
            nome_v = indice_v.get(id_coppia)
            nome_n = indice_n.get(id_coppia)
        else:
            path_riga = riga.get(col_id_path, "").strip() or id_path_default.strip()
            nome_v = _cerca_file_con_id(file_vecchi, path_riga, id_coppia)
            nome_n = _cerca_file_con_id(file_nuovi, path_riga, id_coppia)
        if not nome_v:
            esito.avvisi.append(f"ID '{id_coppia}': nessun file vecchio corrispondente")
            continue
        if not nome_n:
            esito.avvisi.append(f"ID '{id_coppia}': nessun file nuovo corrispondente")
            continue
        esito.coppie.append(Coppia(id_coppia, nome_v, nome_n))


def _cerca_file_con_id(file_dati: dict[str, bytes], id_path: str,
                       id_cercato: str) -> str | None:
    if not id_path:
        return None
    for nome, dati in sorted(file_dati.items()):
        if estrai_valore_da_path(dati, id_path) == id_cercato:
            return nome
    return None


def _abbina_per_id_estratto(esito, id_path, file_vecchi, file_nuovi):
    indice_v = _indicizza_per_id(file_vecchi, id_path, "vecchio", esito.avvisi)
    indice_n = _indicizza_per_id(file_nuovi, id_path, "nuovo", esito.avvisi)
    for id_coppia, nome_v in sorted(indice_v.items()):
        nome_n = indice_n.pop(id_coppia, None)
        if nome_n is None:
            esito.avvisi.append(
                f"ID '{id_coppia}' (file vecchio '{nome_v}'): nessun file nuovo corrispondente")
            continue
        esito.coppie.append(Coppia(id_coppia, nome_v, nome_n))
    for id_coppia, nome_n in sorted(indice_n.items()):
        esito.avvisi.append(
            f"ID '{id_coppia}' (file nuovo '{nome_n}'): nessun file vecchio corrispondente")


def _abbina_per_nome_uguale(esito, file_vecchi, file_nuovi):
    nomi_nuovi = set(file_nuovi)
    for nome in sorted(file_vecchi):
        if nome in nomi_nuovi:
            esito.coppie.append(Coppia(nome, nome, nome))
        else:
            esito.avvisi.append(f"File vecchio '{nome}' senza corrispondente tra i nuovi")
    for nome in sorted(nomi_nuovi - set(file_vecchi)):
        esito.avvisi.append(f"File nuovo '{nome}' senza corrispondente tra i vecchi")
