# Parallel Stalker 3.2.0 — port a Minecraft Java (Forge 1.20.1)

Port del addon de Bedrock **"parralel stalker 3.2.0"** (twixxel) a un mod de **Forge 1.20.1** con **GeckoLib 4.4.9**.

## Cómo compilarlo

Requisitos: **JDK 17** e internet (descarga Forge y GeckoLib la primera vez).

```
./gradlew build          # Windows: gradlew.bat build
```

El mod queda en `build/libs/twixxel-3.2.0.jar`. Ponlo en la carpeta `mods/` junto con
**Forge 1.20.1 (47.x)** y **GeckoLib 4.4.9+ para 1.20.1** (descárgalo de CurseForge/Modrinth).

Para probarlo en desarrollo: `./gradlew runClient`. También puedes abrir la carpeta con IntelliJ IDEA o Eclipse.

> ⚠️ Este proyecto se generó en un entorno sin acceso a los repositorios de Maven, así que **no se pudo compilar ni
> probar el juego**. La conversión de assets sí se validó (todos los modelos, texturas, animaciones y sonidos
> referenciados existen y los JSON son válidos) y el evaluador de Molang está probado, pero si Gradle da algún
> error de compilación (sobre todo por diferencias de versión de GeckoLib), dímelo y se ajusta.

## Qué se portó

**Todo el contenido visual y sonoro (automático, `tools/convert_addon.py`):**
- 69 entidades registradas (`twixxel:stalker_run`, `twixxel:stalker_window`, etc. — mismos ids que en Bedrock, así que `/summon` funciona igual)
- 88 modelos (.geo.json) y todas las animaciones (con sus expresiones Molang)
- Máquinas de animación de Bedrock (`animation_controllers`) convertidas: cada entidad cambia de animación según sus propiedades `twixxel:*` (fase, run, mov, lado, rompe…)
- Texturas, variantes de textura/modelo (boca abierta, grietas del cristal, lado izquierdo/derecho…)
- 123 sonidos/músicas (`sounds.json`), huevos de aparición con sus iconos, traducciones EN/ES (es_es, es_mx)
- Objetos: Zoom (con su receta de 3 palos), Mascot, Pet 2, Pet 3 (sin función especial, solo el objeto)

**Comportamiento (base jugable):**
- **Stalker normal (`stalker_bipedal`)**: aparece cada 15–30 min delante de ti (12→6 bloques, sobre pasto/tierra/arena), te mira siempre, suena su música; si te acercas a 2 bloques desaparece y te deja 3 s a oscuras (darkness + blindness); se va solo a los 2 min.
- **Evils (`stalker_goatevil`, `stalker_evil`, `stalker_quad_red`)**: cuenta regresiva de 21 s ("It is N blocks away from you"), luego aparece a 5 bloques detrás de ti y te persigue 1 min a ~5.6 bloques/s; si te toca, te mata. Los evils naturales alternan goatevil → evil cada 23–30 min. Si se atascan 7 s reaparecen detrás de ti.
- **Tanda 2 (campo abierto):** `stalker_goat` (a 15 bloques te persigue 60 s), `stalker_spotted` (a 8 bloques, 34 s), `stalker_smiler` (mirarlo 10 s lo activa), `stalker_unknown` (a 5 bloques grita y corre 30 s), `stalker_ansiedad` (a 5 bloques abre la cabeza, corre 46 s), `stalker_hello` (a 5 bloques se dobla y te persigue 1 min), `stalker_quad` (a 4 bloques desaparece, oscuridad y empieza el quad rojo) y `stalker_hey` (mirarlo te deja quieto mientras habla, luego oscuridad 3-11 s). Aparecen solos con los tiempos del script y se configuran en `entity/FieldProfile.java`.
- **Tanda 3:** `stalker_door` (puerta cerrada a tu derecha, "GO OUTSIDE", mirarla te congela 7.4 s y luego tienes 1 min para salir) y `stalker_run` (aparece tras salir a cielo abierto, truena la cabeza a 7 bloques y te persigue 96 s).
- **Tanda 4:** `stalker_window` (ventana de cristal 2x2: mirarlo, se rompe el cristal), `stalker_woman` (ventana 1x1 o 3x3, bloquea las puertas) y `stalker_tree` (detras de un arbol: mirarlo o acercarte a 3 bloques).
- **Tanda 5:** `stalker_ignore` (ventana 2x2, hay que ignorarlo; bloquea puertas) y `stalker_screamer` (aparece lejos, te persigue con dos sonidos de persecución).
- **Tanda 6:** variantes de ventana: `stalker_goat_window` (1x1, "Come with me"), `stalker_windowbreak` (cabezazos, rompe el cristal, musica y oscuridad), `stalker_sufrimiento` (gigante que sube), `stalker_spotted2` y `stalker_goatevil_window` (golpean el cristal y entran a perseguirte) y `stalker_run_window` (te llama por chat, salta, te quita 4 corazones y te persigue como RUN). Faltan: grietas/sangre en el cristal y la escena en que la cabra se come al RUN.
- **Tanda 7:** `stalker_observer` (quieto, a 5 bloques truena el cuello y corre), `stalker_arriba` ("No mires arriba": te quita 4 corazones), los que se asoman (`stalker_peeker`, `peek1`, `peek2`, `run_asoma`, `goat_asoma`: se esconden tras arboles o paredes de bloques puestos — tablas, ladrillos, cemento, lana, adoquin — y se asoman) y `stalker_run_peek` (cabeza del RUN en una ventana 1x1 antes del stalker de la puerta). Diferencias: los escondites se buscan entre bloques "de construccion" (no se recuerdan los bloques exactos que pusiste).
- **Retoques (pendientes de tandas 6 y 7):** grietas y sangre en el cristal (`stalker_glass_crack`, `crack6`, `glass_blood`) que cambian con cada golpe; sangre y sonidos viscosos en `goatevil_window`; escena de la cabra que se come al RUN en `run_window` (40 %); frases de `run_window` por chat (4, es/en); `baja` al asomarse por arriba (`run_asoma`, `goat_asoma`); el peeker solo se esconde tras bloques que puso un jugador (se guardan en el mundo); idioma de voces es/en (audios `_es`). La niebla de `windowbreak` se hace con Darkness + Blindness (Java no tiene el comando fog).
- **Tanda 8:** `stalker_jester` (mirarlo 3 s, te sigue 44 s), `stalker_hello2` (saluda y rompe la ventana a manotazos), `stalker_vida` ("¿Te gusta la vida?" con botones Sí/No en el chat; No = persecución y muerte), `stalker_grip` (agarrado del árbol, 3 s mirándolo y se vuelve RUN), `stalker_door2` ("No te muevas": si te mueves te quita 9 corazones) y `stalker_miron` (te sigue al verlo; si miras una ventana en la persecución la rompe y se asoma: "NO TE ESCONDAS"). Nota: miron aparece en campo abierto, no tras bloques.
- **Tanda 9 (parte 1):** `stalker_tortura` (agarrado de la ventana, 4 cabezazos, entra y te persigue 46 s), `stalker_cueva` (se asoma por una esquina de tunel, saca la mano y viene encorvado o a gatas), `stalker_hole` (cabeza asomada en un pozo con su musica de 60 s) y `stalker_agujero` (invisible en un tunel 2x2 hasta que lo miras). Aproximaciones: la caida/levantada de tortura es una pausa, y los pozos/tuneles se detectan por forma (no hay las variantes "dentro del pozo").
- **Tanda 9 (parte 2):** `stalker_hello3` (ventana 2x2 de dia, sube, te mira y dice "Vendre esta noche") + visita cada 2 dias (`HelloVisit`): de noche toca la puerta 3 rondas de 3 golpes; despues, al intentar dormir sale gateando de debajo de la cama, se para y te persigue como el HELLO. Pruebas: `/twixxel event stalker_hello3`, `hello_noche`, `hello_cama`. **Pendiente:** las entidades `stalker_bed`, `bedscene` y `run_bedpeek` (aun no portadas; la escena de cama usa el HELLO normal con animaciones de gateo/parado).
- **Tanda 10 (parte 1):** `stalker_bed` (`BedStalker`): de noche, al intentar dormir, 10 % por noche de que no te deje; el RUN sale arrastrandose de debajo de la cama (3 fases: quieto 1.5 s, gatea 3.5 s, se para 1.2 s), dice "Estoy saliendo de tu cama", truena el cuello y te persigue. Prueba: `/twixxel event stalker_bed` junto a una cama.
- **Tanda 10 (parte 2):** esconderse DEBAJO DE LA CAMA (`BedHide`): agachado + clic derecho en una cama (o clic en una cama mientras te persiguen). Camara a ras del suelo bajo la cama (soporte invisible + paquete de camara de espectador); salir: saltar, o soltar y volver a agacharte. Si ningun stalker te vio meterte te dejan en paz (siguen a otro jugador o se quedan quietos); si alguno te vio va a la cama y hace su escena: `stalker_run_bedpeek` (RUN: manos bajo el borde, cabeza dada vuelta, grito, embestida) y `stalker_bedscene` (13 titeres: lado, colgado, gatear, atras, glitch, aplastado, golpes, doblar, luces); los demas te sacan a rastras. Aproximaciones: el fundido rojo/negro es un Blindness corto, la camara se actualiza cada ~3 ticks (limite de las entidades), el `luz roja` solo tiene su escena si ya existe ese stalker.
- **Tanda 11:** `stalker_redlight` (luz roja: a 30 bloques; quieto si alguien lo mira, corre si no; rompe 1 bloque cada 3 s si se atasca; te mata si te alcanza; barra "ESTA A n BLOQUES DE TI"; cada 22-30 min), `stalker_luz` (solo en minas: te mira 3 s, truena el cuello y te persigue 94 s diciendo "run"; se va si te acercas a un bloque de luz; cada 10-15 min), `stalker_life` (`LifeEvent`: colgado de cabeza en una puerta; si lo miras 3 s dice "hola" y sube, si te acercas te deja a oscuras 10 s) y `stalker_run_pasillo` (`HallwayEvent`: al acostarte, 10 % de que desde la almohada se vea una esquina de pasillo: asoma la cabeza, saca la mano y te persigue como el RUN). Pruebas: `/twixxel event stalker_redlight|stalker_luz|stalker_life|stalker_run_pasillo` (este ultimo: acuestate despues). Aproximaciones: el A* de la luz roja es la navegacion normal de Minecraft; luz usa el nivel de luz del bloque (>= 2) para "bloque de luz".
- Un solo stalker activo a la vez, con al menos 1 min entre uno y el siguiente.
- El resto de stalkers se pueden sacar con su huevo o `/summon`: están en el mundo con su modelo, textura, animación y sonidos, y los que están de pie miran al jugador más cercano.

**Comandos (nivel 2):**
- `/twixxel prop <entidades> <nombre> <valor>` — cambia una propiedad (ej. `/twixxel prop @e[type=twixxel:stalker_run,limit=1] fase 3`) para activar sus animaciones.
- `/twixxel event <bipedal|stalker_evil|stalker_goatevil|stalker_quad_red> [jugador]` — lanza un evento al momento.

Configuración en `config/twixxel-common.toml` (apagar spawns naturales, tiempos).

## Qué NO se portó todavía (lógica del script original, ~22.000 líneas)

Las cinemáticas y comportamientos propios de los demás stalkers: ventana, árbol, puerta, RUN, ignore, mujer de la ventana, criatura gritante, etc. (aparición por escenarios, bloqueo de puertas,
rotura de ventanas, jumpscares, menú de configuración, mascotas con IA, partículas de sangre y niebla). Esos stalkers
existen y se ven/animan bien, pero no tienen su IA propia: cada uno es un siguiente paso independiente.

## Estructura

- `tools/convert_addon.py` — conversor reutilizable: `python3 tools/convert_addon.py <addon_extraido> src/main/resources`
- `src/main/resources/data/twixxel/entity_defs.json` — definición de cada entidad (generada)
- `src/main/java/com/twixxel/stalker/` — mod (entidad genérica, renderer GeckoLib, evaluador Molang, spawns, comandos)

- **Tanda 12**: `stalker_puertas` (+cuerpo/mano), `stalker_vigilante`, `stalker_goat_door` (clases `DoorsEvent`, `VigilanteEvent`, `GoatDoorEvent`, ayudante `Houses`) y `stalker_goat_jester` (perfil de campo + bajada de cabeza a hoyos). Aproximaciones: la casa se detecta con techo + 2 paredes; el vigilante no cambia de lado si queda expuesto; el goat_jester no gatea por huecos de 1 bloque ni sube escaleras.
- **Tanda 13**: `PeleaEvent` (`pelea_spotted` = duelo, `pelea_run` = trio; linea de tiempo en `data/twixxel/pelea.json` copiada del addon). 20 % de las apariciones naturales de la cabra son pelea (30 % de ellas con el RUN). Pared invisible a 8 bloques, la cabra espera a que le mires la cara (o 8 s), al terminar vuelve la cabra normal. Aproximacion: la sangre usa particulas de polvo rojo y bloques de redstone (el addon tenia particulas propias).
- **Tanda 14**: `DuoFight` (la cabra mata al RUN: 10 % durante la persecucion de la cabra, 30 % al aparecer; prueba `/twixxel event goat_run`; la neblina de 10 s se aproxima con Darkness) y `JumpScare` (18 jumpscares unicos de `data/twixxel/jumpscares.json`, camara con armor stand, te mata al final; todas las muertes por stalker pasan por aqui). Aproximaciones: los fundidos de color son Blindness (negro), el equipo se guarda en NBT persistente mientras dura la escena y se devuelve antes de morir.
- **Tanda 15 (final)**: `Pets` (mascota/mascota2/mascota3: pregunta con botones de chat, aparicion a los 30/60 min, adopcion con hueso/carne de vaca/chuleta cocinadas, seguir, teletransporte, sentarse, guardar y colocar como item, Mascot pelea por ti con 5 de dano cada 5 s; comandos `/twxpet ...`), `ZoomItem` + `ZoomClient` (FOV 20), `DoorBreaker` (los stalkers que persiguen rompen puertas con su animacion, tabla `rompe_puertas.json`) y pathfinding mejorado (abren puertas, suben bloques de 1, camino de 128). Aproximaciones: menus y preguntas por chat clicable en vez de formularios; sin temblor de camara al romper puertas; sin trepar escaleras ni gatear por huecos de 1 bloque.
- **Arreglo (visibilidad de partes)**: el port ignoraba `part_visibility` de los render controllers de Bedrock (la cabra mostraba la cabeza de gatear en el torso, pelea_spotted mostraba heridas/brazo suelto, la mano de las puertas mostraba las dos manos...). Ahora `entity_defs.json` trae `partVis` para 8 entidades (`stalker_goat`, `stalker_goat_door`, `stalker_goat_asoma`, `jumpscare`, `pelea_spotted`, `pelea_run`, `stalker_puertas_mano`, `stalker_door`) y `StalkerRenderer.preRender` oculta los huesos segun las reglas.


