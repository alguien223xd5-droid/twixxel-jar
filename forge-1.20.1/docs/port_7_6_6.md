# Mapa del port de Sunny's Inspiration 7.6.6

Análisis del comportamiento de las **96 entidades nuevas** de la 7.6.6 (los recursos ya entraron en la Tanda 68) y de los cambios más visibles en las que ya existían. Fuente: `BP/scripts/main.js`, `silent_door.js`, `silent_door2.js`, `dontcry_door.js` y `BP/entities/*.json`.

**Cómo encontrar el código.** `main.js` está minificado. Las referencias van de dos formas:
- `L130:1507` = línea:columna del **main.js original** (sirve con `sed -n 130p` + buscar el texto).
- `P51008` = línea del main.js **formateado**: `npx prettier@3.3.3 --parser babel --print-width 140 main.js > main.pretty.js` (67 301 líneas). Las líneas `P` son las más útiles para leer.
- Siempre se da también un **identificador único** (`twxPM_ID`, `const hv="twixxel:stalker_ice"`…) que se encuentra con grep en ambos.

Ticks a 20/s. "Jumpscare X" = `re(jugador, tipo)` (P30829), el equivalente de `JumpScare.kill`, que elige la escena con `s3()` (P30612).

---

## 1. Arquitectura de main.js (7.6.6)

### 1.1 Bucles
- No hay un bucle maestro: **cada evento tiene su propio `system.runInterval`** (360 en total), casi siempre dos: uno cada 20 ticks que comprueba el temporizador natural y otro cada tick que lleva la escena (`estado.t++`, máquina de fases por cadenas `phase`/`fase`).
- Cada evento guarda su estado en una variable global (`twxPM`, `Xe`, `za`, `$r`…) y en un `Set` de ids "propios". Un `entitySpawn` borra cualquier entidad de su tipo que no haya creado el propio evento. Si la spawnea un **huevo**, la quita y arranca el evento junto al jugador más cercano. Otro intervalo de 200 ticks limpia los restos. Al cargar el mundo (`cause==="Loaded"`, o un `runTimeout(…,60)`) se borran las que quedaron a medias.
- Parches globales al inicio: caché de `getEntities`/`getBlock`/`getAllPlayers` (rendimiento), interceptación de `setActionBar`/`setTitle` (`P48306`) para que no se pisen los textos.

### 1.2 Programador natural
- `R(key, min, max)` (`L7:233048`, `P23414`) devuelve los ticks hasta la próxima aparición:
  1. Si el jugador puso un valor en el ítem de configuración (`twixxel:cfg_<key>`, minutos 1–100) → ese valor.
  2. **NUEVO: rotación fija** `C5(key)` (`L5:18390`, `P9225`). La lista `id()` (`L5:17412`, `P9215`) tiene **90 claves**, una por minuto de juego: la clave número *i* sale en el minuto `m` cuando `m ≡ i (mod 90)`, o sea **cada stalker de la lista sale una vez cada 90 min, en orden fijo, uno por minuto**. Las entradas `egg:twixxel:<id>` (pelea_run, pelea_desc, watcher, stalker_run, run_mina, hello3, pelea_spotted, pelea_gritante) las spawnea un intervalo aparte (`P55421`, texto `"egg:"` en `L132:39500`) a 12–16 bloques de un jugador al azar (supervivencia, overworld) si `xt()` está libre.
  3. Si la clave no está en la rotación → aleatorio `min..max`.
- Entre las nuevas, **sí están en la rotación**: boybath, boybath_ventana, crack1, crack2, run_toca, vendado, ice, creador, doctor, boiled, hole_goat, escondidas, locust, pelea_desc y pelea_gritante (huevo). **No están** (usan min/max propio): observado, run_mano, atras, sangre, amarilla, run_puerta2, sueno2, gritante2, estrella, asomado2 (run_poste), paga_o_muere(2), cabra_tejado, alcantarilla2, vigilante6, silent_door(2), dontcry_door y goat_mano.
- `xt()` (`L5:18767`, `P9243`) = "¿hay algún evento en curso?". Es una lista enorme de estados, con flags `globalThis.__twx*_busy` para los .js aparte. Los eventos "clásicos" no arrancan si `xt()` es verdadero. **Ojo:** varios nuevos (doctor, creador, boiled, sangre, amarilla, vendado-ke, locust) **no miran `xt()`**, solo su propio estado. Así pueden coincidir con otros.
- Menú de configuración: `Oe` (`L7:228057`, `P23321`) más `Oe.push({key,es,en})` en cada bloque nuevo. Reinicio de relojes: `Zo[key]=()=>{…}`.

### 1.3 Estado global (dynamic properties)
- Mundo: `twixxel:cfg_<key>`, idioma (`Fo`), `twixxel:str_salt`/`str_pos`/`st2_*` (estructuras), `twixxel:sueno_v441…sueno6_v589` (sueños vistos), `twxEvMuros` (muros del evil).
- Jugador: `twixxel:tejado_t` (ticks bajo techo de madera, cabra del tejado), `twixxel:sueno_etapa`.
- Entidad: `twx_bb`, `norun`, `rwsScene`, `expire`, `chase`, `twx_pelea`, `twx_sec`, `twxPV_r`.

### 1.4 Scriptevents nuevos
`twixxel:atras`, `twixxel:goat_mano`, `twixxel:run_mano`, `twixxel:sueno2`, `twixxel:alcantarilla2`, `twixxel:estructura` (casa/depto/campamento), `twixxel:pelea_blanco`. Los demás eventos nuevos se prueban con su **huevo**.

### 1.5 Ítems y sistemas nuevos (no son entidades, pero tocan a varias)
- **Armas**: `pistola` (`const zs` `L14:22081`, `P49790`), `mp5` (`L72:1524`, `P50589`), `escopeta` (`twxEsc_ID` `L252:6`, `P60618`), `bala`, `bala_escopeta`, `*_disparo`/`*_recarga` (variantes de animación) y `manual_*` (formularios con páginas). Disparo: rayo `IN_base()` (`L14:34839`, `P50198`) con alturas por entidad (`twxAltos`, `P49989`). El golpe a un stalker suena su grito (`ks`, `P49874`), y N golpes seguidos lo dejan **aturdido 5 s** (prop `aturdido`). Al **tercer aturdimiento cae y muere** (prop `caido`). Deja `marca_balazo` y `charco_sangre` (`twxSB_MARCA`, `P65858`).
- **Estructuras abandonadas** con botín: casa/depto/campamento, `libro_paralelo` y `diario_campamento` (`P47443`–`P48183`, estructura `BP/structures/twixxel/diario.mcstructure`).
- **Humo negro** (`twixxel:humo_negro`) al aparecer y desaparecer cualquier stalker (`P48183`–`P48296`). **10 %** de las apariciones: oscuridad 5 s + "Él está aquí y no quiere amigar..." (`P48383`).
- Prop calculada `twixxel:anim` para evil, criatura_sangre y estrella_ojo (`twxAnim2Tipos`, `P58161`), según rompe/mov/techo/si se mueve.

