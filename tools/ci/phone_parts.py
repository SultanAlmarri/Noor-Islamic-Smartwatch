#!/usr/bin/env python3
"""
(26 December 2026) The phone's tests run in parts on several machines at once (.github/workflows/android.yml).

  python3 tools/ci/phone_parts.py check <folder>     every test class of the phone ran, and in one part only
  python3 tools/ci/phone_parts.py seconds <folder>   writes the seconds of each class into app/test-seconds.txt, by which
                                                     app/build.gradle.kts shares the classes out evenly

<folder>: a finished run's reports, one folder for each part (the artifacts phone-0, phone-1 ... of a run:
`gh run download <run> -p 'phone-*' -D <folder>`).

`check` compares what ran (the reports) with what there is (the sources), both ways: a class that no part took, a class
that two parts took, and a class that ran but that this script does not find in the sources all end it with 1.
The drawings of old ideas (app/test-drawings.txt) run only with -Pdrawings: `check` counts them, and ends with 1 if one of
them asserts something, for then it would have to run always.
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SOURCES = ("app/src/test/java", "shared/src/testSteady/java")
WORKFLOW = ".github/workflows/android.yml"
SECONDS = "app/test-seconds.txt"
DRAWINGS = "app/test-drawings.txt"
CLASS = re.compile(r"^(?:@.*\)\s+)?((?:(?:private|internal|public|open|abstract|sealed|final|data)\s+)*)(?:class|object)\s+(\w+)", re.M)
TEST = re.compile(r"@(?:org\.junit\.)?Test\b")
ASSERTS = re.compile(r"\b(?:assert\w*|fail|check\w*|require\w*|error|verify\w*|expect\w*)\s*[({]|\bthrow\b")


def parent(header):
    """The class that a class extends: what follows the first colon outside all brackets."""
    depth = 0
    for i, c in enumerate(header):
        if c in "(<[":
            depth += 1
        elif c in ")>]":
            depth -= 1
        elif c == "{" and depth == 0:
            return None
        elif c == ":" and depth == 0:
            m = re.match(r"\s*([\w.]+)", header[i + 1:])
            return m.group(1).split(".")[-1] if m else None
        elif c == "\n" and depth == 0 and not re.match(r"\s*[:({]", header[i:]):
            return None
    return None


def in_the_sources(root=ROOT):
    """The full names of all classes that hold tests, their own or those of a class they extend, and whether their files assert."""
    own, extends, abstract, full, asserts = {}, {}, set(), {}, {}
    for top in SOURCES:
        for folder, _, files in os.walk(os.path.join(root, top)):
            for f in files:
                if not f.endswith((".kt", ".java")):
                    continue
                with open(os.path.join(folder, f), encoding="utf-8") as h:
                    text = h.read().replace("\r\n", "\n")
                # (What stands in a comment is no test and no class.)
                text = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group().count("\n"), text, flags=re.S)
                code = re.sub(r"//[^\n]*", "", re.sub(r'"(?:\\.|[^"\\\n])*"', '""', text))
                package = re.search(r"^package\s+([\w.]+)", text, re.M)
                found = list(CLASS.finditer(text))
                for m, after in zip(found, found[1:] + [None]):
                    name = m.group(2)
                    key = (package.group(1) + "." if package else "") + name
                    full.setdefault(name, []).append(key)
                    body = text[m.end():after.start() if after else len(text)]
                    own[key] = bool(TEST.search(body))
                    asserts[key] = bool(ASSERTS.search(code))
                    extends[key] = parent(body)
                    if "abstract" in m.group(1) or "sealed" in m.group(1):
                        abstract.add(key)

    def tests(key, seen=()):
        if own.get(key):
            return True
        up = extends.get(key)
        return any(tests(k, seen + (key,)) for k in full.get(up, ()) if k not in seen)

    def assertion(key, seen=()):
        return asserts.get(key) or any(assertion(k, seen + (key,)) for k in full.get(extends.get(key), ()) if k not in seen)

    return {k: bool(assertion(k)) for k in own if k not in abstract and tests(k)}


def ran(folder):
    """What the reports say: for each class the parts it ran in, how many tests it has and its seconds."""
    classes = {}
    if not os.path.isdir(folder):
        return classes
    for part in sorted(os.listdir(folder)):
        for where, _, files in os.walk(os.path.join(folder, part)):
            for f in files:
                if f.startswith("TEST-") and f.endswith(".xml"):
                    suite = ET.parse(os.path.join(where, f)).getroot()
                    c = classes.setdefault(suite.get("name"), dict(parts=[], tests=0, seconds=0.0))
                    c["parts"].append(part)
                    c["tests"] += int(suite.get("tests"))
                    c["seconds"] += float(suite.get("time"))
    return classes


def some_only(root=ROOT):
    """Whether this commit's own workflow asks for some of the phone's tests by name (a helper's quick run)."""
    with open(os.path.join(root, WORKFLOW), encoding="utf-8") as h:
        phone = re.search(r"^  phone:\n.*?(?=^  \w+:\n)", h.read().replace("\r\n", "\n"), re.M | re.S)
    commands = [line for line in phone.group().split("\n") if not line.lstrip().startswith("#")]
    return any("--tests" in line for line in commands)


def lines(name, root=ROOT):
    with open(os.path.join(root, name), encoding="utf-8") as h:
        return [line.split() for line in h if line.strip() and not line.startswith("#")]


def measured(root=ROOT):
    """The seconds of each class in the list."""
    return dict(lines(SECONDS, root))


def drawings(root=ROOT):
    """The drawings of old ideas, which run only with -Pdrawings."""
    return {c for c, in lines(DRAWINGS, root)}


def seconds(folder):
    done = {c: r for c, r in ran(folder).items() if c not in drawings()}
    if in_the_sources().keys() - done.keys() - drawings():
        print("Not every test class ran here (see `check`): the list stays as it is.")
        return 1
    with open(os.path.join(ROOT, SECONDS), "w", encoding="utf-8", newline="\n") as h:
        h.write("# The seconds each of the phone's test classes took in a finished run on GitHub: by them app/build.gradle.kts shares the\n"
                "# classes out evenly. Written by tools/ci/phone_parts.py seconds; a class that is not here goes by its name.\n")
        h.writelines(f"{c} {max(1, round(r['seconds']))}\n" for c, r in sorted(done.items()))
    print(f"{len(done)} classes written to {SECONDS}")
    return 0


def check(folder):
    if some_only():
        print("This run asks for some of the phone's tests only: nothing to check.")
        return 0
    there, done, old = in_the_sources(), ran(folder), drawings()
    left = old - done.keys()
    if left != old:
        left = set()   # (With -Pdrawings all of them run, as any other.)
    wrong = []
    for c in sorted(old):
        if c not in there:
            wrong.append(f"{c} stands in {DRAWINGS}, but not in the sources")
        elif there[c]:
            wrong.append(f"{c} stands in {DRAWINGS}, but it asserts something: it has to run always")
    for c in sorted(there.keys() - done.keys() - left):
        wrong.append(f"no part ran {c}")
    for c, r in sorted(done.items()):
        if len(r["parts"]) > 1:
            wrong.append(f"{c} ran {len(r['parts'])} times: {', '.join(r['parts'])}")
        if c not in there:
            wrong.append(f"{c} ran in {r['parts'][0]}, but this check does not find it in the sources")
    parts = sorted({p for r in done.values() for p in r["parts"]})
    print(f"{len(there)} test classes in the sources; {len(done)} ran, with {sum(r['tests'] for r in done.values())} tests, in {len(parts)} parts")
    for p in parts:
        its = [r["seconds"] for r in done.values() if p in r["parts"]]
        print(f"  {p}: {len(its)} classes, {sum(its):.0f} s")
    if left:
        print(f"{len(left)} drawings of old ideas left out (-Pdrawings runs them)")
    asserting = [c for c in done if there.get(c)]
    print(f"{sum(done[c]['tests'] for c in asserting)} of the tests that ran assert something, in {len(asserting)} classes")
    new = there.keys() - measured().keys() - old
    if new:
        print(f"{len(new)} of them are not in {SECONDS} yet and go by their name (together {sum(done[c]['seconds'] for c in new if c in done):.0f} s)")
    if wrong:
        print(f"\n{len(wrong)} wrong:")
        print("\n".join("  " + w for w in wrong))
        return 1
    print("Each ran, and in one part only." if not left else "Each of the others ran, and in one part only.")
    return 0


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] in ("check", "seconds"):
        sys.exit(check(sys.argv[2]) if sys.argv[1] == "check" else seconds(sys.argv[2]))
    sys.exit(__doc__)
