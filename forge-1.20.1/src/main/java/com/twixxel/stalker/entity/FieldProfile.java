package com.twixxel.stalker.entity;

import java.util.HashMap;
import java.util.Map;

/**
 * Parametros de los stalkers "de campo abierto" del addon (goat, spotted, smiler, unknown, ansiedad, hello, quad, hey).
 * Todos siguen el mismo esquema: aparecen lejos, esperan, un disparador (distancia o mirada) los activa y entonces
 * te persiguen, o desaparecen dejandote a oscuras. Los numeros salen del script original.
 */
public final class FieldProfile {
    public enum Action {CHASE, VANISH, FREEZE_TALK}

    public int[] dist;                 // distancias de aparicion (frente al jugador)
    public int stayTicks = 2400;       // se va solo si lo ignoras (0 = nunca)
    public String waitSound;           // sonido de espera (al aparecer)
    public double triggerDist = 0;     // se activa al acercarte a N bloques
    public int gazeTicks = 0;          // o al mirarlo N ticks seguidos
    public double gazeCos = 0.94;
    public Action action = Action.CHASE;
    public int darkMin = 60, darkMax = 60;  // oscuridad al desaparecer
    public int nauseaTicks = 0;
    public int preTicks = 0;           // animacion previa quieto (abrir boca, gritar...)
    public String preProp;
    public int preVal;
    public String preSound;
    public String chaseSound;
    public int chaseSoundRepeat = 0;   // cada cuantos ticks se repite (0 = una vez)
    public String runSound;            // "RUN" repetido
    public int runSoundEvery = 0;
    public String text;                // texto en pantalla durante la persecucion
    public int chaseTicks = 1200;
    public double catchDist = 2.0;
    public String runProp = "fase";
    public int runVal = 1;
    public float yawOffset = -90f;
    public int natMinTicks = 15 * 1200, natMaxTicks = 30 * 1200;   // aparicion natural
    public String followUp;            // evento que empieza al desaparecer (quad -> quad_red)
    public String freezeSound;
    public String freezeText;
    public int freezeTicks;
    public int waitRepeat = 0;         // la voz de espera se repite cada N ticks (RUN)
    public String waitText;
    public boolean natural = true;     // aparece solo
    public boolean spawnBehind = false;
    public String chaseSound2;         // segundo audio de la persecucion
    public int chaseSound2At = 0;
    public String runProp2;            // segunda propiedad al empezar a correr (screamer: run)
    public int runVal2 = 1;
    public double vanishNear = 0;      // si te acercas a N bloques antes de activarse: desaparece y te deja neblina
    public int darkAfter = 0;          // al acabar la persecucion te deja a oscuras N ticks
    public double seeCos = 0;          // miron: lo ves aunque sea un pedacito (cono muy amplio)
    public String preTextEn;           // idem en ingles (si es null se usa preText)
    public String preText;             // texto en pantalla durante la animacion previa
    public int watchTicks = 0;         // se activa solo tras N ticks de espera (o al acercarte a triggerDist)
    public boolean mineOnly = false;   // solo aparece si el jugador esta en una mina (bajo tierra)
    public boolean lightScare = false; // se va si te acercas a un bloque de luz
    public boolean spawnAround = false; // aparece a cualquier angulo (no solo delante)
    public int graceTicks = 0;         // triggerDist solo cuenta pasados N ticks de espera
    public boolean pitClimb = false;   // si te metes en un hoyo baja de cabeza a buscarte
    public boolean redlight = false;   // "luz verde, luz roja": quieto si lo miran
    public boolean darkDuring = false; // oscuridad durante toda la persecucion
    public boolean windowScene = false; // miron: en la persecucion, si miras una ventana la rompe y se asoma

    /** Un paso de la animacion previa (hablar, tronar el cuello...): quieto, con su propiedad, sonido y texto. */
    public static final class Step {
        public int ticks, ticksEn;         // duracion (ticksEn = 0: la misma)
        public String prop;
        public int val;
        public String sound, soundEn;      // sonido al empezar (soundEn = 0: el mismo)
        public String text, textEn;        // texto en pantalla (cada 10 ticks)
        public int[] crackAt = {};
        public String[] crackSnd = {};
        public float crackShake = 0;       // temblor de camara con cada crujido
        public int dark = 0;               // oscuridad al empezar el paso (ticks)
        public float shake = 0;            // temblor al empezar el paso
        public int shakeTicks = 0;
        public String chat, chatEn;        // mensaje en el chat al empezar el paso
        public String title, titleEn;      // titulo grande cada 20 ticks durante el paso
        public int nausea = 0;             // nausea al empezar el paso (ticks)
        public int slow = 0, slowAmp = 0;  // lentitud al empezar el paso
    }

    public java.util.List<Step> steps = new java.util.ArrayList<>();
    public String vanishSound;             // VANISH: sonido al desaparecer
    public double[] gazeHeights;           // mirar a estas alturas del cuerpo (criaturas gigantes)
    public double gazeRadius = 0;          // tolerancia de la mirada en bloques (0 = usa gazeCos)
    public double gazeRange = 64;
    public double catchDy = 3;             // te alcanza aunque estes tantos bloques mas arriba
    public String textEn;                  // texto de la persecucion en ingles

