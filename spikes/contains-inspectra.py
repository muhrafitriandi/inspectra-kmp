"""contains-inspectra.py <present|absent> <APK, framework or app>: fails unless that is true, also when there is
nothing to check. Searches every file, inside zips too,
as UTF-8 and UTF-16 (Kotlin/Native keeps class names as UTF-16)."""
import pathlib, sys, zipfile

NEEDLES = [n.encode(e) for n in ("dev.inspectra", "dev/inspectra") for e in ("utf-8", "utf-16-le")]

def blobs(root):
    for path in ([root] if root.is_file() else [p for p in root.rglob("*") if p.is_file()]):
        if zipfile.is_zipfile(path):
            with zipfile.ZipFile(path) as z:
                yield from ((f"{path.name}!{n}", z.read(n)) for n in z.namelist())
        else:
            yield str(path), path.read_bytes()

expected, root = sys.argv[1], pathlib.Path(sys.argv[2])
if expected not in ("present", "absent"): sys.exit(__doc__)
if not root.exists(): sys.exit(f"missing: {root}")
checked, hits = 0, {}
for name, data in blobs(root):
    checked += len(data)
    count = sum(data.count(n) for n in NEEDLES)
    if count: hits[name] = count
if not checked: sys.exit(f"empty: {root}")
print(f"{root}: {checked/1e6:.1f} MB checked, {sum(hits.values())} mentions {dict(list(hits.items())[:5])}")
found = "present" if hits else "absent"
sys.exit(0 if found == expected else f"FAILED: expected {expected}, found {found}")