## Idioma (es / en)
Como en el addon: al entrar por primera vez a un mundo sale en el chat "Language / Idioma" con botones [Español] [English] (se repite cada 15 s hasta elegir; la pregunta de la mascota espera a que elijas). La elección se guarda en el mundo (`twixxel_lang`) y cambia textos, voces (`*_es`) y mensajes. Se puede cambiar luego con `/twxlang es|en`. Se eliminó la opción `language` del config. El ítem de configuración de tiempos de aparición NO se porta (ya está en el creativo).

## Preguntas en pantalla
Idioma y "activar mascota" salen como pantalla con botones (paquete `twixxel:main`, `ChoiceScreen`), primero el idioma y luego la mascota; se repiten cada 15 s hasta responder. Las animaciones son las originales del addon (se revirtió la regeneración; `tools/gen_animations.py` queda solo como herramienta).

## Tanda 16 (addon 5.0.0 Infdev)
Conversor actualizado (`tools/convert_addon.py`): lee JSON con comentarios, ignora todo lo de Classic Aspect (HecXD) y vanilla (solo se portan modelos/texturas/sonidos de nuestras entidades, sonidos `stalker.*`, `mascota*`, `twixxel.*`), y soporta texturas en subcarpetas (secuencias de cuadros de `tele`, `windowbreak`).
Entidades: 114 definiciones (45 nuevas, `stalker_observer` se conserva aunque 5.0 la quitó). Las nuevas ya existen y se pueden invocar con /summon, **pero todavía sin comportamiento propio** (eventos, `calma`/`aturdido`, linterna, celular, pila, cassette, VHS, verity, armarios, mascotas 4–7): van en las siguientes tandas.

## Tanda 17 (addon 5.0.0): linterna, pila y aturdido
- Ítems `linterna`, `linterna_prendida` (20 usos de durabilidad) y `pila`. Recetas: vidrio/redstone/palo en columna = linterna; hierro + cobre = pila; pila + linterna = linterna recargada.
- Clic derecho prende la linterna 3 s (gasta 1 uso; recarga 10 s). Prendida, un bloque de luz nivel 15 te sigue. Un stalker que te persigue y toque la luz queda aturdido 3 s (propiedad `aturdido`): se congela, sus temporizadores se pausan y NO te mata (`JumpScare.kill` lo respeta). La linterna se apaga y recarga 5 s al aturdir.
- Barrita de usos en la action bar (en el addon es una imagen propia; aquí son bloques de color).
- Quitadas 822 texturas de objetos de vanilla/Classic Aspect que el conversor copiaba por error.

## Tanda 18 (addon 5.0.0): celular
- Ítem `celular` (3 lingotes de hierro). Clic derecho: menú con 6 videos (Vulnerable, Stalker, Endless, Gato, Gameplay, Video 6); al elegir sale el teléfono en medio de la pantalla con el video y su audio en bucle; usarlo otra vez lo apaga y vuelve el menú. Se apaga solo si lo sueltas o mueres. Todo del lado del cliente (`CelularClient`).
- Los cuadros (3268 de 76x72) van en 6 atlas `textures/gui/cel_<letra>.png` (64 colores, ~5 MB en total) generados con `tools/make_phone_atlas.py`.
- Pendiente: el video 1 en el addon "llama al watcher" 20 min después (se hará con el watcher).

## Tanda 19 — armarios y Verity
- 12 armarios (`armario_<madera>`), bloque de 2 de alto con puerta. Receta: 9 tablones de la madera (roble pálido: 9 troncos de abedul sin corteza, porque 1.20.1 no tiene tablón pálido). Tócalo sin agacharte para esconderte; salta o agáchate para salir.
- Se esconde igual que la cama (mismo sistema `BedHide`): si el stalker te vio entrar, abre la puerta, te saca y te mata; si no, te pierde. Dentro solo miras hacia delante (vista `armario_vista` con las 3 rendijas).
- Peluche de Verity (`verity_peluche`): úsalo para ponerlo; te sigue, al tocarlo rebota y suena su canción (19 trocitos), agachado + tocar = menú (agarrar / sentar / silenciar). No se le puede pegar.
- Generador de assets: `tools/gen_armarios.py`.

## Tanda 20 — mascotas 4–7, reloj y cabra
- Mascotas 4, 5, 6 y 7 (ítems `pet4`..`pet7`): se adoptan con carne de cerdo cocinada (la 5, con pollo crudo o cocinado y dice "gracias"); tocarla suena su audio y rebota; agachado + tocar = menú (sentar / agarrar). La 5 salvaje dice "xd" cuando te acercas a 4 bloques. Solo el dueño puede tocar su mascota.
- Reloj de las mascotas (solo si elegiste "Sí"): cada una sale UNA sola vez contando el tiempo jugado del mundo: 10, 20, 30, 40, 50, 60 y 70 min (mascota 1 a 7), con aviso en el chat. `/twxpet reiniciar` lo reinicia; `/twxpet aparecer4`..`aparecer7` las hacen salir ya.
- Todas las mascotas rebotan al tocarlas (propiedad `rebote`, ver `tools/patch_pets.py`).
- La cabra se come tu mascota (`GoatEatsPet`): si una mascota está a ≤7 bloques de una cabra, va por ella, se la come a mordiscos, le arranca la cabeza, te dice "eres el siguiente" y desaparece con ella.

## Tanda 21 — Nuestra diversión, Solo Corre y barcos
- `stalker_diversion` (12 bloques): sale sola cada 5–10 min. Mirarle la cara 3 s o acercarte a 3 bloques → dice "Tu sufrimiento es nuestra diversión", truena los huesos (4 tronidos) y te persigue 94 s con su música. Te alcanza aunque estés 10 bloques más arriba.
- `stalker_solocorre`: sale sola cada 10–15 min, lejos. Mirarlo (o acercarte a 5) → truena el cuello, "no me mires... solo corre", abre la boca y corre 35 s ("CORRE CORRE CORRE"); si te pierde te deja a oscuras 3 s. Si nadie lo mira en 3 min se va.
- Hecho con `FieldProfile` (nuevos campos: `steps`, `gazeHeights`, `gazeRadius`, `catchDy`, `textEn`). Prueba: `/summon twixxel:stalker_diversion` o el huevo.
- Los stalkers rompen los barcos que tocan o en los que se suben (`BoatBreaker`).
- Aproximación: la persecución usa la navegación común de campo abierto (no el pathfinding propio del addon que trepaba paredes y se arrastraba por huecos de 1x1).

## Tanda 22 — Alcantarillas
- `Alcantarilla`: cada 5–10 min, si hay una trampilla con hueco detrás a ≤14 bloques, sale de ahí el RUN (`stalker_alcantarilla`) o la cabra (`stalker_alcantarilla_goat`).
  - Trampilla en el piso: el 1.er intento de abrirla no abre ("Sientes que hay algo abajo..."); el 2.º la abre, saca las manos, asoma la cabeza, sube y se vuelve el RUN/cabra que te persigue (la cabra dice "CORRE").
  - Trampilla en el techo: la abre sola si estás debajo a ≤5 bloques, asoma media cabeza, la mano, y baja a perseguirte.
  - Se va si la ignoras 3 min o te alejas 32 bloques. La trampilla no se puede romper mientras tanto.
  - Prueba: `/twxalcantarilla [run|goat]` (op) o el huevo cerca de una trampilla.
- Aún no hecho: que los stalkers que te siguen abran y cierren alcantarillas (v3.1.13).

## Tanda 23
- `AsomandomeEvent`: stalker_asomandome (se asoma por un costado, se acerca y se vuelve RUN). `/twxasomandome`.
- `EscaleraEvent`: stalker_escalera, cuelga del techo al final de una escalera (solo minas, 1-5 min). Mirarlo 3 s o acercarse -> se sacude y se vuelve RUN. `/twxescalera` o huevo (funciona fuera de minas).

## Tanda 24 (texturas de huevos)
- 53 texturas de `textures/item/eggs` eran casi todo negro sobre transparente (se veian como mancha negra en el inventario): se les agrego un fondo circular gris con borde claro. Originales en tools/eggs_orig.zip no incluidos (tamano); se regeneran con convert_addon.py.

## Tanda 25
- `stalker_goat_ventana2` (ScareProfile + campos runEvery/runN/selfGrieta/followOut/leaveChase/aguAt). Natural 10-15 min con ventana 1x1.
- Fix GeckoLib: keyframes duplicados ("0" y "0.00") unificados en todas las animaciones; `twx_verityball.geo` sin poly_mesh (4 cubos rotados que simulan la bola).
- Molang: `rotation_to_camera(0/1)`, `body_y_rotation`, `distance_from_camera` -> variables `query.twx_cam_pitch/yaw/dist`, `query.twx_body_yaw` (las fija StalkerRenderer).

## Tanda 25b (Verity)
- Verity usa la malla real (`assets/twixxel/verity_mesh.json`, convertida del poly_mesh) dibujada por `StalkerRenderer.renderCubesOfBone` en el hueso `ball`; el geo conserva los cubos como respaldo si la malla no carga.

## Tanda 26
- `stalker_smiler_ventana` (ScareProfile + nearVanish/nearDark). Verity: v de la malla invertida (estaba boca abajo).
- Tanda 27: `stalker_vida_ventana` (ScareProfile.askVida: pregunta Si/No por chat; Si = se agacha, No = 3 cabezazos, rompe y se vuelve el stalker_vida persiguiendo).
- Tanda 28: watcher (1a vez, VANISH a 9 bloques) y watcher2 (persecucion). Aproximacion: sin el reloj de 20 min del video 1 del celular; ambos salen solos con su propio temporizador.
- Tanda 29: envuelto (ventana: ScareProfile + FieldProfile envuelto_run redlight; se acerca: EnvueltoAcerca /twxenvuelto), run_mina (MinaRunEvent /twxrunmina, animacion por prop fase en entity_defs).
- Tanda 30: evilblack (EvilblackEvent: 30 animales -> castigo; /twxevilblack).
- Tanda 31: stalker_cuernos (FieldProfile, cada 18 min).

## Tanda 32: PATHFINDING DEL ADDON (ChaseNav)
- `entity/ChaseNav.java`: port de findPathLow/twxAdvance/twxLowCheck del main.js: A* (1400 nodos, replan cada 12 ticks) con escaleras y enredaderas, trepar paredes (costo 2.6),
  parkour (saltos 2-4), gateo por huecos de 1, nadar, bajar hasta 6, trampillas (las abre al pasar y las cierra, no las pisa). Mueve la entidad con moveTo cada tick (como el teleport del addon).
- Sustituye `getNavigation().moveTo + boostAlongPath` en: chaserTick (evil/goatevil), persecucion de campo (FieldProfile), redlight, vida. Prop `mov` 0/1/2 (stalker_run: fase 7 escalar / 6 gatear).
- Tanda 32b: ChaseNav.relocate/watchdog = runRelocate del addon (>34 bloques 2 s o atascado 2x2 s -> reaparece detras; no si estas dentro de una casa o hay una puerta de por medio).

## Tanda 33 - Puertas rotas por los stalkers
- `ChaseNav`: puertas cerradas en el camino/entre el stalker y el jugador -> se planta a `hold` bloques, golpea (sonidos g/t/r/c1-3 segun `door_break.json`), rompe la puerta (2 mitades) a `brk` ticks y sigue. Si abres la puerta antes, aborta. Prop `rompe` 1/0 para la animacion.
- `door_break.json`: configuracion por entidad (39 entidades).
- Corregido: `tickChase` ahora aplica `yawOffset` del perfil (cabras/redlight).
- No portado: variante 50 % "dk" (golpea/arrastra) y camara temblando.

## Tanda 34 - Goat de la puerta
- `GoatPuertaEvent` (/twixxel event stalker_goat_puerta o huevo): abre la puerta mas cercana (con pared al lado), saca cabeza (t=16) y mano, cuerpo siempre oculto tras el marco segun tu vista. Si le ves la cara 3 s o te acercas a 2.2 bloques, se esconde y sale como stalker_goat persiguiendote. Natural cada 15-30 min. Se va si en 5 min no la miras.
- Aproximado: sin comprobacion de "cuerpo expuesto" del original, y el stalker_goat no se fuerza a gatear toda la persecucion.

## Tanda 35 - Craneo y Trepador
- `stalker_craneo` (FieldProfile): quieto con su musica (se corta al activarse); a 2 bloques: manos/cuello con crujidos, voz "solo corre" y persecucion 2 min con oscuridad continua (`darkDuring`), musica cr_chase cada 457 ticks y grito cada 128. Natural 15-30 min.
- `stalker_trepador` (FieldProfile): solo en minas/cuevas, aparece detras de ti y te persigue 59.5 s con su musica. Aproximado: sin la subida por la escalera de mano del pozo.
- Nuevo campo `darkDuring`; la musica de espera se corta al activarse/terminar.

## Fix Verity (cara)
- `StalkerModel.setCustomAnimations`: para `verity` el yaw del hueso `ball` se calcula en Java (cuerpo - camara) para que la cara siempre mire al jugador.

