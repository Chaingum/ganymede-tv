"""Prints the CHANGELOG.md section of a version (without its heading), or nothing."""
import re
import sys

version = sys.argv[1].lstrip("v")
text = open(sys.argv[2] if len(sys.argv) > 2 else "CHANGELOG.md", encoding="utf-8").read()
match = re.search(rf"^## \[{re.escape(version)}\][^\n]*\n(.*?)(?=^## \[|\Z)", text, re.S | re.M)
if match:
    print(match.group(1).strip())
