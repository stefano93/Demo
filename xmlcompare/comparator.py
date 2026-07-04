"""Motore di confronto tra due file XML ("vecchio" e "nuovo").

Il confronto lavora su tutti i campi dei due file: ogni elemento foglia,
ogni testo e ogni attributo viene appiattito in un elenco di campi con il
proprio path XML. I campi vengono poi abbinati tra vecchio e nuovo per
individuare:

- valori identici (``uguale``)
- stesso valore logico ma formato diverso, es. ``1.234,50`` vs ``1234.50``
  oppure ``01/03/2026`` vs ``2026-03-01`` (``formato``)
- stesso path ma valore diverso (``valore``)
- stesso valore ma path diverso, cioe' una discrepanza di mappatura
  (``spostato``); se anche il nome del tag e' cambiato la nota lo segnala
- campi presenti solo nel vecchio (``solo_vecchio``) o solo nel nuovo
  (``solo_nuovo``)
"""

from __future__ import annotations

import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field, asdict
from datetime import datetime
from decimal import Decimal, InvalidOperation

# ---------------------------------------------------------------------------
# Appiattimento del file XML in campi (path, valore)
# ---------------------------------------------------------------------------


@dataclass
class Campo:
    """Un singolo campo estratto dall'XML: testo di un elemento o attributo."""

    path: str            # path completo con indici, es. /Ordine/Righe/Riga[2]/Importo
    path_canonico: str   # path senza indici, es. /Ordine/Righe/Riga/Importo
    nome: str            # nome del tag foglia oppure @attributo
    valore: str          # valore testuale cosi' com'e' nel file
    tipo: str            # "testo" oppure "attributo"


def _nome_locale(tag: str) -> str:
    """Rimuove il namespace ``{uri}`` dal nome del tag per path leggibili."""
    if "}" in tag:
        return tag.split("}", 1)[1]
    return tag


def appiattisci_xml(contenuto: bytes | str) -> list[Campo]:
    """Trasforma un documento XML in un elenco piatto di campi con path.

    Gli indici ``[n]`` vengono aggiunti solo quando un elemento ha piu'
    fratelli con lo stesso nome, cosi' i path restano stabili anche se
    l'altro file ha un numero diverso di ripetizioni.
    """
    if isinstance(contenuto, str):
        contenuto = contenuto.encode("utf-8")
    radice = ET.fromstring(contenuto)
    campi: list[Campo] = []
    _visita(radice, "", "", "", campi)
    return campi


def _visita(elem: ET.Element, path_padre: str, canonico_padre: str,
            suffisso: str, campi: list[Campo]) -> None:
    nome = _nome_locale(elem.tag)
    path = f"{path_padre}/{nome}{suffisso}"
    canonico = f"{canonico_padre}/{nome}"

    for attr, val in sorted(elem.attrib.items()):
        attr_nome = _nome_locale(attr)
        campi.append(Campo(
            path=f"{path}/@{attr_nome}",
            path_canonico=f"{canonico}/@{attr_nome}",
            nome=f"@{attr_nome}",
            valore=val,
            tipo="attributo",
        ))

    figli = list(elem)
    testo = (elem.text or "").strip()
    if testo or not figli:
        # elemento foglia (anche vuoto) oppure elemento con testo proprio
        campi.append(Campo(
            path=path,
            path_canonico=canonico,
            nome=nome,
            valore=testo,
            tipo="testo",
        ))

    conteggi: dict[str, int] = {}
    for figlio in figli:
        nome_figlio = _nome_locale(figlio.tag)
        conteggi[nome_figlio] = conteggi.get(nome_figlio, 0) + 1
    progressivi: dict[str, int] = {}
    for figlio in figli:
        nome_figlio = _nome_locale(figlio.tag)
        if conteggi[nome_figlio] > 1:
            progressivi[nome_figlio] = progressivi.get(nome_figlio, 0) + 1
            suffisso_figlio = f"[{progressivi[nome_figlio]}]"
        else:
            suffisso_figlio = ""
        _visita(figlio, path, canonico, suffisso_figlio, campi)


# ---------------------------------------------------------------------------
# Normalizzazione dei valori (numeri, date, booleani, spazi)
# ---------------------------------------------------------------------------

_FORMATI_DATA = (
    "%Y-%m-%d", "%d/%m/%Y", "%d-%m-%Y", "%Y/%m/%d", "%d.%m.%Y", "%Y%m%d",
    "%Y-%m-%dT%H:%M:%S", "%Y-%m-%d %H:%M:%S", "%d/%m/%Y %H:%M:%S",
    "%d/%m/%Y %H:%M", "%Y-%m-%dT%H:%M:%S.%f",
)

_BOOLEANI = {
    "true": "true", "false": "false",
    "si": "true", "sì": "true", "no": "false",
    "y": "true", "n": "false", "yes": "true",
    "s": "true",
}

