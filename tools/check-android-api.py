#!/usr/bin/env python3
"""
Checks that every Java standard-library method and field used by a JAR exists in an Android API level's
android.jar (BUILD_SPEC 7.2: Java APIs missing from Android are not caught by a JVM compile).
Part of "UPR ZX for Android (unofficial)", GPLv3.

Usage: tools/check-android-api.py <code.jar> <android.jar for the min API, e.g. platforms/android-26/android.jar>
Exit 0 when nothing is missing, 1 otherwise. Needs a JDK (javap) on PATH.
Limitations: checks direct references only (not reflection); lambdas and string concatenation use
invokedynamic, which Android's D8 desugars, so java/lang/invoke bootstrap references are ignored.
"""
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

REF = re.compile(r"// (Method|InterfaceMethod|Field) ([\w/$]+)\.(\"?[\w<>$]+\"?):(\S+)")
IGNORED_OWNERS = ("java/lang/invoke/",)


def javap(args):
    return subprocess.run(["javap"] + args, capture_output=True, text=True).stdout


def used_refs(jar):
    with tempfile.TemporaryDirectory() as tmp:
        with zipfile.ZipFile(jar) as z:
            classes = [n for n in z.namelist() if n.endswith(".class")]
            z.extractall(tmp, classes)
        own = {c[:-6] for c in classes}
        refs = set()
        paths = [str(Path(tmp, c)) for c in classes]
        for i in range(0, len(paths), 200):
            for m in REF.finditer(javap(["-c", "-p"] + paths[i:i + 200])):
                owner = m.group(2)
                if owner.startswith(("java/", "javax/")) and owner not in own \
                        and not owner.startswith(IGNORED_OWNERS):
                    refs.add((owner, m.group(3).strip('"'), m.group(4), m.group(1)))
        return refs


class AndroidApi:
    def __init__(self, android_jar):
        # javap resolves java.* names from the running JDK even with -classpath, so read the class files
        # extracted from android.jar by path instead.
        self.tmp = tempfile.TemporaryDirectory()
        with zipfile.ZipFile(android_jar) as z:
            z.extractall(self.tmp.name, [n for n in z.namelist() if n.startswith(("java/", "javax/")) and n.endswith(".class")])
        self.cache = {}

    def members(self, owner):
        """(set of (name, descriptor), supertypes) for a class, or None if the class does not exist."""
        if owner in self.cache:
            return self.cache[owner]
        path = Path(self.tmp.name, owner + ".class")
        if not path.is_file():
            self.cache[owner] = None
            return None
        out = javap(["-s", "-protected", str(path)])
        if not out.strip() or "error:" in out:
            self.cache[owner] = None
            return None
        lines = out.splitlines()
        header = next((l for l in lines if re.search(r"\b(class|interface)\b", l) and l.rstrip().endswith("{")), "")
        supers = []
        for kw in ("extends", "implements"):
            m = re.search(kw + r" ([\w.$<>, ?]+?)(?: implements| \{|$)", header)
            if m:
                for t in re.sub(r"<[^<>]*>", "", re.sub(r"<[^<>]*>", "", m.group(1))).split(","):
                    t = t.strip()
                    if t:
                        supers.append(t.replace(".", "/"))
        if "interface" not in header and owner != "java/lang/Object" and not any("extends" in header for _ in [0]):
            supers.append("java/lang/Object")
        simple = owner.split("/")[-1].split("$")[-1]
        found = set()
        last = None
        for l in lines:
            s = l.strip()
            if s.startswith("descriptor:") and last is not None:
                found.add((last, s.split(":", 1)[1].strip()))
                last = None
                continue
            if s.endswith(";") and not s.startswith("descriptor"):
                decl = s[:-1]
                if "(" in decl:
                    name = decl[:decl.index("(")].split()[-1]
                    name = "<init>" if name.split(".")[-1].split("$")[-1] == simple else name
                else:
                    name = decl.split()[-1]
                last = name
        self.cache[owner] = (found, supers)
        return self.cache[owner]

    def has(self, owner, name, desc, seen=None):
        seen = seen or set()
        if owner in seen:
            return False
        seen.add(owner)
        info = self.members(owner)
        if info is None:
            return False
        found, supers = info
        if (name, desc) in found:
            return True
        # Calls on interface/abstract types may resolve to Object methods or superinterfaces.
        return any(self.has(s, name, desc, seen) for s in supers + ["java/lang/Object"])


def main():
    jar, android_jar = sys.argv[1], sys.argv[2]
    refs = used_refs(jar)
    api = AndroidApi(android_jar)
    missing = sorted(r for r in refs if not (r[1] == "<clinit>" or api.has(r[0], r[1], r[2])))
    owners = {r[0] for r in refs}
    print(f"{len(refs)} distinct standard-library members used from {len(owners)} classes; checked against {android_jar}")
    for owner, name, desc, kind in missing:
        print(f"MISSING: {kind} {owner}.{name}{'' if kind == 'Field' else ''}:{desc}")
    print("RESULT:", "OK, nothing missing" if not missing else f"{len(missing)} missing")
    return 0 if not missing else 1


if __name__ == "__main__":
    sys.exit(main())