---

## 2. Las 96 entidades nuevas

Convención: **Disparo** = cómo empieza · **Hace** = paso a paso · **Parecido** = qué mecanismo del mod reutilizar · **Código**.

### 2.1 Jumpscares (8): `js_vendado`, `js_doctor`, `js_creador`, `js_boiled`, `js_sangre`, `js_amarilla`, `js_run_evil`, `js_estrella`
- **Disparo:** `re()` cuando un stalker mata. `s3()` (`P30612`) mapea: `vendado_*`→vendado, `doctor_nowhere*`→doctor, creador, boiled, criatura_sangre→sangre, criatura_amarilla→amarilla, **stalker_evil→run_evil** (cambio: antes era "evil"), estrella_ojo→estrella (usa la línea de tiempo de `run`), stalker_run_sueno→run_sueno.
- **Hace:** escenas de cámara iguales a las 18 que ya están portadas (puppet + cam + fade + shake + snd). Las nuevas: `Qo.vendado` (P30270), `Qo.doctor` (P30314), `Qo.creador` (P30364), `Qo.boiled` (P30408), `Qo.sangre` (P30531), `Qo.run_evil = copia de Qo.run` (P30579), `Qo.amarilla` (P30581), `Qo.estrella` (P60571). `Qo.run` (P30218) se redefinió, así que hay que revisar el `run` de `jumpscares.json`.
- **Parecido:** `JumpScare` + `data/twixxel/jumpscares.json`: solo es añadir datos y la tabla puppet→modelo (`spawnEntity(r==="vendado"?QC:…)`, P30872).
- **Código:** `const JC="twixxel:jumpscare"` (P29310), `Qo={` (P29320), `Qo.vendado` `L11:127132`.
- **Estado:** hecho en la Tanda 69 (escenas + `ent` + `modelOf`; `/twixxel jumpscare <escena>`). API: `JumpScare.kill(ServerPlayer, StalkerEntity|String defId)`. Pendiente (otros grupos): escenas cambiadas `goatevil`, `goat` (+`js_goat`), `screamer`, `vida`, `run_sueno` con `js_run_sueno`.

### 2.2 Perseguidores "espera → te ve → persigue" (9)
Todos siguen la misma plantilla: aparece lejos, quieto, mirándote → se activa si lo miras N ticks (`Bs()`) o te acercas → anuncio (voz/texto/huesos) → persecución con `Fe()` (= ChaseNav) a ~0.28–0.32 bloques/tick con su música, barra "N bloques" → si te alcanza (y no estás escondido, `Kt()`), jumpscare → si se acaba el tiempo, `fase 3/4` "vete" y humo. **Parecido:** `FieldProfile` (gaze, near, steps, catch, chase…). Casi todo se puede declarar como perfil.

| Entidad | Disparo natural | Activación | Anuncio | Persecución | Fin | Código |
|---|---|---|---|---|---|---|
| `creador` | 10–20 min (rotación), jugador **afuera** (`!Qt`), a 30–45 bloques | mirarlo 40 t o ≤5 bl | fase 1, chat "<El Creador> Hola" + `peek_hola/hi`; a los 50 t fase 2: oscuridad 64 s, crujidos 2/12/20 | fase 3, 1200 t, `creador_chase`, barra "NO DEBISTE SALUDAR.. N", oscuridad cada 200 t, vel 0.3 | mata a 1.6 → js creador | `const Ir` `L130:41051`, P53144–53649 |
| `boiled` | 30–45 min (rotación), afuera, 14–26 bl | ≤2.5 bl | fase 1 "truena" 52 t (5 crujidos + shake) | fase 2, 650 t, `boiled_chase`, vel 0.32 | 1.7 → js boiled | `key:"boiled"` `L132:6147`, P53651–54440 |
| `criatura_sangre` | 45 min fijos, 16–28 bl (overworld) | mirarla 60 t o ≤2.5 | fase 1 "habla" 120 t: voz `sangre_voz(_en)` + chat "la humanidad no sirve, corre lejos de mí" | fase 2, 867 t, `sangre_chase`, título "CORRE LEJOS DE MÍ", vel 0.28 | 1.8 → js sangre | `const wa` `L132:40261`, P55477–55779 |
| `criatura_amarilla` (gigante, alto 6.19) | 20–35 min, 16–28 bl | mirarla 100 t o ≤5.5 | fase 1, 54 t, crujidos `run_crack_1` a 6/18/30/40 | fase 2, 867 t, `amarilla_chase`, título "CORRE", voz `hello_run(_es)` cada 100 t, grito de cabra si gatea/techo (cada 160 t), vel 0.281 | 1.8 → js amarilla; espera máx. 10 min | `const Ma` `L132:45257`, P55781–56106 |
| `estrella_ojo` | 45 min, 13–28 bl | mirarla 100 t o ≤3 | fase 1, voz `estrella_voz_es/en` 50 t, oscuridad, "No debiste verme" | `estrella_musica` 920 t, vel 0.2806, oscuridad cada 40 t | 1.9 → js estrella | `twxEO_ID` `L224:6`, P60301–60606 |
| `stalker_screamer2` | 45 min, 14–30 bl | mirarla 20 t o ≤4 | "Te sientes vigilado por alguien..." (al aparecer), luego voz 10 t + fase 1 grito 70 t | fase 2, `gritante2_chase` ×2 (772 t), vel 0.2806 | 1.7 → js **screamer** | `twxG2_ID` `L202:6`, P60034–60298 |
| `stalker_atras` | 40–45 min | inmediato | música `atras_musica` + oscuridad 514 t, título "CORRE", barra "Correr no te servirá de nada" | a los 20 t aparece **10 bl detrás** y lo mueve el motor del RUN (`K`, phase "run") 494 t; pasos `atras_pasos` cada 107 t | lo que haga el RUN | `twxAtr_AT_ID` `L134:6`, P57813–58104 |
| `stalker_crack1` | 10–15 min (rotación), 6–11 bl en cualquier dirección | — | sonido `js_crack1` al aparecer | **no persigue**: si lo miras 60 t o te acercas a 2 → `js_crack2`, oscuridad 10 s + ceguera 2 s y desaparece | vida 5 min | `const EO` `L13:5817`, P47119–47280 |
| `stalker_crack2` | 15–30 min (rotación) | igual que crack1 (mismo código, solo cambia el reloj) | | | | `const LO` `L13:8402`, P47281–47442 |

**Estado:** hecho en la Tanda 70 (perfiles de `FieldProfile` + The Locust en el overworld; `/twixxel event <id>`). Campos nuevos de `FieldProfile` listados en el README (speed, distBar, title, leaveProp, floatY...).

Notas: screamer2 y estrella_ojo son el mismo código casi línea por línea (una sola clase con parámetros). `stalker_atras` es un RUN con otro modelo: usar el `stalker_run` de `StalkerEntity` con `setFieldProfile`. crack1/2 se parecen al `bipedal` del Director (desaparece y oscuridad).

