#!/usr/bin/env python3
"""Pre-release check for IPVIO Stream (read only, changes nothing).

Run it on the branch you want to release (normally `dev`, after the release commit).
It compares against the last release (default: origin/main) and checks:

  1. Versions: versionCode raised, versionName new, CHANGELOG section, feature register version.
  2. Translations: every text added since the last release is in every UI language (no English or German copies).
  3. Signing: the certificate digest recorded for the published APK, the maintainer key, and an APK if one is built.
  4. Documentation: release notes file, task IDs in CHANGELOG, feature register, register entries touched.
  5. Release notes: menu paths such as "Settings > Playlists" exist with these English labels in the dictionaries.
  6. Tests and tools: test files for changed logic, behaviour check, protected identifiers, English check.

Exit code 0 = no ERROR. Exit code 1 = at least one ERROR. WARN and INFO do not block, but read them.

Usage:
  .claude/scripts/pre-release-check.py                     # base origin/main, version from app/build.gradle.kts
  .claude/scripts/pre-release-check.py --base v1.5.3       # compare with another ref
  .claude/scripts/pre-release-check.py --apk path/to.apk   # also check the signing certificate of a built APK
"""
import argparse
import datetime
import glob
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip())
SRC = ROOT / "app/src/main/java/com/ipvio/stream"
ANDROID_DEBUG_DIGEST = "e447a64b67fa17ad8caf0372e93e8b52fc9809b9e4c17c75e8477538ebe8b560"  # Android default debug key

findings = []  # (section, level, text)


def add(section, level, text):
    findings.append((section, level, text))


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True)


def read(path):
    p = ROOT / path
    return p.read_text(encoding="utf-8") if p.exists() else ""


# ---------- dictionary model (mirrors I18nCore.kt and Lang.kt) ----------

def parts(line):
    return [c.strip().replace("\\n", "\n") for c in line.split("¦")]


def data_lines(text):
    for line in text.splitlines():
        if not line.strip() or line.startswith("#") or "¦" not in line:
            continue
        yield line


def load_model():
    core = read("app/src/main/java/com/ipvio/stream/I18nCore.kt")
    m = re.search(r'val CODES = listOf\(([^)]*)\)', core)
    codes = [c.strip().strip('"') for c in m.group(1).split(",")] if m else []

    dict_text = {}
    dict_file_of_block = {}
    for f in glob.glob(str(SRC / "Dict*.kt")):
        src = Path(f).read_text(encoding="utf-8")
        for name, body in re.findall(r'val\s+(\w+)\s*=\s*"""(.*?)"""', src, re.S):
            dict_text[name] = body
            dict_file_of_block[name] = Path(f).name

    lang = read("app/src/main/java/com/ipvio/stream/Lang.kt")
    events = []
    for mm in re.finditer(r'I18nCore\.load\(([^)]*)\)', lang):
        events.append((mm.start(), "main", [x.strip() for x in mm.group(1).split(",") if x.strip()]))
    for mm in re.finditer(r'I18nCore\.loadColumn\(I18nCore\.CODES\.indexOf\("(\w+)"\),([^)]*)\)', lang):
        events.append((mm.start(), "col:" + mm.group(1), [x.strip() for x in mm.group(2).split(",") if x.strip()]))
    for mm in re.finditer(r'"(\w\w)" to (\w+)', lang):
        events.append((mm.start(), "col:" + mm.group(1), [mm.group(2)]))
    events.sort()

    main_blocks, col_blocks, registered = [], {}, set()
    for _, kind, names in events:
        for n in names:
            registered.add(n)
        if kind == "main":
            main_blocks += names
        else:
            col_blocks.setdefault(kind[4:], []).extend(names)
    return codes, dict_text, dict_file_of_block, main_blocks, col_blocks, registered


