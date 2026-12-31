#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
# Copyright (C) 2026 Jonathan Jackson - torusapps.com
"""
Turns Ofcom's telephone number files into the small list inside the app.

  1. Open https://www.ofcom.org.uk/phones-and-broadband/phone-numbers/numbering-data/ in a web browser and download
     "all telephone number CSV files in ZIP format" (codelist.zip). Note the date the files were published.
  2. python3 tools/ofcom/build.py codelist.zip 2026-12-23
  3. Build the app as usual. The tests check the new list.

The file holds two lists. The first is every part of the UK's numbers that could belong to someone: blocks marked
Allocated, Reserved (kept for a phone company) and Quarantined (handed back not long ago). The second is everything
Ofcom lists at all. A number in the second but not the first hasn't been given to anyone. A number in neither is left
for the app's other number rules to judge.

File: "OFC1", the date as days since 1970, then for each list how many stretches there are, and each stretch as the gap
since the last one ended and its length. All are whole numbers in 7-bit groups, lowest first. A stretch counts the
first eight digits after +44. Contains Ofcom numbering data, copyright Ofcom.
"""
import csv, datetime, io, os, random, re, sys, zipfile

WIDTH = 8
FILES = ["s1.csv", "s3.csv", "s5.csv", "s7.csv", "s8.csv", "s9.csv"]
REAL = {"allocated", "allocated(closed range)", "reserved", "quarantined"}
EMPTY = {"free", "protected"}

def blocks(path):
    z = zipfile.ZipFile(path); names = {n.replace("\\", "/").split("/")[-1].lower(): n for n in z.namelist()}
    for f in FILES:
        if f not in names: sys.exit(f"{f} is missing from {path}")
        rows = csv.reader(io.StringIO(z.read(names[f]).decode("utf-8-sig"))); head = next(rows)
        block, status = head.index("NMS Number Block: Number Block"), head.index("Block Status")
        for r in rows:
            if not any(r): continue
            b, s = r[block].replace(" ", ""), r[status].strip().lower()
            if not re.fullmatch(r"[0-9]{3,8}", b): sys.exit(f"{f}: can't read the block {r[block]!r}")
            if s not in REAL and s not in EMPTY: sys.exit(f"{f}: Ofcom has a new status, {r[status]!r}. Decide what it means before going on.")
            yield b, s in REAL

def varint(n):
    out = bytearray()
    while True:
        out.append((n & 127) | (128 if n > 127 else 0)); n >>= 7
        if not n: return bytes(out)

def main():
    path, date = sys.argv[1], datetime.date.fromisoformat(sys.argv[2]); real, listed = [], []; every = list(blocks(path))
    for b, r in every:
        size = 10 ** (WIDTH - len(b)); a = int(b) * size; listed.append((a, a + size))
        if r: real.append((a, a + size))
    def merge(x):
        out = []
        for a, b in sorted(x):
            if out and a <= out[-1][1]: out[-1][1] = max(out[-1][1], b)
            else: out.append([a, b])
        return out
    def pack(x):
        body, at = bytearray(varint(len(x))), 0
        for a, b in x: body += varint(a - at) + varint(b - a); at = b
        return bytes(body)
    keep, known = merge(real), merge(listed)
    data = b"OFC1" + varint((date - datetime.date(1970, 1, 1)).days) + pack(keep) + pack(known)
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/res/raw/ofcom.bin")
    os.makedirs(os.path.dirname(out), exist_ok=True); open(out, "wb").write(data)
    # A sample straight from Ofcom's files, so the tests can prove the packed list gives the same answers.
    pick = random.Random(date.toordinal()); sample = pick.sample([x for x in every if x[1]], 300) + pick.sample([x for x in every if not x[1]], 300)
    test = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/test/resources/ofcom_sample.csv"); os.makedirs(os.path.dirname(test), exist_ok=True)
    open(test, "w").write("".join(f"+44{b}{pick.randrange(10 ** (10 - len(b))):0{10 - len(b)}d},{int(r)}\n" for b, r in sample))
    print(f"{len(listed):,} blocks read, {len(real):,} could belong to someone, {len(keep):,} and {len(known):,} stretches, {len(data):,} bytes, dated {date}")

main()