### 2.3 El Vendado (6) + Doctor Nowhere (2) + grieta `stalker_glass_crack_vd` (1)
**Vendado** (`key:"vendado"` `L130:16672`, bloque P51876–52734). La máquina es `ut()` P52207 y el estado se guarda en la prop **`twixxel:estado`** (0 IDLE, 1 GRITO, 2 CORRER, 3 HUNDIR, 4 COLGADO, 5 SUSTO, 6 SALIR, 7 CAMINAR, 8 OCULTO, 9 CONGELADO, 10 GIRO, 11 VENTANA, 12 GOLPEA; P52617). Eventos de entidad: `twixxel:quieto` / `perseguir` / `flotar` (sin gravedad).
- **Disparo natural:** 6–10 min la primera vez y luego 8–15 min (está en la rotación). Solo si no hay ningún vendado en el mundo. Elige una variante al azar entre las que tengan sitio (`ke()` P52561).
- Persecución común `J()` P52185: `vendado_chase`, barra "Está a N bloques de ti" / "⚠️ESTÁ MUY CERCA DE TI⚠️", sonidos ambiente, vel 0.3, duración 800 t (por defecto). Mata a 1.6 → js vendado. Al terminar: "hundir" (fase HUNDIR 80 t y desaparece).
- `vendado_griton`: aparece a 24–32 bl. SALIR 40 t → espera. Si lo miras 60 t (umbral 0.85) o te acercas a ≤12 → GRITO: huesos + golpe, shake, náusea 6 s, lentitud 1.5 s. A los 50 t persigue 800 t. Se va a los 3600 t.
- `vendado_parpadeo`: a 26–32 bl, "acecha". Cada 80 t, **si lo estás viendo**: ceguera 26 t + puerta cerrándose, y a los 10 t se teletransporta 4 bl hacia ti con un estado al azar. Si queda a ≤2.5 → mata. Si no lo ves 160 t: "...te encontraré" y se va. Máximo 2400 t.
- `vendado_atras`: aparece 3 bl detrás de ti, "No te des la vuelta...". Te sigue a tu espalda. Cada vez que lo miras: "Más cerca..." / "Ya casi..." / "No mires...", se esconde (OCULTO) 100–200 t y vuelve más cerca (3 → 1.6). A la 3.ª vez te mata. A los 800 t "Cobarde..." y se va.
- `vendado_colgado`: bajo un techo de ≥3 de alto (`rn()` busca a 6 bl), flota pegado al techo. Si te pones debajo (<2.2) → cae. Si lo miras 80 t → GIRO 34 t (3 crujidos) y cae. Al caer: grito; si estás a <2.6: lentitud total 2.5 s, ceguera, náusea y **12 de daño**. Luego persigue 500 t. Se va a los 4800 t.
- `vendado_imitador`: a 16–22 bl, CONGELADO. **Solo se mueve cuando tú te mueves** (a tu velocidad ×1.1, máx. 0.5). Escribe en el chat **con tu nombre** frases al azar ("¿hay alguien ahí?", "estoy detrás de ti"…). Si estás quieto 200 t: "qué aburrido..." y se va. Mata a 1.5.
- `vendado_ventana`: solo si estás dentro de casa y hay ventana 2x2 (`Cf()`). Se pega al cristal con `stalker_glass_crack_vd` (prop `grieta`). Mientras lo miras golpea (estado 12): grietas a 20/50/80 t mirando y rompe a 105 → entra y persigue 900 t. Si no lo ves 2400 t, se va.
- **Parecido:** griton/parpadeo/imitador → `FieldProfile` con fases especiales. atras → como `stalker_arriba`. colgado → `LifeEvent`/escalera (colgado del techo). ventana → `ScareProfile` (grietas, rotura, salir a perseguir). Clase nueva sugerida: `VendadoEvent`.

**Doctor Nowhere** (`key:"doctor"` `L130:33743`, P52736–53140)
- `doctor_nowhere_ventana`: 15–30 min (rotación), jugador **dentro** con ventana 2x2. Lo miras 6 t → fase 1, voz `saf_voz` + chat "<Doctor Nowhere> Sal afuera". A los 50 t pone una grieta `stalker_glass_crack_vd` (grieta 2) en el cristal (dura 3 min), shake, fase 2 "asoma" 40 t, fase 3 y se va. **Te marca 3600 t.**
- `doctor_nowhere`: si en esos 3 min **sales afuera**, aparece a 18–26 bl, quieto con `doctor_espera`. A ≤5 bl → fase 1 "dobla" 34 t (huesos, shake) → fase 2 persigue 1312 t con `vendado_chase` + `smiler_chase` (repite cada 308 t), título "VEN AQUÍ", vel 0.3. Mata a 1.7 → js doctor. Si te alejas más de 80 bl o pasan 1200 t esperando, se va.
- **Parecido:** la ventana es una `ScareProfile` corta; "salir afuera" es como `SalAfueraEvent`. Clase nueva: `DoctorEvent`.

**Estado:** hecho en la Tanda 71 (`VendadoEvent`, `DoctorEvent`, perfiles `vendado_griton`/`doctor_nowhere` y `FieldProfile.vendadoChase`; `/twixxel event <id>`). APIs en el README.

### 2.4 Los que se asoman (7)
- `stalker_peek3`: tercera variante de peek1/peek2 (`const Kd` `L7:130694`, P17983). Se elige al azar entre las tres. Mismo código y altura de cabeza `rj[2]=2.1`. **Parecido:** `PeekProfile` de peek1/2, solo añadirla a la lista.
- `stalker_observado` (P56490–57016, `const xv` `L132:56593`): 5 min fijos. Se esconde tras un árbol o bloques a unos 8 bl, en 3 modos: **lado** (fase 1 asoma, 2 crack, 0 regreso), **arriba** (3/4/5, prop `baja`), **cabeza** (6/7/8). "Te sientes observado..." a los 2 y 50 t. Si lo miras 4 t → crujido `run_crack` y se esconde. Si te acercas a ≤2 → oscuridad 5 s + ceguera + sonido `watcher` y desaparece. Cambia de lado si lo rodeas (`cct()`). **Parecido:** `PeekProfile` (peeker / run_asoma), pero con 3 modos.
- `vigilante6` (P65534–65856, `V6_ID` `L950:6`): 1–5 min (!). Media cabeza asomada por un borde de bloque (prop `modo` 1 der / 2 izq / 3 arriba). Entra en 16 t con `v6_music` (340 t). Mirarlo 60 t (punto > 0.975) → se va en 14 t. Acercarte a 2.3 → oscuridad 5 s + ceguera 2 s. **Parecido:** `PeekProfile`.
- `silent_door` + `silent_door_mano` (`silent_door.js`): 10–20 min. Ventana 1x2 junto a una puerta: abre la puerta y saca media mano por el marco (`lado`). El cuerpo te sigue con props `yaw_rel`/`pitch`. Música `silent_door` en bucle (340 t) hasta que lo miras 100 t; entonces se va hacia atrás y abajo. No deja acercarse a menos de 2 bl (empuja).
- `silent_door2` + `silent_door2_mano` (`silent_door2.js`): 10–15 min. Igual, pero a los 30 t dice "Parece que está cerrado... déjame entrar" / "Déjame entrar...", abre a los 118 y la mano llega a los 175. Basta mirarlo 40 t para que se vaya. **Si sales afuera hasta 10 s después**: oscuridad 10 s, "No debiste salir" y la **cabra en modo agujero 2x2** (`globalThis.__twxGoatHole`, P66410) aparece a 20 bl y te persigue hasta que termina su grito 3 veces.

