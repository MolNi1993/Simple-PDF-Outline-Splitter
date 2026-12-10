#!/usr/bin/env python3
"""
Erzeugt alle values*/strings.xml aus tools/strings/*.py und prüft die Platzhalter.

    python3 tools/gen_strings.py app/src/main/res

values/ = Englisch (Rückfall), values-de/ … values-ur/ = die übrigen Sprachen.
Welche Sprache beim Start gilt, bestimmt variant.properties (defaultLanguage) bzw. die Einstellung in der App.
"""
import importlib.util
import os
import re
import sys

LANGS = ["de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"]
FOLDER = {code: ("values" if code == "en" else f"values-{code}") for code in LANGS}
HERE = os.path.dirname(os.path.abspath(__file__))
PH = re.compile(r"%(\d+\$)?[sd]")


def load_parts():
    texts, plurals = {}, {}
    folder = os.path.join(HERE, "strings")
    for name in sorted(os.listdir(folder)):
        if not name.endswith(".py"):
            continue
        spec = importlib.util.spec_from_file_location(name[:-3], os.path.join(folder, name))
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        for k, v in getattr(mod, "T", {}).items():
            if k in texts:
                sys.exit(f"Doppelter Schlüssel: {k}")
            texts[k] = v
        plurals.update(getattr(mod, "P", {}))
    return texts, plurals


def french_spacing(s):
    nb = "\u00a0"
    s = s.replace("« ", "«" + nb).replace(" »", nb + "»")
    return re.sub(r" ([:;?!])", nb + r"\1", s)


def escape(s, lang):
    if lang == "fr":
        s = french_spacing(s)
    s = s.replace(" %%", "\u00a0%%")
    s = s.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    if s[:1] in ("@", "?"):
        s = "\\" + s
    return s


def main(res_dir):
    texts, plurals = load_parts()
    errors = []
    for key, values in texts.items():
        if len(values) != len(LANGS):
            errors.append(f"{key}: {len(values)} statt {len(LANGS)} Sprachen")
            continue
        ref = sorted(PH.findall(values[0]))
        for lang, v in zip(LANGS, values):
            if sorted(PH.findall(v)) != ref:
                errors.append(f"{key} [{lang}]: Platzhalter {sorted(PH.findall(v))} statt {ref}")
            if not v.strip():
                errors.append(f"{key} [{lang}]: leer")
            if "%" in v and not ref and "%%" not in v and "٪" not in v:
                errors.append(f"{key} [{lang}]: einzelnes % ohne Platzhalter")
    for key, per_lang in plurals.items():
        for lang in LANGS:
            if lang not in per_lang or "other" not in per_lang[lang]:
                errors.append(f"plurals {key} [{lang}]: „other“ fehlt")
    if errors:
        print("\n".join(errors))
        sys.exit(1)

    for i, lang in enumerate(LANGS):
        d = os.path.join(res_dir, FOLDER[lang])
        os.makedirs(d, exist_ok=True)
        out = ['<?xml version="1.0" encoding="utf-8"?>',
               "<!-- Erzeugt von tools/gen_strings.py – nicht von Hand bearbeiten. -->",
               "<resources>"]
        for key, values in texts.items():
            fmt = ' formatted="false"' if ("%" in values[i] and not PH.search(values[i])) else ""
            out.append(f'    <string name="{key}"{fmt}>{escape(values[i], lang)}</string>')
        for key, per_lang in plurals.items():
            out.append(f'    <plurals name="{key}">')
            for q in ("zero", "one", "two", "few", "many", "other"):
                if q in per_lang[lang]:
                    out.append(f'        <item quantity="{q}">{escape(per_lang[lang][q], lang)}</item>')
            out.append("    </plurals>")
        out.append("</resources>")
        with open(os.path.join(d, "strings.xml"), "w", encoding="utf-8") as f:
            f.write("\n".join(out) + "\n")
    print(f"{len(texts)} Texte + {len(plurals)} Mengenformen in {len(LANGS)} Sprachen geschrieben.")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/res")
