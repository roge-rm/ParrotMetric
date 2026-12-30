#!/usr/bin/env python3
"""Turns manual/*.md into the manual the app carries.

The manual is Markdown in manual/, so it reads on the git host, and the app's
Help screen shows the same words from shared/.../ui/Manual.kt, which this
writes. It also writes the contents list in manual/README.md.

The manual uses this much Markdown:

    # Title              the section, one per file
    > summary            the line under it in the contents
    ## or ### Heading    a heading or subheading
    [text](file.md#id)   a link to a chapter or heading
    ![caption](illustrations/id.svg) and [Open a copy](examples/id.pmet)
                         each on its own line
    paragraph            run of lines, joined
    - bullet             a list item
    1. step              a numbered item
    `code` and **bold**  left in the text, drawn by the Help screen

Run it after editing the manual:  python3 tools/gen_manual.py
Check both are up to date:        python3 tools/gen_manual.py --check
"""
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "manual"
OUT = ROOT / "shared/src/commonMain/kotlin/com/rm/parrotmetric/ui/Manual.kt"
INDEX = SRC / "README.md"
OPEN, CLOSE = "<!-- contents -->", "<!-- /contents -->"
LINK = re.compile(r"\[([^\]]+)\]\(([^)]+)\)")


def parse(path):
    """One file as (title, summary, [(kind, text)])."""
    title, summary, blocks, para = None, "", [], []

    def flush():
        if para:
            blocks.append(("Para", " ".join(para)))
            para.clear()

    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.rstrip()
        if not line.strip():
            flush()
        elif line.startswith("# "):
            flush(); title = line[2:].strip()
        elif line.startswith("> "):
            flush(); summary = line[2:].strip()
        elif line.startswith("### "):
            flush(); blocks.append(("Subheading", line[4:].strip()))
        elif line.startswith("!["):
            flush(); blocks.append(("Figure", line[1:]))
        elif LINK.fullmatch(line) and "(examples/" in line:
            flush(); blocks.append(("Example", line))
        elif line.startswith("## "):
            flush(); blocks.append(("Heading", line[3:].strip()))
        elif line.startswith("- "):
            flush(); blocks.append(("Bullet", line[2:].strip()))
        elif re.match(r"^\d+\. ", line):
            flush(); blocks.append(("Step", line))
        elif line.startswith("  ") and blocks and blocks[-1][0] in ("Bullet", "Step") and not para:
            kind, text = blocks[-1]
            blocks[-1] = (kind, text + " " + line.strip())
        else:
            para.append(line.strip())
    flush()
    if title is None:
        sys.exit(f"gen_manual: {path} has no '# Title' line")
    return title, summary, blocks