def resolve(codes, dict_text, main_blocks, col_blocks):
    """Returns {german_key: [value per code]} exactly as I18nCore.fill and applyColumns would."""
    n = len(codes)
    by_de = {}
    for name in main_blocks:
        for line in data_lines(dict_text.get(name, "")):
            p = parts(line)
            de = p[0]
            en = p[1] if len(p) > 1 and p[1] else de
            row = by_de.setdefault(de, [None] * n)
            row[0] = de
            for li in range(1, n):
                if li == 1:
                    v = en
                elif li in (4, 5):
                    v = (p[li] if len(p) > li else "") or (p[3] if len(p) > 3 else "") or en
                else:
                    v = (p[li] if len(p) > li else "") or en
                row[li] = v
    for code, names in col_blocks.items():
        li = codes.index(code) if code in codes else -1
        if li <= 0:
            continue
        for name in names:
            for line in data_lines(dict_text.get(name, "")):
                p = parts(line)
                if len(p) >= 2 and p[1] and p[0] in by_de:
                    by_de[p[0]][li] = p[1]
    return by_de


def has_letters(s):
    return re.search(r"[^\W\d_]", s) is not None


# ---------- checks ----------

def check_versions(base):
    S = "1 Versions"
    gradle = read("app/build.gradle.kts")
    vn = re.search(r'versionName = "([^"]+)"', gradle)
    vc = re.search(r'versionCode = (\d+)', gradle)
    if not vn or not vc:
        add(S, "ERROR", "versionName or versionCode not found in app/build.gradle.kts")
        return None, None
    vn, vc = vn.group(1), int(vc.group(1))
    add(S, "INFO", f"releasing versionName {vn}, versionCode {vc}")

    base_g = git("show", f"{BASE}:app/build.gradle.kts").stdout
    bvc = re.search(r'versionCode = (\d+)', base_g)
    bvn = re.search(r'versionName = "([^"]+)"', base_g)
    if bvc and vc <= int(bvc.group(1)):
        add(S, "ERROR", f"versionCode {vc} is not higher than in {BASE} ({bvc.group(1)}); raise it (docs/RELEASE.md)")
    elif bvc:
        add(S, "PASS", f"versionCode raised from {bvc.group(1)} to {vc}")
    if bvn and vn == bvn.group(1):
        add(S, "ERROR", f"versionName is still {vn}, the same as in {BASE}")

    cl = read("CHANGELOG.md")
    if not re.search(rf"^## {re.escape(vn)} \(versionCode {vc}\)", cl, re.M):
        add(S, "ERROR", f"CHANGELOG.md has no heading '## {vn} (versionCode {vc})' (CLAUDE.md section 18, step 1)")
    unrel = re.search(r"^## Unreleased\n(.*?)(?=^## )", cl, re.M | re.S)
    feat = read("docs/FEATURES.md")
    fv = re.search(r"Feature register for version (\d+(?:\.\d+)+)", feat)
    if not fv or fv.group(1) != vn:
        add(S, "WARN", f"docs/FEATURES.md names version {fv.group(1) if fv else '?'}, release is {vn}")
    else:
        add(S, "PASS", "docs/FEATURES.md names the release version")
    return vn, vc