    // ---- 7.6.6 (Tanda 70): perseguidores simples (creador, boiled, sangre, amarilla, estrella, gritante 2, atras, crack, locust)
    public double speed = 0;               // velocidad del addon en bloques/tick (0 = la de la config); 0.2806 = la config
    public boolean distBar = false;        // barra "Esta a N bloques de ti" cada 10 ticks
    public String distPre, distPreEn;      // texto antes de la distancia (creador: "NO DEBISTE SALUDAR..")
    public String title, titleEn;          // titulo grande cada 20 ticks durante la persecucion
    public int textEvery = 0;              // repite el texto de la persecucion cada N ticks
    public int darkEvery = 0, darkLen = 0; // oscuridad cada N ticks durante la persecucion
    public boolean clearDarkEnd = false;   // al terminar quita la oscuridad
    public boolean outsideOnly = false;    // solo aparece si el jugador esta afuera (no en una casa)
    public boolean overworldOnly = false;  // solo en el overworld
    public double floatY = 0;              // flota N bloques sobre el suelo (sin gravedad): crack
    public String[] stopSounds = {};       // sonidos que se cortan al terminar (los de los pasos previos)
    public String spawnText, spawnTextEn;  // texto al aparecer (y a los 30 y 60 ticks)
    public int gazeDecay = 0;              // al dejar de mirarlo la mirada baja N por tick (0 = vuelve a 0)
    public int vanishBlind = -1;           // VANISH: ceguera (ticks); -1 = igual que la oscuridad
    public String leaveProp;               // al irse (tiempo agotado): propiedad "vete"...
    public int leaveVal, leaveTicks = 0;   // ...su valor y cuanto dura antes de desaparecer
    public double leaveFar = 0;            // si te alejas mas de N bloques mientras espera, se va
    public boolean smoke = false;          // humo negro al desaparecer
    public String footstep;                // sonido vanilla de pasos durante la persecucion (locust: arana)
    public int footstepEvery = 0;
    public String crawlSound;              // grito al gatear o ir bajo techo (amarilla)
    public int crawlEvery = 0;
    // 7.6.6 (Tanda 71, vendado/doctor)
    public int introTicks = 0;             // al aparecer: animacion de entrada N ticks (no se activa mientras tanto)
    public String introProp, introSound;   // propiedad y sonido de la entrada (vendado: estado 6 SALIR)
    public int introVal;
    public String waitAmb;                 // sonido suelto mientras espera (id con ':' = vanilla), 50 % cada waitAmbEvery
    public int waitAmbEvery = 0;
    public double nearBarDist = 0;         // barra de distancia: a menos de N bloques muestra nearBar
    public String nearBar, nearBarEn;
    public int titleEvery = 0;             // titulo cada N ticks (0 = cada 20)
    public String leaveSound;              // sonido al empezar la animacion "vete"
    public String[] randSounds = {};       // sonidos sueltos en la persecucion (vendado W(): el 1.o con randFirst, si no uno de los demas)
    public double randFirst = 0;
    public int randMin = 60, randMax = 160;
    // 7.6.6 (Tanda 80): aura negra y temblor en la animacion previa (RUN P66771, gritante P67283)
    public int auraFrom = -1, auraTo = 0;  // aura cada 2 ticks entre estos ticks de la animacion previa
    public double auraAlto = 6;            // twxAltos: el aura sale a 0.45 de esta altura
    public int auraShakeAt = -1, auraShakeTicks = 28;
    public float auraShakeAmp = 0.3f;
    public String auraSfx;                 // sonido (tsin_run_sfx) al empezar el aura
    public boolean goat766 = false;
    public boolean spot766 = false;        // spotted 7.6.6: voces a 5/2/10 bl, grito con aura y pose de huesos (StalkerEntity.spotWait)        // cabra 7.6.6: "ven aqui" a 5 bl y persecucion de la mirada (StalkerEntity.goatWait)

    private static Step step(int ticks, int ticksEn, String prop, int val, String sound, String soundEn, String text, String textEn) {
        Step t = new Step();
        t.ticks = ticks;
        t.ticksEn = ticksEn;
        t.prop = prop;
        t.val = val;
        t.sound = sound;
        t.soundEn = soundEn;
        t.text = text;
        t.textEn = textEn;
        return t;
    }

    private static int[] range(int from, int to, int step) {
        int n = (from - to) / step + 1;
        int[] r = new int[n];
        for (int i = 0; i < n; i++) r[i] = from - i * step;
        return r;
    }

    private static int min(int m) {
        return m * 1200;
    }

    public static final Map<String, FieldProfile> ALL = new HashMap<>();

    /** Persecucion del RUN de "sal afuera": musica saf_musica 60 s, oscuridad y texto "No debiste salir". */
    public static final FieldProfile DREAM_RUN = new FieldProfile();
    public static final FieldProfile SAL_AFUERA = new FieldProfile();
    static {
        FieldProfile r = DREAM_RUN;   // RUN del sueño 4: quieto hasta que te acercas (7 bloques), truena la cabeza y te persigue; no se va solo
        r.natural = false;
        r.stayTicks = 24000;
        r.triggerDist = 7;
        r.preTicks = 48;
        r.preProp = "fase";
        r.preVal = 1;
        r.preSound = "stalker.run_crack";
        r.chaseSound = "stalker.run";
        r.chaseTicks = 1920;
        r.runVal = 2;
        r.text = "\u00a7c\u00a7lRUN";
        r.yawOffset = 0f;
    }

    static {
        FieldProfile q = SAL_AFUERA;
        q.natural = false;
        q.chaseSound = "stalker.saf_musica";
        q.chaseTicks = 1201;
        q.runVal = 2;
        q.text = "\u00a7c\u00a7lNO DEBISTE SALIR";
        q.textEn = "\u00a7c\u00a7lYOU SHOULDN'T HAVE GONE OUT";
        q.yawOffset = 0f;
        q.darkDuring = true;
        q.catchDist = 2.0;
    }

