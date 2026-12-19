"""Writes a Markdown summary of the JUnit results for the GitHub run page."""
import glob
import os
import sys
import xml.etree.ElementTree as ET

files = sorted(glob.glob(sys.argv[1] if len(sys.argv) > 1 else "app/build/test-results/**/*.xml", recursive=True))
total = failed = skipped = 0
rows, failures = [], []
for f in files:
    suite = ET.parse(f).getroot()
    name = suite.get("name", "").rsplit(".", 1)[-1]
    for case in suite.iter("testcase"):
        total += 1
        problem = case.find("failure") if case.find("failure") is not None else case.find("error")
        if problem is not None:
            failed += 1
            status = "❌"
            msg = (problem.get("message") or problem.text or "").strip().splitlines()
            failures.append((name, case.get("name"), msg[0][:300] if msg else ""))
        elif case.find("skipped") is not None:
            skipped += 1
            status = "⏭️"
        else:
            status = "✅"
        rows.append(f"| {status} | {name} | {case.get('name')} | {float(case.get('time', 0)):.2f} s |")

out = ["## Tests"]
if not files:
    out.append("Aucun résultat de test trouvé : la compilation a échoué avant les tests.")
else:
    head = f"**{total - failed - skipped} réussis** sur {total}"
    if failed:
        head += f", **{failed} en échec**"
    if skipped:
        head += f", {skipped} ignorés"
    out.append(head)
    if failures:
        out.append("\n### Échecs")
        for suite, case, msg in failures:
            out.append(f"- **{suite} › {case}** : `{msg}`")
        out.append("\nLe rapport complet est dans l'artefact `test-report` en bas de la page.")
    out += ["", "<details><summary>Détail</summary>", "", "| | Fichier | Test | Durée |", "|---|---|---|---|", *rows, "", "</details>"]

text = "\n".join(out) + "\n"
target = os.environ.get("GITHUB_STEP_SUMMARY")
if target:
    with open(target, "a", encoding="utf-8") as fh:
        fh.write(text)
else:
    print(text)