- **Parecido** (silent doors): `GoatPuertaEvent` (puerta + cuerpo tras el marco) + `DoorsEvent`. Clase nueva: `SilentDoorEvent`, con un parámetro para la variante 2.

**Estado:** hecho en la Tanda 72 (`PeekProfile` peek3, `ObservadoEvent`, `Vigilante6Event`, `SilentDoorEvent`; `/twixxel event <id>`). Nota: el codigo real del vigilante6 usa `modo` 3 (encima) y 4 (colgando), no 1/2. La cabra de la silent door 2 es la persecucion normal (`__twxGoatHole(p,false)`).

### 2.5 Lugares especiales que acaban en persecución (11)
- `stalker_boybath` (P49091–49493, `const xs` `L14:10105`): 12–18 min (rotación). Aparece a 16–28 bl delante. Sonido `boybath_aparece` cada 270 t. **Se mueve solo cuando no lo miras** (fase 1, vel 0.17). Si lo miras se queda quieto (fase 0) y se acumula la mirada: a los 160 t mirándolo (a menos de 40 bl) → "NO ME MIRES", dash de 140 t (fase 2, vel 0.42) y música `boybath_chase` + `grito` (3 repeticiones de 247 t). Si te toca a 1.5 → **jumpscare propio** (cámara libre `camera set free`, fase 3, 34 t, fade) y te mata. Vida máx. 3000 t (9000 con música). **Parecido:** al revés que el redlight (`stalker_redlight`) + OJS (jumpscare propio).
- `stalker_boybath_ventana` (P49494–49789, `L14:16738`): 15–25 min (rotación). Solo es un huevo/marcador: el actor es `stalker_boybath`, bajo una ventana 2x2 (jugador dentro). "Te sientes observado..." (cada 40 t). Si miras la ventana 4 t → sube 30 t (fase 0) y 40 t después grita (fase 4, o 5 si el cristal es fino) con `stalker_glass_crack_bb` (grieta 1/2/3 a 66/132/198 t). Rompe el cristal a los 264 t, entra y empieza la caza del boybath con música. **Parecido:** `ScareProfile` (windowbreak).
- `stalker_glass_crack_bb`: solo la capa de grietas de la anterior (prop `grieta`), como `stalker_glass_crack` del mod.
- `stalker_ice` + `stalker_ice_crack` (P51480–51874, `const hv` `L130:9464`): el reloj (rotación) solo cuenta cuando llevas **≥2400 t sobre hielo** (acumulado; se reinicia tras 10 s fuera del hielo). Busca hielo 2x2 a 1.6–5 bl y pone al RUN debajo (fase 3). Barra "Mira abajo tuyo". Si lo miras 10 t → `stalker_ice_crack` con grieta 1/2/3 a 1/30/60 t (`wb_crack1-3` + golpe + shake). A los 92 t rompe el hielo (lo pasa a aire), fase 1 "sale" (`ice_sale`) y se arrastra hacia ti 76–112 t. A los 124 t → **RUN normal** en fase "crack" (`jn()`). Si rompes tú el hielo, sale antes. Vida 3600 t. **Parecido:** `Alcantarilla` (sale de un hueco y se vuelve RUN).
- `stalker_hole_goat` (P51309–51479, `L130:6320`): 8–12 min (rotación). Usa el buscador de pozos con escaleras del `stalker_hole` (`bP`) y su música `hole_music`. Cabeza de cabra asomada, `pitch` fijo. Fases 0→1 a 172 t, 2 a 332, 3 a 392 y se va a 426. Si te acercas (antes de 392) → oscuridad + ceguera 10 s y desaparece. **Parecido:** `stalker_hole` de `SpawnHelper.spawnHole` (Tanda 9).
- `stalker_run_escondidas` (P51008–51308, `L130:1507`): 20–30 min (rotación). Aparece a 12–22 bl delante, quieto mirándote (espera ≤3600 t). Si te acercas a ≤7: voz `esc_voz(_es)` y cuenta de **21 s** "Te quedan N segundos para esconderte" (chat + barra). Al terminar: a los que estén escondidos (cama/armario, `BedHide`) les dice "Stalker: No te encontré..."; si hay alguien sin esconder, aparece el **RUN** en su sitio (fase crack) y lo persigue. **Parecido:** usa `BedHide.isHidden` + arranque de RUN.
- `stalker_alcantarilla2` (P64932–65530, `A2_ID` `L793:6`): 1–5 min, necesita una trampilla en el suelo con hueco. Abre la trampilla, asoma la cabeza (peek) con `alc2_music` (339 t) y saca la mano a los 170 t (fase 2). Si te acercas a ≤4.5 → **te agarra y te mete** (grab). Al terminar la música: fase 3 "down", 52 t → "out" (sale), 56 t → "lunge" (3 de daño) → "rise" 37 t → RUN normal (fase 2). **Parecido:** `Alcantarilla` (Tanda 22).
- `run_poste_asoma` + `run_poste` + `run_poste_mano` (P61228–61875, `twxRP_ASO` `L298:6`; clave del menú `asomado2`, 49 min fijos): **RUN gigante (escala 1.5)**.
  - asoma tras un obstáculo alto (fase 1). Si lo miras 60 t → crack (fase 2) y a los 16 t lo cambia por `run_poste`, que persigue (fase 2, vel 0.38) con `run_poste_grito` cada 459 t.
  - Si se atasca rompe bloques (`twxRP_Rompe`). Si estás dentro de casa va a una ventana 2x2 ("vent_ir"), la rompe (fases 4/5/6) y mete `run_poste_mano` por dentro hacia ti (27–128 t). Luego rompe la pared (`dig.wood`, 140–162 t) y sigue la persecución.
  - Mata a 2.4 → js **run_sueno**. Acaba a >110 bl o a los 240 s.
  - **Parecido:** `FieldProfile` + `ChaseNav` + `DoorBreaker`. La mano en la ventana se parece a `stalker_hello2`.

**Estado:** hecho en la Tanda 73 (`BoyBathEvent`, `IceEvent`, `HoleGoatEvent`, `EscondidasEvent`, `Alcantarilla2Event`, `RunPosteEvent`; `/twixxel event <id>`). Detalles y aproximaciones en el README.