def q(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$") + '"'


def slug(title):
    return re.sub(r"[^\w -]", "", title.lower()).replace(" ", "-")


def figure(file):
    """Translate the manual's small SVG subset into paths and labels for Compose."""
    svg = ET.parse(SRC / file).getroot()
    x, y, w, h = svg.get("viewBox").split()
    if (x, y) != ("0", "0"):
        sys.exit(f"{file}: the viewBox must start at 0 0")
    lines = [f"        {q(file)} -> ManualFigure({w}f, {h}f, listOf("]
    for e in svg:
        tag = e.tag.split("}")[-1]
        a = e.attrib.copy()

        def colour(key, default):
            value = a.pop(key, default)
            if value == "none":
                return "null"
            if not re.fullmatch("#[0-9a-fA-F]{6}", value):
                sys.exit(f"{file}: expected #rrggbb, got {value}")
            return "0xff" + value[1:] + "L"

        fill = colour("fill", "#000000")
        if tag == "text":
            align = {"start": 0, "middle": 0.5, "end": 1}[a.pop("text-anchor", "start")]
            args = [q(e.text), a.pop("x")+"f", a.pop("y")+"f", a.pop("font-size")+"f", f"{align}f", fill]
            lines.append(f"            FigureLabel({', '.join(args)}),")
        else:
            if tag == "path":
                d = a.pop("d")
            elif tag == "rect":
                x, y, width, height = (a.pop(k) for k in ("x", "y", "width", "height"))
                d = f"M{x} {y}h{width}v{height}h-{width}Z"
            elif tag in ("circle", "ellipse"):
                x, y = a.pop("cx"), a.pop("cy")
                if tag == "circle":
                    rx = ry = a.pop("r")
                else:
                    rx, ry = a.pop("rx"), a.pop("ry")
                arc = f"a{rx} {ry} 0 1 0"
                d = f"M{float(x)-float(rx):g} {y}{arc} {2*float(rx):g} 0{arc} -{2*float(rx):g} 0Z"
            else:
                sys.exit(f"{file}: unsupported SVG element {tag}")
            stroke = colour("stroke", "none")
            width = a.pop("stroke-width", "1")
            lines.append(f"            FigurePath({q(d)}, {fill}, {stroke}, {width}f),")
        if a:
            sys.exit(f"{file}: unsupported SVG attributes {a}")
    return lines + ["        ))"]


def kotlin(files, sections):
    targets = {p.name for p in files}
    for path, (_, _, blocks) in zip(files, sections):
        for kind, text in blocks:
            if kind in ("Heading", "Subheading"):
                target = path.name + "#" + slug(text)
                if target in targets:
                    sys.exit(f"Duplicate heading {target}")
                targets.add(target)
    out = [
        "package com.rm.parrotmetric.ui",
        "",
        "// Generated by tools/gen_manual.py from manual/.",
        "",
        "object Manual {",
        "    val sections = listOf(",
    ]
    figures, examples = set(), set()
    for path, (title, summary, blocks) in zip(files, sections):
        out.append(f"        ManualSection({q(path.name)}, {q(title)}, {q(summary)}, listOf(")
        for kind, text in blocks:
            extra = ""
            if kind in ("Heading", "Subheading"):
                extra = ", " + q(slug(text))
            elif kind in ("Figure", "Example"):
                m = LINK.fullmatch(text)
                pattern = r"illustrations/[\w-]+\.svg" if kind == "Figure" else r"examples/[\w-]+\.pmet"
                if not m or not re.fullmatch(pattern, m[2]):
                    sys.exit(f"{path}: invalid {kind} {text}")
                (figures if kind == "Figure" else examples).add(m[2])
                text, extra = m[1], ", " + q(m[2])
            else:
                for _, dest in LINK.findall(text):
                    if dest not in targets:
                        sys.exit(f"{path}: unknown link {dest}")
            out.append(f"            ManualBlock(ManualKind.{kind}, {q(text)}{extra}),")
        out.append("        )),")
    out += ["    )", "", "    internal fun example(file: String): String = when (file) {"]
    for file in sorted(examples):
        design = json.loads((SRC / file).read_text(encoding="utf-8"))
        data = json.dumps(design, ensure_ascii=False, separators=(",", ":"))
        out.append(f"        {q(file)} -> {q(data)}")
    out += ['        else -> error("Unknown example $file")', "    }", "",
            "    internal fun figure(file: String): ManualFigure = when (file) {"]
    for file in sorted(figures):
        out.extend(figure(file))
    out += ['        else -> error("Unknown figure $file")', "    }", "}", ""]
    return "\n".join(out)


def indexed(files, sections):
    text = INDEX.read_text(encoding="utf-8")
    a, b = text.find(OPEN), text.find(CLOSE)
    if a < 0 or b < 0:
        sys.exit(f"gen_manual: {INDEX} has no {OPEN} ... {CLOSE}")
    rows = []
    for i, (path, (title, summary, _)) in enumerate(zip(files, sections), 1):
        # "Extrude, ..." reads on as "- extrude, ...", but "STL" stays as it is.
        start = summary[:1] if summary[1:2].isupper() else summary[:1].lower()
        tail = f" - {start + summary[1:]}" if summary else ""
        rows.append(f"{i}. [{title}]({path.name}){tail}")
    return text[:a] + "\n".join([OPEN, ""] + rows + ["", CLOSE]) + text[b + len(CLOSE):]


def main():
    files = sorted(p for p in SRC.glob("*.md") if p.name != "README.md")
    sections = [parse(p) for p in files]
    text, index = kotlin(files, sections), indexed(files, sections)
    words = sum(len(t.split()) for _, _, bs in sections for _, t in bs)
    if "--check" in sys.argv:
        for path, want in ((OUT, text), (INDEX, index)):
            if not path.exists() or path.read_text(encoding="utf-8") != want:
                sys.exit(f"gen_manual: {path} is out of date; run python3 tools/gen_manual.py")
        print(f"gen_manual: {len(sections)} sections, {words} words, up to date")
        return
    OUT.write_text(text, encoding="utf-8")
    INDEX.write_text(index, encoding="utf-8")
    print(f"gen_manual: {len(sections)} sections, {words} words")


main()