## Tanda 36 - Maebi
- `MaebiEvent` (/twixxel event stalker_maebi, natural cada 30 min): quieta mirandote; a 7 bloques dobla la cabeza (3 crujidos), salta sobre ti (5 corazones), te agarra (inmoviliza ~2 s con slowness), rasguno (1 corazon, sangre, titulo "Eres mio"), 3 s de ventaja y persecucion 60 s (perfil `stalker_maebi`: musica mb_music, grito cada 128 ticks, oscuridad continua).
- Aproximado: sin camera shake; la inmovilizacion usa efectos en vez de permisos de input. Desde huevo (sin escena) te persigue al acercarte a 7 bloques.

## Tanda 37 - spotted_asoma y vida_asoma
- `stalker_spotted_asoma`: PeekProfile igual al RUN que se asoma (headLat 1.2, headUp 2.6, headStand 2.9); natural 1-5 min.
- `stalker_vida_asoma`: solo troncos, se asoma de costado con texto rojo "¿Te gusta la vida?.."; mirarlo 3 s -> se retira; a 2 bloques desaparece + oscuridad; natural 15-30 min.
- Corregido: `remove(RemovalReason)` duplicado en StalkerEntity.

## Tanda 38 - Escapa de mi (stalker_lc)
- Perfil `stalker_lc`: mirarle la cara 3 s -> 80 ticks doblando huesos (10 crujidos), voz + texto rojo "Escapa de mi..." y persecucion 59.5 s con lc_music y grito de cabra cada 128 ticks. Natural 8-16 min.
- Aproximado: la musica empieza al iniciar la persecucion (el original arranca al doblarse).

## Tanda 39 - goat_real2 y run_salafuera
- `stalker_goat_real2` (ScareProfile): agarrado de una ventana 2x2, te llama por tu nombre en el chat; al mirarlo (0.6 s) rompe el cristal a cabezazos (grietas a 16/36/56, rompe a 76), se lanza (3 corazones), cae, se para y es el stalker_goat.
- `SalAfueraEvent` (/twixxel event stalker_run_salafuera): RUN asomado por la ventana; sin mirarlo toca cada 5 s; al mirarlo "sal afuera" y se hunde; cuenta "Stalker: 10..0" en el chat; si sales a cielo abierto 0.5 s te persigue un RUN 60 s (musica saf_musica, oscuridad, "NO DEBISTE SALIR"). Natural 10-15 min. Aproximado: "afuera" = cielo abierto sobre ti; la cuenta usa ventanas de cristal (no vallas).
- `StalkerEntity.setFieldProfile` + `FieldProfile.SAL_AFUERA` (perfil suelto fuera de ALL).

## Tanda 40 - EL SUEÑO (base + sueños 1 y 2)
- Dimension propia `twixxel:sueno` (datapack: dimension, dimension_type, bioma sin mobs; mundo plano vacio, noche fija) y `SuenoEvent`.
- Al acostarte de noche (una vez por noche, sin stalkers activos), a los 3 s despiertas en el sueño. Etapas por jugador: sueño 1 -> sueño 2 (el 3 y el 4 llegan en las siguientes tandas). Prueba: `/twixxel event sueno` (siguiente etapa), `sueno_1`, `sueno_2`.
- Terreno 361x361 (sueño 1: arboles cada 20; sueño 2: arboles gigantes de roble oscuro cada 10, casa de abeto), casa de madera 9x9, TV + cassette (1) / VHS (2, video de 124 cuadros). Cassette/VHS se recoge con clic (un cassette por jugador en el sueño); clic derecho a la tele lo reproduce; al terminar el audio despiertas donde dormiste. Se construye por lotes la primera vez (pantalla negra mientras tanto).
- Niebla clara solo en el cliente (`SuenoClient`). Si te desconectas/mueres en el sueño, vuelves a donde estabas.
- Aproximado: el cassette/VHS no es un item del inventario (es un estado interno); el fundido es con ceguera.

## Tanda 41 - Sueño 3 (pasillo + THE LOCUST)
- `/twixxel event sueno_3` (o tercera etapa al dormir): pasillo de 120 bloques (piso de petalos rosas, pared de piedra, ventanales con mar de 40 bloques afuera, techo), VHS a la mitad del camino y la tele grande (tele3) al final con video de 263 cuadros (26.3 s). Clic al VHS, clic derecho a la tele: al terminar, THE LOCUST sale de la tele (6 s), cae, se levanta y te persigue (0.3 bloques/tick, pasos de arana, grito cada 7 s). Si te alcanza: grito, pantalla roja/negra y despiertas.
- `the_locust` tambien tiene perfil de huevo: aparece quieto, grita (2.5 s) y te persigue 3 min (mata). `/twixxel event the_locust`.
- Niebla del sueño 3: del 55 % al 100 % de la distancia de render.
- Aproximado: susto propio simple (sin escena de camara de jumpscares.json), sin temblor de camara.

## Tanda 42 — Sueño 4 (pueblo) + correcciones
- **Sueño 4**: pueblo de 29×29 casas de tablones (841), el mundo se repite al alejarte 100 bloques del centro; dura 4 minutos y despiertas. Un stalker RUN con la skin del sueño por cada soñador (aparece 15–25 bloques delante, en una esquina de calle). Si te atrapa: su susto (`run_sueno`) y despiertas, no mueres. Niebla muy cerrada. Comando: `/twixxel event sueno_4`.
- Durante un sueño el Director no genera eventos naturales para el soñador (`SuenoEvent.isDreaming/busy`).
- **Locust**: animaciones horneadas (idle / emerge / run / scr) como keyframes numéricos en `the_locust.animation.json` (antes eran expresiones Molang largas).
- **Jumpscares**: `modelOf` portado igual que `jsModelOf` del addon (spotted → solocorre, variantes por subcadena); añadidas las escenas `solocorre`, `diversion` y `run_sueno`; cada muerte escribe en el log `JumpScare: mata X -> escena Y`.
- **Maebi**: `purge()` elimina cualquier Maebi suelto al iniciar y antes de la persecución (solo uno a la vez).
- **TV**: se quitó la pantalla trasera de `twx_tele.geo.json`; el video sale solo por el frente.
- **Jumpscare**: los demás stalkers a menos de 64 bloques se quedan quietos mientras dura la escena; el puppet se sincroniza cada tick.

## Tanda 43 — jumpscares propios, ambiente y chat
- **Jumpscare propio (OJS del addon)** para Luster (`stalker_lc`), Cuernos, Craneo, Trepador, The Locust y Maebi: el stalker, con su modelo y su animación de matar, aparece delante, grita y se te tira a la cara (40 ticks). Antes caían a la escena `run` (el figurín de papel). El de Maebi es el largo (104 ticks): dobla el cuello, grita, te tira al piso, te rasguña y te pisotea. En el sueño solo despiertas.
- **Ambiente** (`event/Ambiente.java`): cada 1–30 min suena al azar uno de `amb_horror_drone / amb_creepy_wind / amb_dark_ambient / amb_cs_door` (no en sueños ni jumpscares).
- **Chat**: mientras algo te persigue te escribe `???:` cada 10 s (ES/EN según idioma); el stalker del sueño no habla.

## Tanda 44 — opciones de config (calma y sin oscuridad)
- `/twxcalma yes|no` (**Quitar movimiento**): sin temblores de cámara en jumpscares y escondites, cámara suave en los jumpscares de escena y animaciones de stalkers sin temblor (prop `calma`, sincronizada cada segundo). Se guarda en `twixxel-common.toml` (`options.calma`).
- `/twxoscuridad yes|no` (**Quitar oscuridad de mods**): el efecto Oscuridad nunca entra en jugadores (evento `MobEffectEvent.Applicable`) y, si se cuela, se quita cada 4 ticks (`options.sinOscuridad`).
- Ambos comandos no piden permisos, igual que `/twxvida`.

## Tanda 45 — alcantarillas y trampillas
- `event/Trampillas.java` (v3.1.13 del addon): cualquier stalker que se esté moviendo abre las trampillas a 1.25 bloques (también encima/debajo) y las cierra 0.8 s después de alejarse 2.6 bloques; solo cierra las que abrió. Complementa a ChaseNav (que abre las del camino). Las trampillas del evento de alcantarilla en curso no se tocan (`Alcantarilla.reserved`).

## Tanda 46 — "Configurar stalkers" e idioma
- **Item `config` ("Configurar stalkers")**: se entrega una sola vez a cada jugador, 2 s después de entrar al mundo (con aviso en el chat); si el inventario está lleno cae al suelo. Clic derecho abre el menú: una barra por stalker (67 entradas de la lista del addon; 0 = tiempo normal, 1–100 min), más los botones "Quitar movimiento" y "Quitar oscuridad de mods". Rueda del ratón para ver más.
- Se guarda por mundo (`twixxel_cfg`) y se aplica al instante (los relojes naturales se reinician). Solo opera quien tenga permiso 2 o el dueño en un mundo local. Los tiempos se aplican donde el mod usa `SpawnConfig.ticks` (los naturales del Director, de campo abierto, de ventana/árbol, puerta, especiales); eventos con reloj propio (p. ej. alcantarilla, escalera) aún usan el tiempo normal.
- **Idioma**: el idioma elegido en el mundo se sincroniza al cliente (`Net.LangSync` → `ClientLang`); el celular y las pantallas ya no dependen del idioma de Minecraft. Traducidos los textos que seguían fijos (cuenta atrás de los evils, texto previo del smiler, mensajes de comandos).
- Los nombres de ítems/entidades siguen el idioma de Minecraft (archivos `lang`), no el elegido en el mod.

## Tanda 47
- Arrastre por la puerta (Bedrock `dk_*`): 50 % de las veces el stalker toca fuerte (`stalker.dk_knock`), si te acercas a la puerta la rompe, se te tira encima (4 de daño), te arrastra 7 bloques afuera y te mata con su jumpscare. Otro jugador puede pegarle 10 veces (se cancela el daño, cuenta golpes) y te suelta; queda aturdido 10 s. En vez de la caja invisible `dk_cara` se golpea al stalker mismo.
- Sacudida de camara (`Net.Shake` + `client/ShakeClient`, desactivada en modo calma): al romper puertas, golpes del arrastre, tiron y salto.
- "Configurar stalkers" ahora tambien controla escalera y asomandome (usaban temporizador propio).

## Tanda 49
- Monstruo-video de la ventana (`stalker_windowbreak`): ahora avanza los 146 cuadros (15 fps: sale de abajo hasta el cuadro 24, al mirarlo sigue hasta el 145), con el audio del video (`stalker.wb_video`), cabezazos en 7/42/81 y el vidrio revienta a los 138 ticks (antes usaba el audio viejo y la propiedad `frame` nunca cambiaba).
- HUD (`client/HudClient`, overlay): titulos grandes en rojo, multiplicados (6 capas) y temblando (twxc) para RUN / "Eres el siguiente" / textos de jumpscare; imagen a pantalla completa `twx_foto` con `/twxfoto <nombre|off>` (op 2; incluida `cabra`). Ojo: en el addon nada dispara el HUD de foto, solo existe en la UI.
- Watcher por reloj: ver el video 1 del celular arma 20 min (guardado en el jugador); a la hora, si estas a cielo abierto, aparece el 1o; cuando desaparece arma otros 20 min para el 2o (persecucion). Ya no aparecen solos (`natural=false`).

## Tanda 50
- Arrastre por la puerta: ahora la victima ve su camara en tercera persona (`Net.Cam`, se restaura sola al soltarla, morir o salir del mundo) y va acostada (`Pose.SLEEPING` cada tick; se vuelve a `STANDING` al soltar).
- "Configurar stalkers" ahora tambien controla puertas (stalker de la puerta 3), goat bad, goat de la puerta, life, maebi y vigilante (antes tenian temporizador propio). El cambio aplica desde el proximo reloj de cada uno.
- Nombres de items/entidades/bloques siguen el idioma elegido en el mundo (`client/ModLang`: overlay sobre `Language` con assets/twixxel/lang/es_es|en_us.json; se quita al salir del mundo).

## Tanda 51
- Video del celular mas realista: fundido entre cuadros consecutivos (10 fps -> se ve fluido), filtro suave en los atlas (`cel_*.png.mcmeta` blur) con recorte de 1 px para evitar bordes, y el celular se escala con la pantalla (hasta x3). Limite: los cuadros originales son de 76x72 px a 10 fps, no se puede inventar mas detalle.
- Video del celular: ahora usa los 3268 cuadros como imagenes sueltas (`textures/gui/cel/a0000.png`...), igual que el addon, en vez de 6 hojas. Se cargan al reproducir y los ya vistos se sueltan de la GPU; el suavizado se aplica por codigo (se quitaron los `.mcmeta`).

## Tanda 53
- El celular y el HUD (`CelularClient`, `HudClient`) ya no usan el registro de overlays (`RegisterGuiOverlaysEvent`, que daba "Overlay already registered"): se dibujan con `RenderGuiEvent.Post`. Si el menu salia pero el video no, era por ese registro.

## Tanda 54
- Verity y las mascotas no te seguian: `StalkerEntity` ponia `setNoAi(true)` a todo lo que no persigue, y sin IA el navegador no avanza. Ahora `verity` y `mascota*` tienen IA (siguen con pathfinding); los ya guardados se corrigen solos al hacer tick.

## Tanda 55
- Celular diagnosticable: en `latest.log` salen las lineas `[twixxel] celular: video N`, `dibujando video N` y `apagado`; si falta un cuadro PNG sale un error con su ruta y un aviso rojo en pantalla. Tambien deja de apagarse si el celular esta en la mano izquierda.

