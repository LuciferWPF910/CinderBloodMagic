#!/usr/bin/env python3
"""
Draws the README cards for this fork from its own git history.

Run by .github/workflows/fork-stats.yml. The finished cards go to the
"readme-stats" branch, so the code branch never gets automatic commits.

Only work since the fork point (FORK_POINT) is counted, not the years of
original Blood Magic commits before it.

  progress.json   the list shown on the progress card; edit it by hand.
                  "state" is done, testing or planned.

Usage:  python .github/stats/build_stats.py <output folder>
Standard library only.
"""

import json
import os
import re
import subprocess
import sys
from datetime import date, timedelta

# =============================================================================
#  Settings
# =============================================================================
#
# +---------------+----------------------------------------------------------+
# | FORK_POINT    | Last original Blood Magic commit before the fork's work  |
# | WEEKS         | Weeks shown in the calendar                              |
# | RECENT        | Most updates listed                                      |
# | SUBJECT_MAX   | Longest update title, in characters, before it is cut    |
# | AREAS_MAX     | Most areas listed                                        |
# +---------------+----------------------------------------------------------+
FORK_POINT = "e830736ee8ee10b0eff208504db8f92f24cd1f1c"
WEEKS = 53
RECENT = 6
SUBJECT_MAX = 54
AREAS_MAX = 6

# First match wins. Files that match nothing count as "Other".
IGNORED = ("README.md", ".github/")
AREAS = [
    ("Rituals", ("/ritual/",)),
    ("Sacrifice", ("/sacrifice/", "sacrific")),
    ("Interface", ("/client/", "/gui/")),
    ("Altar", ("/altar/",)),
    ("Items", ("/item/",)),
    ("Blocks", ("/block/", "/tile/")),
    ("Effects", ("/potion/",)),
    ("Creatures", ("/entity/",)),
    ("Networking", ("/network/",)),
    ("Textures and models", (".png", "/models/", "/blockstates/")),
    ("Text", ("/lang/",)),
    ("Build", ("gradle", ".info")),
    ("Core", (".java",)),
]

# Colours: the purple card of the BigHat Studios profile, with blood red
BG, PANEL, BORDER = "#120e1a", "#221a30", "#3b2c52"
TEXT, DIM, FAINT = "#ece6f7", "#a99bc2", "#8577a0"
RED, GOLD, GREEN = "#e5484d", "#f6c56b", "#6fe0a8"
HEAT = ["#241b33", "#5a1f33", "#8f2a3c", "#c43a45", "#ff5a5f"]
STATES = [("done", "Done", GREEN), ("testing", "In testing", GOLD), ("planned", "Planned", FAINT)]

SANS = "'Segoe UI', Ubuntu, 'Helvetica Neue', Arial, sans-serif"
WIDTH = 840
PAD = 24


# =============================================================================
#  Git
# =============================================================================
def git(*args):
    return subprocess.run(("git",) + args, check=True, stdout=subprocess.PIPE).stdout.decode("utf-8", "replace")


def read_commits():
    """Newest first: [(date, title)], merges left out."""
    out = git("log", "--no-merges", "--date=short", "--format=%ad%x09%s", FORK_POINT + "..HEAD")
    commits = []
    for line in out.splitlines():
        day, _, title = line.partition("\t")
        commits.append((date.fromisoformat(day), title.strip()))
    return commits


def read_changes():
    """Files changed and lines added / removed against the original, plus lines per area."""
    files = added = removed = 0
    areas = {}
    for line in git("diff", "--numstat", "--no-renames", FORK_POINT, "HEAD").splitlines():
        plus, minus, path = line.split("\t", 2)
        if path.startswith(IGNORED):
            continue
        files += 1
        plus = 0 if plus == "-" else int(plus)
        minus = 0 if minus == "-" else int(minus)
        added += plus
        removed += minus
        area = area_of(path)
        areas[area] = areas.get(area, 0) + plus + minus
    ranked = sorted(areas.items(), key=lambda a: -a[1])
    return files, added, removed, ranked[:AREAS_MAX]


