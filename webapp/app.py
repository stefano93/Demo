"""Applicazione web per il confronto di coppie di file XML.

Avvio:
    python3 webapp/app.py            # ascolta su http://127.0.0.1:5000

L'utente carica i file XML vecchi e nuovi piu' un CSV opzionale con le
coppie; il tool genera un report HTML consultabile nel browser e
scaricabile anche in formato CSV e JSON.
"""

from __future__ import annotations

import sys
import uuid
from collections import OrderedDict
from pathlib import Path

from flask import Flask, Response, render_template, request

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from xmlcompare.comparator import CATEGORIE, confronta_file  # noqa: E402
from xmlcompare.pairing import abbina_coppie  # noqa: E402
from xmlcompare.report import (  # noqa: E402
    ETICHETTE_CATEGORIE, genera_csv, genera_html, genera_json, totali_globali,
)

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 200 * 1024 * 1024  # 200 MB per richiesta

# risultati recenti tenuti in memoria per i download (token -> risultati)
_MASSIMO_SESSIONI = 20
_sessioni: OrderedDict[str, dict] = OrderedDict()


def _salva_sessione(risultati, avvisi) -> str:
    token = uuid.uuid4().hex[:12]
    _sessioni[token] = {"risultati": risultati, "avvisi": avvisi}
    while len(_sessioni) > _MASSIMO_SESSIONI:
        _sessioni.popitem(last=False)
    return token


@app.get("/")
def indice():
    return render_template("index.html", errore=None, id_path="")


@app.post("/confronta")
def confronta():
    file_vecchi = {f.filename: f.read() for f in request.files.getlist("vecchi") if f.filename}
    file_nuovi = {f.filename: f.read() for f in request.files.getlist("nuovi") if f.filename}
    id_path = request.form.get("id_path", "").strip()

    if not file_vecchi or not file_nuovi:
        return render_template(
            "index.html", id_path=id_path,
            errore="Carica almeno un file XML vecchio e uno nuovo."), 400

    csv_coppie = None
    file_csv = request.files.get("coppie")
    if file_csv and file_csv.filename:
        csv_coppie = file_csv.read()

    esito = abbina_coppie(file_vecchi, file_nuovi, csv_coppie, id_path)
    risultati = [
        confronta_file(c.id_coppia, c.nome_vecchio, file_vecchi[c.nome_vecchio],
                       c.nome_nuovo, file_nuovi[c.nome_nuovo])
        for c in esito.coppie
    ]
    token = _salva_sessione(risultati, esito.avvisi)

    from datetime import datetime
    return render_template(
        "report.html",
        risultati=risultati,
        avvisi=esito.avvisi,
        totali=totali_globali(risultati),
        etichette=ETICHETTE_CATEGORIE,
        categorie=CATEGORIE,
        generato_il=datetime.now().strftime("%d/%m/%Y %H:%M:%S"),
        token=token,
    )


@app.get("/scarica/<token>/<nome>")
def scarica(token: str, nome: str):
    sessione = _sessioni.get(token)
    if sessione is None:
        return "Sessione scaduta: rilancia il confronto.", 404
    risultati, avvisi = sessione["risultati"], sessione["avvisi"]
    if nome == "report.html":
        corpo, mime = genera_html(risultati, avvisi), "text/html"
    elif nome == "discrepanze.csv":
        corpo, mime = genera_csv(risultati), "text/csv"
    elif nome == "risultati.json":
        corpo, mime = genera_json(risultati, avvisi), "application/json"
    else:
        return "Formato non disponibile.", 404
    return Response(
        corpo, mimetype=mime,
        headers={"Content-Disposition": f"attachment; filename={nome}"},
    )


if __name__ == "__main__":
    app.run(host="127.0.0.1", port=5000, debug=False)