def check_translations(codes, dict_text, dict_file_of_block, main_blocks, col_blocks, registered, by_de):
    S = "2 Translations"
    if not codes:
        add(S, "ERROR", "could not read CODES from I18nCore.kt")
        return
    en_i = codes.index("en")
    de_i = codes.index("de")
    changed = git("diff", "-U0", BASE, "--", "app/src/main/java/com/ipvio/stream/Dict*.kt").stdout
    new_rows = []  # (key, file)
    current = None
    for raw in changed.splitlines():
        if raw.startswith("+++ b/"):
            current = Path(raw[6:]).name
        elif raw.startswith("+") and not raw.startswith("+++"):
            line = raw[1:]
            # Kotlin comments and declarations are not rows (they sit outside the """ blocks)
            if line.lstrip().startswith(("//", "/*", "*", "package", "import", "val ")):
                continue
            if line.strip() and not line.startswith("#") and "¦" in line:
                new_rows.append((parts(line)[0], current))
    if not new_rows:
        add(S, "PASS", f"no new or changed dictionary rows since {BASE}")
        return
    files = sorted({f for _, f in new_rows})
    add(S, "INFO", f"{len(new_rows)} new or changed rows in {len(files)} dictionary files since {BASE}")

    # Dictionary files that hold new rows but are not registered in Lang.kt (their texts would never be shown)
    for f in files:
        blocks = [b for b, fn in dict_file_of_block.items() if fn == f]
        if blocks and not any(b in registered for b in blocks):
            add(S, "ERROR", f"{f} has new rows but is not registered in Lang.kt, its texts are never shown")

    seen = set()
    problems = {}
    for key, f in new_rows:
        if key in seen or not has_letters(key):
            continue
        seen.add(key)
        row = by_de.get(key)
        if row is None:
            add(S, "ERROR", f"'{key}' ({f}) is not in a main dictionary block; it is never translated or shown")
            continue
        en = row[en_i]
        bad = []
        for li in range(codes.index("tr"), len(codes)):
            v = row[li]
            if v == key:
                bad.append((codes[li], "German"))
            elif v == en:
                bad.append((codes[li], "English"))
        if bad:
            problems[key] = bad

    for key, bad in problems.items():
        german = [c for c, k in bad if k == "German"]
        english = [c for c, k in bad if k == "English"]
        if german:
            add(S, "ERROR", f"'{key}': German text in {', '.join(german)}")
        if english:
            short = len(by_de[key][en_i].split()) <= 2
            level = "WARN" if short else "ERROR"
            add(S, level, f"'{key}': English text in {', '.join(english)}"
                + (" (short term, may be the same word in that language, check it)" if short else ""))
    if not problems:
        add(S, "PASS", f"all {len(seen)} new texts have a translation in every language")
    else:
        add(S, "INFO", f"{len(problems)} of {len(seen)} new texts still have English or German copies")
    add(S, "INFO", "not checked here: texts written in the code without a dictionary row (run /english-check) and "
                   "the quality of the translations (native speaker review)")