## Tanda 56
- Crash al cruzar el portal del Nether con la mascota suelta: las mascotas y la Verity usaban `Entity.changeDimension` (logica de portales de vanilla) para seguirte a otra dimension. Ahora `Pets.followAcross` las lleva directo con `teleportTo` entre dimensiones, sin buscar ni crear portales, y si algo falla lo deja en `latest.log` (`[twixxel] mascota: no pude llevarla...`) y reintenta a los 10 s en vez de tumbar el juego.
- Aproximacion: no pude reproducir el crash (sin el crash-report es la causa mas probable, no confirmada). Si vuelve a crashear, mandame el `crash-reports/*.txt`.
- CI: el jar se compila con GitHub Actions (`.github/workflows/build.yml`).

## Tanda 57
- Celular con diagnostico en pantalla (sin necesitar el `latest.log`): al elegir un video sale en la barra de accion "[celular] Video N iniciado"; los primeros 4 s se ve debajo del telefono "Video N  cuadro/total"; si se apaga solo avisa "Apagado: ya no tienes el celular en la mano"; si un cuadro falla al dibujarse avisa y lo deja en el log en vez de tumbar el juego. Ademas `latest.log` registra "celular: eventos de dibujo registrados" al arrancar (si no sale, la clase de eventos no se registro).
- Como leerlo: si ves "iniciado" pero ningun texto gris ni video, el evento de dibujo no se ejecuta; si ves el texto gris pero no el telefono, es la textura; si sale "Apagado", el tick lo esta cortando.
- Aproximacion: es una version de diagnostico, no un arreglo confirmado del video (sigue sin reproducirse el fallo aqui).

## Tanda 58
- Los que se asoman tras una pared (`run_asoma`, `spotted_asoma`, `goat_asoma`, `peeker`) quedaban mal colocados:
  - El costado se calculaba en diagonal (jugador -> bloque) y no a lo largo de la pared: ahora se usa la cara del bloque que da al jugador (N/S/E/O).
  - Se asomaban de costado en medio de una pared ancha (la cabeza quedaba dentro de los bloques): ahora de costado solo si al lado de la pared hay hueco a la altura del cuerpo y la cabeza; si no, solo por arriba; si no se puede ninguna, se busca otro sitio.
  - El lado izquierdo/derecho era al azar (la mitad de las veces se asomaba contra la pared): ahora siempre hacia el borde libre.
  - De costado se exige que la pared tape toda la cabeza (antes valian paredes mas bajas y se veia la cabeza por encima).
  - El cuerpo se corre al asomarse: se comprueba que ahi no haya bloques.
- Los de arbol (`peek1/2`, `vida_asoma`, `grip`) no cambian.
- Aproximacion: no se pudo probar en el juego.

## Tanda 59
- Texturas "bugueadas" (ej. la cabra malvada: manos en circulo, piernas en rombos, cabeza y piezas descolocadas): casi todos los modelos (117 de 122) son planos de grosor 0 con cara delantera y trasera en el mismo plano. GeckoLib dibuja por defecto sin ocultar caras traseras (`entityCutoutNoCull`), asi que se veia el dibujo encimado con su reflejo (o con el dibujo de la espalda). Ahora `StalkerModel.getRenderType` usa `entityCutout` (oculta la cara trasera, como en Bedrock). La Verity sigue igual por su malla propia.
- Comprobado con el codigo de GeckoLib 4.4.9: las caras estan bien orientadas para esto, y con el giro hacia la camara del addon (`twx_mirar ... .yz`) la cara que queda de frente es la correcta.
- Aproximacion: no se pudo ver en el juego; si algun stalker se ve de espaldas o desaparece desde un lado, avisa cual.

## Tanda 60
- La mascota se multiplicaba: en creativo el juego devuelve el item tras usarlo, asi que `st.shrink(1)` no lo gastaba y cada clic sacaba otra mascota. Ahora al ponerla el item se quita de la mano (`setItemInHand(EMPTY)` / devolver `EMPTY`), tambien en creativo.
- "Agarrar" ignora un segundo clic sobre una mascota ya recogida.
- Aproximacion: si en supervivencia tambien se duplicaba, dime como lo haces paso a paso.

## Tanda 61
- Celular: con la tanda 57 se vio que el video arranca (sale "Video N iniciado" y el audio) pero no se dibuja nada (ni el texto gris): el evento de dibujo de la GUI de Forge no esta pintando el celular. Ahora, si en un cuadro no se dibujo por `RenderGuiEvent.Post`, se dibuja con un respaldo propio al final del cuadro (`RenderTickEvent` + proyeccion de GUI propia), sin depender de ese evento.
- Diagnostico: a los 2 s sale en la barra de accion "dibujo: GUI X / respaldo Y" (cuantas veces se dibujo por cada via).
- Aproximacion: no se pudo probar en el juego.

## Tanda 62
- `stalker_door`: al mirarlo se activaba la animacion de "alcanzar" pero nunca se abria el bloque de la puerta (metia el brazo con la puerta cerrada). Ahora el spawner le pasa la puerta (`setDoorPos`), al activarse la abre y al terminar la animacion la cierra.
- Mientras esta afuera no puedes usar puertas (es del addon, "GO OUTSIDE"); ahora al intentarlo sale "La puerta no se abre..." para que no parezca un bug.
- Aproximacion: no se pudo probar en el juego; el addon original no esta en el repo para confirmar si dejaba la puerta abierta al final.

## Tanda 63
- Jumpscares pegados a la camara: la camara (armor stand) y el stalker se movian por separado desde el servidor (20 veces/s) y el cliente suavizaba cada uno a su manera; ademas la carta plana solo giraba en horizontal. Por eso el susto se desfasaba, se ladeaba al mirar arriba/abajo y dejaba de mirarte.
- Ahora el servidor manda la posicion y el giro del stalker RELATIVOS a la camara (`StalkerEntity.setCamLock`, dato sincronizado aparte) y el cliente lo dibuja con la rotacion real de la camara de cada cuadro (`StalkerRenderer.renderLocked`): queda fijo en pantalla y mirandote. Vale para los jumpscares de escena y los propios (OJS).
- Aproximacion: no se pudo probar en el juego.

## Tanda 64
- "Come with me" (`stalker_goat_window`) casi nunca salia: solo buscaba ventanas de EXACTAMENTE 1x1 (un solo cristal sin otro alrededor) y en casas normales no hay, asi que reintentaba cada 5 s sin encontrar sitio. Ahora sigue prefiriendo una 1x1, pero si no hay usa una de 1x2, 2x1 o 2x2 (`ScareProfile.fallbackSizes`).
- Sale solo de forma natural cada 7.5-15 min si no hay otro stalker activo; para probarlo: `/twixxel event stalker_goat_window` cerca de una ventana (a 12 bloques o menos, con hueco detras del cristal).
- Aproximacion: no se pudo probar en el juego.

## Tanda 65
- Stalkers de ventana: antes elegian el lado del cristal solo al aparecer. Ahora, mientras esperan (antes de activarse), cada medio segundo revisan de que lado esta el jugador: si estas afuera se ponen adentro y si entras a la casa se pasan afuera, siempre pegados al cristal y mirando hacia el (`StalkerEntity.windowSide`). Las grietas/sangre del cristal pasan a la cara que ve el jugador. Tiene medio bloque de margen para no temblar si estas justo en la pared, y solo cambia si al otro lado hay sitio.
- Aproximacion: no se pudo probar en el juego.

## Tanda 66
- "No se pudo iniciar" en los stalkers de ventana (`run_window`, `smiler_ventana`, etc.): cada uno pedia una ventana de tamano EXACTO (casi todos 2x2) y ademas solo probaba la mas cercana. Ahora todos prueban primero su tamano, luego sus tamanos de respaldo y al final cualquier ventana de 1x1 a 3x3; y prueban todas las ventanas cercanas (de la mas cercana a la mas lejana) hasta encontrar una con sitio al otro lado.
- El mensaje de `/twixxel event` dice el motivo: "no hay ninguna ventana de cristal (de 1x1 a 3x3) a 12 bloques" o "hay ventana, pero al otro lado del cristal no hay sitio libre (2 de alto)".
- Aproximacion: no se pudo probar en el juego; en ventanas mas grandes o mas chicas que la original el stalker puede verse algo distinto.

## Tanda 67
- Mascotas que "cambiaban" al agarrarlas: la correspondencia mascota -> item -> mascota esta bien (mascota2 -> pet2 -> mascota2, etc.). Lo probable: el menu de la mascota son botones en el chat y los viejos seguian funcionando, asi que un "[Agarrar]" de un menu anterior agarraba a OTRA mascota (por ejemplo Mascot 1). Ahora solo sirve el ultimo menu que abriste (un boton viejo avisa "Ese menu ya no sirve") y el boton dice el nombre: "[Agarrar a PET 2]".
- Aproximacion: no se pudo probar en el juego; si sigue pasando usando el ultimo menu, avisa con los pasos exactos.

## Tanda 68 — addon nuevo: Sunny's Inspiration 7.6.6
- Recursos de la 7.6.6 convertidos con `tools/convert_addon.py` (arreglado para los `render_controllers` con condicion de addons nuevos): 208 entidades (96 nuevas), 182 modelos, 334 sonidos, animaciones y texturas actualizadas. Las 96 nuevas ya existen en el mod (con su huevo) pero todavia SIN su comportamiento: se portan en las siguientes tandas.
- Se conservan `mascota7` y `stalker_observer` (no estan en la 7.6.6 pero el mod las usa), los 12 modelos que usa el codigo (jumpscares, cama, observer...) y los textos/sonidos que se habian agregado a mano (armarios, peluche de la Verity, etc.).
- Avisos: falta `twx_pm2_red.png` (paga_o_muere2) y `tejado_grieta` usa las grietas de bloque de vanilla (destroy_stage_0..9); se resuelven al portar esos eventos.

## Tanda 69 — jumpscares de la 7.6.6 (G1)
- 8 escenas nuevas en `data/twixxel/jumpscares.json`, sacadas de la tabla `Qo` del addon con `tools/extract_jumpscares.py` (evalua los literales con node): `vendado`, `doctor`, `creador`, `boiled`, `sangre`, `amarilla`, `estrella` y `run_evil` (copia del `run`). Tambien se actualizo `run` a la version 7.6.6 (86 ticks, golpe con el cuello torcido).
- Cada escena puede llevar `"ent"`: la entidad que hace de titere (`js_vendado`, `js_doctor`, `js_creador`, `js_boiled`, `js_sangre`, `js_amarilla`, `js_estrella`, `js_run_evil`, `js_run`). Sin `ent` se usa la entidad `jumpscare` de antes. Usan el mismo pegado a la camara de la Tanda 63 (`setCamLock`).
- Que stalker usa que escena (`JumpScare.modelOf`, igual que `s3()` del addon): `vendado_*` -> vendado, `doctor_nowhere*` -> doctor, `creador`, `boiled`, `criatura_sangre` -> sangre, `criatura_amarilla` -> amarilla, `estrella_ojo` -> estrella y **`stalker_evil` -> run_evil** (antes era `evil`). Los eventos nuevos solo tienen que llamar `JumpScare.kill(jugador, stalker)` o `JumpScare.kill(jugador, "creador")`.
- Fundidos de color de verdad: el `camera fade` del addon ahora es una capa de color en el HUD (paquete `Net.Fade`, `HudClient.fade`) en vez de Blindness; vale para todas las escenas (los destellos rojos del boiled/sangre/estrella se ven rojos). Al terminar la escena hay un fundido negro de 0.3 s como en el addon.
- `"stop"` en la escena: sonidos que se cortan 30 ticks despues (el boiled corta `boiled_aparece` y `js_screamer`).
- Los titeres que quedaran guardados (cerrar el mundo en mitad del susto) se borran al cargar.
- Prueba: `/twixxel jumpscare <escena>` (sugiere todas: `vendado`, `doctor`, `creador`, `boiled`, `sangre`, `amarilla`, `estrella`, `run_evil`, `run`...) o con el id del stalker (`/twixxel jumpscare criatura_amarilla`, `/twixxel jumpscare stalker_lc` para un OJS). Opcional `[jugador]`. Te mata al final, como un jumpscare de verdad.
- Aproximacion: el addon 7.6.6 aleja y agranda el titere cuando queda a menos de 2.4 bloques de la camara (truco para el plano cercano de Bedrock); no se porto porque en Java el titere pegado a la camara no se corta y alejarlo lo meteria en las paredes. Las escenas `goatevil`, `goat`, `screamer` y `vida` tambien cambiaron en la 7.6.6 (y `goat`/`run_sueno` usan titeres propios `js_goat`/`js_run_sueno`), pero no son de este grupo: siguen como estaban. No se porto el programador por rotacion. No se pudo probar en el juego.

## Tanda 70 — perseguidores simples de la 7.6.6 (G2)
- 9 stalkers nuevos con comportamiento, todos como perfiles de `FieldProfile` (espera -> mirada/cerca -> pasos previos -> persecucion -> jumpscare), con los tiempos, sonidos y valores de `fase` del `main.js`:
  - `creador`: afuera, a 30-45 bl; mirarlo 2 s (o a 5 bl) -> "<El Creador> Hola" (fase 1, 50 t), se dobla (fase 2, 34 t: oscuridad 64 s, crujidos, temblor) y te persigue 60 s (fase 3, `creador_chase`, barra "NO DEBISTE SALUDAR.. Esta a N bloques", oscuridad cada 10 s); al acabar "vete" (fase 4).
  - `boiled`: afuera, a 14-26 bl, con `boiled_aparece`; a 2.5 bl truena 52 t (5 crujidos con temblor) y te persigue 32.5 s (vel 0.32); "vete" fase 3.
  - `criatura_sangre`: mirarla 3 s o a 2.5 -> voz + chat "la humanidad no sirve..." 6 s y te persigue 43 s con el titulo "CORRE LEJOS DE MI". Calcula `twixxel:anim` como el addon.
  - `criatura_amarilla`: mirarla 5 s o a 5.5 -> crujidos 54 t y te persigue 43 s ("CORRE", voz `hello_run` cada 5 s, grito de cabra si gatea o va bajo techo, cada 8 s como minimo).
  - `estrella_ojo`: mirarla 5 s o a 3 -> voz "No debiste verme" y te persigue 46 s con oscuridad cada 2 s.
  - `stalker_screamer2`: "Te sientes vigilado por alguien..."; mirarla 1 s o a 4 -> grito (fase 1, 70 t) y te persigue a oscuras hasta que acaba el grito repetido (772 t en total); jumpscare `screamer`.
  - `stalker_atras`: musica + "CORRE" + "Correr no te servira de nada"; al segundo aparece 10 bl detras y te persigue 25 s como el RUN (fase 2, gatea/escala con las fases 6/7), pasos cada 107 t; jumpscare `run`.
  - `stalker_crack1` / `stalker_crack2`: flotan a 1 bl del suelo a 6-11 bl en cualquier direccion con un crujido; mirarlo 3 s o acercarte a 2 -> `js_crack2`, oscuridad 10 s + ceguera 2 s y desaparece (vida 5 min).
  - `the_locust`: ahora tambien sale en el overworld (afuera, a 25-40 bl): a 5 bl se dobla (fase 5, 48 t) y te persigue 28 s (`locust_chase`, pasos de arana); mata con su OJS. El del sueño 3 no cambia.