    static {
        FieldProfile p;

        p = new FieldProfile();   // CUERNOS: quieto mirandote; mirarlo 3 s -> "solo corre" y te persigue ~40 s con su musica gritando como la cabra
        p.dist = new int[]{26, 22, 30, 18, 14};
        p.stayTicks = 3 * 1200;
        p.gazeTicks = 60;
        p.gazeCos = 0.96;
        p.gazeHeights = new double[]{2.46, 1.5};
        p.gazeRange = 64;
        p.steps.add(step(44, 44, "fase", 1, "stalker.cu_voz_es", "stalker.cu_voz_en", "\u00a74\u00a7lSolo corre", "\u00a74\u00a7lJust run"));
        p.runVal = 2;
        p.chaseSound = "stalker.cu_chase";
        p.runSound = "stalker.goat_crawl_scream";
        p.runSoundEvery = 128;
        p.chaseTicks = 805;
        p.catchDist = 2;
        p.darkAfter = 60;
        p.natMinTicks = 21600;
        p.natMaxTicks = 21600;
        ALL.put("stalker_cuernos", p);

        p = new FieldProfile();   // CRANEO: quieto con su musica (60 s); a 2 bloques dobla manos y cuello, "solo corre" y te persigue 2 min en oscuridad
        p.dist = new int[]{26, 24, 22, 20, 18};
        p.stayTicks = 3 * 1200;
        p.triggerDist = 2;
        p.waitSound = "stalker.cr_musica";
        Step cr1 = step(30, 30, "fase", 1, null, null, "\u00a74\u00a7lSolo corre", "\u00a74\u00a7lJust run");
        cr1.crackAt = new int[]{8, 17, 26};
        cr1.crackSnd = new String[]{"stalker.js_crack1", "stalker.js_crack2", "stalker.js_crack3"};
        p.steps.add(cr1);
        p.steps.add(step(40, 40, "fase", 1, "stalker.cu_voz_es", "stalker.cu_voz_en", "\u00a74\u00a7lSolo corre", "\u00a74\u00a7lJust run"));
        p.runVal = 2;
        p.chaseSound = "stalker.cr_chase";
        p.chaseSoundRepeat = 457;
        p.runSound = "stalker.goat_crawl_scream";
        p.runSoundEvery = 128;
        p.chaseTicks = 2400;
        p.catchDist = 2;
        p.darkDuring = true;
        p.darkAfter = 0;
        p.natMinTicks = 18000;
        p.natMaxTicks = 36000;
        ALL.put("stalker_craneo", p);

        p = new FieldProfile();   // TREPADOR: en cuevas sale de la oscuridad detras de ti y te persigue caminando como arana con su musica (59.5 s)
        p.dist = new int[]{18, 15, 12, 20, 10};
        p.spawnBehind = true;
        p.mineOnly = true;
        p.stayTicks = 0;
        p.triggerDist = 100;
        p.runVal = 2;
        p.chaseSound = "stalker.trep_music";
        p.chaseTicks = 1190;
        p.catchDist = 2;
        p.natMinTicks = 6000;
        p.natMaxTicks = 12000;
        ALL.put("stalker_trepador", p);

        p = new FieldProfile();   // MAEBI (persecucion; la escena de salto/agarre la hace MaebiEvent): 60 s con su musica, grito de cabra y oscuridad
        p.dist = new int[]{26, 24, 22, 20, 18, 16};
        p.stayTicks = 6000;
        p.triggerDist = 7;           // si sale de un huevo: sin la escena, te persigue al acercarte
        p.natural = false;           // el natural lo maneja MaebiEvent
        p.runVal = 2;
        p.chaseSound = "stalker.mb_music";
        p.runSound = "stalker.goat_crawl_scream";
        p.runSoundEvery = 128;
        p.chaseTicks = 1200;
        p.catchDist = 2.2;
        p.darkDuring = true;
        ALL.put("stalker_maebi", p);

        // THE LOCUST: la 7.6.6 lo saca tambien en el overworld (y el huevo hace lo mismo); el del sueño 3 lo maneja SuenoEvent
        ALL.put("the_locust", locust());

        p = new FieldProfile();   // "ESCAPA DE MI...": quieto mirandote; verle la cara 3 s -> se doblan todos los huesos (crujidos), voz + texto rojo y te persigue 59.5 s con su musica
        p.dist = new int[]{24, 22, 20, 18, 16};
        p.stayTicks = 3 * 1200;
        p.gazeTicks = 60;
        p.gazeCos = 0.96;
        p.gazeHeights = new double[]{2.37, 1.42};
        p.gazeRange = 64;
        Step lc1 = step(80, 80, "fase", 1, null, null, null, null);
        lc1.crackAt = new int[]{11, 19, 27, 33, 41, 45, 49, 57, 61, 67};
        lc1.crackSnd = new String[]{"stalker.run_crack_1", "stalker.run_crack_2", "stalker.run_crack_3", "stalker.run_crack_1", "stalker.run_crack_2",
                "stalker.run_crack_3", "stalker.run_crack_1", "stalker.run_crack_2", "stalker.run_crack_3", "stalker.run_crack_1"};
        p.steps.add(lc1);
        p.steps.add(step(76, 76, "fase", 1, "stalker.lc_voz_es", "stalker.lc_voz_en", "\u00a74Escapa de m\u00ed...", "\u00a74Escape from me..."));
        p.runVal = 2;
        p.chaseSound = "stalker.lc_music";
        p.runSound = "stalker.goat_crawl_scream";
        p.runSoundEvery = 128;
        p.chaseTicks = 1190;
        p.catchDist = 2;
        p.natMinTicks = 9600;
        p.natMaxTicks = 19200;
        ALL.put("stalker_lc", p);

        p = new FieldProfile();   // NUESTRA DIVERSION (12 bloques): mirarle la cara 3 s o acercarte a 3 -> habla, truena los huesos y te persigue 94 s
        p.dist = new int[]{26, 22, 30, 18, 14};
        p.stayTicks = 0;
        p.triggerDist = 3;
        p.gazeTicks = 140;
        p.gazeCos = 0.985;
        p.gazeHeights = new double[]{11.2};
        p.gazeRange = 96;
        Step t1 = step(100, 72, "fase", 1, "stalker.diversion_voz_es", "stalker.diversion_voz_en", "\u00a74Tu sufrimiento es nuestra diversi\u00f3n", "\u00a74Your suffering is our fun");
        Step t2 = step(68, 68, "fase", 2, null, null, null, null);
        t2.crackAt = new int[]{10, 22, 34, 46};
        t2.crackSnd = new String[]{"stalker.js_crack1", "stalker.js_crack2", "stalker.js_crack3", "stalker.js_crack1"};
        p.steps.add(t1);
        p.steps.add(t2);
        p.runVal = 3;
        p.chaseSound = "stalker.diversion_music";
        p.chaseTicks = 1884;
        p.catchDist = 2.2;
        p.catchDy = 10;
        p.yawOffset = 0f;
        p.natMinTicks = min(5);
        p.natMaxTicks = min(10);
        ALL.put("stalker_diversion", p);

        p = new FieldProfile();   // SOLO CORRE: mirarlo (o acercarte a 5) -> truena el cuello, "no me mires... solo corre", abre la boca y corre 35 s
        p.dist = new int[]{26, 22, 30, 18, 34, 14};
        p.spawnAround = true;
        p.stayTicks = 3 * 1200;
        p.triggerDist = 5;
        p.gazeTicks = 140;
        p.gazeHeights = new double[]{3.6, 2.0};
        p.gazeRadius = 1.6;
        p.gazeRange = 96;
        Step c1 = step(48, 48, "fase", 1, "stalker.run_crack", null, null, null);
        Step c2 = step(90, 80, "fase", 2, "stalker.solocorre_voz_es", "stalker.solocorre_voz_en", "\u00a74\u00a7lDEJA DE MIRARME... SOLO CORRE", "\u00a74\u00a7lSTOP LOOKING AT ME... JUST RUN");
        p.steps.add(c1);
        p.steps.add(c2);
        p.runVal = 3;
        p.runProp2 = "boca";
        p.runVal2 = 1;
        p.chaseSound = "stalker.solocorre_musica";
        p.chaseSound2 = "stalker.solocorre_grito";
        p.chaseSound2At = 1;
        p.runSound = "stalker.luz_run";
        p.runSoundEvery = 160;
        p.text = "\u00a74\u00a7lCORRE CORRE CORRE";
        p.textEn = "\u00a74\u00a7lRUN RUN RUN";
        p.chaseTicks = 708;
        p.catchDist = 1.8;
        p.darkAfter = 60;
        p.yawOffset = 0f;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_solocorre", p);

        p = new FieldProfile();   // watcher (1a vez): de pie, lejos, observandote; a 9 bloques desaparece, 10 s de oscuridad
        p.dist = new int[]{24, 22, 26, 20, 28, 18, 30};
        p.action = Action.VANISH;
        p.triggerDist = 9;
        p.darkMin = 200;
        p.darkMax = 200;
        p.vanishSound = "stalker.watcher";
        p.stayTicks = 12000;
        p.natMinTicks = min(20);
        p.natMaxTicks = min(30);
        p.natural = false;         // solo por el reloj: 20 min despues de ver el video 1 (WatcherClock)
        ALL.put("stalker_watcher", p);

        p = new FieldProfile();   // watcher (2a vez): mirarlo 7 s o acercarte a 8 bloques -> se truena la cabeza y te persigue ~34 s
        p.dist = new int[]{24, 22, 26, 20, 28, 18, 30};
        p.waitSound = "stalker.watcher_theme";
        p.triggerDist = 8;
        p.gazeTicks = 140;
        p.gazeCos = 0.95;
        p.preTicks = 48;
        p.preProp = "fase";
        p.preVal = 1;
        p.chaseSound = "stalker.watcher_chase";
        p.chaseSoundRepeat = 339;
        p.runSound = "stalker.hello_run";
        p.runSoundEvery = 60;
        p.text = "\u00a74\u00a7lCORRE";
        p.textEn = "\u00a74\u00a7lRUN";
        p.runProp = "fase";
        p.runVal = 2;
        p.chaseTicks = 678;
        p.catchDist = 1.8;
        p.stayTicks = 12000;
        p.natMinTicks = min(30);
        p.natMaxTicks = min(45);
        p.natural = false;         // 20 min despues de que el 1o desaparezca
        ALL.put("stalker_watcher2", p);

        p = new FieldProfile();   // cabra: 7.6.6 -> a 5 bloques "ven aqui" (habla o truena) y te persigue; mirarla 3 s = persecucion de la mirada
        p.dist = range(28, 16, 2);
        p.waitSound = "stalker.goat";
        p.goat766 = true;
        p.title = "\u00a74\u00a7lCORRE";
        p.titleEn = "\u00a74\u00a7lRUN";
        p.stopSounds = new String[]{"stalker.solocorre_musica", "stalker.goat_ven_aqui", "stalker.goat_ven_aqui_en", "twixxel.tsin_voz_es", "twixxel.tsin_voz_en"};
        p.chaseSound = "stalker.goat_chase";
        p.chaseSoundRepeat = 1200;
        p.chaseTicks = 1200;
        p.natMinTicks = min(5);
        p.natMaxTicks = min(10);
        ALL.put("stalker_goat", p);

        p = new FieldProfile();   // spotted: 7.6.6 -> a 5 bl "no tengas miedo"; a 2 grita "corre" (o a 10 "por que te alejas"), pose de huesos y te sigue 34.6 s
        p.dist = range(20, 10, 2);
        p.spot766 = true;
        p.stopSounds = new String[]{"stalker.spotted_nomiedo_es", "stalker.spotted_nomiedo_en", "stalker.spotted_alejas_es", "stalker.spotted_alejas_en", "stalker.solocorre_grito"};
        p.chaseSound = "stalker.spotted_chase";
        p.chaseTicks = 693;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_spotted", p);

        p = new FieldProfile();   // smiler: mirarlo 10 s lo activa
        p.dist = range(26, 14, 2);
        p.gazeTicks = 200;
        p.chaseSound = "stalker.smiler_chase";
        p.chaseSoundRepeat = 309;
        p.chaseTicks = 927;
        p.natMinTicks = min(15);
        p.natMaxTicks = min(20);
        ALL.put("stalker_smiler", p);

        p = new FieldProfile();   // desconocido: a 5 bloques grita (fase 2) y corre 30 s
        p.dist = new int[]{30, 31, 29, 32, 28, 33, 27, 26, 25};
        p.triggerDist = 5;
        p.preTicks = 36;
        p.preProp = "fase";
        p.preVal = 2;
        p.preSound = "stalker.unknown_scream";
        p.chaseTicks = 600;
        p.natMinTicks = min(30);
        p.natMaxTicks = min(35);
        ALL.put("stalker_unknown", p);

        p = new FieldProfile();   // ansiedad: a 5 bloques abre la cabeza y corre 46 s
        p.dist = range(20, 10, 2);
        p.waitSound = "stalker.ansiedad_spawn";
        p.triggerDist = 5;
        p.preTicks = 24;
        p.preProp = "fase";
        p.preVal = 1;
        p.chaseSound = "stalker.ansiedad_mom";
        p.chaseTicks = 923;
        p.runVal = 2;
        p.text = "§c§lRUN";
        p.yawOffset = 0f;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_ansiedad", p);

        p = new FieldProfile();   // hello: no se va solo; a 5 bloques se dobla y te persigue 1 min
        p.dist = new int[]{16, 14, 12, 10, 8};
        p.stayTicks = 0;
        p.waitSound = "stalker.hello";
        p.triggerDist = 5;
        p.preTicks = 24;           // 7.6.6 (twxHB_*): se dobla 24 t y "baila" con hello_hueso (721 t) en vez de la musica de antes
        p.preProp = "fase";
        p.preVal = 3;
        p.preSound = "stalker.hello_hueso";
        p.stopSounds = new String[]{"stalker.hello_hueso"};
        p.text = "§c§lRUN";
        p.chaseTicks = 697;
        p.catchDist = 1.3;
        p.runVal = 2;
        p.natMinTicks = 9000;
        p.natMaxTicks = 18000;
        ALL.put("stalker_hello", p);

        p = new FieldProfile();   // cuadrupedo blanco: sin sonido; si te acercas (4) desaparece y empieza el rojo
        p.dist = range(14, 6, 2);
        p.triggerDist = 4;
        p.action = Action.VANISH;
        p.followUp = "stalker_quad_red";
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_quad", p);

        p = new FieldProfile();   // hey: mirarlo 0.5 s -> voz, te quedas quieto, y se va dejandote a oscuras 3-11 s
        p.dist = range(18, 10, 2);
        p.gazeTicks = 10;
        p.action = Action.FREEZE_TALK;
        p.freezeSound = "stalker.hey_voice";
        p.freezeText = "§cHey human, look at this, you are next";
        p.freezeTicks = 84;
        p.darkMin = 60;
        p.darkMax = 220;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(20);
        ALL.put("stalker_hey", p);

        p = new FieldProfile();   // RUN: aparece detras de ti (tras la puerta), te habla, a 7 bloques truena la cabeza y corre 96 s
        p.dist = new int[]{9, 8, 7, 6, 5, 4};
        p.natural = false;
        p.spawnBehind = true;
        p.stayTicks = 1200;
        p.waitSound = "stalker.run_hola";
        p.waitRepeat = 200;
        p.waitText = "\u00a7cCome here human, I won't do anything to you";
        p.triggerDist = 7;
        p.preTicks = 48;
        p.preProp = "fase";
        p.preVal = 1;
        p.preSound = "stalker.run_crack";
        p.auraFrom = 24;           // 7.6.6: aura negra y temblor los ultimos 24 t antes de perseguir
        p.auraTo = 48;
        p.auraShakeAt = 24;
        p.chaseSound = "stalker.run";
        p.chaseTicks = 1920;
        p.runVal = 2;
        p.text = "\u00a7c\u00a7lRUN";
        p.yawOffset = 0f;
        ALL.put("stalker_run", p);

        p = new FieldProfile();   // LIGHT: solo en minas; te mira 3 s, truena el cuello y te persigue 94 s (se va con la luz)
        p.dist = new int[]{16, 14, 12, 18, 10, 20, 8};
        p.stayTicks = 6000;
        p.watchTicks = 60;
        p.triggerDist = 7;
        p.preTicks = 48;
        p.preProp = "fase";
        p.preVal = 1;
        p.preSound = "stalker.run_crack";
        p.chaseSound = "stalker.luz_chase";
        p.chaseTicks = 1884;
        p.runVal = 2;
        p.runSound = "stalker.luz_run";
        p.runSoundEvery = 160;
        p.text = "\u00a7c\u00a7lRUN";
        p.catchDist = 1.8;
        p.yawOffset = 0f;
        p.mineOnly = true;
        p.lightScare = true;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_luz", p);

        p = new FieldProfile();   // LUZ ROJA: aparece a 30 bloques; quieto si lo miras, corre si no; te mata si te alcanza
        p.dist = new int[]{30};
        p.spawnAround = true;
        p.redlight = true;
        p.watchTicks = 2;
        p.stayTicks = 2400;
        p.chaseTicks = 1200;
        p.runProp = "run";
        p.runVal = 1;
        p.catchDist = 1.5;
        p.yawOffset = -90f;
        p.natMinTicks = 27000;
        p.natMaxTicks = 36000;
        ALL.put("stalker_redlight", p);

        p = new FieldProfile();   // evilblack (castigo): persigue lo que queda de su musica; solo lo inicia EvilblackEvent
        p.dist = new int[]{14};
        p.chaseTicks = 694;
        p.catchDist = 1.8;
        p.natural = false;
        ALL.put("evilblack", p);

        p = new FieldProfile();   // envuelto (persecucion de la ventana): 40 s, solo se mueve cuando nadie lo mira
        p.redlight = true;
        p.runProp = "cara";
        p.runVal = 1;
        p.chaseSound = "stalker.envuelto_chase";
        p.chaseTicks = 800;
        p.catchDist = 1.6;
        p.natural = false;
        ALL.put("envuelto_run", p);

        p = new FieldProfile();   // criatura gritante: audio pesado al aparecer; a 5 bloques dobla la cabeza y te sigue 1 min
        p.dist = range(30, 18, 2);
        p.waitSound = "stalker.screamer_spawn";
        p.triggerDist = 5;
        p.preTicks = 48;
        p.preProp = "fase";
        p.preVal = 1;
        p.auraFrom = 25;           // 7.6.6: aura negra solo mientras grita (59-106 de 114 t en el addon)
        p.auraTo = 45;
        p.auraAlto = 4.5;
        p.auraShakeAt = 25;
        p.auraShakeTicks = 48;
        p.auraSfx = "twixxel.tsin_run_sfx";
        p.chaseSound = "stalker.screamer_chase1";
        p.chaseSound2 = "stalker.screamer_chase2";
        p.chaseSound2At = 127;
        p.chaseTicks = 1200;
        p.runVal = 2;
        p.runProp2 = "run";
        p.catchDist = 1.7;
        p.natMinTicks = 18000;
        p.natMaxTicks = 27000;
        ALL.put("stalker_screamer", p);

        p = new FieldProfile();   // observador: quieto mirandote; a 5 bloques truena el cuello (3 crujidos) y corre 30.7 s
        p.dist = new int[]{30, 28, 26, 24, 22, 20, 18};
        p.stayTicks = 12000;
        p.triggerDist = 5;
        p.preTicks = 50;
        p.preProp = "fase";
        p.preVal = 1;
        p.preSound = "stalker.run_crack";
        p.chaseSound = "stalker.observer_chase";
        p.chaseSoundRepeat = 307;
        p.chaseTicks = 614;
        p.runVal = 2;
        p.text = "\u00a7c\u00a7lRUN";
        p.catchDist = 2.5;
        p.yawOffset = 0f;
        p.natMinTicks = min(15);
        p.natMaxTicks = min(40);
        ALL.put("stalker_observer", p);

        p = new FieldProfile();   // jester: mirarlo 3 s -> RUN y te sigue 44.3 s; si te acercas a 6 antes, desaparece
        p.dist = new int[]{22, 20, 18, 16, 14, 12};
        p.stayTicks = 6000;
        p.gazeTicks = 60;
        p.gazeCos = 0.95;
        p.vanishNear = 6;
        p.darkMin = 100;
        p.darkMax = 100;
        p.chaseSound = "stalker.jester_chase";
        p.chaseTicks = 886;
        p.catchDist = 2.0;
        p.text = "\u00a7c\u00a7lRUN";
        p.darkAfter = 100;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_jester", p);

        p = new FieldProfile();   // GOAT JESTER: te saluda; si te acercas a 6 (pasados 2 s) truena el cuello y te persigue 44 s; si te metes en un hoyo baja de cabeza
        p.dist = new int[]{12, 11, 10, 13, 9, 14};
        p.stayTicks = 6000;
        p.triggerDist = 6;
        p.graceTicks = 40;
        p.waitSound = "stalker.hello_run";
        p.waitRepeat = 1000000;
        p.preTicks = 48;
        p.preProp = "fase";
        p.preVal = 1;
        p.preSound = "stalker.run_crack";
        p.chaseSound = "stalker.goat_jester_chase";
        p.chaseTicks = 886;
        p.runVal = 2;
        p.text = "\u00a7c\u00a7lRUN";
        p.catchDist = 2.0;
        p.darkAfter = 60;
        p.yawOffset = -90f;
        p.pitClimb = true;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_goat_jester", p);

        p = new FieldProfile();   // solo te quiere ver: si ves aunque sea un pedacito, texto y corre 15.4 s; mirando una ventana la rompe
        p.dist = new int[]{24, 22, 20, 18, 16, 14};
        p.stayTicks = 2400;
        p.gazeTicks = 1;
        p.gazeCos = 0.62;
        p.preTicks = 30;
        p.preProp = "fase";
        p.preVal = 1;
        p.preText = "\u00a7cIgn\u00f3ralo, solo te quiere ver...";
        p.preTextEn = "\u00a7cIgnore it, it just wants to see you...";
        p.chaseSound = "stalker.smiler_chase";
        p.chaseTicks = 308;
        p.runProp = "fase";
        p.runVal = 2;
        p.runProp2 = "run";
        p.runVal2 = 1;
        p.catchDist = 1.6;
        p.windowScene = true;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(15);
        ALL.put("stalker_miron", p);

        p = new FieldProfile();   // tortura (fase de persecucion): musica 46 s, corre
        p.natural = false;
        p.chaseSound = "stalker.tortura";
        p.chaseTicks = 915;
        p.runProp = "corre";
        p.runVal = 1;
        p.catchDist = 1.3;
        p.yawOffset = 0f;
        ALL.put("stalker_tortura_run", p);

        p = new FieldProfile();   // cueva (fase de persecucion): 30 s, al final truena y te deja a oscuras 3 s
        p.natural = false;
        p.chaseSound = null;
        p.chaseTicks = 600;
        p.runProp = "fase";
        p.runVal = 4;
        p.catchDist = 1.35;
        p.darkAfter = 60;
        p.yawOffset = 0f;
        ALL.put("stalker_cueva_run", p);
    }

