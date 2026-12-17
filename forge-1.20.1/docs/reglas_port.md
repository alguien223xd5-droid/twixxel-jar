# Reglas para portar un grupo de la 7.6.6 (leer antes de empezar)

## Donde esta todo
- Repo: `/home/claude/twixxel-jar`, proyecto en `forge-1.20.1/`. Java en `src/main/java/com/twixxel/stalker/` (entity/, event/, client/). Recursos ya convertidos de la 7.6.6 en `src/main/resources/`.
- Mapa del port (leer la seccion del grupo en detalle y la linea "Estado" de cada grupo/entidad): `forge-1.20.1/docs/port_7_6_6.md`.
- Addon original: `/home/claude/addon_nuevo/x` (RP/, BP/; logica en `BP/scripts/main.js`, lineas enormes: usar el metodo de lectura que explica el mapa). Si esa carpeta no existe, se descarga del release `V5` del repo `alguien223xd5-droid/nuevo-addon-Sunny-moln` (`gh api repos/alguien223xd5-droid/nuevo-addon-Sunny-moln/releases/latest --jq '.assets[0].id'` y luego `gh api -H "Accept: application/octet-stream" repos/alguien223xd5-droid/nuevo-addon-Sunny-moln/releases/assets/<id> > a.mcaddon`, descomprimir en `/home/claude/addon_nuevo/x`).
- `forge-1.20.1/README.md`: historia por tandas. Leer las tandas 69 en adelante (APIs reutilizables: `JumpScare.kill/scene`, campos y Steps de `FieldProfile`, `StalkerEntity.toChaser/hasFieldProfile/smokePuff/startLeave`, `VendadoEvent.lookingWin`, `EvUtil`, `StalkerConfig.ALIAS`/`CfgList`; los titeres de evento se agregan a `StalkerEntity.ACTIVE` para que el programador espere).
- Decision fija: se mantiene el programador natural actual (tiempos al azar del Director); NO se porta la rotacion fija de la 7.6.6. Los stalkers nuevos se meten en ese programador con los tiempos del addon cuando sean razonables.

## Para no perder progreso si el proceso se corta (OBLIGATORIO)
1. Trabajar SIEMPRE en la rama `wip-7.6.6`: `git -C /home/claude/twixxel-jar fetch origin && git -C /home/claude/twixxel-jar checkout wip-7.6.6 && git -C /home/claude/twixxel-jar pull --ff-only origin wip-7.6.6`. Si `forge-1.20.1` tiene commits que `wip-7.6.6` no tiene, primero `git merge --ff-only origin/forge-1.20.1` (o merge normal si hace falta).
2. Antes de empezar, mirar `git log origin/wip-7.6.6` y la linea "Estado" del grupo en el mapa: si un intento anterior dejo trabajo a medias, CONTINUAR desde ahi (no rehacer).
3. Despues de cada entidad (o paso importante) hacer commit y `git -c push.negotiate=true push origin wip-7.6.6`, aunque aun no compile, y actualizar en el mapa la linea "Estado" del grupo con que entidades ya estan hechas y cuales faltan.
4. Compilar la rama wip con: `gh api -X POST repos/alguien223xd5-droid/twixxel-jar/actions/workflows/build.yml/dispatches -f ref=wip-7.6.6`, luego `gh run list --repo alguien223xd5-droid/twixxel-jar --branch wip-7.6.6 --limit 1` y `gh run watch <id> --repo alguien223xd5-droid/twixxel-jar --exit-status`. Si falla: `gh run view <id> --repo alguien223xd5-droid/twixxel-jar --log-failed | grep -E 'error:|symbol|location'`, arreglar, push, repetir hasta verde. (GraphQL de gh esta bloqueado; estos comandos REST funcionan.) No hay Gradle local.
5. Cuando el grupo este completo y la rama wip compile en verde: `git checkout forge-1.20.1 && git pull --ff-only origin forge-1.20.1 && git merge --ff-only wip-7.6.6 && git -c push.negotiate=true push origin forge-1.20.1` (eso dispara el build de forge-1.20.1; esperar a que salga verde). Luego volver a `wip-7.6.6`.

## Commits y documentacion
- Mensajes: `git -c user.name="Claude" -c user.email="noreply@anthropic.com" commit -m "Tanda NN: <resumen en espanol>" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_01RHEXKv9JwicF3SuMWnU4Ug"`.
- Agregar `## Tanda NN` al README (espanol, conciso): que se porto, como probarlo (`/twixxel event <id>` etc.), "Aproximacion:" para lo que no es igual al addon, y "APIs nuevas" si se crearon helpers reutilizables.
- No romper lo que ya funciona. Estilo del codigo: comentarios en espanol sin tildes. Evitar escaneos de bloques enormes por tick (repartir en varios ticks). Cada entidad nueva: que salga sola si en el addon sale sola, y que se pueda lanzar con `/twixxel event <id>`.