- Aparicion natural con el programador de siempre (un stalker a la vez), tiempos del addon: creador 10-20 min, boiled 30-45, sangre 45, amarilla 20-35, estrella 45, gritante 2 45, atras 40-45, crack1 10-15, crack2 15-30, locust 30-45. Configurables en el item (claves `creador`, `boiled`, `sangre`, `amarilla`, `estrella`, `screamer2`, `atras`, `crack1`, `crack2`, `locust`).
- `FieldProfile` nuevo (sirve para los siguientes grupos): `speed` (velocidad del addon, relativa a 0.2806 = la de la config), `distBar`/`distPre`, `title`, `textEvery`, `darkEvery`/`darkLen`, `clearDarkEnd`, `outsideOnly`, `overworldOnly`, `floatY`, `stopSounds`, `spawnText`, `gazeDecay`, `vanishBlind`, `leaveProp`/`leaveVal`/`leaveTicks` (animacion "vete"), `leaveFar`, `smoke`, `footstep`, `crawlSound`; y en `Step`: `dark`, `shake`, `crackShake`, `chat`, `title`.
- Arreglo: las entidades 7.6.6 con `alto` 0-9 (cabra, spotted, hello...) recibian `alto=1` al perseguir y se agachaban; ahora `alto`/`techo` se calculan como en el addon (altura libre). Las viejas con `alto` 0/1 siguen igual.
- Prueba: `/twixxel event <creador|boiled|criatura_sangre|criatura_amarilla|estrella_ojo|stalker_screamer2|stalker_atras|stalker_crack1|stalker_crack2|the_locust> [jugador]` (necesita pasto/tierra/arena cerca, salvo atras).
- Aproximacion: el humo negro es humo de vanilla; la mirada usa alturas fijas (en los gigantes tambien la cara, a 5.3 bl); el anuncio del atras se ve 1 s quieto detras de ti (en el addon aparece al segundo); los sonidos "aparece" se cortan al activarse; no se porto la rotacion fija de 90 min ni las peleas Creador/Vendado y Locust/Boiled (G9). No se pudo probar en el juego.

## Tanda 71 — El Vendado y Doctor Nowhere de la 7.6.6 (G3)
- **El Vendado** (6 variantes, prop `estado` 0-12 del addon: IDLE, GRITO, CORRER, HUNDIR, COLGADO, SUSTO, SALIR, CAMINAR, OCULTO, CONGELADO, GIRO, VENTANA, GOLPEA), con los tiempos y sonidos de `main.js`:
  - `vendado_griton` (perfil de campo): a 24-32 bl, sale (40 t); mirarlo 3 s o acercarte a 12 -> grito (huesos + golpe, temblor, nausea 6 s, lentitud) y te persigue 40 s.
  - `vendado_parpadeo`: a 26-32 bl; cada 4 s, si lo ves, parpadeas (ceguera + puerta) y aparece 4 bl mas cerca con una pose al azar; a 2.5 te mata. Si no lo ves 8 s: "...te encontrare" y se hunde. Max 2 min.
  - `vendado_atras`: 3 bl detras ("No te des la vuelta..."); cada vez que lo miras se esconde 5-10 s y vuelve mas cerca ("Mas cerca..." / "Ya casi..." / "No mires..."); a la 3.a te mata; a los 40 s "Cobarde..." y se va.
  - `vendado_colgado`: pegado a un techo de 3+ bloques; si pasas debajo o lo miras 4 s (gira 34 t con crujidos) cae: grito y, si estas a menos de 2.6, te paraliza, ciega y quita 12 de vida; luego te persigue 25 s.
  - `vendado_imitador`: a 16-22 bl congelado; solo se mueve cuando tu te mueves y te escribe en el chat con tu nombre; si te quedas quieto 10 s "que aburrido..." y se va; a 1.5 te mata.
  - `vendado_ventana` + `stalker_glass_crack_vd`: por fuera de una ventana 2x2; mientras la miras golpea el cristal (grietas a 20/50/80 t), a 105 t lo rompe, entra y te persigue 45 s; si nadie mira en 2 min se va.
  - Persecucion comun: `vendado_chase`, barra "Esta a N bloques de ti" / "ESTA MUY CERCA DE TI" (a menos de 10), crujidos sueltos, vel 0.3, mata a 1.6 (jumpscare `vendado`), al acabar se hunde (estado 3, 4 s) con humo.
- **Doctor Nowhere**: `doctor_nowhere_ventana` se asoma por una ventana 2x2 estando tu dentro; mirarla 6 t -> voz + "<Doctor Nowhere> Sal afuera", deja una grieta (`stalker_glass_crack_vd`, 3 min), se asoma y se va. Quedas marcado 3 min: si sales afuera aparece `doctor_nowhere` a 18-26 bl con `doctor_espera`; a 5 bl se dobla (huesos, temblor) y te persigue 65.6 s ("VEN AQUI", `vendado_chase` + `smiler_chase` cada 308 t); mata a 1.7 (jumpscare `doctor`). Se va si pasan 60 s o te alejas 80 bl.
- Natural (programador de siempre, un stalker a la vez): vendado 6-10 min la primera vez y luego 8-15 (variante al azar con sitio; la de ventana solo si estas dentro), doctor 15-30 min (dentro de casa con ventana 2x2). En el addon los dos estan en la rotacion fija de 90 min; aqui no. Claves del item de config: `vendado`, `doctor`.
- Prueba: `/twixxel event <vendado|vendado_griton|vendado_parpadeo|vendado_atras|vendado_colgado|vendado_imitador|vendado_ventana|stalker_glass_crack_vd|doctor_nowhere_ventana|doctor_nowhere> [jugador]` (`vendado` = variante al azar; `stalker_glass_crack_vd` = la de ventana). Los huevos tambien arrancan el evento junto al jugador mas cercano.
- APIs nuevas: `VendadoEvent.start/startRandom/any`, `VendadoEvent.lookingWin(jugador, ventana)` ($S del addon), `DoctorEvent.startWindow/marked`, `StalkerEntity.toChaser(perfil, jugador)` (un titere pasa a perseguidor), `hasFieldProfile()`, `smokePuff()` publico, `FieldProfile.vendadoChase(ticks)`; campos de `FieldProfile`: `introTicks/introProp/introVal/introSound` (entrada), `waitAmb/waitAmbEvery`, `nearBarDist/nearBar`, `titleEvery`, `leaveSound`, `randSounds/randFirst/randMin/randMax`; en `Step`: `nausea`, `slow/slowAmp`.
- Aproximacion: "afuera" del doctor = `Houses.isInsideHouse` falso; el humo es humo de vanilla; los titeres se mueven a saltos (teleport) como en el addon; el doctor y el griton salen solo sobre pasto/tierra/arena; la lentitud "255" del colgado es nivel 10; no se porto la pelea Creador contra Vendado (G9). No se pudo probar en el juego.

## Tanda 72 — los que se asoman de la 7.6.6 (G4)
- `stalker_peek3`: tercera imagen quieta tras un arbol, mismo codigo que peek1/peek2 (`PeekProfile` STATIC, cara a 2.1 bl). Natural 1-5 min, como peek1/2.
- `stalker_observado` ("Te sientes observado", `ObservadoEvent`): se esconde tras un arbol o una columna de 2+ bloques a unos 8 bl (prefiere arboles) en 3 modos: **lado** (fase 1 asoma y se corre al costado, 2 crack), **arriba** (3/4/5, prop `baja`) y **cabeza** (6/7/8). "Te sientes observado..." a los 2 y 50 t. Mirarlo 4 t -> crujido `run_crack` y se mete detras. Si alguien se acerca a 2 bl -> oscuridad 5 s + ceguera + `watcher` y desaparece. Si lo rodeas busca el otro lado del mismo bloque (o se va). Sin mirarlo, se va a los 60 s. Natural: 5 min fijos.
- `vigilante6` (`Vigilante6Event`): media cabeza del stalker de los suenos asomada por encima (modo 3) o colgando por debajo (modo 4) del borde de un bloque a 5-16 bl. Entra en 16 t con `v6_music`; mirarlo 3 s seguidos -> corta la musica y se va en 14 t; acercarte a 2.3 -> oscuridad 5 s + ceguera 2 s; al acabar la musica (17 s) se va. Humo al entrar y salir. Natural 1-5 min.
- `silent_door` / `silent_door2` + sus manos (`SilentDoorEvent`): puerta con una ventana 1x2 al lado (la 2 tambien 2x2). Sube por fuera de la ventana, abre la puerta y mete media mano por el hueco; la cara te sigue (`yaw_rel`/`pitch`). Musica `silent_door` en bucle cada 340 t. Te empuja si te acercas a menos de 2 bl (y te regresa si insistes). Mirarlo (cara o mano) 5 s (la 2: 2 s) -> corta la musica, saca la mano, cierra la puerta y se va hacia atras y abajo. La 2: "Dejame entrar..." con voz a los 30 t, abre a los 118, mano a los 175; si sales afuera hasta 10 s despues: oscuridad 10 s, "No debiste salir..." y a los 3 s la cabra aparece a 20 bl con su grito y te persigue. Natural (dentro de casa): 10-20 min y 10-15 min.
- Todos entran en el programador de siempre (un evento a la vez; los titeres van a `StalkerEntity.ACTIVE`) con los tiempos del addon. Claves nuevas del item de config: `observado`, `vigilante6`, `silent_door`, `silent_door2`. Arreglo: la clave `peek` ahora si vale para peek1/2/3 (alias).
- Prueba: `/twixxel event <stalker_peek3|stalker_observado|vigilante6|silent_door|silent_door2> [jugador]`. Los huevos de observado, vigilante6 y silent door arrancan el evento junto al jugador mas cercano (buscan cerca del huevo).
- Aproximacion: la busqueda del observado es una sola pasada por la zona (~29x29 columnas) cuando toca aparecer; la del silent door (25x25x7) tambien, solo al aparecer (reintento cada 10 s). "Dentro de casa" = `Houses.isInsideHouse`. La cabra de la silent door 2 usa la persecucion normal de `stalker_goat` (en el addon `__twxGoatHole(p,false)` tambien es la persecucion normal, sin gatear). La linea de vista del vigilante6 y del observado sigue la del addon (cristal no tapa en el observado). No se porto el aturdido por armas (G11). No se pudo probar en el juego.
- APIs nuevas: `ObservadoEvent.start(jugador, posHuevo|null, natural)`, `Vigilante6Event.start(jugador, natural)`, `SilentDoorEvent.start(jugador, v2, natural)` (y `active()` en las tres); `EvUtil` (paquete `event`): sonidos `stalker.*`/`twixxel.*`, `stop`, `bar`, `dark`, `blind`, `free`, `ease`, `lerp`, `move`, `nearest`.