    // ------------------------------------------------------------------ 7.6.6: perseguidores simples (Tanda 70)

    /** Alturas de mirada como Bs() del addon: la cabeza y el 80 % y 60 % del camino desde los pies. */
    private static double[] eyes(double head) {
        return new double[]{head, head * 0.8, head * 0.6};
    }

    private static int[] spread(int from, int to) {
        int[] r = new int[to - from + 1];
        for (int i = 0; i < r.length; i++) r[i] = from + i;
        return r;
    }

    private static final String NO_VERME = "\u00a7cNo debiste verme", NO_VERME_EN = "\u00a7cYou shouldn't have seen me";

    /** The Locust del overworld (P54443): espera, a 5 bloques se dobla y te persigue 566 t con su musica; mata con su OJS. */
    private static FieldProfile locust() {
        FieldProfile p = new FieldProfile();
        p.dist = spread(25, 40);
        p.spawnAround = true;
        p.outsideOnly = true;
        p.overworldOnly = true;
        p.stayTicks = 7200;
        p.leaveFar = 120;
        p.waitSound = "stalker.creador_chase";     // el addon pone este audio al aparecer (Ie)
        p.triggerDist = 5;
        Step s = step(48, 48, "fase", 5, null, null, null, null);
        s.crackAt = new int[]{4, 12, 20};
        s.crackSnd = new String[]{"stalker.js_crack1", "stalker.js_crack2", "stalker.js_crack3"};
        s.crackShake = 0.4f;
        p.steps.add(s);
        p.runVal = 2;
        p.chaseSound = "stalker.locust_chase";
        p.chaseSoundRepeat = 283;
        p.chaseTicks = 566;
        p.speed = 0.28;
        p.catchDist = 2.2;
        p.distBar = true;
        p.footstep = "minecraft:entity.spider.step";
        p.footstepEvery = 9;
        p.leaveProp = "fase";
        p.leaveVal = 3;
        p.leaveTicks = 12;
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(30);
        p.natMaxTicks = min(45);
        return p;
    }

