"""Confere cada citação dos JSON da análise contra os arquivos do repositório.

Uso: python3 -I check_citations.py <raiz dos arquivos citados> <pasta com os .jsonl>
Uma citação vale quando o trecho citado aparece na linha indicada ou até 3 linhas de distância.
"""

import json
import pathlib
import sys

WINDOW = 3


def normalized(text):
    return " ".join(text.split())


def citation_holds(root, citation):
    path = root / citation.get("file", "")
    if not path.is_file():
        return False, "arquivo não existe"
    lines = path.read_text(encoding="utf-8", errors="replace").split("\n")
    try:
        line = int(citation.get("line", 0))
    except (TypeError, ValueError):
        return False, "linha inválida"
    quote = normalized(str(citation.get("quote", "")))
    if not quote:
        return False, "trecho vazio"
    first = max(1, line - WINDOW)
    last = min(len(lines), line + WINDOW)
    window_text = normalized(" ".join(lines[first - 1 : last]))
    if quote in window_text:
        return True, ""
    if quote in normalized(" ".join(lines)):
        return False, "trecho existe, em outra linha"
    return False, "trecho não encontrado no arquivo"


def records_of(file):
    lines = file.read_text(encoding="utf-8").split("\n")
    return [json.loads(line) for line in lines if line.strip()]


def citations_of(records):
    for index, row in enumerate(records):
        label = row.get("element") or row.get("name") or "?"
        for citation in row.get("evidence", []):
            yield f"linha {index + 1} ({label})", citation


def main():
    root = pathlib.Path(sys.argv[1])
    folder = pathlib.Path(sys.argv[2])
    total = 0
    failed = 0
    for file in sorted(folder.glob("*.jsonl")):
        rows = records_of(file)
        statuses = {}
        without_evidence = 0
        for row in rows:
            statuses[row.get("status")] = statuses.get(row.get("status"), 0) + 1
            if not row.get("evidence") and row.get("status") != "nao-encontrado":
                without_evidence += 1
        file_total = 0
        file_failed = []
        for where, citation in citations_of(rows):
            file_total += 1
            holds, reason = citation_holds(root, citation)
            if not holds:
                file_failed.append(f"  {where}: {citation.get('file')}:{citation.get('line')} -> {reason}")
        total += file_total
        failed += len(file_failed)
        print(f"{file.name}: {len(rows)} linhas {statuses}; {file_total} citações, {len(file_failed)} não batem; {without_evidence} linhas sem evidência")
        for line in file_failed[:40]:
            print(line[:230])
    print(f"TOTAL: {total} citações, {failed} não batem")


main()