## Tanda 73 — lugares especiales de la 7.6.6 (G5)
- `stalker_boybath` (`BoyBathEvent`): aparece a 16-28 bl (detras o a los lados) con `boybath_aparece` cada 270 t. Solo camina (fase 1, 0.17 bl/t) cuando nadie lo mira; mirado se queda quieto (fase 0) y acumula la mirada: a los 160 t "NO ME MIRES" y dash de 140 t (fase 2, 0.42) con `boybath_chase` (3 veces) + `boybath_grito`. Si te toca (1.5 bl) hace su jumpscare propio (fase 3: camara fija, se te viene encima, fundido a negro a los 28 t) y mueres a los 34 t. Vida 3000 t (9000 con musica).
- `stalker_boybath_ventana` + `stalker_glass_crack_bb`: dentro de casa con ventana 2x2. "Te sientes observado..."; mirar la ventana 4 t -> sube por fuera (30 t), grita (fase 4, o 5 si es panel) y agrieta el cristal a 66/132/198 t; a los 264 lo rompe, entra y te caza (0.3 bl/t, con musica).
- `stalker_ice` + `stalker_ice_crack` (`IceEvent`): solo si llevas 2 min sobre hielo (se reinicia tras 10 s fuera). El RUN bajo hielo 2x2 a 1.6-5 bl (fase 3), barra "Mira abajo tuyo"; mirarlo 10 t -> grietas a 1/30/60 t, a los 92 rompe el hielo (lo vuelve aire), sale (fase 1, `ice_sale`), se arrastra y a los 124 t es el RUN normal (crack del cuello). Si rompes tu el hielo sale antes.
- `stalker_hole_goat` (`HoleGoatEvent`): buscador nuevo de pozos con escaleras de mano (bP del addon). La cabeza de la cabra asoma por el borde de arriba (pitch 55) con `hole_music`; fases 1/2/3 a 172/332/392 t y se va a 426. Si te acercas antes: oscuridad + ceguera 10 s.
- `stalker_run_escondidas` (`EscondidasEvent`): a 12-22 bl delante, quieto. A 7 bl: voz `esc_voz` y cuenta de 21 s (chat + barra). Los escondidos (cama/armario) reciben "No te encontre..."; si alguien no se escondio, el RUN aparece en su sitio y lo persigue.
- `stalker_alcantarilla2` (`Alcantarilla2Event`): trampilla en el piso con hueco a 1-10 bl. La abre, asoma (fase 1) con `alc2_music`, mano a los 170 t (fase 2). A 4.5 bl te agarra y te mete (jumpscare del RUN). Al acabar la musica: down/out/lunge (pega 3 y empuja)/rise (fases 3-6) y RUN normal persiguiendo. La trampilla queda bloqueada.
- `run_poste_asoma` + `run_poste` + `run_poste_mano` (`RunPosteEvent`): RUN gigante asomado tras un tronco o columna de 3+ bloques a 10-26 bl. Mirarlo 3 s (o acercarte a 4) -> crack y te persigue (0.38 bl/t, `run_poste_grito` cada 459 t, rompe bloques si se atasca). Si estas dentro va a una ventana 2x2, la rompe y mete el brazo buscandote (27-128 t), luego entra. Mata a 2.4 bl (o la mano a 1.4) con `JumpScare.kill(p, "stalker_run_sueno")`. Se va a 110 bl o a los 240 s.
- Natural (programador de siempre; mientras dura uno no sale otro): boybath 12-18 min, ventana 15-25, ice 8-12 (+2 min sobre hielo), hole_goat 8-12, escondidas 20-30, alcantarilla2 1-5, RUN del poste 49 min (solo overworld). Claves nuevas del item de config: `boybath`, `boybath_ventana`, `ice`, `hole_goat`, `escondidas`, `alcantarilla2`, `asomado2`.
- Prueba: `/twixxel event <stalker_boybath|stalker_boybath_ventana|stalker_ice|stalker_hole_goat|stalker_run_escondidas|stalker_alcantarilla2|run_poste_asoma> [jugador]`. Los huevos arrancan el evento junto al jugador mas cercano (ice/alcantarilla2/poste buscan cerca del huevo).
- Aproximacion: el boybath se mueve con `ChaseNav` (el A* del addon) y no rompe puertas; la camara del jumpscare del boybath se fija teletransportando al jugador (no hay `camera set free`); el humo negro es humo de vanilla; el RUN de la alcantarilla 2 entra a la persecucion normal sin crack (en el addon entra al final del crack); la rotura de pared del RUN del poste son solo sonidos de madera (como el addon, entra por la ventana rota). No se porto el aturdido por armas (G11). No se pudo probar en el juego.
- APIs nuevas: `EvUtil.solid/stand/ground/standAt/sight/at/near/smoke/breakAll`; `BoyBathEvent`, `IceEvent`, `HoleGoatEvent`, `EscondidasEvent`, `Alcantarilla2Event`, `RunPosteEvent` (todos con `start(...)` y `active()`). `ChaseNav` sirve tambien para titeres con guion (`new ChaseNav(e).tickChase(p, vel, 0)`).