    static {
        FieldProfile p;

        p = new FieldProfile();   // EL CREADOR (P53144): afuera, a 30-45 bl; mirarlo 2 s o acercarte a 5 -> "Hola", se dobla y te persigue 60 s
        p.dist = spread(30, 45);
        p.spawnAround = true;
        p.outsideOnly = true;
        p.overworldOnly = true;
        p.stayTicks = 7200;
        p.leaveFar = 120;
        p.triggerDist = 5;
        p.gazeTicks = 40;
        p.gazeCos = 0.975;
        p.gazeHeights = eyes(1.7);
        p.gazeDecay = 2;
        Step cr1 = step(50, 50, "fase", 1, "stalker.peek_hola", "stalker.peek_hi", null, null);
        cr1.chat = "\u00a74<El Creador> Hola";
        cr1.chatEn = "\u00a74<The Creator> Hello";
        Step cr2 = step(34, 34, "fase", 2, "stalker.vendado_huesos", null, null, null);
        cr2.dark = 1280;
        cr2.shake = 0.6f;
        cr2.shakeTicks = 24;
        cr2.crackAt = new int[]{2, 12, 20};
        cr2.crackSnd = new String[]{"stalker.js_crack1", "stalker.js_crack2", "stalker.js_crack3"};
        p.steps.add(cr1);
        p.steps.add(cr2);
        p.runVal = 3;
        p.chaseSound = "stalker.creador_chase";
        p.chaseTicks = 1200;
        p.speed = 0.3;
        p.catchDist = 1.6;
        p.distBar = true;
        p.distPre = "\u00a74NO DEBISTE SALUDAR.. ";
        p.distPreEn = "\u00a74YOU SHOULDN'T HAVE SAID HI.. ";
        p.darkEvery = 200;
        p.darkLen = 260;
        p.clearDarkEnd = true;
        p.leaveProp = "fase";
        p.leaveVal = 4;
        p.leaveTicks = 40;
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(10);
        p.natMaxTicks = min(20);
        ALL.put("creador", p);

        p = new FieldProfile();   // THE BOILED ONE (P53651): afuera, a 14-26 bl; a 2.5 bl truena (5 crujidos) y te persigue 32.5 s
        p.dist = spread(14, 26);
        p.spawnAround = true;
        p.outsideOnly = true;
        p.overworldOnly = true;
        p.stayTicks = 7200;
        p.leaveFar = 120;
        p.waitSound = "stalker.boiled_aparece";
        p.triggerDist = 2.5;
        Step bo = step(52, 52, "fase", 1, null, null, null, null);
        bo.crackAt = new int[]{3, 11, 19, 28, 35};
        bo.crackSnd = new String[]{"stalker.js_crack1", "stalker.js_crack2", "stalker.js_crack3", "stalker.js_crack2", "stalker.js_crack1"};
        bo.crackShake = 0.35f;
        p.steps.add(bo);
        p.runVal = 2;
        p.chaseSound = "stalker.boiled_chase";
        p.chaseTicks = 650;
        p.speed = 0.32;
        p.catchDist = 1.7;
        p.distBar = true;
        p.leaveProp = "fase";
        p.leaveVal = 3;
        p.leaveTicks = 40;
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(30);
        p.natMaxTicks = min(45);
        ALL.put("boiled", p);

        p = new FieldProfile();   // CRIATURA DE SANGRE (P55477): a 16-28 bl; mirarla 3 s o acercarte a 2.5 -> habla 6 s y te persigue 43 s
        p.dist = spread(16, 28);
        p.spawnAround = true;
        p.overworldOnly = true;
        p.stayTicks = 12000;
        p.leaveFar = 140;
        p.waitSound = "stalker.sangre_aparece";
        p.triggerDist = 2.5;
        p.gazeTicks = 60;
        p.gazeCos = 0.975;
        p.gazeHeights = new double[]{5.3, 2.6, 2.1, 1.6};
        Step sa = step(120, 120, "fase", 1, "stalker.sangre_voz", "stalker.sangre_voz_en", null, null);
        sa.chat = "\u00a74La criatura de sangre: \u00a7cla humanidad no sirve, corre lejos de m\u00ed";
        sa.chatEn = "\u00a74The creature of blood: \u00a7chumanity is useless, run far away from me";
        p.steps.add(sa);
        p.runVal = 2;
        p.chaseSound = "stalker.sangre_chase";
        p.chaseTicks = 867;
        p.speed = 0.28;
        p.catchDist = 1.8;
        p.distBar = true;
        p.title = "\u00a74\u00a7lCORRE LEJOS DE M\u00cd";
        p.titleEn = "\u00a74\u00a7lRUN FAR AWAY FROM ME";
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(45);
        p.natMaxTicks = min(45);
        ALL.put("criatura_sangre", p);

        p = new FieldProfile();   // CRIATURA AMARILLA (P55781): gigante; mirarla 5 s o acercarte a 5.5 -> truena 2.7 s y te persigue 43 s
        p.dist = spread(16, 28);
        p.spawnAround = true;
        p.overworldOnly = true;
        p.stayTicks = 12000;
        p.leaveFar = 140;
        p.waitSound = "stalker.amarilla_aparece";
        p.triggerDist = 5.5;
        p.gazeTicks = 100;
        p.gazeCos = 0.975;
        p.gazeHeights = new double[]{5.3, 2.6, 2.1, 1.6};
        Step am = step(54, 54, "fase", 1, null, null, null, null);
        am.crackAt = new int[]{6, 18, 30, 40};
        am.crackSnd = new String[]{"stalker.run_crack_1", "stalker.run_crack_1", "stalker.run_crack_1", "stalker.run_crack_1"};
        p.steps.add(am);
        p.runVal = 2;
        p.chaseSound = "stalker.amarilla_chase";
        p.chaseTicks = 867;
        p.speed = 0.281;
        p.catchDist = 1.8;
        p.distBar = true;
        p.title = "\u00a74\u00a7lCORRE";
        p.titleEn = "\u00a74\u00a7lRUN";
        p.runSound = "stalker.hello_run";          // en espanol usa hello_run_es solo
        p.runSoundEvery = 100;
        p.crawlSound = "stalker.js_goat";
        p.crawlEvery = 160;
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(20);
        p.natMaxTicks = min(35);
        ALL.put("criatura_amarilla", p);

        p = new FieldProfile();   // ESTRELLA CON OJO (P60301): mirarla 5 s o acercarte a 3 -> voz "No debiste verme" y te persigue 46 s a oscuras
        p.dist = new int[]{20, 16, 24, 13, 28};
        p.spawnAround = true;
        p.overworldOnly = true;
        p.stayTicks = 3600;
        p.triggerDist = 3;
        p.gazeTicks = 100;
        p.gazeCos = 0.975;
        p.gazeHeights = new double[]{3.1, 2.5, 1.9};
        p.gazeDecay = 1;
        Step eo = step(50, 50, "fase", 1, "stalker.estrella_voz_es", "stalker.estrella_voz_en", NO_VERME, NO_VERME_EN);
        eo.dark = 120;
        p.steps.add(eo);
        p.runVal = 1;                               // el addon no cambia la fase al perseguir
        p.chaseSound = "stalker.estrella_musica";
        p.chaseTicks = 920;
        p.speed = 0.2806;
        p.catchDist = 1.9;
        p.catchDy = 4;
        p.text = NO_VERME;
        p.textEn = NO_VERME_EN;
        p.textEvery = 10;
        p.darkEvery = 40;
        p.darkLen = 80;
        p.clearDarkEnd = true;
        p.stopSounds = new String[]{"stalker.estrella_voz_es", "stalker.estrella_voz_en"};
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(45);
        p.natMaxTicks = min(45);
        ALL.put("estrella_ojo", p);

        p = new FieldProfile();   // CRIATURA GRITANTE 2 (P60034): "te sientes vigilado"; mirarla 1 s o acercarte a 4 -> grita y te persigue a oscuras
        p.dist = new int[]{22, 18, 26, 14, 30};
        p.spawnAround = true;
        p.overworldOnly = true;
        p.stayTicks = 2400;
        p.spawnText = "\u00a7cTe sientes vigilado por alguien...";
        p.spawnTextEn = "\u00a7cYou feel watched by someone...";
        p.triggerDist = 4;
        p.gazeTicks = 20;
        p.gazeCos = 0.975;
        p.gazeHeights = new double[]{3.6, 1.65, 1.3, 1.0};
        p.gazeDecay = 2;
        Step g1 = step(10, 10, "fase", 0, null, null, NO_VERME, NO_VERME_EN);
        g1.dark = 10 + 386 * 2 + 40;
        Step g2 = step(70, 70, "fase", 1, "stalker.gritante2_chase", null, NO_VERME, NO_VERME_EN);
        p.steps.add(g1);
        p.steps.add(g2);
        p.runVal = 2;                               // acecho; corre segun la velocidad (como en el addon)
        p.chaseSound2 = "stalker.gritante2_chase"; // el grito se repite a los 386 t de empezar
        p.chaseSound2At = 386 - 70;
        p.chaseTicks = 386 * 2 - 70;
        p.speed = 0.2806;
        p.catchDist = 1.7;
        p.text = NO_VERME;
        p.textEn = NO_VERME_EN;
        p.textEvery = 10;
        p.darkEvery = 40;
        p.darkLen = 80;
        p.clearDarkEnd = true;
        p.stopSounds = new String[]{"stalker.gritante2_chase"};
        p.smoke = true;
        p.natMinTicks = min(45);
        p.natMaxTicks = min(45);
        ALL.put("stalker_screamer2", p);

        p = new FieldProfile();   // EL STALKER DE ATRAS (P57813): musica y "CORRE"; al segundo aparece 10 bl detras y te persigue 25 s (motor del RUN)
        p.dist = new int[]{10, 9, 11, 8, 12};
        p.spawnBehind = true;
        p.stayTicks = 0;
        p.triggerDist = 1000;
        Step at = step(20, 20, "fase", 0, "stalker.atras_musica", null, "\u00a7cCorrer no te servir\u00e1 de nada", "\u00a7cRunning won't help you");
        at.dark = 514 + 40;
        at.title = "\u00a74\u00a7lCORRE";
        at.titleEn = "\u00a74\u00a7lRUN";
        p.steps.add(at);
        p.runVal = 2;
        p.chaseTicks = 514 - 20;
        p.catchDist = 2.0;
        p.runSound = "stalker.atras_pasos";
        p.runSoundEvery = 107;
        p.text = "\u00a7cCorrer no te servir\u00e1 de nada";
        p.textEn = "\u00a7cRunning won't help you";
        p.textEvery = 20;
        p.title = "\u00a74\u00a7lCORRE";
        p.titleEn = "\u00a74\u00a7lRUN";
        p.darkDuring = true;
        p.clearDarkEnd = true;
        p.stopSounds = new String[]{"stalker.atras_musica"};
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(40);
        p.natMaxTicks = min(45);
        ALL.put("stalker_atras", p);

        // CRACK 1 y 2 (P47119): aparecen a 6-11 bl flotando, suena un crujido; mirarlo 3 s o acercarte a 2 -> crujido, oscuridad 10 s y se va
        for (String id : new String[]{"stalker_crack1", "stalker_crack2"}) {
            p = new FieldProfile();
            p.dist = spread(6, 11);
            p.spawnAround = true;
            p.floatY = 1;
            p.stayTicks = 6000;
            p.waitSound = "stalker.js_crack1";
            p.action = Action.VANISH;
            p.triggerDist = 2;
            p.gazeTicks = 60;
            p.gazeCos = 0.95;
            p.gazeHeights = new double[]{1.75};
            p.gazeRange = 48;
            p.vanishSound = "stalker.js_crack2";
            p.darkMin = 200;
            p.darkMax = 200;
            p.vanishBlind = 40;
            p.smoke = true;
            p.natMinTicks = id.endsWith("1") ? min(10) : min(15);
            p.natMaxTicks = id.endsWith("1") ? min(15) : min(30);
            ALL.put(id, p);
        }
    }