### 2.6 Puertas, brazos y arrastres (12)
- `stalker_run_toca` (P54900–55420, `const o_` `L132:30423`): 5 min (rotación). Escanea (con `runJob`, radio 100, y −6..+6) **puertas dobles 2x2** a 7–100 bl. El RUN toca la puerta por fuera: fase 1/2 alternando cada 168 t con `run_toca_puerta`. Las puertas quedan bloqueadas ("La puerta no se abre..."). Si pasas al otro lado, cambia de lado. Cuando te acercas a ≤5 (tras 168 t) → abre las puertas (fase 3), gira hacia ti y a los 12 t dice `run_toca_voz(_en)` + chat "Stalker: te estoy viendo". A los 72 t se va hacia atrás (fase 4) y a los 96 t te deja 11 s de oscuridad + ceguera. Expone `globalThis.__rtp` (buscador de puertas, reutilizado). **Parecido:** `stalker_door` / `DoorsEvent`.
- `stalker_run_puerta2` (P56106–56488, `const r_` `L132:50592`): 20 min. Usa `__rtp` (12–100 bl). Toca igual, pero si estás a ≤10 bl y miras la puerta 20 t (tras 168 t) → **rompe las puertas** (sonido de golpe + shake), fase 3 agacha 32 t, fase 4 entra 50 t, fase 5 mira 16 t, fase 6 huesos 72 t (crujidos) → spawnea el **RUN** en fase "crack".
- `dontcry` + `dontcry_mano_corta` + `dontcry_mano_larga` (`dontcry_door.js`, comentado): 15–20 min, puerta doble 2x2 a 1–20 bl. Toca (`dontcry_knock` cada 70 t) hasta que alguien mira la puerta (máx. 1200 t). Entonces abre (`dontcry_door_open`), asoma la cabeza y el cuello (k 2–18) y apoya la mano en la pared (k 22). En k 30: **zoom FOV 52 y quien lo vio no se puede mover** (solo cámara, tag `twx_dontcry_frozen`) mientras suena `dontcry_saw` 171 t. Luego se retira, se va de lado y suena `dontcry_run`. Si hay ventana 2x2 cerca, pasos hacia ella y aparece el **Evil Goat en la ventana** (K_GOAT 56). Al romperla: oscuridad + música (`grace`). **Parecido:** `DoorsEvent` + `ZoomClient` (FOV) + bloqueo de movimiento como en el arrastre (Tanda 47).
- `stalker_run_mano` + `stalker_run_mano_brazo` + `stalker_run_mano_doblada` + `stalker_run_mano_seg` (P57019–57810, `const H0` `L132:66764`): 10–20 min, jugador dentro con **ventana 2x1 junto a una puerta**. Espera ≤2400 t. Si miras la ventana o te acercas a ≤8 → sube (sonido `asomandome`, 20 t), abre la puerta a los 50 t y a los 60 t **cambia el cuerpo por `_doblada`** (cuello torcido, `puertas_crack`). De 60 a 330 t estira `_brazo` hacia dentro. Si estás a ≤2 de la mano → **te agarra**: pose dormido (`playanimation … sleeping`), cámara en 1.ª persona, te arrastra por la puerta en 3 puntos; la cadena de `_seg` se estira cada 1.5 bl. Otro jugador lo suelta con **4 golpes** ("n / 4"). A los 413 t → RUN normal desde dentro. Scriptevent `twixxel:run_mano`. **Parecido:** arrastre `dk_*` (Tanda 47, `Net.Cam`, `Pose.SLEEPING`).
- `stalker_sueno2` + `sueno2_cabeza` + `sueno2_mano` (P59347–59975, `twxS2_EGG` `L149:6`): 30 min. Ventana 2x1 o trampilla a 3–9 bl. `stalker_sueno2` es solo el huevo. La cabeza sube en 14 t con `atras_musica` y la barra "¿Por qué te escondes?". Si te acercas a <1.9 te empuja hacia atrás. Abre la puerta o ventana a los 60 t. A los 68 t sale `sueno2_mano`, que avanza durante 90 t. Si la mano te toca (≤1.5) → te agarra y te jala (cámara 1.ª persona, 18 t), "Me hiciste enfadar" y arranca un **RUN** (fase crack). Si no, recoge la mano a los 514 t. Scriptevent `twixxel:sueno2`. **Parecido:** el mismo agarre que run_mano.

**Estado:** hecho en la Tanda 74 (`DoubleDoors`, `RunTocaEvent`, `RunPuerta2Event`, `DontCryEvent`, `RunManoEvent` + `BrazoSeg`, `Sueno2Event`; `Net.View` para zoom/primera persona; `/twixxel event <id>`). Nota: el "Me hiciste enfadar" del sueño 2 es codigo muerto en el addon (la mano siempre acaba en el jumpscare `run_sueno`). G7 puede reutilizar `BrazoSeg` para `goat_mano`.

### 2.7 La cabra (11)
- `goat_cabeza` + `goat_mano` + `goat_mano_larga` + `goat_mano_lado` (`let twxGW` `L144:0`, P58967–59334): **no tiene reloj propio**. Durante una persecución de la cabra (`Ht`), si estás **dentro** y a ≤2.6 de una ventana 2x2, hay un 50 % (se tira una vez por persecución). La cabra aparece en la ventana: `goat_cabeza` asomada, barra "HOLA". Si la miras 10 t → grietas y rompe el cristal a los 30 t. Luego la mano te busca ("busca"), se estira ("estira", 6 t) y **te jala por la ventana** ("jala", 18 t) → js goat. La mano cambia de modelo según la fase y el largo (`lado` al asomarse, `larga` si mide >2.6, normal si no). Scriptevent `twixxel:goat_mano`. Reutiliza `stalker_run_mano_brazo/seg`.
- `goat_bed` + `goat_cama_huevo` (P66795–67282, `twxGC_St` `L1231:4`; comentario completo en el código): 25 % cada noche al usar la cama. 1.er toque: "Sientes que hay algo bajo tu cama". 2.º: "Debería salir de aquí". 3.º: "Mira tu cama" + voz `goatcama_voz_es/en`. Después `goat_bed` se asoma bajo la cama (fase 0, 30 t), gatea (fase 1, 70 t) y se para (fase 2, 24 t). Entonces se cambia por la `stalker_goat` normal (fase 15): huesos 82 t con aura negra, `tsin_run_sfx`, shake, lentitud y náusea, texto RUN/CORRE que crece. Persigue con su música hasta que termina. Esa noche ya no puedes dormir. `goat_cama_huevo` fuerza que salga. **Parecido:** `BedStalker` (Tanda 10), con la cabra.
- `closet_puerta` + `closet_mano` + `cabra_closet_huevo` (P61876–62350, `twxCC_W` `L365:6`): al entrar en un armario (`armario_*`), 10 % si `xt()` está libre. No te deja entrar: "Sientes que hay algo en tu closet, no te puedes meter". Voz `closet_voz` a los 30 t. A los 122 t pone `closet_puerta` (prop `madera` = índice de madera, fase 1 abre) con `closet_puerta`. A los 166 t sale `closet_mano` (gracia 352 t, `closet_grace`). Después varias manos, y la **cabra sale gateando** del armario (grito a 44, puerta a 84). A SALE+102 t empieza la persecución normal de la cabra. El armario queda cerrado y no se puede romper mientras tanto. El huevo pone la probabilidad al 100 % la próxima vez. **Parecido:** `BedHide.enterArmario` + `ArmarioBlock`.
- `tejado_grieta` + `cabra_tejado_huevo` (P64052–64487, `twxRT_St` `L5:18953`): se acumula el tiempo que pasas **bajo un techo de madera** (`twixxel:tejado_t`). A los 40 min (48 000 t) la cabra camina sobre el techo (`step.wood` cada 9 t) durante 200 t. Pisa fuerte y agrieta: `tejado_grieta` con grieta 0–9 cada 14 t (el modelo usa las texturas `destroy_stage_*` de vanilla), astillas y shake creciente. A los 340 t rompe los bloques de madera (`setType air`) y cae dentro (`damage.fallbig`). Voz `tejado_voz_es/en` a los 372 t + "Estar adentro no te salvará". A los 445 t → persecución de la cabra. El huevo necesita techo de madera encima. **Parecido:** `GoatDoorEvent` + roturas de `DoorBreaker`.

