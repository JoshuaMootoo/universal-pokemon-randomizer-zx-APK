#!/usr/bin/env python3
"""Makes test inputs out of a 3DS game (.cci) you already have, for the container and game update tests (Phase 7).

  python tools/golden/make-3ds-variants.py "testroms/<game>.cci" testroms/golden-work/variants [randomized.cxi]

Writes: game.cxi and game.app (the bare game), game.cia (in a synthetic CIA wrapper), encrypted.cxi (the game's header
followed by noise, flagged as encrypted: must be refused). With a randomized .cxi of the same game, also update.cia: that
game under the update's title ID, standing in for a real game update. It is NOT a real update, it only exercises the code.
Outputs contain game data: keep them in testroms/ (gitignored). Nothing is decrypted or downloaded.
Part of "UPR ZX for Android (unofficial)", GPLv3.
"""
import os
import struct
import sys

CHUNK = 1 << 24


def copy(src, offset, size, out, patch=None):
    """Copies a range; patch(first chunk as bytearray) may change the NCCH header."""
    src.seek(offset)
    first = True
    while size > 0:
        data = src.read(min(CHUNK, size))
        if not data:
            break
        size -= len(data)
        if first and patch:
            data = bytearray(data)
            patch(data)
        first = False
        out.write(data)


def cia_head(title_version, content_size):
    cert, ticket, tmd = 0, 0x350, 0xB34
    align = lambda n: (n + 63) // 64 * 64
    tmd_at = align(align(0x2020) + cert) + align(ticket)
    content_at = align(tmd_at + tmd)
    head = bytearray(content_at)
    struct.pack_into("<IHHIIIIQ", head, 0, 0x2020, 0, 0, cert, ticket, tmd, 0, content_size)
    struct.pack_into(">I", head, tmd_at, 0x010004)
    struct.pack_into(">H", head, tmd_at + 4 + 0x100 + 0x3C + 0x9C, title_version)
    return head


def update_id(data):
    for at in (0x108, 0x118):  # partition ID and program ID, little endian: 0004000E... instead of 00040000...
        data[at + 4] = 0x0E


def main():
    src_path, out_dir = sys.argv[1], sys.argv[2]
    os.makedirs(out_dir, exist_ok=True)
    path = lambda n: os.path.join(out_dir, n)
    with open(src_path, "rb") as src:
        head = src.read(0x200)
        assert head[0x100:0x104] == b"NCSD", "not a .cci/.3ds"
        offset, size = (n * 0x200 for n in struct.unpack_from("<II", head, 0x120))
        for name in ("game.cxi", "game.app", "game.cia"):
            with open(path(name), "wb") as out:
                if name.endswith(".cia"):
                    out.write(cia_head(0, size))
                copy(src, offset, size, out)
        src.seek(offset)
        header = bytearray(src.read(0xA00))
        header[0x188 + 7] &= ~0x04
        with open(path("encrypted.cxi"), "wb") as out:
            out.write(header + os.urandom(64 << 20))
    if len(sys.argv) > 3:
        size = os.path.getsize(sys.argv[3])
        with open(sys.argv[3], "rb") as src, open(path("update.cia"), "wb") as out:
            out.write(cia_head(5232, size))
            copy(src, 0, size, out, update_id)
    for n in sorted(os.listdir(out_dir)):
        print(n, os.path.getsize(path(n)))


main()