_RE_NUM_EU = re.compile(r"^[+-]?\d{1,3}(\.\d{3})+(,\d+)?$")   # 1.234.567,89
_RE_NUM_US = re.compile(r"^[+-]?\d{1,3}(,\d{3})+(\.\d+)?$")   # 1,234,567.89
_RE_NUM_SEMPLICE = re.compile(r"^[+-]?\d+([.,]\d+)?$")        # 1234,5 / 1234.5 / 1234


def normalizza(valore: str) -> str:
    """Riduce un valore alla sua forma canonica per confrontare i formati.

    Se due valori normalizzati coincidono ma i valori grezzi no, la
    differenza e' solo di formato.
    """
    v = " ".join(valore.split())  # trim + collassa spazi interni
    if not v:
        return ""

    minuscolo = v.lower()
    if minuscolo in _BOOLEANI:
        return _BOOLEANI[minuscolo]

    # prima le date: i formati sono piu' restrittivi dei numeri e cosi'
    # ``20260315`` viene riconosciuto come data e non come intero
    data = _normalizza_data(v)
    if data is not None:
        return data

    numero = _normalizza_numero(v)
    if numero is not None:
        return numero

    return v


def _normalizza_numero(v: str) -> str | None:
    candidato: str | None = None
    if _RE_NUM_EU.match(v):
        candidato = v.replace(".", "").replace(",", ".")
    elif _RE_NUM_US.match(v):
        candidato = v.replace(",", "")
    elif _RE_NUM_SEMPLICE.match(v):
        candidato = v.replace(",", ".")
    if candidato is None:
        return None
    try:
        dec = Decimal(candidato)
    except InvalidOperation:
        return None
    dec = dec.normalize()
    # evita la notazione scientifica di Decimal.normalize (es. 1E+3)
    testo = format(dec, "f")
    return f"num:{testo}"


def _normalizza_data(v: str) -> str | None:
    for formato in _FORMATI_DATA:
        try:
            dt = datetime.strptime(v, formato)
        except ValueError:
            continue
        if dt.hour or dt.minute or dt.second or dt.microsecond:
            return "data:" + dt.strftime("%Y-%m-%dT%H:%M:%S")
        return "data:" + dt.strftime("%Y-%m-%d")
    return None


# ---------------------------------------------------------------------------
# Confronto
# ---------------------------------------------------------------------------

CATEGORIE = ("uguale", "formato", "valore", "spostato", "solo_vecchio", "solo_nuovo")

# valori troppo generici per dedurre uno spostamento di path dal solo valore
_VALORI_GENERICI = {"", "0", "1", "true", "false", "num:0", "num:1"}


@dataclass
class Discrepanza:
    categoria: str
    path_vecchio: str = ""
    path_nuovo: str = ""
    valore_vecchio: str = ""
    valore_nuovo: str = ""
    nota: str = ""


@dataclass
class RisultatoCoppia:
    """Risultato del confronto di una coppia di file."""

    id_coppia: str
    file_vecchio: str
    file_nuovo: str
    discrepanze: list[Discrepanza] = field(default_factory=list)
    errore: str = ""

    @property
    def conteggi(self) -> dict[str, int]:
        conta = {cat: 0 for cat in CATEGORIE}
        for d in self.discrepanze:
            conta[d.categoria] += 1
        return conta

    @property
    def esito(self) -> str:
        if self.errore:
            return "ERRORE"
        if any(d.categoria != "uguale" for d in self.discrepanze):
            return "DIFFORME"
        return "OK"

    def per_json(self) -> dict:
        return {
            "id": self.id_coppia,
            "file_vecchio": self.file_vecchio,
            "file_nuovo": self.file_nuovo,
            "esito": self.esito,
            "errore": self.errore,
            "conteggi": self.conteggi,
            "discrepanze": [asdict(d) for d in self.discrepanze],
        }


