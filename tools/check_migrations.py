#!/usr/bin/env python3
"""
Database upgrade check (no Android needed).

1. Builds a real SQLite database exactly like Owed 1.0 created it (schema v1) with sample rows.
2. Runs every migration's SQL, taken straight from OwedDatabase.kt.
3. Compares the result with the schema Room expects for the latest version
   (app/schemas/.../<latest>.json, written by the build): columns, types, NOT NULL,
   primary keys, defaults, foreign keys and indices - the same things Room checks
   when the app opens the database on a phone.
4. Checks that no row was lost or changed.

Usage: python3 tools/check_migrations.py   (from the project folder)
"""
import glob, json, os, re, sqlite3, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
KT = open(os.path.join(ROOT, "app/src/main/java/app/owed/data/OwedDatabase.kt"), encoding="utf-8").read()
SCHEMAS = sorted(glob.glob(os.path.join(ROOT, "app/schemas/app.owed.data.OwedDatabase/*.json")),
                 key=lambda p: int(os.path.basename(p)[:-5]))
latest = json.load(open(SCHEMAS[-1], encoding="utf-8"))["database"]

V1 = [
    "CREATE TABLE IF NOT EXISTS `people` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS `debts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `personId` INTEGER NOT NULL, `title` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `currency` TEXT NOT NULL, `theyOweMe` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `dueDate` INTEGER, `note` TEXT NOT NULL, FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_debts_personId` ON `debts` (`personId`)",
    "CREATE TABLE IF NOT EXISTS `payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `debtId` INTEGER NOT NULL, `amountCents` INTEGER NOT NULL, `paidAt` INTEGER NOT NULL, `note` TEXT NOT NULL, FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_payments_debtId` ON `payments` (`debtId`)",
]
ROWS = [
    "INSERT INTO people VALUES (1, 'Μαρία', '', 1000)",
    "INSERT INTO people VALUES (2, 'Nikos', 'friend', 1001)",
    "INSERT INTO debts VALUES (1, 1, 'Δείπνο', 50000, 'EUR', 1, 1000, NULL, 'σημείωση')",
    "INSERT INTO debts VALUES (2, 2, 'Rent', 70000, 'EUR', 0, 1002, 20500, '')",
    "INSERT INTO payments VALUES (1, 1, 20000, 2000, '')",
]

# Every migration block in OwedDatabase.kt, in order, with its SQL statements.
migrations = []
for m in re.finditer(r"Migration\((\d+),\s*(\d+)\)\s*\{(.*?)\n        \}", KT, re.S):
    stmts = []
    for call in re.findall(r"db\.execSQL\((.*?)\)\s*\n", m.group(3), re.S):
        if call.strip() == "it":
            continue
        stmts.append("".join(re.findall(r'"((?:[^"\\]|\\.)*)"', call)))
    # lists of statements run with `LIST.forEach { db.execSQL(it) }`
    for name in re.findall(r"(\w+)\.forEach \{ db\.execSQL\(it\) \}", m.group(3)):
        lst = re.search(name + r": List<String> = listOf\((.*?)\n\)", KT, re.S)
        assert lst, f"list {name} not found"
        stmts += [x.encode().decode("unicode_escape") if "\\" in x else x for x in re.findall(r'"((?:[^"\\]|\\.)*)"', lst.group(1))]
    migrations.append((int(m.group(1)), int(m.group(2)), stmts))
migrations.sort()
assert migrations and migrations[0][0] == 1, "no migrations found"
assert migrations[-1][1] == latest["version"], f"migrations end at v{migrations[-1][1]}, schema is v{latest['version']}"

db = sqlite3.connect(":memory:")
db.execute("PRAGMA foreign_keys = ON")
for s in V1 + ROWS:
    db.execute(s)
before = {t: db.execute(f"SELECT * FROM {t} ORDER BY id").fetchall() for t in ("people", "debts", "payments")}
for a, b, stmts in migrations:
    for s in stmts:
        db.execute(s)
    print(f"  ran migration {a} -> {b} ({len(stmts)} statement(s))")

def affinity(t):
    t = (t or "").upper()
    if "INT" in t: return "INTEGER"
    if any(x in t for x in ("CHAR", "CLOB", "TEXT")): return "TEXT"
    if "BLOB" in t or not t: return "BLOB"
    if any(x in t for x in ("REAL", "FLOA", "DOUB")): return "REAL"
    return "NUMERIC"

def norm_default(v):
    if v is None: return None
    v = str(v).strip()
    while v.startswith("(") and v.endswith(")"): v = v[1:-1].strip()
    return v.strip("'")

problems = []
for ent in latest["entities"]:
    t = ent["tableName"]
    cols = {r[1]: r for r in db.execute(f"PRAGMA table_info(`{t}`)")}
    if not cols:
        problems.append(f"{t}: table missing"); continue
    pk = ent["primaryKey"]["columnNames"]
    for f in ent["fields"]:
        c = cols.get(f["columnName"])
        if not c:
            problems.append(f"{t}.{f['columnName']}: column missing"); continue
        _, name, typ, notnull, dflt, pkpos = c
        if affinity(typ) != f["affinity"]:
            problems.append(f"{t}.{name}: type {typ} != {f['affinity']}")
        if bool(notnull) != f.get("notNull", False):
            problems.append(f"{t}.{name}: NOT NULL {bool(notnull)} != {f.get('notNull', False)}")
        exp_pk = pk.index(name) + 1 if name in pk else 0
        if pkpos != exp_pk:
            problems.append(f"{t}.{name}: primary key position {pkpos} != {exp_pk}")
        if "defaultValue" in f and norm_default(dflt) != norm_default(f["defaultValue"]):
            problems.append(f"{t}.{name}: default {dflt!r} != {f['defaultValue']!r}")
    extra = set(cols) - {f["columnName"] for f in ent["fields"]}
    if extra:
        problems.append(f"{t}: unexpected columns {sorted(extra)}")
    fks = {(r[2], r[3], r[4], r[6]) for r in db.execute(f"PRAGMA foreign_key_list(`{t}`)")}
    for fk in ent.get("foreignKeys", []):
        for col, ref in zip(fk["columns"], fk["referencedColumns"]):
            if (fk["table"], col, ref, fk["onDelete"]) not in fks:
                problems.append(f"{t}: foreign key {col} -> {fk['table']}.{ref} ({fk['onDelete']}) missing")
    idx = {r[1] for r in db.execute(f"PRAGMA index_list(`{t}`)")}
    for i in ent.get("indices", []):
        if i["name"] not in idx:
            problems.append(f"{t}: index {i['name']} missing")

after = {t: db.execute(f"SELECT * FROM {t} ORDER BY id").fetchall() for t in before}
for t in before:
    for old, new in zip(before[t], after[t]):
        if tuple(new[: len(old)]) != tuple(old):
            problems.append(f"{t}: row changed {old} -> {new}")
    if len(before[t]) != len(after[t]):
        problems.append(f"{t}: row count {len(before[t])} -> {len(after[t])}")
new_cols = [r[1] for r in db.execute("PRAGMA table_info(`debts`)")]
cash = db.execute("SELECT cashMoved FROM debts").fetchall()
if any(v[0] != 0 for v in cash):
    problems.append("debts.cashMoved should default to 0 for old rows")

if problems:
    print("FAILED:")
    for p in problems: print("  -", p)
    sys.exit(1)
print(f"OK: a v1 database upgrades to v{latest['version']}, matches Room's schema exactly, and keeps every row.")
