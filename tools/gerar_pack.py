"""Gera o resource pack do CCSkins a partir das grades 8x8 de 32x32 em resourcepack/fonte.

Por padrao o token e ESTATICO (quadro QUADRO da grade). Com ANIMADO = True gera a tira animada de 64 quadros.

Uso (na raiz do repo):  python tools/gerar_pack.py
Troque a correspondencia grade -> skin na tabela SKINS (o palpite foi pelas cores). Velocidade: FRAMETIME (ticks por quadro).
"""
import json
import pathlib
import shutil
from PIL import Image

RAIZ = pathlib.Path(__file__).resolve().parent.parent
FONTE = RAIZ / "resourcepack" / "fonte"
PACK = RAIZ / "resourcepack" / "ccskins-pack"
ITEM_BASE = "amethyst_shard"
FRAMETIME = 2
ANIMADO = False
QUADRO = 0  # indice (0 a 63, linha a linha) do quadro usado no modo estatico
PACK_FORMAT = 34  # Minecraft 1.21.1
LADO = 32
GRADE = 8

# (arquivo da grade, id da skin, customModelData) - PALPITE pelas cores, conferir com o dono.
SKINS = [
    ("grade_3.png", "sca_01", 2001),  # roxo (Gligar/Gliscor)
    ("grade_2.png", "sca_02", 2002),  # verde (Mawile)
    ("grade_1.png", "sca_03", 2003),  # rosa cereja
    ("grade_4.png", "sca_04", 2004),  # branco e rosa
]


def escrever(caminho, texto):
    caminho.parent.mkdir(parents=True, exist_ok=True)
    caminho.write_text(texto, encoding="utf-8", newline="\r\n")


def main():
    if PACK.exists():
        shutil.rmtree(PACK)
    overrides = []
    for arquivo, sid, cmd in SKINS:
        grade = Image.open(FONTE / arquivo).convert("RGBA")
        assert grade.size == (LADO * GRADE, LADO * GRADE), f"{arquivo}: {grade.size}"
        tex = PACK / "assets" / "ccskins" / "textures" / "item" / f"{sid}.png"
        tex.parent.mkdir(parents=True, exist_ok=True)
        if ANIMADO:
            tira = Image.new("RGBA", (LADO, LADO * GRADE * GRADE))
            for i in range(GRADE * GRADE):
                r, c = divmod(i, GRADE)
                tira.paste(grade.crop((c * LADO, r * LADO, (c + 1) * LADO, (r + 1) * LADO)), (0, i * LADO))
            tira.save(tex, optimize=True)
            escrever(tex.with_name(tex.name + ".mcmeta"), json.dumps({"animation": {"frametime": FRAMETIME, "interpolate": False}}, indent=2) + "\n")
        else:
            r, c = divmod(QUADRO, GRADE)
            grade.crop((c * LADO, r * LADO, (c + 1) * LADO, (r + 1) * LADO)).save(tex, optimize=True)
        escrever(PACK / "assets" / "ccskins" / "models" / "item" / f"{sid}.json",
                 json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"ccskins:item/{sid}"}}, indent=2) + "\n")
        overrides.append({"predicate": {"custom_model_data": cmd}, "model": f"ccskins:item/{sid}"})
    escrever(PACK / "assets" / "minecraft" / "models" / "item" / f"{ITEM_BASE}.json",
             json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"minecraft:item/{ITEM_BASE}"}, "overrides": overrides}, indent=2) + "\n")
    escrever(PACK / "pack.mcmeta", json.dumps({"pack": {"pack_format": PACK_FORMAT, "description": "CCSkins - tokens animados"}}, indent=2) + "\n")
    print("ok:", PACK)


if __name__ == "__main__":
    main()