def confronta_campi(campi_vecchio: list[Campo], campi_nuovo: list[Campo]) -> list[Discrepanza]:
    """Confronta gli elenchi di campi dei due file e classifica le differenze."""
    risultati: list[Discrepanza] = []

    per_path_vecchio: dict[str, list[Campo]] = {}
    for c in campi_vecchio:
        per_path_vecchio.setdefault(c.path, []).append(c)
    per_path_nuovo: dict[str, list[Campo]] = {}
    for c in campi_nuovo:
        per_path_nuovo.setdefault(c.path, []).append(c)

    resto_vecchio: list[Campo] = []
    resto_nuovo: list[Campo] = []

    # 1) abbinamento per path identico
    for path, lista_v in per_path_vecchio.items():
        lista_n = per_path_nuovo.pop(path, [])
        for cv, cn in zip(lista_v, lista_n):
            risultati.append(_confronta_valori(cv, cn))
        resto_vecchio.extend(lista_v[len(lista_n):])
        resto_nuovo.extend(lista_n[len(lista_v):])
    for lista_n in per_path_nuovo.values():
        resto_nuovo.extend(lista_n)

    # 2) discrepanze di mappatura: stesso nome tag + stesso valore normalizzato
    resto_vecchio, resto_nuovo = _abbina_spostati(
        risultati, resto_vecchio, resto_nuovo,
        chiave=lambda c: (c.nome, normalizza(c.valore)),
        salta_generici=False,
    )

    # 3) mappatura con tag rinominato: solo valore normalizzato (non generico)
    resto_vecchio, resto_nuovo = _abbina_spostati(
        risultati, resto_vecchio, resto_nuovo,
        chiave=lambda c: normalizza(c.valore),
        salta_generici=True,
    )

    # 4) tutto cio' che resta e' presente in un solo file
    for c in resto_vecchio:
        risultati.append(Discrepanza(
            categoria="solo_vecchio", path_vecchio=c.path, valore_vecchio=c.valore,
            nota="Campo presente solo nel file vecchio",
        ))
    for c in resto_nuovo:
        risultati.append(Discrepanza(
            categoria="solo_nuovo", path_nuovo=c.path, valore_nuovo=c.valore,
            nota="Campo presente solo nel file nuovo",
        ))

    return risultati


def _confronta_valori(cv: Campo, cn: Campo) -> Discrepanza:
    base = dict(path_vecchio=cv.path, path_nuovo=cn.path,
                valore_vecchio=cv.valore, valore_nuovo=cn.valore)
    if cv.valore == cn.valore:
        return Discrepanza(categoria="uguale", **base)
    if normalizza(cv.valore) == normalizza(cn.valore):
        return Discrepanza(categoria="formato", nota="Stesso valore, formato diverso", **base)
    return Discrepanza(categoria="valore", nota="Valore diverso a parita' di path", **base)


def _abbina_spostati(risultati: list[Discrepanza], resto_vecchio: list[Campo],
                     resto_nuovo: list[Campo], chiave,
                     salta_generici: bool) -> tuple[list[Campo], list[Campo]]:
    """Abbina i campi rimasti orfani tra vecchio e nuovo usando ``chiave``.

    Ogni abbinamento produce una discrepanza ``spostato``; restituisce i
    campi ancora senza corrispondenza.
    """
    indice_nuovo: dict[object, list[Campo]] = {}
    for c in resto_nuovo:
        indice_nuovo.setdefault(chiave(c), []).append(c)

    ancora_vecchio: list[Campo] = []
    abbinati_nuovo: set[int] = set()
    for cv in resto_vecchio:
        if salta_generici and normalizza(cv.valore) in _VALORI_GENERICI:
            ancora_vecchio.append(cv)
            continue
        candidati = indice_nuovo.get(chiave(cv), [])
        if not candidati:
            ancora_vecchio.append(cv)
            continue
        scelto = candidati.pop(0)
        abbinati_nuovo.add(id(scelto))
        nota = "Stesso valore trovato sotto un path diverso (mappatura cambiata)"
        if cv.nome != scelto.nome:
            nota += f"; tag rinominato: {cv.nome} -> {scelto.nome}"
        if cv.valore != scelto.valore:
            nota += "; anche il formato del valore e' cambiato"
        risultati.append(Discrepanza(
            categoria="spostato",
            path_vecchio=cv.path, path_nuovo=scelto.path,
            valore_vecchio=cv.valore, valore_nuovo=scelto.valore,
            nota=nota,
        ))
    ancora_nuovo = [c for c in resto_nuovo if id(c) not in abbinati_nuovo]
    return ancora_vecchio, ancora_nuovo


def confronta_file(id_coppia: str, nome_vecchio: str, contenuto_vecchio: bytes,
                   nome_nuovo: str, contenuto_nuovo: bytes) -> RisultatoCoppia:
    """Confronta una coppia di file XML e restituisce il risultato completo."""
    risultato = RisultatoCoppia(id_coppia=id_coppia, file_vecchio=nome_vecchio,
                                file_nuovo=nome_nuovo)
    try:
        campi_vecchio = appiattisci_xml(contenuto_vecchio)
    except ET.ParseError as exc:
        risultato.errore = f"XML non valido nel file vecchio '{nome_vecchio}': {exc}"
        return risultato
    try:
        campi_nuovo = appiattisci_xml(contenuto_nuovo)
    except ET.ParseError as exc:
        risultato.errore = f"XML non valido nel file nuovo '{nome_nuovo}': {exc}"
        return risultato
    risultato.discrepanze = confronta_campi(campi_vecchio, campi_nuovo)
    return risultato
