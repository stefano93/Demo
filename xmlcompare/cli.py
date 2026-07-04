"""Interfaccia a riga di comando per gli utenti tecnici.

Esempi:
    python3 -m xmlcompare.cli --vecchi cartella_vecchi --nuovi cartella_nuovi \
        --coppie coppie.csv --out report.html

    python3 -m xmlcompare.cli --vecchi v/ --nuovi n/ \
        --id-path /Ordine/Testata/IdOrdine --out report.html --csv-out diff.csv
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

from .comparator import confronta_file
from .pairing import abbina_coppie
from .report import genera_csv, genera_html, genera_json


def _carica_file(percorsi: list[str]) -> dict[str, bytes]:
    file_dati: dict[str, bytes] = {}
    for voce in percorsi:
        p = Path(voce)
        if p.is_dir():
            for xml in sorted(p.glob("*.xml")):
                file_dati[xml.name] = xml.read_bytes()
        elif p.is_file():
            file_dati[p.name] = p.read_bytes()
        else:
            print(f"Attenzione: '{voce}' non trovato, ignorato", file=sys.stderr)
    return file_dati


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        prog="xmlcompare",
        description="Confronta coppie di file XML (vecchio vs nuovo) e genera "
                    "un report delle discrepanze di path e di contenuto.")
    parser.add_argument("--vecchi", nargs="+", required=True,
                        help="file o cartelle con gli XML prodotti prima dell'upgrade")
    parser.add_argument("--nuovi", nargs="+", required=True,
                        help="file o cartelle con gli XML prodotti dopo l'upgrade")
    parser.add_argument("--coppie", help="CSV con le coppie da confrontare")
    parser.add_argument("--id-path", default="",
                        help="path del tag/attributo con l'ID univoco del file, "
                             "es. /Ordine/Testata/IdOrdine")
    parser.add_argument("--out", help="report HTML da generare")
    parser.add_argument("--csv-out", help="esporta le discrepanze in CSV")
    parser.add_argument("--json-out", help="esporta i risultati in JSON")
    argomenti = parser.parse_args(argv)

    file_vecchi = _carica_file(argomenti.vecchi)
    file_nuovi = _carica_file(argomenti.nuovi)
    if not file_vecchi or not file_nuovi:
        print("Errore: nessun file XML trovato tra i vecchi o tra i nuovi", file=sys.stderr)
        return 2

    csv_coppie = Path(argomenti.coppie).read_bytes() if argomenti.coppie else None
    esito = abbina_coppie(file_vecchi, file_nuovi, csv_coppie, argomenti.id_path)

    for avviso in esito.avvisi:
        print(f"AVVISO: {avviso}", file=sys.stderr)

    risultati = [
        confronta_file(c.id_coppia, c.nome_vecchio, file_vecchi[c.nome_vecchio],
                       c.nome_nuovo, file_nuovi[c.nome_nuovo])
        for c in esito.coppie
    ]

    difformi = 0
    for r in risultati:
        conta = r.conteggi
        dettaglio = ", ".join(f"{cat}: {n}" for cat, n in conta.items() if n and cat != "uguale")
        print(f"[{r.esito:8}] {r.id_coppia}: {r.file_vecchio} -> {r.file_nuovo}"
              + (f"  ({dettaglio})" if dettaglio else "")
              + (f"  {r.errore}" if r.errore else ""))
        if r.esito != "OK":
            difformi += 1

    if argomenti.out:
        Path(argomenti.out).write_text(genera_html(risultati, esito.avvisi), encoding="utf-8")
        print(f"Report HTML scritto in {argomenti.out}")
    if argomenti.csv_out:
        Path(argomenti.csv_out).write_text(genera_csv(risultati), encoding="utf-8")
        print(f"CSV scritto in {argomenti.csv_out}")
    if argomenti.json_out:
        Path(argomenti.json_out).write_text(genera_json(risultati, esito.avvisi), encoding="utf-8")
        print(f"JSON scritto in {argomenti.json_out}")

    print(f"\nCoppie confrontate: {len(risultati)} — difformi: {difformi} — "
          f"avvisi: {len(esito.avvisi)}")
    return 1 if difformi or esito.avvisi else 0


if __name__ == "__main__":
    raise SystemExit(main())
