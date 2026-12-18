"""Convert Markdown (.md) files to PDF (via headless Chrome/Edge) and Word (.docx).

Usage (from project root):
    .\\.venv\\Scripts\\python.exe scripts\\convert_md.py <path_to_file.md> [--format both|pdf|docx] [--out-dir <dir>]
"""

from __future__ import annotations

import argparse
import shutil
import subprocess
import tempfile
from pathlib import Path

import markdown
from bs4 import BeautifulSoup, NavigableString, Tag
from docx import Document
from docx.shared import Pt, RGBColor


BROWSER_CANDIDATES = [
    r"C:\Program Files\Google\Chrome\Application\chrome.exe",
    r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
]

PRINT_CSS = """
@page { size: A4; margin: 14mm; }
body {
    font-family: "Segoe UI", Arial, sans-serif;
    font-size: 10.5pt;
    line-height: 1.45;
    color: #1f2937;
    max-width: 100%;
}
h1 { font-size: 18pt; color: #0f172a; border-bottom: 2px solid #0f766e; padding-bottom: 4px; }
h2 { font-size: 13.5pt; color: #0f766e; margin-top: 16px; }
h3 { font-size: 11.5pt; color: #1e293b; margin-top: 12px; }
table { width: 100%; border-collapse: collapse; margin: 8px 0 14px; font-size: 9pt; }
th, td { border: 1px solid #cbd5e1; padding: 6px 8px; text-align: left; vertical-align: top; }
th { background-color: #f1f5f9; font-weight: 700; color: #0f172a; }
tr { break-inside: avoid; }
code { background: #f1f5f9; padding: 1px 4px; border-radius: 3px; font-family: Consolas, monospace; font-size: 9pt; }
pre { background: #f8fafc; border: 1px solid #e2e8f0; padding: 8px 10px; border-radius: 6px; overflow-x: auto; }
pre code { background: none; padding: 0; }
blockquote { border-left: 3px solid #0f766e; margin: 8px 0; padding: 4px 12px; background: #f0fdfa; color: #134e4a; }
"""


def find_browser() -> str:
    for candidate in BROWSER_CANDIDATES:
        if Path(candidate).exists():
            return candidate
    for cmd in ("chrome", "msedge"):
        found = shutil.which(cmd)
        if found:
            return found
    raise FileNotFoundError("Neither Google Chrome nor Microsoft Edge was found for PDF export.")


def md_to_html(md_text: str, title: str) -> str:
    body = markdown.markdown(md_text, extensions=["tables", "fenced_code", "sane_lists"])
    return (
        f"<!DOCTYPE html><html><head><meta charset='utf-8'>"
        f"<title>{title}</title><style>{PRINT_CSS}</style></head>"
        f"<body>{body}</body></html>"
    )


def export_pdf(html_text: str, pdf_path: Path) -> None:
    browser = find_browser()
    with tempfile.NamedTemporaryFile("w", suffix=".html", delete=False, encoding="utf-8") as tmp:
        tmp.write(html_text)
        tmp_html = Path(tmp.name)
    try:
        cmd = [
            browser,
            "--headless=new",
            "--disable-gpu",
            "--no-pdf-header-footer",
            f"--print-to-pdf={pdf_path.resolve()}",
            tmp_html.resolve().as_uri(),
        ]
        subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    finally:
        tmp_html.unlink(missing_ok=True)


def _append_inline_runs(paragraph, node) -> None:
    for child in node.children:
        if isinstance(child, NavigableString):
            text = str(child)
            if text:
                paragraph.add_run(text)
        elif isinstance(child, Tag):
            name = child.name.lower()
            if name in ("strong", "b"):
                run = paragraph.add_run(child.get_text())
                run.bold = True
            elif name in ("em", "i"):
                run = paragraph.add_run(child.get_text())
                run.italic = True
            elif name == "code":
                run = paragraph.add_run(child.get_text())
                run.font.name = "Consolas"
                run.font.size = Pt(9.5)
                run.font.color.rgb = RGBColor(0x0F, 0x76, 0x6E)
            elif name == "br":
                paragraph.add_run("\n")
            else:
                _append_inline_runs(paragraph, child)


def export_docx(html_text: str, docx_path: Path) -> None:
    soup = BeautifulSoup(html_text, "html.parser")
    doc = Document()
    body = soup.body or soup

    for elem in body.children:
        if not isinstance(elem, Tag):
            continue
        tag = elem.name.lower()
        if tag in ("h1", "h2", "h3", "h4"):
            level = int(tag[1])
            doc.add_heading(elem.get_text().strip(), level=level)
        elif tag == "p":
            p = doc.add_paragraph()
            _append_inline_runs(p, elem)
        elif tag in ("ul", "ol"):
            style = "List Bullet" if tag == "ul" else "List Number"
            for li in elem.find_all("li", recursive=False):
                p = doc.add_paragraph(style=style)
                _append_inline_runs(p, li)
        elif tag == "blockquote":
            p = doc.add_paragraph(style="Intense Quote")
            _append_inline_runs(p, elem)
        elif tag == "pre":
            p = doc.add_paragraph()
            run = p.add_run(elem.get_text())
            run.font.name = "Consolas"
            run.font.size = Pt(9)
        elif tag == "table":
            rows = elem.find_all("tr")
            if not rows:
                continue
            cols_count = max(len(r.find_all(["th", "td"])) for r in rows)
            table = doc.add_table(rows=len(rows), cols=cols_count)
            table.style = "Table Grid"
            for r_idx, row in enumerate(rows):
                cells = row.find_all(["th", "td"])
                for c_idx, cell in enumerate(cells):
                    p = table.cell(r_idx, c_idx).paragraphs[0]
                    _append_inline_runs(p, cell)
                    if cell.name.lower() == "th":
                        for run in p.runs:
                            run.bold = True

    doc.save(str(docx_path))


def main() -> None:
    parser = argparse.ArgumentParser(description="Convert Markdown to PDF and/or Word (.docx)")
    parser.add_argument("input", help="Path to the input .md file")
    parser.add_argument("--format", choices=["both", "pdf", "docx"], default="both")
    parser.add_argument("--out-dir", default=None, help="Optional output directory")
    args = parser.parse_args()

    src = Path(args.input).resolve()
    if not src.exists():
        raise FileNotFoundError(f"Markdown file not found: {src}")

    out_dir = Path(args.out_dir).resolve() if args.out_dir else src.parent
    out_dir.mkdir(parents=True, exist_ok=True)

    md_text = src.read_text(encoding="utf-8")
    html_text = md_to_html(md_text, src.stem)

    if args.format in ("both", "pdf"):
        pdf_out = out_dir / f"{src.stem}.pdf"
        export_pdf(html_text, pdf_out)
        print(f"PDF  -> {pdf_out}")

    if args.format in ("both", "docx"):
        docx_out = out_dir / f"{src.stem}.docx"
        export_docx(html_text, docx_out)
        print(f"DOCX -> {docx_out}")


if __name__ == "__main__":
    main()