## Tanda 74 — puertas, brazos y arrastres de la 7.6.6 (G6)
- `stalker_run_toca` (`RunTocaEvent`): busca una puerta doble 2x2 a 7-100 bl (buscador nuevo `DoubleDoors`, repartido en ~40 ticks). El RUN se pone por fuera, al lado, y toca (fase 1/2 cada 168 t, `run_toca_puerta`; lejos se oye bajito). Sus puertas no se abren ("La puerta no se abre..."); si pasas al otro lado cambia de lado. A 5 bl (tras 168 t): no te puedes mover, abre las puertas, se asoma girando (fase 3) y a los 12 t "te estoy viendo" (voz + chat); a los 72 t se echa atras (fase 4) y se va con 11 s de oscuridad + ceguera.
- `stalker_run_puerta2` (`RunPuerta2Event`): mismo buscador (12-100 bl), toca detras de la puerta. Tras 168 t, si estas a 10 bl, miras la puerta 1 s o abres una hoja: rompe las puertas (golpe + temblor), agacha (3), entra (4), te mira (5), huesos con crujidos (6) y sale el RUN normal persiguiendo. Se va si nadie viene en 60 s.
- `dontcry` + `dontcry_mano_corta/larga` (`DontCryEvent`, `dontcry_door.js`): puerta doble 2x2 con pared al lado a 1-20 bl; toca cada 70 t. Si alguien mira la puerta (o la abre) la abre, asoma cabeza y cuello y pone la mano en la pared (corta o larga segun la distancia). Zoom a FOV 52 y los que lo vieron no se pueden mover mientras suena `dontcry_saw` (171 t); luego se va de lado (`dontcry_run`). Si hay ventana 2x2 cerca: pasos hacia ella y la cabra malvada de la ventana (`stalker_goatevil_window`); al romperla no persigue: oscuridad + `dontcry_grace`.
- `stalker_run_mano` + `_brazo` + `_doblada` + `_seg` (`RunManoEvent`): dentro de casa, ventana 2x1 con una puerta a 1-3 bl de pared. Espera (2 min); si miras la ventana o te acercas a 8 bl sube (`asomandome`), abre la puerta (50 t), se le tuerce el cuello (60 t, `puertas_crack`) y estira el brazo por la puerta. A 2 bl del brazo te agarra: acostado, primera persona, te arrastra afuera con el brazo estirado por segmentos (`BrazoSeg`) -> jumpscare del RUN. Otro jugador te suelta con 4 golpes a la mano/brazo. A los 413 t (o al soltarte) entra el RUN con crack. No deja acercarse a 2 bl. Sin ventana (huevo/comando) aparece delante de ti.
- `stalker_sueno2` (huevo) + `sueno2_cabeza` + `sueno2_mano` (`Sueno2Event`): ventana 2x1 o trampilla a 3-9 bl (mejor con puerta al lado). La cabeza sube con `atras_musica` y "¿Por qué te escondes?"; te empuja si te acercas; a los 60 t abre la puerta/trampilla (o rompe el otro cristal) y la mano avanza; si te toca te jala (primera persona, 18 t) -> jumpscare del stalker de los sueños. A los 514 t recoge la mano y se va.
- Natural (programador de siempre; mientras uno esta en marcha o buscando no sale otro): run_toca 5 min, run_puerta2 20, Don't Cry 15-20, run_mano 10-20 (dentro de casa), sueño 2 30. Claves nuevas del item de config: `run_toca`, `run_puerta2`, `dontcry_door`, `run_mano`, `sueno2` (`StalkerConfig.ALIAS` ahora usa `Map.ofEntries`).
- Prueba: `/twixxel event <stalker_run_toca|stalker_run_puerta2|dontcry|stalker_run_mano|stalker_sueno2> [jugador]`. Los huevos arrancan el evento junto al jugador mas cercano (run_toca/puerta2 buscan a 16 bl del huevo, Don't Cry a 10).
- Aproximacion: "no moverse" es lentitud 10 + salto negativo (no hay inputpermission); la pose del arrastre es `Pose.SLEEPING` como el arrastre de la Tanda 47; la cabra de Don't Cry es el `ScareProfile` de la ventana de siempre (mira 12 t para activarla) con el seguimiento cambiado por la oscuridad; el texto "Me hiciste enfadar" del sueño 2 no se porto porque en el addon nunca se llama; la mirada a la ventana del run_mano no mira paredes (igual que el addon). No se pudo probar en el juego.
- APIs nuevas: `DoubleDoors.search(level, centro, radio, dyMin, dyMax, callback)` (pares de puertas, repartido en ticks, salta secciones sin puertas) y `busy()`; `RunTocaEvent.lugar/golpes/callar/humo` (paquete); `BrazoSeg` (mano + segmentos cada 1.5 bl, para la cabra de G7); `Net.view(jugador, fov, cam)` (zoom de evento y primera persona; `ZoomClient.eventFov`, `HudClient.firstPerson`); `StalkerEntity.onFollow` (un evento reemplaza el followUp de un ScareProfile); `CommonEvents.retryLater(id, ticks)` (busquedas asincronas); `EvUtil.hold/unhold/door/doorOpen/place/looking`.

## Tanda 75 — la cabra de la 7.6.6 (G7)
- `goat_cabeza` + `goat_mano` + `goat_mano_lado` + `goat_mano_larga` (`GoatManoEvent`): sin reloj propio. Durante una persecucion de la cabra, si estas dentro de casa y a 2.6 bl o menos de una ventana 2x2, 50 % (una tirada por persecucion): la cabra desaparece y se asoma en la ventana con la mano de lado y "HOLA". Mirarla 10 t -> grietas a 6/14/22 t y rompe el cristal a los 30 t; la mano te busca por la casa (hasta 500 t), si pasa a 1.5 bl se estira (6 t) y te jala por la ventana (18 t) -> jumpscare de la cabra. Si no la miras en 30 s o te alejas 16 bl, se va. El modelo de la mano cambia segun la fase y el largo (lado / larga si mide mas de 2.6 / normal).
- `goat_bed` + `goat_cama_huevo` (`GoatBedEvent`): 25 % cada noche al tocar la cama (una tirada por noche, antes que el RUN de la cama). Toques: "Sientes que hay algo bajo tu cama" / "Deberia salir de aqui" / "Mira tu cama" + voz `goatcama_voz`. Sale de debajo de la cama (asoma 30 t, gatea 70 t, se para 24 t), se cambia por la cabra normal con huesos (fase 15, 82 t): aura negra, `tsin_run_sfx`, temblor, lentitud, nausea y "RUN"/"CORRE" que crece; despues te persigue. Esa noche ya no se puede dormir. El huevo pone la proxima vez al 100 % (cama a 12 bl).
- `closet_puerta` + `closet_mano` + `cabra_closet_huevo` (`ClosetGoatEvent`): al meterte en un armario, 10 % (si no hay otro evento): "Sientes que hay algo en tu closet, no te puedes meter", voz `closet_voz` (30 t), se abre con la puerta de su madera (122 t), sale la mano (166 t, `closet_grace`), luego dos manos y la cabra sale del armario (grito, golpe, puerta) y te persigue a los 672 t. El armario se cierra solo despues y no se puede romper mientras tanto. El huevo pone la proxima vez al 100 % (armario a 12 bl).
- `tejado_grieta` + `cabra_tejado_huevo` (`RoofGoatEvent`): se suma el tiempo bajo techo de madera (overworld, guardado en el jugador). A los 40 min la cabra camina sobre el techo (200 t, pasos de madera), lo agrieta 0-9 cada 14 t con astillas y temblor creciente, rompe 2x2 bloques de madera (340 t), cae dentro, voz `tejado_voz` + "Estar adentro no te salvara" y te persigue a los 445 t. Clave nueva del item de config: `cabra_tejado` (minutos dentro de casa).
- Todos bloquean el programador mientras duran (los textos de la cama y la espera del armario tambien, como `xt()` del addon); bed/closet/tejado no salen si hay otro stalker o evento en marcha (`CommonEvents.anyBusy()`).
- Prueba: `/twixxel event <goat_mano|goat_bed|cabra_closet_huevo|cabra_tejado_huevo> [jugador]` (goat_mano necesita una ventana 2x2 cerca; goat_bed empieza ya en el 3.er toque con la cama mas cercana o frente a ti; closet usa el armario mas cercano a 12 bl; tejado necesita techo de madera encima). Los huevos hacen lo del addon.
- Aproximacion: las grietas del techo son las de vanilla puestas con `destroyBlockProgress` sobre los 4 bloques (la entidad `tejado_grieta` no se usa; su textura ahora apunta a `minecraft:block/destroy_stage_N`, `StalkerDef` acepta texturas `ns:ruta`); el aura negra (`tsin_roar`) es humo + tinta de vanilla; la persecucion final de la cabra de la cama es la normal (sin la variante "tsin"); la cabra del armario sale con la animacion agachada (fase 5) y `alto` calculado; la mano de la ventana es una sola entidad como en el addon (no usa `BrazoSeg`); el bloqueo de "no puedes dormir esta noche" y el 100 % de los huevos no se guardan al cerrar el mundo. No se pudo probar en el juego.
- APIs nuevas: `CommonEvents.anyBusy()`, `GoatManoEvent.near2x2(jugador, dist)` (ventana 2x2 mas cercana), `GoatManoEvent.eo` (polvo rojo), `GoatBedEvent.alto(cabra)` / `aura(nivel, cabra)`, `ClosetGoatEvent.intenta(...)` (gancho en `BedHide.enterArmario`), `RoofGoatEvent.madera(estado)`.

## Tanda 76 — peleas con despiece de la 7.6.6 (G8)
- `pelea_desc` + `pdesc_goat` + `pdesc_goatevil` + `pdesc_unknown` + `pdesc_limb` (`PeleaDesc`): **la cabra contra el Desconocido**. La cabra en el ancla y el Desconocido a 6 bl (de lado, mirando tu). Gritan a los 12 t; a los 55 t la cabra se transforma y a los 85 t es la cabra malvada (explosion, rugido de warden); el Desconocido ataca (122 t), la cabra embiste (128) y lo levanta (136); le arranca brazos y piernas a los 165/195/225/255 t (`pdesc_limb` con `parte` 0-3 sale volando con fisica, al caer pone `suelo` y deja charco; el cuerpo pierde la parte por la prop `sin`); lo lanza (285-300 t), ruge (320), "Eres el siguiente" + `goat_next_voice` (360) y se acaba a los 430 t. Lineas de tiempo transcritas tick a tick del `main.js`.
- `pelea_sufrimiento` + `psuf_cabra` + `psuf_victima` + `psuf_parte` (`PeleaSufrimiento`): **la cabra contra Nuestra diversion** (el gigante, a 9 bl). Voz `diversion_voz` y "Tu sufrimiento es nuestra diversion"; golpes a los 84/92/100/108/128/136 t, brazo (117), pierna y caida (145-153), lo levanta (170-185), mas partes (205/240) y la cabeza (276 t: la cabra la sostiene en alto chorreando hasta el final), el cuerpo cae (292), ruge (295), "Eres el siguiente" a los 330 t y fin a los 440 t.
- Cuando salen: la del Desconocido con el **10 %** de las apariciones naturales de la cabra (la cabra aparece delante y a los 30 t empieza la pelea; si el Desconocido te estaba persiguiendo, la pelea es junto a el), y con su propio reloj de **90 min** en el programador (la rotacion fija del addon; clave nueva `pelea_desc` del item de config; overworld, a 12-16 bl). La de la diversion empieza sola si una diversion y una cabra de verdad estan a 96 bl o menos (las quita). Mientras dura una no sale ningun otro stalker (`GoreFight.active()` en `CommonEvents`). Se acaba si no queda nadie a 96 bl.
- Prueba: `/twixxel event pelea_desc` (a ~14 bl delante) y `/twixxel event pelea_sufrimiento` (a ~18 bl delante). Los huevos `pelea_desc` y `pelea_sufrimiento` arrancan la pelea donde caen. Los titeres sueltos (`/summon`, guardados al cerrar) se quitan.
- Arreglo: la conversion de la Tanda 68 habia borrado el `partVis` (part_visibility) de `entity_defs.json`. Se restauraron las 8 reglas de antes (`stalker_goat`, `stalker_goat_door`, `stalker_goat_asoma`, `jumpscare`, `pelea_spotted`, `pelea_run`, `stalker_puertas_mano`, `stalker_door`), se agregaron las del despiece (`pdesc_unknown`, `psuf_victima` por bits de `sin`) y `crawl_head` oculta en `pdesc_goat`, `psuf_cabra`, `goat_bed`, `js_goat` y `stalker_goat_puerta`. Molang soporta `math.mod`. Los trozos se sincronizan cada tick.
- Aproximacion: la sangre (`twixxel:sangre_chorro/trozos/salpica/gota/charco`) son particulas de vanilla (polvo rojo, trozos de bloque de redstone, polvo que cae); la cabra que aparece antes de la pelea del Desconocido esta quieta 30 t (en el addon ya te perseguia); la pelea del Desconocido por la rotacion es un reloj de 90 min, no a un minuto fijo; el `camerashake` es el temblor del mod. No se pudo probar en el juego.
- APIs nuevas: `GoreFight` (base: eje `sr`, `snd`, `shake`, `blood(level, tipo, pos, dir, tam)` publico, `boom`, `fly`/`physics` de trozos, `siguiente()`; `GoreFight.active()`), `PeleaDesc.fromGoatSpawn/natural/command/ahead/around`, `PeleaSufrimiento.command`.

## Tanda 77 — otras peleas de la 7.6.6 (G9)
- `pelea_rg` + `prg_run` + `prg_parte` (`PeleaRG`): **el RUN contra la criatura gritante** (gana el RUN). El RUN (`prg_run`, prop `ph`) y la gritante de verdad (`stalker_screamer`, prop `pr`) a +-3.5 bl; posiciones de cada tick, las 4 partes que salen volando (`prg_parte` con `parte`/`pf`) y la sangre salen de las tablas del addon (`twxRG_TB/EV/RS/CS/PZ`), extraidas tal cual a `data/twixxel/peleas_g9.json`. Gritos, golpes de golem y crujidos en sus ticks; 336 t y se van con humo.
- `pelea_hello` (`PeleaHello`): **HELLO contra la gritante** (gana HELLO), con los `stalker_hello`/`stalker_screamer` de verdad como actores (prop `ph`) y la tabla `twxHG_TB`; la estampa dos veces (148/170 t), le rompe los huesos (196/208/220), la gritante desaparece (232), HELLO baila (272) y se va (300).
- `pelea_ansiedad` (`PeleaAnsiedad`): cada "te gusta la vida" nueva tiene un **10 %** (60-400 t despues, espera si esta preguntando) de que salga la **Ansiedad suicida** detras y se pelee con ella (prop `pelea` 1-4, crujidos a 65/80/95 t, golpes, la vida desaparece a 190 t); a los 230 t la ansiedad te persigue (abre la cabeza y su persecucion normal). El huevo pone una "te gusta la vida" donde cae.
- `pelea_gritante` (modo nuevo de `PeleaEvent`, `pelea.json`): la cabra contra la gritante de verdad (prop `pelea` = fase+1, maximo 6). Empieza sola si la gritante te persigue y hay una cabra a 24 bl o menos de ella; tambien con su huevo y con su propio reloj de **90 min** (la rotacion del addon; clave nueva `pelea_gritante` del item de config; overworld, a 12-16 bl).
- **Alianza** (`PeleaEvent`, `pelea.json`): el 50 % de los trios pasan a ser alianza: el spotted y el RUN matan a la cabra y luego salen de verdad y te persiguen (el RUN con su crack). Los actores que salen a la derecha miran al otro lado (`flip` del addon); evento `fin` soportado.
- `pcv_creador` + `pcv_vendado` (`CreadorVsVendado`): si un creador (que no se va) y un vendado (griton/parpadeo/atras/imitador, titere o persiguiendo) estan a 48 bl en el overworld, se quitan y en el punto medio pelean 395 t (fases 0-9): grito, "Hola", empujon, crujidos, lo agarra, 3 golpes contra el suelo, lo lanza 9.5 bl, charco, "Hola" y se va. Los dos de lado al jugador mas cercano.
- **Locust contra Boiled** (`LocustBoiled`, sin entidad propia): si un the_locust y un boiled de verdad estan a 48 bl en el overworld pelean 580 t con las entidades reales (prop `fase` de los dos y `brazo` del Locust); al final el boiled desaparece y el Locust te persigue.
- Solo hay una pelea de `GoreFight` a la vez (y no salen mientras haya una de `PeleaEvent`); bloquean el programador (`g9Busy`).
- Arreglo: `part_visibility` ahora es por hueso como en Bedrock (ocultar un hueso no oculta a sus hijos), y los modelos sin reglas se vuelven a mostrar enteros (los modelos son compartidos: `prg_parte` usa el del RUN de la pelea y el de la gritante). Regla nueva de `prg_parte` (solo el brazo, la pierna o la cabeza segun `parte`).
- Prueba: `/twixxel event <pelea_rg|pelea_hello|pelea_ansiedad|pelea_gritante|pelea_alianza|pcv_creador|locust_boiled>` (delante de ti). Los huevos `pelea_rg`, `pelea_hello`, `pelea_ansiedad` y `pelea_gritante` arrancan la pelea donde caen (o delante, la gritante, como los otros huevos de `PeleaEvent`).
- Aproximacion: el humo negro es humo de vanilla y la sangre son particulas de vanilla (como la Tanda 76); RUN/HELLO contra la gritante empiezan al momento (el addon espera 4 t); la cabra de la gritante es la de `PeleaEvent` (aparece y espera 2 s, el addon usa la cabra que te perseguia); la pelea Creador/Vendado no retrasa el siguiente creador (el addon le suma 3 min) ni Locust/Boiled sus relojes (+5 min); solo una pelea con despiece a la vez (en el addon RUN/HELLO, la ansiedad, Creador y Locust llevan estados separados). No se pudo probar en el juego.
- APIs nuevas: `GoreFight(level, ancla)` (constructor sin eje), `range()`, `sndAt`, `humo`, `fuera`, `limpia(level, sonidos...)`; `PeleaRG.Axis` (eje de las peleas contra la gritante: `p(sv, h)`, `choose(svs)`, `viewer()`), `PeleaRG.pareja(idA, idB)`; `StalkerEntity.fieldPhase()`, `vidaPhase()`, `toChaserPre(perfil, jugador)`; `VendadoEvent.entities()`; `PeleaEvent.naturalGritante(jugador)`.

## Tanda 78 — paga o muere y sueño 6 de la 7.6.6 (G10)
- **Paga o Muere** (`paga_o_muere` + `twx_popup_a/b/pay`, `PagaOMuere`): minijuego de "virus". Salen 7 ventanas rojas (5 `b` y 2 `a`) y 1 de pagar en los mismos sitios de pantalla que la UI del addon (`twxPM_SR/SP`); cerrar todas = ronda nueva; si a los 400 t quedan rojas: -5 de vida y ronda nueva. Pagar = clic en la de pagar con **16 lingotes de hierro** ("Pagaste... por ahora."). A los 1484 t sin pagar: "DEBISTE PAGAR", 10 de daño y oscuridad 10 s. Musica `paga_virus` (se repite a los 742 t), barra "Ronda N · Xs".
- **Paga o Muere 2** (`paga_o_muere2` + `twx_popup2_a/b/n/pay`): 7-8 rojas (n 50 %, a 25 %, b 25 %); cada 100 t se cierran 1-2 y salen 1-3 (max 10) y la de pagar puede cambiar de sitio (30 %); glitches de 2 s; ventanas con separacion de color que tiemblan (cian/magenta/amarillo como `twxq_j*`). Pagar = **1 diamante**. A los 1142 t sin pagar: oscuridad, "DEBISTE PAGAR" y te mata. Musica `paga_virus2`.
- Como se juega: al empezar se abre una pantalla con cursor (no pausa): clic en una ventana roja la cierra (destello `twx_glitch` + `paga_glitch`), clic en la de pagar paga. ESC la cierra para moverte y mirar (los popups siguen en el HUD); un clic de ataque la vuelve a abrir. Con la pantalla abierta se puede caminar (WASD, salto, agacharse, correr).
- Natural (programador de siempre, mientras dura no sale otro stalker): 120 min y 180 min fijos. Claves nuevas del item de config: `paga_o_muere`, `paga_o_muere2`. Los huevos lo arrancan con el jugador mas cercano ("Ya está activo" si hay uno).
- **Sueño 6** (`tele6`, `SuenoEvent`): despues del sueño 4 viene el 6 (no hay 5, como `LL()` del addon). Pradera de pasto alto de 100 bl de radio con barreras y un bloque negro en el centro (x=12000 de la dimension del sueño), niebla `sueno_fog6` (30..130, #a9b2bd). Una tele por soñador en fila y un VHS por soñador; metes el VHS en una tele libre ("Esta ya se esta reproduciendo... usa otra tele" si otra persona la usa): video de 600 t (100 cuadros con el ritmo de `zot`) con `sueno6_video` y despiertas. Si no lo metes, a los 5 min despiertas igual.
- Prueba: `/twixxel event <paga_o_muere|paga_o_muere2|sueno_6> [jugador]` (`tele6` tambien arranca el sueño 6).
- Aproximacion: en el addon los popups son entidades invisibles que se recolocan cada tick delante de la camara para pegarles (y el HUD de la UI las dibuja); aqui el HUD es de cliente (`PopupClient`, mismo codigo `twxp~R05a~P03` / `twxq~S05n~Y03y` por `Net.Popup`) y se cierran con el cursor; las entidades `twx_popup*` no se usan (se quitan si aparecen) y tienen partVis `twx_invis` (todo oculto) como en el addon. El destello `twx_glitch` es la imagen del RP en el HUD (no una particula del mundo); la separacion de color tiembla con desplazamientos al azar (no con las animaciones exactas de la UI). `twx_pm2_red.png` no faltaba en el addon (esta en `RP/textures/ui`): faltaba en el mod porque la conversion de la Tanda 68 no copio las texturas de la UI; se copio a `textures/gui/popup/` y a `textures/entity/` (huevo `paga_o_muere2`). El VHS del sueño 6 es el de los sueños 2/3 (sin item `vhs_item`). No se pudo probar en el juego.
- APIs nuevas: `PagaOMuere.start(jugador, v2, natural)` / `active()` / `hit(...)`; `Net.popup(jugador, codigo)`, `Net.popupGlitch`, `Net.PopupHit`; `PopupClient.active()`; `SuenoEvent.frame6(t)`.

## Tanda 79 — armas de la 7.6.6 (G11)
- **Items nuevos**: `pistola`, `mp5`, `escopeta`, `bala`, `bala_escopeta`, `manual_pistola`, `manual_mp5`, `manual_escopeta` (`GunItem`, `ManualItem`). Clic derecho dispara (mantenerlo repite); el cargador va en la NBT `twx_cargador` del arma y se recarga solo con las balas del inventario. Contador "cargador / reserva" o "Recargando..." al lado de la barra de objetos (`GunClient`).
  - Pistola: 4 lingotes de hierro (`III` / `I  `), cargador 6, recarga 30 t, `twx.pistola_disparo`; 5 de daño a los mobs normales; 4 balazos seguidos (en 20 s) aturden a un stalker 5 s.
  - MP5: redstone + 2 diamantes + hierro (`RDD` / `I  `), cargador 20, recarga 40 t; cada toque es una ráfaga de 4 tiros (uno cada 1.6 t) con `twx.mp5_rafaga`, mantener = automática; 10 de daño; cada balazo cuenta 2 (2 balazos aturden).
  - Escopeta: 2 obsidianas + palo + redstone (`OO` / `SR`), balas de escopeta (oro), cargador 20, un tiro por segundo, recarga 50 t con `twx.escopeta_recarga`; 20 de daño a 5.5 bl o menos y 7 más lejos; a los stalkers los aturde de un tiro a 5.5 bl, con 3 tiros ("n/3") hasta 10.5 bl, y más lejos solo gritan.
  - Balas: 1 pepita de hierro = 1 bala, 1 pepita de oro = 1 bala de escopeta; manual de la escopeta = libro + pepita de oro. Los 3 manuales se dan una vez al entrar al mundo (6 s después) y abren sus 6 páginas con los textos e imágenes del addon (`ManualScreen`).
- **Disparo** (`GunHandler`, `IN_base` del addon): rayo de 48 bl que para en el primer bloque; los stalkers son un cilindro de radio 0.75 con la altura de `twxAltos` (tabla del addon en `data/twixxel/armas.json`, con los ids que no reciben balazos: titeres de escena, partes, manos, marcas...). Cada balazo hace gritar al stalker (su grito de `ks`/`bN`, o el de su jumpscare; uno cada 30 t). Aturdido = `StalkerEntity.stun(100)` (como la linterna: quieto y no mata).
- `marca_balazo` + `charco_sangre`: cada balazo a un stalker saca sangre, deja una marca pegada al cuerpo (sigue al stalker a 0.12 bl hacia el tirador; quieta mientras esta aturdido) y un charco en el suelo (`tam` 2-7). Duran 30 s, máximo 40 de cada una. Las que quedan guardadas o salen por `/summon` se quitan.
- **Caída**: cada aturdimiento (balas, linterna o el golpe al arrastre) hace sangrar 2 s; al **3.er** el stalker cae hacia el jugador más cercano: se cortan los sonidos y títulos a 96 bl, golpe, mucha sangre y 8 charcos; a los 36 t grita (temblor), a los 70 t el último aliento (RUN) y a los 92 t desaparece con humo (no hay jumpscare).
- Prueba: `/twixxel event armas` (da las 3 armas, 64 de cada bala y los manuales), `/twixxel event marca_balazo` (balazo de prueba al stalker que miras) y `/twixxel event charco_sangre` (un charco donde miras).
- Aproximacion: las armas se ven en la mano como sprite 2D (su icono del addon) girado para apuntar hacia adelante; no se portaron los attachables 3D ni las animaciones de disparo/recarga (las variantes `*_disparo`/`*_recarga` del addon solo cambian la animación, aquí no existen; el arma solo "sube" un poco en cada uso). "Mantener" es el uso repetido de Java (cada 4 t), y la MP5 pasa a automática si el uso se repite antes de 6 t. Recetas de 10 balas con 1 lingote: en Java chocan con lingote -> 9 pepitas, así que son **2 lingotes (uno encima del otro) = 20 balas** (hierro) y 20 balas de escopeta (oro); el texto de los manuales se cambió para decirlo (la imagen de la receta sigue siendo la del addon). Los manuales de pistola y MP5 se dan al entrar (en el addon al activar a la Verity). El contador no va en la barra de acciones. El golpe al bloque saca polvo del bloque (el addon no hace nada). El humo negro y la sangre son partículas de vanilla (`GoreFight.blood`). La marca mira al tirador por el giro de la entidad (la animación usaba `query.rotation_to_camera`, que GeckoLib no tiene). A los títeres de evento los aturde igual (su evento los sigue moviendo). No se pudo probar en el juego.
- APIs nuevas: `GunHandler.ray(jugador)` / `shoot` / `aturde(jugador, stalker, grito)` / `scream(defId)` / `charco(level, pos, pies)` / `onStun(stalker)` (lo llama `StalkerEntity.stun`); `StalkerEntity.freezeFor(ticks)` (quieto sin animación de aturdido); `JumpScare.screamOf(defId)`; `GunItem.mag/reloading`; `ManualScreen.open(arma)`.

## Tanda 80 — cambios de la 7.6.6 en los stalkers que ya existian (G12)
- **Cabra** (`stalker_goat`, perfil con `goat766`): ya no te persigue a 15 bl. A **5 bl** dice "Goat: ven aquí" (chat + voz). Si te quedas cerca (4.5 bl) **habla** (fase 16, voz `tsin_voz`: "Por favor no corras... Soy amigable... ¿Confías?") y cuando te alejas 5 bl (o a los 17 s) grita **RUN/CORRE** que crece (fase 15, `tsin_run_sfx`, temblor, lentitud, náusea y aura negra) y te persigue en modo "tsin" (barra CORRE/RUN parpadeando entre barras negras, sin título). Si te alejas antes (9 bl) o pasan 8 s, **truena los huesos** (fase 15, 4 crujidos) y te persigue normal (título CORRE). **Mirarla 3 s** = persecución de la mirada: `solocorre_musica`, "No tienes un lugar a dónde ir...", se queda **quieta mientras alguien la mira**, corre **al doble**, dura 708 t; si estás dentro de casa y **miras una ventana 2x2**, aparece en ella ("Te encontré"), agrieta el cristal, lo rompe y se lanza sobre ti (jumpscare de la cabra; `GoatMirada`). La cabra de la cama ahora persigue en modo "tsin".
- **Spotted** (`spot766`): a 5 bl "No tengas miedo, no te haré daño" (voz); si te acercas a 2 bl grita "CORREE, CORREE" con aura negra, o si te alejas a 10 bl "¿Por qué te alejas?" y luego grita; después pose de huesos (fase 2, `spotted_hueso`, 30 t) y te persigue con "CORRE" / "NO DEBISTE ALEJARTE" parpadeando.
- **HELLO**: antes de perseguir se dobla 24 t y "baila" con `hello_hueso` (fase 3); la persecución dura lo que la música (697 t) y ya no suenan `hello_chase`/`hello_run`.
- **RUN**: aura negra y temblor los últimos 24 t del crack antes de perseguir. **Criatura gritante**: aura, `tsin_run_sfx` y temblor solo mientras grita.
- **Humo negro global** (`Humo`): todos los stalkers echan humo al aparecer y al desaparecer (con las excepciones del addon: partes, manos, jumpscares, mascotas, grietas...). El **10 %** de las apariciones deja oscuridad 5 s y "Él está aquí y no quiere amigar..." a 64 bl (una vez cada 45 s por jugador; respeta "quitar oscuridad").
- **Evil natural**: cuenta de 444 t con `evil_cuenta` y números que **aceleran** (400 → 0), lentitud y oscuridad hasta que sale; la persecución usa `evil_jeopardy` (622 t), título "¡NO TE ESCONDAS!" / "¡VEN!" y cada 10 s (desde los 10 s) un **muro invisible** 3x3 a 5 bl delante de ti (vallas de ladrillo del nether, glitch y temblor). Los muros se guardan en el mundo (`EvilMuros`) y se quitan al acabar o al abrir el mundo. El evil del huevo sigue como antes.
- **El RUN secuestra mascotas** (`Secuestro`): si un RUN te persigue y pasa a 8 bl de una mascota (2-6), deja la persecución, la agarra (prop `secuestro` 1, modelo `sec_hold`) y dice "El sufrimiento que descubrí secuestrando a tu mascota..."; luego se aleja con ella y a los 20 s **desaparecen los dos**. **3 golpes en la cabeza** (a 4.3 bl de sus pies; si no, "¡Pégale en la cabeza!") la sueltan: corre 16 bl, "NO DEBISTE HACER ESO", cuenta 5..1 y sale el **evil** contra quien lo golpeó (o, si ya hay uno, el RUN rojo te persigue 60 s).
- **Nuestra diversión contra el RUN** (`GiganteRun`): si un RUN te persigue con una diversión a 40 bl (una tirada por pareja), o al aparecer una diversión natural sin nada más en marcha (sale un RUN a 7 bl de ella), **30 %**: el gigante camina hasta el RUN, lo levanta, lo **parte por la mitad** (prop `mitad`, sin piernas, sangre y crujidos), lo deja caer y empieza a hablarte (su secuencia normal).
- **partVis** que faltaban (de los render controllers del addon): `mitad` en `stalker_run`/`stalker_atras`/`stalker_run_sueno`, brazo oculto del `run_poste` en fase 6, el Vendado invisible en estado 8 (OCULTO, el `vendado_atras` ya no se ve escondido) y las grietas de `stalker_goat_ventana2` (solo la del nivel actual; fina si es panel). `stalker_run` elige el modelo/textura `sec_hold` con `secuestro` 1. Revisado: la regla `crawl_head` de la cabra (Tanda 76) sigue igual que el addon.
- Prueba: `/twixxel event stalker_goat` (acércate a 5 bl o mírala 3 s), `stalker_spotted`, `stalker_hello`, `stalker_run`, `stalker_screamer`, `stalker_evil` (natural con el reloj del evil), `/twixxel event secuestro` (el RUN sale a 6 bl de tu mascota 2-6 más cercana) y `/twixxel event gigante_run` (diversión a 20 bl delante con el RUN a su lado).
- Aproximación: el aura (`tsin_roar`) y el humo negro son humo + tinta de vanilla; la mirada de la cabra se cuenta para cualquier jugador (el addon la cuenta por pareja jugador/cabra); los muros del evil solo salen en el evil natural (cuenta regresiva); el RUN del secuestro y del gigante son títeres que se mueven a saltos como en el addon (el RUN rojo del secuestro no usa el A*); los golpes al RUN del secuestro solo cuentan cuerpo a cuerpo (no flechas). El modelo `sec_evil` del RUN no se usa (el `main.js` tampoco lo elige) y no se portó el modo agujero (`forceCrawl`) de la cabra (el addon solo la llama sin agujero). No se pudo probar en el juego.
- APIs nuevas: `Humo.appear/vanish/puff/aura/soundNear/shakeNear`; `FieldProfile.auraFrom/auraTo/auraAlto/auraShakeAt/auraShakeTicks/auraShakeAmp/auraSfx`, `goat766`, `spot766`; `StalkerEntity.goatMira(jugador)`, `setGoatTsin(jugador)`, `isGoatTsin/isGoatMirada`, `startSteps(jugador)`; `GoatMirada.tryWindow`, `EvilMuros.muro/quitar`, `Secuestro.command/active`, `GiganteRun.command/active`.

## Tanda 81 — revision final del port 7.6.6
- Revision de lo que la conversion de la Tanda 68 pudo pisar: todas las animaciones, modelos y texturas que usan las 210 entidades y el codigo existen (0 referencias rotas). Las animaciones viejas de la 3.2.0 que se perdieron ya no las usa nada.
- Restaurados 18 textos de `es_mx` que se habian perdido (armarios, mascota7, observer, peluche de la Verity).
- Nombres que faltaban desde antes: objetos `pet2` ("PET 2") y `zoom` ("Zoom") en los 3 idiomas.
- Estado del port 7.6.6: G1-G12 hechos (96/96 entidades nuevas + cambios en las viejas). Nada probado en el juego; aproximaciones anotadas en cada tanda.

## Tanda 82
- Sonido de las persecuciones pegado al stalker: la musica/sonido de persecucion (`chaseSound`/`chaseSound2` de los perfiles de campo y la musica de los perseguidores evil/goatevil/quad_red sin cuenta atras, y `evil_jeopardy`) se manda con `ClientboundSoundEntityPacket`: se mueve con el stalker y se oye segun la distancia a el (hasta ~64 bl). Antes sonaba fijo donde estaba el jugador y al alejarse dejaba de oirse. Se sigue cortando con los mismos stop de siempre (MASTER). A jugadores a mas de 96 bl se les pone como antes.
- Ya no se teletransporta detras de ti si te alejas (se quito el "a mas de 34 bl por 2 s -> reaparece"). En cambio, si vas mas rapido que el (elitra, caballo...), iguala tu velocidad horizontal (`PlayerSpeed`, medida en el servidor): a 20 b/s va a 20 b/s. Sigue reapareciendo cerca solo si se queda ATASCADO (sin moverse) como antes.
- Lo demas no cambia. Aproximacion: no se pudo probar en el juego; los sonidos propios de algunos eventos (boybath, alcantarilla...) siguen como estaban.

## Tanda 83 — crashes al iniciar / cargar mundo
- Crash al iniciar ("multiple starting keyframes ... 0.00"): en `stalker_run_salafuera.animation.json` (`tocar`) `forearm_r` y `hand_r` tenian las claves "0" y "0.00" a la vez. Se quito "0.00". Revisadas TODAS las animaciones: no hay mas claves repetidas.
- Crash al cargar el mundo (ClassCastException `PagaOMuere$Events` -> `GoreFight$Events` en ServerTickEvent): dos clases internas con el mismo nombre en el mismo paquete chocaban en el EventBus de Forge. Renombradas a `GoreFightEvents` y `PagaOMuereEvents`. Por lo mismo se renombraron las 3 `ForgeEvents`/`ModEvents` del cliente (`HudForgeEvents`, `CelularForgeEvents`, `LangForgeEvents`, `LangModEvents`).

## Tanda 84 — crash del cliente al cargar recursos
- `twx_verityball.geo.json` volvio a traer el `poly_mesh` de la 7.6.6 (la conversion de la Tanda 68 deshizo el arreglo de las primeras tandas) y GeckoLib 4.4.9 crashea al leerlo: "JsonSyntaxException: Array must have size 1, but has size 3" (PolyMesh). Restaurado el modelo con cubos, con `format_version` 1.12.0 porque GeckoLib 4.4.9 rechaza la 1.19.0 (la malla real sigue en `verity_mesh.json`; las texturas de la Verity son identicas en la 7.6.6). `tools/convert_addon.py` ya no vuelve a meter `poly_mesh`.
- Nueva prueba de arranque en GitHub Actions (`.github/workflows/smoke.yml`): instala un servidor Forge 1.20.1-47.3.0 con GeckoLib 4.4.9 y el jar, crea un mundo y corre 60 s; y arranca el cliente con pantalla virtual hasta cargar todos los recursos. Falla si hay crash. Se lanza a mano (Actions > Prueba de arranque > Run workflow).
- `build.gradle`: remapeo del refmap de mixins en las ejecuciones de desarrollo (GeckoLib no arrancaba en runClient). No afecta al jar.

## Tanda 85
- Las animaciones de "mirar al jugador" (cabezas que te siguen con la vista, la bola de la Verity, mascotas, goat_bed, ventanas, etc.) no se cargaban: usaban `query.rotation_to_camera(...)`, `query.body_y_rotation` y `query.property(...)`, que GeckoLib no tiene. Ahora usan las variables del mod (`twx_cam_pitch`, `twx_cam_yaw`, `twx_body_yaw`, `twx_<prop>`).
- GeckoLib 4.4.9 tampoco entiende `==`, `>=` ni `<=`: se reescribieron como `!(a != b)`, `!(a < b)` y `!(a > b)` (17 expresiones: vigilante6, asomandome, grip, estrella, locust, pelea_rg...).
- El conversor (`tools/convert_addon.py`) hace todo esto solo de ahora en adelante.
- Nueva prueba `.github/workflows/molang.yml`: pasa las ~3600 expresiones de las animaciones por el parser real de GeckoLib (0 fallos). La prueba de arranque del cliente ya no muestra ningún "Unable to parse animation".