**Estado:** hecho en la Tanda 75 (`GoatManoEvent`, `GoatBedEvent`, `ClosetGoatEvent` + gancho en `BedHide.enterArmario`, `RoofGoatEvent` con grietas de vanilla por `destroyBlockProgress`; `/twixxel event <goat_mano|goat_bed|cabra_closet_huevo|cabra_tejado_huevo>`). Nota: la mano de la ventana es una sola entidad en el addon (no usa los segmentos `stalker_run_mano_seg`). Pendiente para G12: la cabra con mirada/ventana/agujero/"ven aqui" (tsin) y su aura de particulas propia.

### 2.8 Peleas con despiece (9)
Usan los mismos ayudantes (`Sr` = posición en el eje de la pelea, `Te` = sonido a todos, `oi` = partícula `twixxel:sangre_<tipo>` {chorro, trozos, salpica, gota, charco, fuente}, `zo` = fase del actor). Los trozos vuelan con física simple (vy −0.045/t) y al tocar el suelo ponen la prop `suelo`. **Parecido:** `PeleaEvent` / `DuoFight` (Tanda 13–14). Las líneas de tiempo están escritas como `e===N &&` en el código (no son tablas), así que hay que transcribirlas a mano o con un script.
- `pelea_desc` (huevo, entra en la rotación) + `pdesc_goat` + `pdesc_unknown` + `pdesc_goatevil` + `pdesc_limb` (`let Is=null` `L132:23524`, P54596–54898): **cabra contra Desconocido**. También sale con el **10 % de las apariciones de la cabra** (`qit`, P3998). La cabra está a 0 y el Desconocido a −6 bl. A los 12 t gritan los dos. A los 85 t la cabra **se convierte en goatevil** (explosión, rugido de warden). A los 136 t golpea. Le arranca 4 miembros a 165/195/225/255 t: `pdesc_limb` con prop `parte` 0–3 sale volando y el cuerpo pierde partes (prop `sin`, máscara de bits). Cae a los 300 t. A los 360 t "Eres el siguiente" + `goat_next_voice`. Termina a los 430 t.
- `pelea_sufrimiento` (huevo) + `psuf_cabra` + `psuf_victima` + `psuf_parte` (`twxPS_KA` `L268:21`, P60863–61225): **cabra contra "Nuestra diversión" (gigante)**. Empieza sola si hay un `stalker_diversion` y una cabra a ≤96 bl. La víctima está a −9 bl. Voz `diversion_voz`. Golpes en 84/92/100/108/128/136 t, partes (`psuf_parte`, `parte`) desde los 117 t, mucha sangre que cae desde 7 bl de alto. A los 330 t "Eres el siguiente".

**Estado:** hecho en la Tanda 76 (`GoreFight` base, `PeleaDesc`, `PeleaSufrimiento`; `/twixxel event <pelea_desc|pelea_sufrimiento>`; partVis restaurado y `math.mod` en Molang). Nota: la Tanda 68 habia perdido todo el `partVis`; se restauraron las 8 de antes + las del despiece, pero faltan las nuevas de la 7.6.6 que dependen de props (`twx_run2_normal`/mitad, `vendado` estado 8, `run_poste` fase 6, `stalker_goat_ventana2` grietas, `prg_parte`, popups `twx_invis`), a revisar en su grupo.

### 2.9 Otras peleas (8)
- `pelea_rg` (huevo) + `prg_run` + `prg_parte` (`twxRG=null` `L610:4`, P63287–64050): **RUN contra criatura gritante; gana el RUN**. Empieza sola si un RUN y una gritante están a ≤48 bl (y el jugador a ≤80). Quita las dos y pone los actores a ±3.5 bl (a 12 bl de ti si estás lejos). Datos **en tablas** (`twxRG_TB`, `twxRG_EV`, `twxRG_RS`, `twxRG_CS`, `twxRG_PZ`; `FIN=336`, 15 piezas `prg_parte` con prop `parte`). Se pueden extraer a JSON tal cual.
- `pelea_hello` (huevo) (`twxHG=null` `L534:4`, P62933–63285): **HELLO contra criatura gritante; gana HELLO**. Mismo disparador (≤48 bl). Usa las entidades reales `stalker_hello`/`stalker_screamer` como actores y la tabla `twxHG_TB`.
- `pelea_ansiedad` (huevo) (`twxPV=null` `L460:4`, P62616–62930): cada `stalker_vida` que aparece tiene un 10 % (60–400 t después, si no está preguntando) de que salga la **Ansiedad suicida** y se pelee con él. Grietas en 65/80/95, prop `pelea`, fin a los 230 t.
- `pelea_gritante` (huevo, entra en la rotación): es un **modo nuevo de `PeleaEvent`**. `sf.gritante` (`L11:66989`, P26875) con actores G = cabra y S = `stalker_screamer` real (prop `pelea`=1). Empieza sola cuando la criatura gritante está a ≤24 bl de una cabra (P48536).
- `pcv_creador` + `pcv_vendado` (P54546–54590 y P53431–53575): **Creador contra Vendado**. Si un `creador` y un vendado (griton/parpadeo/atras/imitador) están a ≤48 bl, se quitan y se monta una cinemática de 395 t en el punto medio (fases 0–9). El Creador saluda, golpea, levanta al Vendado, lo estampa (charco) y lo lanza 9.5 bl. El vendado desaparece a los 340 t.
- Extra sin entidad propia: **Locust contra Boiled** (P54075–54360, 580 t) cuando the_locust y boiled están a ≤48 bl.