def check_signing(rel_docs):
    S = "3 Signing"
    published = re.search(r"Digest of the currently published release[^`]*`([0-9a-f]{64})`", rel_docs)
    maint = re.search(r"Maintainer release key digest[^`\n]*`([0-9a-f]{64})`", rel_docs)
    ry = read(".github/workflows/release.yml")
    expected = re.search(r"EXPECTED=([0-9a-f]{64})", ry)

    pub = published.group(1) if published else None
    if pub is None:
        add(S, "ERROR", "docs/RELEASE.md has no 'Digest of the currently published release' line")
    elif pub == ANDROID_DEBUG_DIGEST and maint and maint.group(1) == pub:
        add(S, "INFO", "the published digest is the Android DEBUG key, recorded as the project key by the maintainer "
                       "(docs/RELEASE.md, 1 Dec 2026). Installed apps keep updating only while the runner keeps producing it.")
    elif pub == ANDROID_DEBUG_DIGEST:
        add(S, "ERROR", "the published digest is the Android DEBUG key (known state of 1.5.1, docs/RELEASE.md). "
                        "The APK is not signed with the project key. Installed apps can update only while the runner keeps "
                        "producing this debug key. Decide with the maintainer before releasing.")
    if expected and pub and expected.group(1) != pub:
        add(S, "WARN", f"release.yml expects {expected.group(1)}, docs/RELEASE.md says {pub}; keep them equal")

    if not maint:
        add(S, "ERROR", "docs/RELEASE.md has no 'Maintainer release key digest' value. The maintainer must record the "
                        "SHA-256 of the project key once (keytool -list -v -keystore <keystore>, or apksigner of a "
                        "release APK built with it). This is a public fingerprint, not the key.")
        maint_d = None
    else:
        maint_d = maint.group(1)
        if pub and maint_d != pub:
            add(S, "ERROR", f"the maintainer key ({maint_d}) differs from the published digest ({pub}). A release with the "
                            "maintainer key cannot update the published app. A migration plan is needed (CLAUDE.md section 6).")
        else:
            add(S, "PASS", "maintainer key digest equals the published digest")

    apk = APK_ARG or (ROOT / "app/build/outputs/apk/release/app-release.apk")
    apk = Path(apk)
    if apk.exists():
        candidates = glob.glob(os.path.expandvars("$ANDROID_HOME/build-tools/*/apksigner")) + \
            glob.glob(os.path.expanduser("~/Android/Sdk/build-tools/*/apksigner"))
        signer = shutil.which("apksigner") or (sorted(candidates)[-1] if candidates else None)
        if not signer:
            add(S, "WARN", f"APK found at {apk} but apksigner is not installed; run "
                           "`apksigner verify --print-certs <apk>` on the maintainer machine")
        else:
            out = subprocess.run([signer, "verify", "--print-certs", str(apk)], capture_output=True, text=True).stdout
            m = re.search(r"certificate SHA-256 digest: ([0-9a-f]{64})", out)
            if not m:
                add(S, "ERROR", "apksigner could not read a certificate from the APK")
            else:
                d = m.group(1)
                if "Android Debug" in out or d == ANDROID_DEBUG_DIGEST:
                    add(S, "ERROR", "the APK is signed with the Android debug key, not with the project key")
                if maint_d and d != maint_d:
                    add(S, "ERROR", f"APK certificate {d} differs from the maintainer key {maint_d}")
                elif maint_d:
                    add(S, "PASS", "APK certificate equals the maintainer key")
                if pub and d != pub:
                    add(S, "WARN", f"APK certificate {d} differs from the published digest {pub}; installed apps will not update")
    else:
        add(S, "INFO", "no APK here; the signature of the new build must be checked on the maintainer machine "
                       f"(`apksigner verify --print-certs`), or pass --apk")

    tracked = git("ls-files").stdout.splitlines()
    secret_like = [f for f in tracked if re.search(r"(\.jks$|\.keystore$|keystore\.properties$|secrets\.properties$)", f)]
    if secret_like:
        add(S, "ERROR", f"key or secret files are tracked by git: {', '.join(secret_like)}")
    else:
        add(S, "PASS", "no keystore or secrets file is tracked by git")


def check_docs(vn, vc):
    S = "4 Documentation"
    if vn is None:
        return
    rn = ROOT / f"docs/release-notes/v{vn}.md"
    if not rn.exists():
        add(S, "ERROR", f"{rn.relative_to(ROOT)} is missing (release.yml falls back to the PR list without it)")
    else:
        out = subprocess.run([str(ROOT / ".claude/scripts/check-release-notes.sh"), vn], cwd=ROOT,
                             capture_output=True, text=True).stdout
        for line in out.splitlines():
            if line.startswith("ERROR:"):
                add(S, "ERROR", "release notes: " + line[6:].strip())
            elif line.startswith("WARN:"):
                add(S, "WARN", "release notes: " + line[5:].strip())
        if "ERROR:" not in out:
            add(S, "PASS", "release notes pass check-release-notes.sh (highlights, paths, user data statement)")

    log = git("log", f"{BASE}..HEAD", "--format=%s").stdout.splitlines()
    ids = sorted({i for s in log for i in re.findall(r"\bT-\d{3}\b", s)})
    cl = read("CHANGELOG.md")
    notes = rn.read_text(encoding="utf-8") if rn.exists() else ""
    if ids:
        missing = [i for i in ids if i not in cl]
        if missing:
            add(S, "WARN", f"task IDs in commits since {BASE} but not in CHANGELOG.md: {', '.join(missing)}")
        else:
            add(S, "PASS", f"all {len(ids)} task IDs of the commits appear in CHANGELOG.md")
        for i in ids:
            if not glob.glob(str(ROOT / f"docs/tasks/{i}*")):
                add(S, "WARN", f"no task file for {i} in docs/tasks/")
    add(S, "INFO", f"{len(log)} commits since {BASE}; read the CHANGELOG section for the users' view")

    changed = set(git("diff", "--name-only", BASE).stdout.splitlines())
    reg = read("docs/BEHAVIOUR-REGISTER.md")
    entries = re.split(r"(?m)^### ", reg)[1:]
    touched = []
    for e in entries:
        eid = e.split()[0]
        paths = set(re.findall(r"in `([^`]+)`", e))
        if any(p in changed for p in paths):
            touched.append(eid)
    if touched:
        add("5 Behaviour", "WARN", "register entries whose code changed: " + ", ".join(touched) +
            " (go through their device test steps before release, CLAUDE.md 7a)")
    else:
        add("5 Behaviour", "PASS", "no register entry touches a changed file")
    bc = subprocess.run([str(ROOT / ".claude/scripts/behaviour-check.sh")], cwd=ROOT, capture_output=True, text=True)
    if bc.returncode == 0:
        add("5 Behaviour", "PASS", "behaviour-check.sh: " + (bc.stdout.strip().splitlines() or ["ok"])[-1])
    else:
        add("5 Behaviour", "ERROR", "behaviour-check.sh failed: " + (bc.stdout + bc.stderr).strip()[-300:])


