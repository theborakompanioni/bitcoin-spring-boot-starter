"""Keep only keyring blocks that were already present or are referenced by verification-metadata.xml.

`--export-keys` exports every key of the local Gradle key cache (including keys of unrelated projects),
this keeps the existing keyring verbatim and appends only new keys referenced by verification-metadata.xml.

usage: filter-verification-keyring.py <old.keys> <new.keys> <verification-metadata.xml> <out.keys>
"""
import re
import sys

old_path, new_path, meta_path, out_path = sys.argv[1:5]


def blocks(path):
    text = open(path).read()
    # each block: header lines (pub/sub/uid...) followed by an armored key block
    parts = re.findall(r"((?:^(?!-----BEGIN).*\n)*?-----BEGIN PGP PUBLIC KEY BLOCK-----\n[\s\S]*?-----END PGP PUBLIC KEY BLOCK-----\n?)", text, re.M)
    result = {}
    for p in parts:
        ids = re.findall(r"^(?:pub|sub)\s+([0-9A-F]+)", p, re.M)
        if not ids:
            raise SystemExit("block without ids: " + p[:80])
        result[ids[0]] = (p, ids)
    return result


old = blocks(old_path)
new = blocks(new_path)
meta = open(meta_path).read().upper()
referenced = set(re.findall(r'(?:ID|VALUE)="([0-9A-F]{16,40})"', meta))
referenced_long = {r[-16:] for r in referenced}

added, dropped = [], []
appended = []
for pub, (p, ids) in new.items():
    if pub in old:
        continue
    if any(i[-16:] in referenced_long for i in ids):
        appended.append(p.strip("\n"))
        added.append(pub)
    else:
        dropped.append(pub)

text = open(old_path).read()
with open(out_path, "w") as f:
    f.write(text)
    for p in appended:
        if not text.endswith("\n\n"):
            f.write("\n")
        f.write(p + "\n")
        text = p + "\n"

print(f"old={len(old)} new={len(new)} added={added} dropped_unreferenced={dropped}")