**Estado:** hecho en la Tanda 77 (`PeleaRG`, `PeleaHello`, `PeleaAnsiedad`, `CreadorVsVendado`, `LocustBoiled` sobre `GoreFight`; modos `gritante` y `alianza` de `PeleaEvent`; tablas en `data/twixxel/peleas_g9.json`; partVis de `prg_parte` y visibilidad por hueso; `/twixxel event <pelea_rg|pelea_hello|pelea_ansiedad|pelea_gritante|pelea_alianza|pcv_creador|locust_boiled>`). Nota: solo una pelea de `GoreFight` a la vez.

### 2.10 Paga o Muere (9) + sueño 6 (1)
- `paga_o_muere` + `twx_popup_a` + `twx_popup_b` + `twx_popup_pay` (`twxPM_ID` `L142:6`, P58513–58965): cada **120 min fijos** (`twxPM_MIN=144000`). Es un minijuego de "virus":
  - Cada ronda pone 7 popups rojos (5 `b` y 2 `a`) y 1 `pay` **delante de la cámara**: posiciones fijas en coordenadas de pantalla (`twxPM_SR`/`SP`, FOV tan 0.577, a ≤2.3 bl). Se recolocan **cada tick** para seguir la vista.
  - Pegar o tocar un rojo lo cierra (partícula `twx_glitch` + `paga_glitch`). Tocar `pay` con **16 lingotes de hierro** paga: "Pagaste... por ahora."
  - Rondas de 400 t: si quedan rojos, −5 de vida y nueva ronda. A los 1484 t sin pagar: "DEBISTE PAGAR", 10 de daño + oscuridad.
  - Música `paga_virus`. HUD por título codificado `twxp~Rxxa…` (lo lee la UI JSON del RP).
- `paga_o_muere2` + `twx_popup2_a` + `twx_popup2_b` + `twx_popup2_n` + `twx_popup2_pay` (`twxP2_ID` `L764:6`, P64489–64930): cada **180 min**. Se paga con **1 diamante**, los popups cambian de sitio cada 100 t, hay un tipo nuevo `n`, máx. 10 rondas y música `paga_virus2`. A los 1142 t sin pagar te **mata**. HUD `twxq`.
- **Parecido:** nada directo. En Java conviene una **pantalla o overlay del cliente** (como `CelularClient`/`HudClient`) con botones, en vez de entidades delante de la cámara. Falta `twx_pm2_red.png`.
- `tele6` (`qe===6` `L12:98010`, P43980–45100): **sueño 6** (etapa siguiente al 4; `LL(t)` da 4→6). Pradera de pasto con barreras, una tele `tele6` por soñador (prop `frame` con el video), VHS (`vhs_item`), video `sueno6_video` de 600 t, niebla `sueno_fog6`; dura como máximo 5 min y luego despiertas. **Parecido:** `SuenoEvent` (añadir la etapa 6).

**Estado:** hecho en la Tanda 78 (`PagaOMuere` + `PopupClient` con `Net.Popup/PopupGlitch/PopupHit`: HUD de cliente con el mismo codigo `twxp`/`twxq` y pantalla con cursor para cerrar/pagar; sueño 6 en `SuenoEvent` (etapa 4 -> 6) con una `tele6` por soñador; partVis `twx_invis` de los popups; `/twixxel event <paga_o_muere|paga_o_muere2|sueno_6>`). Nota: `twx_pm2_red.png` si esta en el addon (`RP/textures/ui`); solo faltaba copiarla al mod.

### 2.11 Armas (2)
- `marca_balazo`: marca de bala pegada al stalker al que disparaste. Lo sigue y mira al tirador; como máximo N marcas.
- `charco_sangre`: charco en el suelo (prop `tam` 2–7).
- Las dos dependen del sistema de armas (§1.5, P65858–66200), con caída al 3.er aturdimiento (`caido`) y muerte del stalker. **Parecido:** la linterna y `aturdido` (Tanda 17). Hay que portar antes pistola, MP5 y escopeta (ítems, recetas, balas, recarga, manuales).

**Estado:** hecho en la Tanda 79 (`GunItem`/`ManualItem`, `GunHandler`: rayo, recarga, aturdir, sangre, `marca_balazo`, `charco_sangre` y caida al 3.er aturdimiento; `ManualScreen`, `GunClient`; recetas; `/twixxel event <armas|marca_balazo|charco_sangre>`). Nota: las armas se ven como sprite 2D (sin los attachables 3D); 10 balas por lingote pasa a 20 por 2 lingotes en columna (chocaba con lingote -> pepitas).

---

## 3. Cambios en entidades que ya existían (resumen)
- **Programador**: rotación fija de 90 claves (ver §1.2). Es el cambio más grande del ritmo de juego.
- **Cabra (`stalker_goat`)**:
  - Mirarla 60 t → la persigue con `solocorre_musica` y "No tienes un lugar a dónde ir..."; si estás dentro y miras una ventana, aparece en ella, la rompe y te mata ("Te encontré") (`twxGM_MUS` `L140:6`, P58217).
  - Brazo por la ventana (`goat_mano`, §2.7).
  - Modo **agujero 2x2** (`__twxGoatHole`, P66410).
  - "Ven aquí" estilo *Shadow in the Nightmare*: frases "Por favor no corras... Soy amigable", RUN/CORRE creciente, aura negra (P66634).
  - Prop `tunel`.
- **RUN**: aura negra + temblor justo antes de perseguir (P66771). **Secuestra mascotas**: prop `secuestro` 0–3, `Rat()` `L14:3022`, P48704; también hay una versión con el evil.
- **Gigante ("Nuestra diversión") contra RUN**: 30 % de que lo parta por la mitad (prop `mitad`, `function vrt(` `L13:2577`, P46954).
- **Props `alto`/`techo`** en los perseguidores: altura libre medida cada pocos ticks (alto 0–9, techo 0/1/2 = ≥7 / 3–6 / <3 bloques) para agacharse o gatear bajo techos bajos (P40545).
- **HELLO**: "baile" con `hello_hueso` antes de perseguir (`twxHB_MUS`, P59978).
- **Spotted**: pose de huesos antes de perseguir (P62351). Voces "no tengas miedo" (a 5 bl), grito "corre" (a 2), "¿por qué te alejas?" (a 10) (P62402).
- **Criatura gritante**: aura negra solo mientras grita (P67283). Peleas con HELLO, RUN y la cabra (§2.9).
- **PeleaEvent**: el 50 % de los "trío" pasan a ser **alianza** (`sf.alianza` `L11:60732`). Modo `gritante` nuevo.
- **Evil**: cuenta atrás que acelera (400→0) con música `evil_jeopardy` y muros invisibles guardados en el mundo (`twxEvMuros`, P66493). Su jumpscare ahora es `run_evil`.
- **The Locust**: ahora también sale **en el overworld** (clave `locust`, 30–45 min, rotación): espera, a 5 bl se dobla (fase 5), persigue 566 t a 0.28 con `locust_chase`, y te mata a 2.2 con su OJS (P54443–54540).
- **Global**: humo negro al aparecer y desaparecer, 10 % de oscuridad "no quiere amigar", `twixxel:anim` para evil/sangre/estrella, armas que aturden y matan stalkers.