    // ------------------------------------------------------------------ EL VENDADO y DOCTOR NOWHERE (Tanda 71)
    private static final Map<Integer, FieldProfile> VENDADO_CHASE = new HashMap<>();
    private static final String[] VENDADO_AMB = {"stalker.vendado_huesos", "minecraft:ambient.cave", "minecraft:block.wooden_door.close", "minecraft:block.stone.step"};

    private static void vendadoChaseFields(FieldProfile p, int ticks) {
        p.runProp = "estado";
        p.runVal = 2;                             // CORRER
        p.chaseSound = "stalker.vendado_chase";
        p.chaseTicks = ticks;
        p.speed = 0.3;
        p.catchDist = 1.6;
        p.distBar = true;
        p.nearBarDist = 10;
        p.nearBar = "\u00a7c\u26a0EST\u00c1 MUY CERCA DE TI\u26a0";
        p.nearBarEn = "\u00a7c\u26a0IT IS VERY CLOSE TO YOU\u26a0";
        p.randSounds = VENDADO_AMB;
        p.randFirst = 0.35;
        p.leaveProp = "estado";
        p.leaveVal = 3;                           // HUNDIR
        p.leaveTicks = 80;
        p.leaveSound = "stalker.vendado_huesos";
        p.yawOffset = 0f;
        p.smoke = true;
    }

