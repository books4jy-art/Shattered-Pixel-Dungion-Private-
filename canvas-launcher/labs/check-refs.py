# Checks that every game class, method and field the SPD Labs add-on uses exists in the official
# release build (whose shrinker drops members the game itself never uses).
import re, sys
labs, official = sys.argv[1], sys.argv[2]
GAME = ('Lcom/shatteredpixel/', 'Lcom/watabou/')

have = {}  # class -> set of (name, type)
supers = {}
cur = None
for line in open(official, errors='replace'):
    m = re.search(r"Class descriptor  : '(L[^']+;)'", line)
    if m:
        cur = m.group(1); have.setdefault(cur, set()); continue
    m = re.search(r"Superclass        : '(L[^']+;)'", line)
    if m and cur: supers[cur] = m.group(1); continue
    m = re.search(r"name          : '([^']+)'", line)
    if m and cur: name = m.group(1); continue
    m = re.search(r"type          : '([^']+)'", line)
    if m and cur: have[cur].add((name, m.group(1)))

def found(cls, name, typ):
    c = cls
    while c:
        if (name, typ) in have.get(c, ()):
            return True
        c = supers.get(c)
    return False

refs = set()
for line in open(labs, errors='replace'):
    for m in re.finditer(r"(L[\w/$]+;)\.([\w<>$]+):(\([^)]*\)[\w/$;\[]+|[\w/$;\[]+)", line):
        refs.add(m.groups())
missing = []
for cls, name, typ in sorted(refs):
    if not cls.startswith(GAME) or cls.startswith('Lcom/spdlabs/'):
        continue
    if cls not in have:
        missing.append(f"class {cls}")
    elif not found(cls, name, typ):
        # interface/abstract methods may be declared on an interface: accept if the name exists anywhere
        if not any(n == name and t == typ for v in have.values() for (n, t) in v):
            missing.append(f"{cls}.{name}{typ}")
print(f"checked {len(refs)} references to the game")
if missing:
    print("NOT IN THE OFFICIAL BUILD:")
    for m in missing: print("  " + m)
    sys.exit(1)
print("all present in the official build")