def check_labels(vn):
    """Menu paths in the users' release notes (e.g. "Settings > Playlists") must use the English labels of the app."""
    S = "5 Release notes paths"
    p = ROOT / f"docs/release-notes/v{vn}.md" if vn else None
    if not p or not p.exists():
        add(S, "INFO", "no release notes file, nothing to check")
        return
    text = p.read_text(encoding="utf-8")
    english = set()
    for f in glob.glob(str(SRC / "Dict*.kt")):
        for m in re.finditer(r'val\s+\w+\s*=\s*"""(.*?)"""', Path(f).read_text(encoding="utf-8"), re.S):
            for line in data_lines(m.group(1)):
                p2 = parts(line)
                if len(p2) > 1:
                    english.add(p2[1].lower())
    # A path is 2 to 4 segments joined by ">", each segment 1 to 4 words starting with a capital letter.
    seg = r"[A-Z][\w&'’-]*(?: [\w&'’-]+){0,3}"
    path_re = re.compile(rf"(?<![\w>])({seg}(?:\s*>\s*{seg}){{1,3}})(?=[.,;:!?)\"”\n]|$)", re.M)
    paths = set()
    warned = set()
    for m in path_re.finditer(text):
        segs = [s.strip() for s in m.group(1).split(">")]
        paths.add(" > ".join(segs))
        for s in segs:
            if s.lower() not in english and s not in warned:
                warned.add(s)
                add(S, "WARN", f"'{s}' is not an English label in the dictionaries; check the label on the device (path: {' > '.join(segs)})")
    if not paths:
        add(S, "INFO", "no menu paths found in the release notes")
    else:
        add(S, "INFO", f"{len(paths)} menu paths in the release notes; each must match what the TV shows: " + "; ".join(sorted(paths)))


def check_tests_and_tools(base):
    S = "6 Tests and tools"
    changed = git("diff", "--name-only", BASE).stdout.splitlines()
    main_changed = [f for f in changed if f.startswith("app/src/main/") and f.endswith(".kt")]
    test_changed = [f for f in changed if f.startswith("app/src/test/")]
    if main_changed and not test_changed:
        add(S, "WARN", f"{len(main_changed)} app source files changed without any test change (CLAUDE.md section 17)")
    for f in main_changed:
        stem = Path(f).stem
        if stem.endswith("Logic") and not glob.glob(str(ROOT / f"app/src/test/java/com/ipvio/stream/{stem}Test*.kt")):
            add(S, "WARN", f"logic file {Path(f).name} has no test file {stem}Test.kt")
    add(S, "INFO", "JVM unit tests (testDebugUnitTest) run in release.yml before publishing. Not run by this script.")
    add(S, "INFO", "Android Lint (lintDebug) is not blocking in release.yml. Last recorded baseline: "
                   + (sorted(glob.glob(str(ROOT / "docs/quality/baseline-*.md")))[-1].split("/")[-1]
                      if glob.glob(str(ROOT / "docs/quality/baseline-*.md")) else "none"))

    pr = subprocess.run([str(ROOT / ".claude/scripts/protected-check.sh")], cwd=ROOT, capture_output=True, text=True)
    add(S, "PASS" if pr.returncode == 0 else "ERROR",
        "protected-check.sh: " + ((pr.stdout.strip().splitlines() or ["ok"])[-1] if pr.returncode == 0
                                  else (pr.stdout + pr.stderr).strip()[-300:]))
    ec = subprocess.run([str(ROOT / ".claude/scripts/english-check.sh")], cwd=ROOT, capture_output=True, text=True)
    last = (ec.stdout.strip().splitlines() or ["?"])[-1]
    add(S, "PASS" if "No German word" in ec.stdout else "WARN", "english-check.sh: " + last)