    /** Persecucion comun del vendado (J() P52185): vendado_chase, barra de distancia, vel 0.3, mata a 1.6, al final se hunde. */
    public static FieldProfile vendadoChase(int ticks) {
        return VENDADO_CHASE.computeIfAbsent(ticks, k -> {
            FieldProfile p = new FieldProfile();
            p.natural = false;
            p.stayTicks = 0;
            vendadoChaseFields(p, k);
            return p;
        });
    }

    static {
        FieldProfile p = new FieldProfile();   // VENDADO GRITON (P52243): a 24-32 bl; sale 40 t; mirarlo 3 s o acercarte a 12 -> grita y te persigue 40 s
        p.natural = false;                     // lo elige VendadoEvent (una variante al azar)
        p.dist = spread(24, 32);
        p.spawnAround = true;
        p.stayTicks = 3600 + 40;
        p.introTicks = 40;
        p.introProp = "estado";
        p.introVal = 6;                        // SALIR
        p.introSound = "stalker.vendado_huesos";
        p.gazeTicks = 60;
        p.gazeCos = 0.85;
        p.gazeHeights = new double[]{1.8};
        p.gazeDecay = 2;
        p.triggerDist = 12;
        p.waitAmb = "minecraft:ambient.cave";
        p.waitAmbEvery = 120;
        Step gr = step(50, 50, "estado", 1, "stalker.vendado_huesos", null, null, null);
        gr.crackAt = new int[]{1};
        gr.crackSnd = new String[]{"stalker.js_golpe"};
        gr.shake = 0.8f;
        gr.shakeTicks = 48;
        gr.nausea = 120;
        gr.slow = 30;
        gr.slowAmp = 2;
        p.steps.add(gr);
        vendadoChaseFields(p, 800);
        p.natMinTicks = min(8);
        p.natMaxTicks = min(15);
        ALL.put("vendado_griton", p);

        p = new FieldProfile();                // DOCTOR NOWHERE afuera (P52881): tras "sal afuera", a 18-26 bl; a 5 bl se dobla y te persigue 65.6 s
        p.natural = false;                     // lo saca DoctorEvent (si sales en los 3 min)
        p.dist = spread(18, 26);
        p.spawnAround = true;
        p.overworldOnly = true;
        p.stayTicks = 1200;
        p.leaveFar = 80;
        p.waitSound = "stalker.doctor_espera";
        p.triggerDist = 5;
        Step db = step(34, 34, "fase", 1, "stalker.vendado_huesos", null, null, null);
        db.crackAt = new int[]{1};
        db.crackSnd = new String[]{"stalker.js_golpe"};
        db.shake = 0.8f;
        db.shakeTicks = 32;
        p.steps.add(db);
        p.runVal = 2;
        p.chaseSound = "stalker.smiler_chase";    // se repite cada 308 t
        p.chaseSoundRepeat = 308;
        p.chaseSound2 = "stalker.vendado_chase";
        p.chaseSound2At = 1;
        p.chaseTicks = 1312;
        p.speed = 0.3;
        p.catchDist = 1.7;
        p.title = "\u00a74\u00a7lVEN AQU\u00cd";
        p.titleEn = "\u00a74\u00a7lCOME HERE";
        p.titleEvery = 600;
        p.leaveProp = "fase";
        p.leaveVal = 3;
        p.leaveTicks = 40;
        p.yawOffset = 0f;
        p.smoke = true;
        p.natMinTicks = min(15);
        p.natMaxTicks = min(30);
        ALL.put("doctor_nowhere", p);
    }
}