**Estado G12 (Tanda 80):** en curso. Hecho: partVis pendientes (mitad, run_poste 6, vendado 8, grietas ventana2), humo negro global + 10 % oscuridad (`Humo`), aura del RUN y de la gritante, baile del HELLO, cabra (ven aqui/habla/tsin/huesos, mirada + ventana `GoatMirada`, tsin de la cabra de la cama), spotted (voces, grito, pose), evil jeopardy (cuenta que acelera, muros `EvilMuros`), secuestro de mascotas (`Secuestro`, modelo sec_hold). Falta: mitad (gigante contra RUN), README.

---

## 4. Propuesta de tandas (grupos)

Orden pensado para que cada grupo compile solo y reutilice lo del anterior.

| # | Grupo | Entidades | Mecánica | Java |
|---|---|---|---|---|
| G1 ✅ T69 | Jumpscares + rotación (rotación no portada) | js_vendado, js_doctor, js_creador, js_boiled, js_sangre, js_amarilla, js_run_evil, js_estrella (8) | escenas nuevas en `jumpscares.json` (extraer `Qo.*` con node), mapeo puppet→modelo y `s3()`. Opcional: programador por rotación de 90 claves | `JumpScare`, `jumpscares.json`, `tools/` (extractor), `Director`/`SpawnConfig` (nueva clase `Rotacion`) |
| G2 ✅ T70 | Perseguidores simples | creador, boiled, criatura_sangre, criatura_amarilla, estrella_ojo, stalker_screamer2, stalker_atras, stalker_crack1, stalker_crack2 (9) | espera → mirada/cerca → anuncio → persecución → jumpscare; crack = desaparece con oscuridad. + Locust natural en el overworld | `FieldProfile` (perfiles nuevos), `Director`, `StalkerEntity` (fases/props), quizá `SimpleChase.java` |
| G3 ✅ T71 | Vendado + Doctor | vendado_griton, vendado_parpadeo, vendado_atras, vendado_colgado, vendado_imitador, vendado_ventana, stalker_glass_crack_vd, doctor_nowhere, doctor_nowhere_ventana (9) | prop `estado`, 6 variantes, ventana con grietas, "sal afuera" → persecución | nuevos `VendadoEvent`, `DoctorEvent`; `ScareProfile` para las ventanas |
| G4 ✅ T72 | Asomados | stalker_peek3, stalker_observado, vigilante6, silent_door, silent_door_mano, silent_door2, silent_door2_mano (7) | peek por árbol/bloque/borde, ventana 1x2 + puerta con media mano | `PeekProfile`, `SpawnHelper.spawnPeek`, nuevo `SilentDoorEvent` (la cabra agujero puede quedar pendiente para G7) |
| G5 ✅ T73 | Lugares especiales | stalker_boybath, stalker_boybath_ventana, stalker_glass_crack_bb, stalker_ice, stalker_ice_crack, stalker_hole_goat, stalker_run_escondidas, stalker_alcantarilla2, run_poste_asoma, run_poste, run_poste_mano (11) | bañera (se mueve si no lo miras), hielo, pozo, escondidas (`BedHide`), alcantarilla 2, RUN gigante | nuevos `BoyBathEvent`, `IceEvent`, `EscondidasEvent`, `RunPosteEvent`; `Alcantarilla`, `SpawnHelper.spawnHole`, `ChaseNav` |
| G6 ✅ T74 | Puertas y brazos | stalker_run_toca, stalker_run_puerta2, dontcry, dontcry_mano_corta, dontcry_mano_larga, stalker_run_mano, stalker_run_mano_brazo, stalker_run_mano_doblada, stalker_run_mano_seg, stalker_sueno2, sueno2_cabeza, sueno2_mano (12) | buscador de puertas dobles (por lotes), tocar/bloquear puertas, brazo con segmentos, agarrar y arrastrar, congelar + zoom | nuevos `DoubleDoors` (buscador), `RunTocaEvent`, `DontCryEvent`, `RunManoEvent` (+ agarre compartido), `Sueno2Event`; `Net.Cam`, `ZoomClient`, `DoorsEvent` |
| G7 ✅ T75 | Cabra | goat_cabeza, goat_mano, goat_mano_larga, goat_mano_lado, goat_bed, goat_cama_huevo, closet_puerta, closet_mano, cabra_closet_huevo, tejado_grieta, cabra_tejado_huevo (11) | brazo por la ventana (reusa G6), cama, armario, techo que se rompe; + cambios de la cabra (§3) | nuevos `GoatManoEvent`, `GoatBedEvent`, `ClosetGoatEvent`, `RoofGoatEvent`; `BedHide`, `ArmarioBlock`, `BedStalker` |
| G8 ✅ T76 | Peleas con despiece | pelea_desc, pdesc_goat, pdesc_goatevil, pdesc_unknown, pdesc_limb, pelea_sufrimiento, psuf_cabra, psuf_victima, psuf_parte (9) | cinemáticas con miembros que vuelan (física), sangre | nuevo `GoreFight` base + `PeleaDesc`, `PeleaSufrimiento`; partículas de sangre de `PeleaEvent` |
| G9 ✅ T77 | Otras peleas | pelea_rg, prg_run, prg_parte, pelea_hello, pelea_ansiedad, pelea_gritante, pcv_creador, pcv_vendado (8) | tablas TB/EV (extraíbles), modo `gritante` y `alianza` de PeleaEvent, Creador contra Vendado, Locust contra Boiled | `PeleaEvent` + `pelea.json` (gritante, alianza), nuevos `PeleaRG`, `PeleaHello`, `PeleaAnsiedad`, `CreadorVsVendado` |
| G10 ✅ T78 | Paga o muere + sueño 6 | paga_o_muere, twx_popup_a, twx_popup_b, twx_popup_pay, paga_o_muere2, twx_popup2_a, twx_popup2_b, twx_popup2_n, twx_popup2_pay, tele6 (10) | minijuego de popups (mejor overlay de cliente), pagar con hierro o diamante; 5.ª etapa del sueño | nuevos `PagaOMuere` (servidor) + `PopupClient` (cliente) + paquetes en `Net`; `SuenoEvent`, `SuenoClient` |
| G11 ✅ T79 | Armas | marca_balazo, charco_sangre (2) + ítems pistola/mp5/escopeta, balas, manuales | disparo por rayo, aturdir, caer al 3.º, marcas y charcos | nuevos ítems en `item/`, `GunHandler`, `StalkerEntity` (`caido`), recetas |
| G12 (opcional) | Cambios de §3 | — | cabra (mirada/ventana/agujero/"ven aquí"), HELLO baile, spotted, alianza, gigante contra RUN, secuestro de mascotas, evil jeopardy, alto/techo, auras, humo | `StalkerEntity`, `FieldProfile`, `PeleaEvent`, `Pets`, `ChaseNav` |

Total G1–G11 = 96 entidades.
