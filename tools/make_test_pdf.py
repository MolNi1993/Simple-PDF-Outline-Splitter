#!/usr/bin/env python3
"""
Erzeugt das neutrale Test-PDF für die Unit-Tests (app/src/test/resources/Test.pdf).
Inhalt frei erfunden: 100 Seiten, 2 Vorspann-Seiten, 6 Kapitel (zwei mit Unterpunkten),
ein Link vom Inhaltsverzeichnis in Kapitel 4, Formularfelder und eine Notiz.

    pip install reportlab
    python3 tools/make_test_pdf.py app/src/test/resources/Test.pdf
"""
import sys

from reportlab.lib.pagesizes import A5
from reportlab.pdfgen import canvas

PAGES = 100
# (Seite 0-basiert, Titel, [(Seite, Unterpunkt)])
CHAPTERS = [
    (2, "01. Introduction", []),
    (5, "02. Basics", []),
    (7, "03. Methods", [(7, "3.1 First method"), (18, "3.2 Second method")]),
    (28, "04. Examples", [(28, "4.1 Simple example"), (45, "4.2 Advanced example")]),
    (63, "05. Exercises", []),
    (99, "06. Index", []),
]


def main(out):
    c = canvas.Canvas(out, pagesize=A5, invariant=1)
    c.setTitle("Sample handbook")
    c.setAuthor("Test")
    c.setSubject("Synthetic test document")
    w, h = A5
    for p in range(PAGES):
        c.setFont("Helvetica-Bold", 16)
        c.drawString(40, h - 60, f"Page {p + 1}")
        c.setFont("Helvetica", 10)
        c.drawString(40, h - 80, "Synthetic test content – no real data.")
        if p == 0:
            c.setFont("Helvetica-Bold", 22)
            c.drawString(40, h / 2, "Sample handbook")
        if p == 1:
            c.drawString(40, h - 120, "Contents")
            c.drawString(40, h - 140, "→ 04. Examples (link)")
            c.linkRect("", "ch28", (35, h - 145, 220, h - 128), relative=0)
        for start, title, subs in CHAPTERS:
            if start == p:
                c.bookmarkPage(f"ch{p}", fit="Fit")
                c.addOutlineEntry(title, f"ch{p}", level=0)
            for sp, sub in subs:
                if sp == p:
                    c.bookmarkPage(f"sub{p}", fit="Fit")
                    c.addOutlineEntry(sub, f"sub{p}", level=1)
        if p == 29:
            c.drawString(40, 200, "Notes:")
            c.acroForm.textfield(name="notes", x=90, y=190, width=200, height=20, value="")
        if p == 50:
            c.drawString(40, 200, "Done:")
            c.acroForm.checkbox(name="done", x=90, y=190, size=16)
        if p == 30:
            c.textAnnotation("Synthetic note", Rect=(40, 300, 60, 320))
        c.showPage()
    c.save()


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "app/src/test/resources/Test.pdf")