def area_of(path):
    low = "/" + path.lower()
    for name, parts in AREAS:
        if any(part in low for part in parts):
            return name
    return "Other"


def read_version():
    with open("gradle.properties", encoding="utf-8") as f:
        match = re.search(r"^mod_version\s*=\s*(\S+)", f.read(), re.M)
    return match.group(1) if match else "?"


# =============================================================================
#  Drawing
# =============================================================================
def esc(s):
    return str(s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace('"', "&quot;")


def text(x, y, s, size=13, colour=TEXT, bold=False, anchor="start"):
    return ('<text x="%.1f" y="%.1f" font-size="%s" fill="%s"%s text-anchor="%s">%s</text>'
            % (x, y, size, colour, ' font-weight="700"' if bold else "", anchor, esc(s)))


def rect(x, y, w, h, colour, r=0, stroke=None):
    return ('<rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" rx="%s" fill="%s"%s/>'
            % (x, y, w, h, r, colour, ' stroke="%s"' % stroke if stroke else ""))


def card(title, height, body):
    return ('<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d" '
            'font-family="%s">\n<title>%s</title>\n%s\n%s\n</svg>\n'
            % (WIDTH, height, WIDTH, height, SANS, esc(title),
               rect(0.5, 0.5, WIDTH - 1, height - 1, BG, 12, BORDER), "\n".join(body)))


def pretty(day):
    return "%d %s" % (day.day, day.strftime("%b %Y"))


def count(n, word):
    return "%s %s%s" % ("{:,}".format(n), word, "" if n == 1 else "s")


# =============================================================================
#  Cards
# =============================================================================
def status_card(commits, changes, version):
    files, added, removed, _ = changes
    columns = [
        ("Last updated", pretty(commits[0][0]) if commits else "Not yet", RED),
        ("Version", version, TEXT),
        ("Updates", "{:,}".format(len(commits)), TEXT),
        ("Files changed", "{:,}".format(files), TEXT),
        ("Lines added", "+{:,}".format(added), GREEN),
        ("Lines removed", "-{:,}".format(removed), DIM),
    ]
    widths = [196, 112, 112, 128, 128, 116]
    body, x = [], PAD
    for (label, value, colour), w in zip(columns, widths):
        body.append(text(x, 36, label, 13, DIM))
        body.append(text(x, 66, value, 24, colour, True))
        x += w
    return card("Fork status", 88, body)


def calendar_card(commits, today):
    per_day = {}
    for day, _ in commits:
        per_day[day] = per_day.get(day, 0) + 1
    monday = today - timedelta(days=today.weekday())
    start = monday - timedelta(weeks=WEEKS - 1)
    shown = {d: n for d, n in per_day.items() if d >= start}
    peak = max(shown.values(), default=1)

    left, top, step, cell = 62, 74, 14.2, 11.6
    body = [text(PAD, 34, "Calendar of updates", 17, TEXT, True),
            text(WIDTH - PAD, 34, "%s on %s in the last year" % (count(sum(shown.values()), "update"), count(len(shown), "day")),
                 13, DIM, anchor="end")]
    last_label = -10
    for week in range(WEEKS):
        first = start + timedelta(weeks=week)
        x = left + week * step
        starts_month = week == 0 or first.month != (first - timedelta(weeks=1)).month
        if starts_month and week - last_label >= 3 and week <= WEEKS - 3:
            body.append(text(x, top - 10, first.strftime("%b"), 12, DIM))
            last_label = week
        for row in range(7):
            day = first + timedelta(days=row)
            if day > today:
                break
            n = shown.get(day, 0)
            level = 0 if n == 0 else max(1, -(-4 * n // max(4, peak)))
            body.append(rect(x, top + row * step, cell, cell, HEAT[level], 2.4))
    for row, name in ((0, "Mon"), (2, "Wed"), (4, "Fri")):
        body.append(text(PAD, top + row * step + 10, name, 12, DIM))

    y = top + 7 * step + 14
    body.append(text(WIDTH - PAD - 5 * 15 - 44, y + 10, "Fewer", 12, DIM, anchor="end"))
    for i, colour in enumerate(HEAT):
        body.append(rect(WIDTH - PAD - 5 * 15 - 36 + i * 15, y, cell, cell, colour, 2.4))
    body.append(text(WIDTH - PAD, y + 10, "More", 12, DIM, anchor="end"))
    return card("Calendar of updates", int(y + 30), body)


def progress_card(items):
    total = max(1, len(items))
    tally = {key: sum(1 for i in items if i["state"] == key) for key, _, _ in STATES}
    body = [text(PAD, 34, "Progress", 17, TEXT, True),
            text(WIDTH - PAD, 34, "%d of %d done" % (tally["done"], len(items)), 13, DIM, anchor="end")]

    x, full = float(PAD), WIDTH - 2 * PAD
    body.append('<clipPath id="bar">%s</clipPath><g clip-path="url(#bar)">' % rect(PAD, 48, full, 12, "#000", 6))
    for key, _, colour in STATES:
        w = full * tally[key] / total
        body.append(rect(x, 48, w, 12, colour if key != "planned" else PANEL))
        x += w
    body.append("</g>")

    col_w = full / len(STATES)
    rows = 0
    for c, (key, label, colour) in enumerate(STATES):
        x = PAD + c * col_w
        body.append(text(x, 92, "%s (%d)" % (label, tally[key]), 13, colour, True))
        names = [i["name"] for i in items if i["state"] == key]
        rows = max(rows, len(names))
        for r, name in enumerate(names):
            body.append(text(x, 116 + r * 22, name, 13))
    return card("Progress", 116 + max(1, rows) * 22, body)


def recent_card(commits, areas):
    split = 500
    body = [text(PAD, 34, "Latest updates", 17, TEXT, True), text(split, 34, "Lines changed by area", 17, TEXT, True)]
    latest = commits[:RECENT]
    for i, (day, title) in enumerate(latest):
        if len(title) > SUBJECT_MAX:
            title = title[:SUBJECT_MAX - 3].rstrip() + "..."
        y = 64 + i * 24
        body.append(text(PAD, y, pretty(day), 13, DIM))
        body.append(text(PAD + 92, y, title, 13))

    whole = float(sum(n for _, n in areas)) or 1.0
    top = max((n for _, n in areas), default=1)
    bar_x, bar_w = split + 138, WIDTH - PAD - 62 - split - 138
    for i, (name, n) in enumerate(areas):
        y = 64 + i * 24
        body.append(text(split, y, name, 13))
        body.append(rect(bar_x, y - 10, max(3.0, bar_w * n / float(top)), 11, RED, 3))
        body.append(text(WIDTH - PAD, y, "{:,}".format(n), 13, DIM, anchor="end"))
    height = 64 + max(len(latest), len(areas), 1) * 24
    return card("Latest updates and areas changed", height, body)


# =============================================================================
#  Main
# =============================================================================
def main():
    if len(sys.argv) != 2:
        sys.exit("Usage: build_stats.py <output folder>")
    out = sys.argv[1]
    here = os.path.dirname(os.path.abspath(__file__))
    with open(os.path.join(here, "progress.json"), encoding="utf-8") as f:
        items = json.load(f)["items"]
    known = [key for key, _, _ in STATES]
    for item in items:
        if item.get("state") not in known:
            sys.exit('progress.json: "%s" needs a state of %s' % (item.get("name"), ", ".join(known)))

    commits = read_commits()
    commits.sort(key=lambda c: c[0], reverse=True)
    changes = read_changes()
    cards = {
        "status.svg": status_card(commits, changes, read_version()),
        "calendar.svg": calendar_card(commits, date.today()),
        "progress.svg": progress_card(items),
        "recent.svg": recent_card(commits, changes[3]),
    }
    os.makedirs(out, exist_ok=True)
    for name, svg in cards.items():
        with open(os.path.join(out, name), "w", encoding="utf-8", newline="\n") as f:
            f.write(svg)
    print("Drew %d cards from %d updates." % (len(cards), len(commits)))


if __name__ == "__main__":
    main()
