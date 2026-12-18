#!/usr/bin/env python3
"""Checks a two-client harness run (README.md). Usage: python3 tools/twoclient/check.py run-twoclient

Fails (exit 1) when:
  - a client never joined, logged "TWOCLIENT FAIL ...", or never reached "TWOCLIENT done" (it stopped or hung; if its
    game log stops right after "Loaded ... advancements", that is said explicitly);
  - there are no SYNC lines at all;
  - a SYNC key is logged by one client and not the other, or the two clients logged different values for it;
  - an EXPECT key=value is not what both clients logged.
Writes <dir>/twoclient-check.txt with the verdict and a table of every SYNC key.
"""
import os
import re
import sys
from collections import OrderedDict

ROLES = ("A", "B")


def read(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read().splitlines()
    except OSError:
        return None


def parse(lines):
    sync, expect = OrderedDict(), OrderedDict()
    for ln in lines:
        m = re.match(r"^(SYNC|EXPECT) ([^=\s]+)=(.*)$", ln)
        if not m:
            continue
        (sync if m.group(1) == "SYNC" else expect).setdefault(m.group(2), []).append(m.group(3).strip())
    return sync, expect


def last_lines(path, n=6):
    ls = read(path) or []
    ls = [l for l in ls if l.strip()]
    return ls[-n:]


def main(d):
    problems, notes = [], []
    logs, syncs, expects = {}, {}, {}
    for r in ROLES:
        lines = read(os.path.join(d, r, "twoclient.log"))
        game = os.path.join(d, r, "logs", "latest.log")
        if lines is None:
            problems.append(f"client {r}: no twoclient.log (the client never got to the title screen; see {r}-console.log)")
            lines = []
        logs[r] = lines
        syncs[r], expects[r] = parse(lines)
        for ln in lines:
            if ln.startswith("TWOCLIENT FAIL"):
                problems.append(f"client {r}: {ln[len('TWOCLIENT FAIL '):]}")
        if lines and not any(l.startswith("TWOCLIENT joined") for l in lines):
            problems.append(f"client {r}: never joined the server")
        if lines and "TWOCLIENT done" not in lines:
            tail = last_lines(game)
            stuck = [l for l in tail if re.search(r"Loaded \d* ?advancements", l)]
            why = "stopped after 'Loaded advancements'" if stuck else "stopped or hung before 'TWOCLIENT done'"
            problems.append(f"client {r}: {why}; last progress: {lines[-1] if lines else '-'}")
            notes.append(f"client {r} game log tail:\n    " + "\n    ".join(tail or ["(no game log)"]))
        crash = os.path.join(d, r, "crash-reports")
        if os.path.isdir(crash) and os.listdir(crash):
            problems.append(f"client {r}: crash report {sorted(os.listdir(crash))[-1]}")
    srv = read(os.path.join(d, "server", "logs", "latest.log")) or []
    joined = [l for l in srv if " joined the game" in l]
    notes.append(f"server: {len(joined)} join(s): " + ", ".join(re.sub(r".*: ", "", l) for l in joined))
    if os.path.isdir(os.path.join(d, "server", "crash-reports")) and os.listdir(os.path.join(d, "server", "crash-reports")):
        problems.append("server: crash report written")

    a, b = syncs["A"], syncs["B"]
    keys = list(OrderedDict.fromkeys(list(a) + list(b)))
    if not keys:
        problems.append("no SYNC lines from either client")
    rows = []
    for k in keys:
        va, vb = a.get(k), b.get(k)
        if va is None or vb is None:
            problems.append(f"SYNC {k}: only client {'A' if vb is None else 'B'} logged it ({va or vb})")
            rows.append((k, va, vb, "MISSING"))
        elif va != vb:
            problems.append(f"SYNC {k}: A={va} B={vb}")
            rows.append((k, va, vb, "DIFF"))
        else:
            rows.append((k, va, vb, "ok"))
    exp = OrderedDict()
    for r in ROLES:
        for k, v in expects[r].items():
            exp.setdefault(k, v[-1])
    for k, want in exp.items():
        for r in ROLES:
            got = syncs[r].get(k)
            if got is None:
                if not any(p.startswith(f"SYNC {k}:") for p in problems):
                    problems.append(f"EXPECT {k}={want}: client {r} never logged it")
            elif got[-1] != want:
                problems.append(f"EXPECT {k}={want}: client {r} logged {got[-1]}")

    out = ["TWOCLIENT CHECK " + ("FAIL" if problems else "OK"), ""]
    out += [f"- {p}" for p in problems]
    out += ["", f"{'key':48} {'A':22} {'B':22} verdict"]
    for k, va, vb, v in rows:
        show = lambda x: "-" if x is None else ",".join(x)
        mark = f" (expect {exp[k]})" if k in exp else ""
        out.append(f"{k:48} {show(va):22} {show(vb):22} {v}{mark}")
    out += [""] + notes
    text = "\n".join(out) + "\n"
    with open(os.path.join(d, "twoclient-check.txt"), "w", encoding="utf-8") as f:
        f.write(text)
    print(text)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "run-twoclient"))
