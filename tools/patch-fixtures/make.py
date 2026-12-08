#!/usr/bin/env python3
"""Makes the patch test files in core/src/test/resources/uprzx/patch/ (no ROMs: made-up data).

Needs: xdelta3 (apt install xdelta3), and pip packages python-bps (bps-diff; on Python 3.8+ replace
"from time import clock" with "from time import perf_counter as clock" in bps/util.py) and ips_util.
UPS has no maintained encoder on PyPI, so a small one is written here.
Run: python3 tools/patch-fixtures/make.py  (from the repository root)
"""
import os, random, subprocess, zlib
from ips_util import Patch

OUT = "core/src/test/resources/uprzx/patch"
os.makedirs(OUT, exist_ok=True)
rng = random.Random(20261208)

src = bytearray(rng.getrandbits(8) for _ in range(48 * 1024))
# A few text-like repeats, so the diff tools find copies.
for i in range(0, 4096, 64): src[8192 + i: 8192 + i + 16] = b"POKEMON-TESTDATA"

tgt = bytearray(src)
for at in (100, 5000, 20000, 40000): tgt[at: at + 37] = bytes(rng.getrandbits(8) for _ in range(37))
tgt[30000:30400] = bytes(400)                                  # a run (IPS RLE, VCDIFF RUN)
tgt[12000:12000] = bytes(rng.getrandbits(8) for _ in range(1000))  # inserted bytes shift the rest
tgt[44000:44300] = tgt[1000:1300]                              # copied from elsewhere
tgt += bytes(rng.getrandbits(8) for _ in range(3000)) + bytes(600) # longer than the source
short = bytearray(src[:40000]); short[10:20] = b"0123456789"   # shorter than the source (IPS truncation)


def write(name, data):
    with open(os.path.join(OUT, name), "wb") as f: f.write(data)


def beat_number(n):
    out = bytearray()
    while True:
        x = n & 0x7F
        n >>= 7
        if n == 0:
            out.append(0x80 | x)
            return out
        out.append(x)
        n -= 1


def ups(a, b):
    p = bytearray(b"UPS1") + beat_number(len(a)) + beat_number(len(b))
    n, i, last = max(len(a), len(b)), 0, 0
    at = lambda d, k: d[k] if k < len(d) else 0
    while i < n:
        if at(a, i) == at(b, i):
            i += 1
            continue
        p += beat_number(i - last)
        while i < n and at(a, i) != at(b, i):
            p.append(at(a, i) ^ at(b, i))
            i += 1
        p.append(0)
        i += 1
        last = i
    p += zlib.crc32(a).to_bytes(4, "little") + zlib.crc32(b).to_bytes(4, "little")
    p += zlib.crc32(p).to_bytes(4, "little")
    return p


write("source.dat", src)
write("target.dat", tgt)
write("short.dat", short)
write("target.ips", Patch.create(bytes(src), bytes(tgt)).encode())
p = Patch.create(bytes(src), bytes(short)); p.set_truncate_length(len(short)); write("short.ips", p.encode())
write("target.ups", ups(src, tgt))
write("short.ups", ups(src, short))
bps = lambda t: subprocess.run(["bps-diff", f"{OUT}/source.dat", f"{OUT}/{t}"], check=True, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL).stdout
write("target.bps", bps("target.dat"))
write("short.bps", bps("short.dat"))
x = lambda opts, name, t="target.dat": subprocess.run(["xdelta3", "-f", "-e", *opts, "-s", f"{OUT}/source.dat", f"{OUT}/{t}", f"{OUT}/{name}"], check=True)
x([], "target-default.xdelta")                                 # xdelta3 default: LZMA secondary compression
x(["-W", "16384"], "target-default-smallwindows.xdelta")       # one LZMA stream continued across windows
x(["-S", "none"], "target.xdelta")
x(["-S", "none", "-9", "-W", "16384"], "target-smallwindows.xdelta")   # many windows, VCD_TARGET copies
x(["-S", "none", "-n", "-A"], "target-nochecksum.xdelta")
x(["-S", "djw"], "target-djw.xdelta")
x(["-S", "none"], "short.xdelta", "short.dat")
