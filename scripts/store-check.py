"""Is Inspectra in this build? Run it on what you ship to the store, in CI.

    python3 store-check.py absent  app-release.apk     fails when Inspectra is in it
    python3 store-check.py present app-debug.apk       fails when it isn't: proves that the check can find it

The no-op libraries don't count: they are one empty function in `inspectra.ktor` or `inspectra.okhttp`. Everything that records,
mocks or shows something needs the packages and classes in PARTS, which is what this looks for.

Takes an APK, an AAB, an iOS framework or an .app folder. Also fails when there is nothing to check. Searches every file, inside
zips too, as UTF-8 and UTF-16 (Kotlin/Native keeps class names as UTF-16).

R8 renames classes, so check a build without minification, or pass its mapping.txt instead of the APK.
"""
import io, pathlib, re, sys, zipfile

PARTS = ("core", "network", "Inspectra", "Panel")

def needle(encoding):
    def any_of(texts): return b"(?:" + b"|".join(re.escape(t.encode(encoding)) for t in texts) + b")"
    return re.compile(any_of(f"io{s}github{s}muhrafitriandi{s}inspectra{s}" for s in "./") + any_of(PARTS))

NEEDLES = [needle(e) for e in ("utf-8", "utf-16-le")]

def contents(name, data):
    yield name, data
    if zipfile.is_zipfile(io.BytesIO(data)):
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            for n in z.namelist(): yield from contents(f"{name}!{n}", z.read(n))

def blobs(root):
    for path in ([root] if root.is_file() else [p for p in root.rglob("*") if p.is_file()]):
        yield from contents(path.name if path == root else str(path), path.read_bytes())

if len(sys.argv) != 3 or sys.argv[1] not in ("present", "absent"): sys.exit(__doc__)
expected, root = sys.argv[1], pathlib.Path(sys.argv[2])
if not root.exists(): sys.exit(f"missing: {root}")
checked, hits = 0, {}
for name, data in blobs(root):
    checked += len(data)
    count = sum(len(n.findall(data)) for n in NEEDLES)
    if count: hits[name] = count
if not checked: sys.exit(f"empty: {root}")
print(f"{root}: {checked/1e6:.1f} MB checked, {sum(hits.values())} mentions {dict(list(hits.items())[:5])}")
found = "present" if hits else "absent"
sys.exit(0 if found == expected else f"FAILED: expected {expected}, found {found}")
