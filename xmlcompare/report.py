"""Generazione del report di confronto in HTML, CSV e JSON.

Il template HTML e' condiviso tra l'applicazione web e la CLI: il report e'
un file autonomo (CSS e JavaScript inline) che puo' essere salvato e
condiviso con gli utenti funzionali.
"""

from __future__ import annotations

import csv
import io
import json
from datetime import datetime
from pathlib import Path

from jinja2 import Environment, FileSystemLoader, select_autoescape

from .comparator import CATEGORIE, RisultatoCoppia

_CARTELLA_TEMPLATE = Path(__file__).resolve().parent.parent / "webapp" / "templates"

ETICHETTE_CATEGORIE = {
    "uguale": "Uguale",
    "formato": "Formato diverso",
    "valore": "Valore diverso",
    "spostato": "Path cambiato",
    "solo_vecchio": "Solo nel vecchio",
    "solo_nuovo": "Solo nel nuovo",
}


def _ambiente() -> Environment:
    return Environment(
        loader=FileSystemLoader(str(_CARTELLA_TEMPLATE)),
        autoescape=select_autoescape(["html"]),
    )


def totali_globali(risultati: list[RisultatoCoppia]) -> dict[str, int]:
    totali = {cat: 0 for cat in CATEGORIE}
    for r in risultati:
        for cat, n in r.conteggi.items():
            totali[cat] += n
    return totali


def genera_html(risultati: list[RisultatoCoppia], avvisi: list[str]) -> str:
    """Report HTML autonomo (usato sia dalla web app sia dalla CLI)."""
    template = _ambiente().get_template("report.html")
    return template.render(
        risultati=risultati,
        avvisi=avvisi,
        totali=totali_globali(risultati),
        etichette=ETICHETTE_CATEGORIE,
        categorie=CATEGORIE,
        generato_il=datetime.now().strftime("%d/%m/%Y %H:%M:%S"),
        standalone=True,
    )


def genera_json(risultati: list[RisultatoCoppia], avvisi: list[str]) -> str:
    dati = {
        "generato_il": datetime.now().isoformat(timespec="seconds"),
        "totali": totali_globali(risultati),
        "avvisi": avvisi,
        "coppie": [r.per_json() for r in risultati],
    }
    return json.dumps(dati, ensure_ascii=False, indent=2)


def genera_csv(risultati: list[RisultatoCoppia]) -> str:
    """CSV piatto con una riga per discrepanza, comodo per Excel."""
    buffer = io.StringIO()
    scrittore = csv.writer(buffer, delimiter=";")
    scrittore.writerow([
        "id_coppia", "file_vecchio", "file_nuovo", "categoria",
        "path_vecchio", "path_nuovo", "valore_vecchio", "valore_nuovo", "nota",
    ])
    for r in risultati:
        if r.errore:
            scrittore.writerow([r.id_coppia, r.file_vecchio, r.file_nuovo,
                                "errore", "", "", "", "", r.errore])
            continue
        for d in r.discrepanze:
            if d.categoria == "uguale":
                continue
            scrittore.writerow([
                r.id_coppia, r.file_vecchio, r.file_nuovo,
                ETICHETTE_CATEGORIE.get(d.categoria, d.categoria),
                d.path_vecchio, d.path_nuovo,
                d.valore_vecchio, d.valore_nuovo, d.nota,
            ])
    return buffer.getvalue()
