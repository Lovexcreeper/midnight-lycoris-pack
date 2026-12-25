#!/usr/bin/env python3
"""Refresca el indice de packwiz y marca los ajustes personales como 'preserve':
se instalan la primera vez y despues no se tocan en la PC de cada jugador."""
import re, subprocess, pathlib, shutil
RAIZ = pathlib.Path(__file__).resolve().parent.parent
PERSONALES = {"options.txt", "optionsof.txt", "optionsshaders.txt", "config/InvTweaks.cfg",
              "config/InvTweaksRules.txt", "config/InvTweaksTree.txt", "config/jei/jei.cfg",
              "config/MorePlayerModels.cfg", "config/dsurround/dsurround.cfg", "config/splash.properties"}
PW = shutil.which("packwiz") or str(pathlib.Path.home() / ".local/bin/packwiz")
def refrescar(): subprocess.run([PW, "refresh"], cwd=RAIZ, check=True, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL)
refrescar()
idx = RAIZ / "index.toml"
bloques = idx.read_text().split("[[files]]")
for i, b in enumerate(bloques):
    m = re.search(r'^file = "(.*)"$', b, re.M)
    if m and m.group(1) in PERSONALES and "preserve = true" not in b:
        bloques[i] = b.rstrip("\n") + "\npreserve = true\n\n"
idx.write_text("[[files]]".join(bloques))
refrescar()  # recalcula el hash del indice en pack.toml
t = idx.read_text()
print("Archivos:", t.count("[[files]]"), "| preservados:", t.count("preserve = true"))
assert t.count("preserve = true") == sum(f'file = "{p}"' in t for p in PERSONALES)
