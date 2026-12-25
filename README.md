# Midnight Lycoris

Modpack de Minecraft 1.12.2 sobre Cleanroom 0.7.14-alpha (Java 25), hecho con packwiz.

- `mods/`, `shaderpacks/`: de donde se baja cada archivo. Los unicos jars propios son LycorisFixes y Bloodmoon-CleanroomFix.
  DungeonTactics va incluido porque no se puede bajar solo (ver Creditos).
- `parches/`: arreglos nuestros a mods de otros. No se incluye el mod: cada PC baja el original y le aplica el `.parche`.
- `config/`: configuracion del pack.
- `herramientas/`: codigo del arranque y de los parches, y el refresco del indice.

## Publicar un cambio

1. Cambiar lo que sea. Para un mod: `packwiz curseforge add <url>`, `packwiz modrinth add <url>` o `packwiz update <mod>`.
2. `python3 herramientas/actualizar-indice.py` (no usar `packwiz refresh` solo: este tambien protege los ajustes personales).
3. commit y push.

Si el mod va tambien en el servidor, hay que cambiarlo alla aparte.

## Parchar un mod

`java -jar parches/lycoris-parches.jar crear original.jar parchado.jar parches/nombre.parche`
y dejar el `.pw.toml` del original en `parches/base/`. No editar los `.parche` a mano.

## Creditos

Cada mod es de su autor y se baja de CurseForge o Modrinth.

- **Dungeon Tactics**, de PegBeard: https://www.curseforge.com/minecraft/mc-mods/dungeon-tactics
  Se incluye sin modificar; su autor permite usarlo en modpacks dando credito. Texturas de las armas de amatista,
  esmeralda, cristal y topacio: The_Whapow. Pruebas: i_Jedi y YawningNeko.