def check_further(vn):
    """Extra checks from CLAUDE.md: secrets, approval-level changes (sections 5, 6, 12), leftovers and tool age."""
    S = "7 Further checks"
    diff = git("diff", "-U0", BASE).stdout
    added, cur = [], None
    for raw in diff.splitlines():
        if raw.startswith("+++ b/"):
            cur = raw[6:]
        elif raw.startswith("+") and not raw.startswith("+++"):
            added.append((cur, raw[1:]))

    secret_re = [
        (r"AIza[0-9A-Za-z_\-]{35}", "Google API key"),
        (r"\bsk-[A-Za-z0-9_\-]{20,}", "API secret key"),
        (r"\bghp_[A-Za-z0-9]{30,}", "GitHub token"),
        (r"-----BEGIN [A-Z ]*PRIVATE KEY-----", "private key"),
        (r'(?i)(password|client_?secret|api_?key|token)\s*[=:]\s*"[^"$]{12,}"', "secret-like value in quotes"),
    ]
    hits = []
    for f, line in added:
        for rx, label in secret_re:
            if re.search(rx, line):
                hits.append(f"{label} in {f}")
    if hits:
        add(S, "ERROR", "possible secret in added lines (CLAUDE.md section 10): " + "; ".join(sorted(set(hits))[:5]))
    else:
        add(S, "PASS", "no secret pattern in added lines")

    todo = [f for f, line in added if f and f.endswith(".kt") and re.search(r"\b(TODO|FIXME|XXX)\b", line)]
    if todo:
        add(S, "WARN", f"{len(todo)} new TODO/FIXME lines in app code ({', '.join(sorted(set(todo))[:5])}); decide if they block the release")
    dbg = [f for f, line in added if f and f.startswith("app/src/main/") and re.search(r"\b(println|Log\.d)\(", line)]
    if dbg:
        add(S, "INFO", f"{len(dbg)} new debug log lines in app code; check they log no addresses, keys or codes (CLAUDE.md section 10)")

    changed = git("diff", "--name-only", BASE).stdout.splitlines()
    rules = [
        ("app/build.gradle.kts", "WARN", "build file changed: check versions, signing and BuildConfig fields (sections 6 and 16)"),
        ("gradle/libs.versions.toml", "WARN", "dependency versions changed: needs maintainer approval (CLAUDE.md section 6)"),
        ("settings.gradle.kts", "WARN", "Gradle settings changed: needs maintainer approval (section 6)"),
        ("app/src/main/AndroidManifest.xml", "WARN", "manifest changed: components, permissions and exported flags are protected (section 5)"),
        ("app/src/main/java/com/ipvio/stream/Backup.kt", "WARN", "backup file changed: backup JSON keys are protected (section 5)"),
    ]
    for path, level, msg in rules:
        if path in changed:
            add(S, level, msg)
    ci = [f for f in changed if f.startswith(".github/workflows/")]
    if ci:
        add(S, "WARN", f"CI workflow changed ({', '.join(ci)}): needs maintainer approval (section 6 and 12)")

    gradle_now = read("app/build.gradle.kts")
    gradle_base = git("show", f"{BASE}:app/build.gradle.kts").stdout
    for key in ("minSdk", "targetSdk", "compileSdk"):
        a = re.search(rf"{key}\s*=\s*(\S+)", gradle_now)
        b = re.search(rf"{key}\s*=\s*(\S+)", gradle_base)
        if a and b and a.group(1) != b.group(1):
            add(S, "WARN", f"{key} changed from {b.group(1)} to {a.group(1)}: check the device list and the update behaviour")
    code_lines = [ln for ln in gradle_now.splitlines() if not ln.strip().startswith("//")]
    if any(re.search(r"\benable = false\b", ln) for ln in code_lines):
        add(S, "WARN", "R8 is switched off in the build file (ADR 0005 rollback); fine for a test, not for a release")

    if "GOOGLE_CLIENT_ID" in gradle_now and not (ROOT / "docs/GOOGLE_DRIVE.md").exists():
        add(S, "ERROR", "Google Drive build fields exist but docs/GOOGLE_DRIVE.md is missing (CLAUDE.md section 1)")

    lint = sorted(glob.glob(str(ROOT / "docs/quality/baseline-*.md")))
    if lint:
        m = re.search(r"baseline-(\d{4})-(\d{2})-(\d{2})", lint[-1])
        if m:
            age = (datetime.date.today() - datetime.date(*map(int, m.groups()))).days
            if age > 30:
                add(S, "WARN", f"the last quality baseline is {age} days old (docs/quality): run lint and the tools again")
            else:
                add(S, "PASS", f"quality baseline is {age} days old")
    else:
        add(S, "WARN", "no quality baseline in docs/quality")


def print_report(head_label, vn, vc):
    print(f"Pre-release check: IPVIO Stream {vn} (versionCode {vc}), base {BASE}")
    print(f"Branch: {git('rev-parse', '--abbrev-ref', 'HEAD').stdout.strip()}  commit {git('rev-parse', '--short', 'HEAD').stdout.strip()}")
    print()
    sections = []
    for s, _, _ in findings:
        if s not in sections:
            sections.append(s)
    order = {"ERROR": 0, "WARN": 1, "INFO": 2, "PASS": 3}
    for s in sections:
        print(f"== {s}")
        for _, level, text in sorted((f for f in findings if f[0] == s), key=lambda f: order[f[1]]):
            print(f"  {level:5} {text}")
        print()
    counts = {k: sum(1 for f in findings if f[1] == k) for k in order}
    print(f"Result: {counts['ERROR']} errors, {counts['WARN']} warnings, {counts['PASS']} passed, {counts['INFO']} notes")
    print()
    print("Still needed by hand (the script cannot do these):")
    print("  - Build the release APK on the maintainer machine and run `apksigner verify --print-certs` on it.")
    print("  - Tests on the device for the touched behaviour entries (see the 5 Behaviour section).")
    print("  - Translations are checked for presence, not for quality: a native speaker should read the new rows.")
    print("  - Read the release notes as a user would, on the TV.")
    return counts["ERROR"]


def main():
    global BASE, APK_ARG
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="origin/main", help="last release (ref), default origin/main")
    ap.add_argument("--apk", default=None, help="signed release APK to check the certificate of")
    args = ap.parse_args()
    BASE = args.base
    APK_ARG = args.apk
    if git("rev-parse", "--verify", "-q", BASE).returncode != 0:
        print(f"ERROR: base ref {BASE} not found. Run `git fetch origin` first.")
        return 1

    codes, dict_text, dict_file_of_block, main_blocks, col_blocks, registered = load_model()
    by_de = resolve(codes, dict_text, main_blocks, col_blocks)
    vn, vc = check_versions(BASE)
    check_translations(codes, dict_text, dict_file_of_block, main_blocks, col_blocks, registered, by_de)
    check_signing(read("docs/RELEASE.md"))
    check_docs(vn, vc)
    check_labels(vn)
    check_tests_and_tools(BASE)
    check_further(vn)
    errors = print_report("", vn, vc)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
