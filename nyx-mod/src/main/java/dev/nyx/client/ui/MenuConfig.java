package dev.nyx.client.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Ustawienia menu Nyx (config/nyx-menu.json): motyw i ulubione serwery. */
public final class MenuConfig {

    private static final Path LOCAL = FabricLoader.getInstance().getConfigDir().resolve("nyx-menu.json");
    /** Wspólny plik dla wszystkich instancji (…/NyxClient/nyx-menu.json) – ustawienia idą za tobą. */
    private static final Path FILE = shared();

    private static Path shared() {
        try {
            Path game = FabricLoader.getInstance().getGameDir().toAbsolutePath();
            Path inst = game.getParent();
            if (inst != null && inst.getFileName().toString().equals("instances") && inst.getParent() != null) {
                return inst.getParent().resolve("nyx-menu.json");
            }
        } catch (Exception ignored) {
        }
        return LOCAL;
    }

    /** Folder wspólny dla wszystkich instancji (…/NyxClient/nazwa), a bez launchera config/nyx-nazwa. */
    static Path sharedDir(String name) {
        return FILE.equals(LOCAL) ? LOCAL.resolveSibling("nyx-" + name) : FILE.resolveSibling(name);
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static MenuConfig instance;

    public String theme = "mono";
    public List<Server> servers = new ArrayList<>();
    /** Pokazywanie aktualnie granej muzyki (Spotify itp.). */
    public boolean music = true;
    /** Ulubione serwery (adresy z listy serwerów Minecrafta). */
    public java.util.Set<String> favorites = new java.util.LinkedHashSet<>();
    public boolean island = true, islandMusic = true, stats = true, coords = true, fps = true, bps = true, ping = true;
    public boolean petals = true, glitch = true;
    /** Rozmycie tapety na ekranie głównym 0..1. */
    public float blur = 0.35f;
    /** Krycie Dynamic Island 0.1..1. */
    public float islandOpacity = 0.55f;

    // ── Lyrics 3D ──
    public boolean lyrics = true;
    /** 0 wers, 1 słowo po słowie, 2 rozsypane. */
    public int lyMode = 1;
    /** 0 za kamerą, 1 w miejscu. */
    public int lyAnchor = 1;
    /** 0 Poppins Bold, 1 SemiBold, 2 Regular, 3 Minecraft, 4 Uniform. */
    public int lyFont = 0;
    public int lyColor = 0xFFFFFFFF, lyColor2 = 0xFF9CA3AF;
    public boolean lyGradient = false, lyGlow = true, lyOutline = false, lyShadow = true, lyComets = true, lyThrough = true;
    /** Rozmiar 0..1 (0.5x..2x), odległość 0..1 (2..12 bloków), wysokość 0..1 (-1.5..+1.5 bloku). */
    public float lySize = 0.4f, lyDistance = 0.25f, lyHeight = 0.55f;
    /** Ile poprzednich wersów widać nad aktualnym. */
    public int lyHistory = 1;
    /** Wejście: 0 zanikanie, 1 wjazd, 2 pop, 3 pisanie; wyjście: 0 zanikanie, 1 w górę, 2 zmniejszenie, 3 glitch. */
    public int lyEnter = 1, lyExit = 1;
    /** Korekta synchronizacji w ms (+ = tekst wcześniej). */
    public int lyOffset = 0;
    /** Kolory wzięte z okładki piosenki, podgląd następnego wersu. */
    public boolean lyCover = true, lyNext = true;

    // ── Item w ręce ──
    public boolean vm = true, vmToolsOnly = true, vmNoEquip = false;
    /** Wspólne ustawienia i własne dla grup („@sword”) albo itemów („minecraft:mace”). */
    public Hold vmAll;
    public java.util.Map<String, Hold> vmItems = new java.util.LinkedHashMap<>();
    /** Stare pola: przy pierwszym uruchomieniu przechodzą do vmAll. Rozmiar 0.3..1.5, przesunięcie X/Y/Z w blokach (-0.5..0.5). */
    public float vmScale = 1f, vmX = 0f, vmY = 0f, vmZ = 0f;
    /** Machanie: 0 jak w grze, 1 góra–dół, 2 płynne, 3 brak; siła 0..2. */
    public int vmSwing = 0;
    public float vmSwingAmount = 1f;

    /** Własne ekrany ładowania (świat, serwer, komunikaty). */
    public boolean loading = true;

    // ── Custom sky ──
    public boolean sky = false;
    /** Chowa chmury Minecrafta (bez zmiany opcji gry). */
    public boolean noClouds = false;
    /** Niebo nocne i dzienne ("" = zwykłe niebo Minecrafta). */
    public String skyId = "aurora", skyDayId = "clear";
    public float skyBrightness = 1f;

    // ── Aura ──
    public boolean aura = false, auraOthers = false, auraRainbow = false, auraGradient = true, auraGround = true, auraSparks = true,
            auraFirstPerson = false;
    public int auraStyle = 0, auraColor = 0xFFD946EF, auraColor2 = 0xFF8B5CF6, auraRings = 2;
    /** Obrys bloku. */
    public boolean outline = false, outlineFill = false, outlineRainbow = false;
    public int outlineColor = 0xFFFFFFFF;
    public float outlineWidth = 0.3f, outlineAlpha = 0.8f, outlineFillAlpha = 0.15f;
    /** Kolor trafienia (zamiast czerwonego mignięcia). */
    public boolean hitColor = false;
    public int hitColorRgb = 0xFFC084FC;
    public float hitAlpha = 0.6f;
    /** Dźwięki trafień: numer dźwięku z {@link Asmr}, tryb 0 wybrany, 1 losowy z grupy, 2 losowy ze wszystkich. */
    public boolean hitSounds = false, hsVary = true;
    public int hsSound = 0, hsMode = 0;
    public float hsVolume = 0.7f, hsPitch = 0.5f;
    /** Cząsteczki trafień. */
    public boolean hitParticles = false, hpAlwaysCrit = true, hpSharpness = true;
    public float hpMultiplier = 0.3f;
    /** Graficzne cząsteczki trafień (styl, kolory, fizyka – suwaki 0..1). */
    public boolean hpVanilla = false, hpShockwave = true, hpFlash = true, hpShrink = true, hpCritBoost = true, hpHalo = true;
    public int hpStyle = 0, hpColorMode = 1, hpColor = 0xFFC084FC, hpColor2 = 0xFF60A5FA;
    public float hpCount = 0.4f, hpSize = 0.4f, hpThickness = 0.35f, hpLength = 0.5f, hpSpeed = 0.5f, hpLife = 0.4f, hpGravity = 0.3f,
            hpDrag = 0.5f, hpGlow = 0.6f, hpSpread = 0.5f;
    /** Efekty zabójstwa. */
    public boolean killFx = false, kfSound = true;
    public int kfStyle = 0, kfColorMode = 1, kfColor = 0xFFF472B6, kfColor2 = 0xFFFDE047;
    public float kfSize = 0.5f, kfAmount = 0.5f;
    /** Kółka skoku; jcWhen: 0 skok, 1 lądowanie, 2 oba. */
    public boolean jumpCircles = false, jcOthers = false, jcWall = true, jcSparks = true;
    public int jcStyle = 0, jcWhen = 0, jcColorMode = 1, jcColor = 0xFFF472B6, jcColor2 = 0xFF818CF8;
    public float jcSize = 0.4f, jcTime = 0.4f, jcGlow = 0.6f, jcSpin = 0.7f;
    /** Szklana kałuża pod nogami (buMove – tylko w ruchu). */
    public boolean bubble = false, buMove = false, buOthers = false;
    public int buColor = 0xFF7DD3FC;
    public float buSize = 0.4f, buStretch = 0.6f, buWobble = 0.5f, buFilm = 0.5f, buStrength = 0.9f;
    /** Free look (domyślnie lewy Alt). */
    public boolean freelook = false, flToggle = false;
    public int flKey = 342;
    /** Smuga za graczem. */
    public boolean trail = false, trOthers = false, trFirstPerson = false, trOnlyMoving = true;
    public int trStyle = 0, trColorMode = 1, trColor = 0xFFC084FC, trColor2 = 0xFF22D3EE;
    public float trWidth = 0.4f, trLength = 0.5f, trGlow = 0.6f, trHeight = 0.1f;
    /** Hitboxy (rysowane normalnie w świecie – ściany je zasłaniają). */
    public boolean hitboxes = false, hbPlayers = true, hbMobs = true, hbAnimals = true, hbItems = false, hbProjectiles = true, hbSelf = false,
            hbEyeLine = false, hbLook = false, hbHurt = true, hbTarget = true, hbRainbow = false, hbFade = true;
    public int hbPlayerColor = 0xFFFFFFFF, hbMobColor = 0xFFF87171, hbAnimalColor = 0xFF86EFAC, hbItemColor = 0xFFFDE047, hbTargetColor = 0xFFC084FC;
    public float hbWidth = 0.35f, hbFill = 0.08f, hbAlpha = 0.9f, hbDistance = 0.5f;
    /** Automatyczna optymalizacja. */
    public boolean autoOpt = true, adaptive = false, bgFps = true;
    public boolean autoOptDone = false;
    public int fpsTarget = 1;
    /** Czas i pogoda tylko u ciebie. */
    public boolean timeChanger = false, tcFreeze = true;
    public float tcTime = 0.25f;
    public int tcWeather = 0;
    /** Niski ogień i tarcza. */
    public boolean lowFire = false;
    public float fireOffset = 0.5f, shieldOffset = 0.3f, fireAlpha = 1f;
    /** Nametagi. */
    public boolean nametags = false, ntSelf = true, ntShadow = true;
    public float ntBackground = 0.25f, ntScale = 0.5f;
    /** Serca nad głową. */
    public boolean healthTags = false, htSelf = false, htMobs = false, htAbsorb = true, htNumber = true;
    public float htScale = 0.5f, htHeight = 0.3f;
    /** Własne serca (edytor tekstur): 9×9 ARGB. */
    public boolean customHearts = false;
    public int[] heartFull, heartEmpty;
    /** HUD: zbroja i ekwipunek. */
    public boolean armorHud = false, armorHands = true, invHud = false, invBg = true;
    public int armorLayout = 0, armorDurability = 0;
    /** Karta gracza po najechaniu: układ (karta/szeroka/mini), miejsce (z edytora/przy celowniku), liczba życia, kolor paska. */
    public boolean target = false, tgFace = true, tgName = true, tgHearts = true, tgBar = true, tgAbsorb = true, tgPing = false,
            tgArmor = true, tgHands = true, tgEmpty = false, tgMobs = false, tgAnim = true, tgHit = true, tgLow = true;
    public int tgLayout = 0, tgPlace = 0, tgNumber = 1, tgColor = 0, tgOwn = 0xFFC084FC, tgDurability = 0;
    /** Klawisze i CPS: kolor (motyw/własny/tęcza). */
    public boolean keys = false, keysMouse = true, keysCps = true, keysSpace = true, cps = false;
    public int keysColor = 0, keysOwn = 0xFFC084FC;
    public float keysOpacity = 0.55f, keysRound = 0.5f;
    /** Efekty mikstur (układ pionowy/poziomy) i liczniki przedmiotów (poziomy/pionowy). */
    public boolean effects = false, fxNames = true, fxBlink = true, fxHide = true, fxBg = true;
    public int fxLayout = 0;
    public boolean counter = false, countZero = false, countBg = true;
    public int countLayout = 0;
    public java.util.List<String> countItems = new java.util.ArrayList<>(java.util.List.of("totem", "pearl", "gapple", "arrow"));
    public float tgOpacity = 0.7f, tgBarH = 0.45f, tgRange = 0.4f, tgHold = 0.2f;
    /** Ręka: prędkość machania (0.5 = vanilla). */
    public float vmSwingSpeed = 0.5f;
    /** Własny celownik (suwaki 0..1). */
    public boolean crosshair = false, chOutline = true, chDot = false, chDynamic = false, chTarget = false, chCustomTint = false;
    public int chStyle = 0, chColor = 0xFFFFFFFF, chOutlineColor = 0xFF000000, chTargetColor = 0xFFF87171;
    public float chSize = 0.3f, chThickness = 0.25f, chGap = 0.3f, chOpacity = 1f;
    public int[] chCustom;
    public boolean glossyArmor = false, glossOnlyEnchanted = false, glossReverse = false;
    public int glossStyle = 0, glossColor = 0xFFFFFFFF, glossBands = 1;
    /** Suwaki 0..1; moc: 0.5 = 100%, 1 = 200%. */
    public float glossStrength = 0.5f, glossSpeed = 0.4f, glossWidth = 0.4f, glossSize = 0.5f, glossAngle = 0.28f;
    public float auraFlow = 0.6f, auraSparkCount = 0.3f;
    public float auraSize = 0.4f, auraSpeed = 0.5f, auraThickness = 0.5f, auraGlow = 0.7f, auraWobble = 0.5f, auraBob = 0.4f;

    // ── Motion blur ──
    public boolean motionBlur = false;
    public float mbStrength = 0.4f;
    public int mbQuality = 1;

    // ── Mokry świat i szklana postać ──
    /** Tryb: 0 = gdy pada, 1 = zawsze. */
    public boolean wet = false, wetRain = false, wetStreaks = true;
    public int wetMode = 1, wetQuality = 1;
    public float wetReflect = 0.9f, wetPuddles = 0.55f, wetRipples = 0.6f;
    public boolean glass = false, glassHand = true;

    // ── Czcionki ──
    /** Miejsce (Fonts.SCOPES) → id czcionki; brak wpisu = domyślna. Rozmiar 0..1 = 75–125%. */
    public boolean fonts = false;
    public java.util.Map<String, String> fontPick = new java.util.LinkedHashMap<>();
    public float fontSize = 0.5f;

    // ── Atmosfera ──
    public boolean atmo = false;
    /** Nastrój: 0 z nieba, 1 złoty, 2 mroźny, 3 różowy, 4 mroczny. */
    public int atmoMood = 0;
    public float atmoHaze = 0.4f, atmoGround = 0.45f, atmoRays = 0.6f, atmoMotes = 0.5f;
    /** Drobinki: 0 same dobrane (dzień – pyłki, noc – świetliki), 1 pyłki, 2 świetliki, 3 śnieg, 4 iskry, 5 płatki. */
    public int atmoType = 0;

    // ── Rozmyte tło GUI ──
    /** Moduł „Rozmyte tło GUI” = Blur+ włączony; ustawienia ekranów zapamiętane przez Nyx. */
    public boolean guiBlur = true;
    public java.util.Map<String, Boolean> blurScreens = new java.util.HashMap<>();
    /** Dodatki z Modrinth: peleryny, inspekcja. Wyłączone jary odłącza launcher przy starcie. */
    public int hbStyle = 0;
    /** Noże (kosmetyka w pierwszej osobie). */
    public boolean knives = false, knSound = true, knEquip = true;
    /** Przytrzymanie prawego przycisku myszy kręci nożem. */
    public boolean knRightSpin = true;
    public int knModel = 0, knSkin = 1, knKey = 0, knColor = 0xFFC084FC, knColor2 = 0xFF22D3EE;
    public float knGloss = 0.6f, knVolume = 0.7f, knSpin = 0.5f, knX = 0.5f, knY = 0.5f, knZ = 0.5f, knRoll = 0f, knScale = 0.5f;
    /** Skrzydła. */
    /** Kosmetyki 3D: co jest założone (miejsce → id) i wybrane kolory (id → wariant). */
    public boolean gear = true, gearHand = true, gearOthers = true;
    public java.util.Map<String, String> gearWorn = new java.util.LinkedHashMap<>();
    public java.util.Map<String, Integer> gearColor = new java.util.LinkedHashMap<>();
    public boolean wings = false, wgGlow = false;
    public int wgModel = 0, wgColor = 0xFF7C3AED, wgColor2 = 0xFF22D3EE;
    public float wgSize = 0.5f, wgFlap = 0.4f;
    public boolean wavey = false, capes = false, inspect = false, wcWind = false;
    /** Wbudowana peleryna Nyx (NyxCapes.IDS). */
    public boolean nyxCape = false;
    public int nyxCapeId = 0;
    /** Animacje peleryn Nyx (wyłączone = nieruchoma klatka, zero kosztu). */
    public boolean nyxCapeAnim = true;
    /** Lock items: włączone + zablokowane sloty paska (bity 0–8). */
    public boolean lockItems = true;
    /** No hurt camera: bez przechylenia kamery po oberwaniu. */
    public boolean noHurtCam = false;
    /** Ostrzeżenie o niskim życiu (głos + dźwięk + powiadomienie) i przypomnienie o jedzeniu. */
    public boolean lowHp = false;
    public float lhHealth = 0.33f;
    public boolean lhVoice = true;
    public boolean lhSound = true;
    public boolean lhFood = true;
    public float lhFoodLevel = 0.33f;
    public float lhVolume = 0.8f;
    /** Flashback: mody wyłączone na czas powtórki (do przywrócenia), po przecinku. */
    public String replayOff = "";
    public int lockedSlots = 0;
    /** Klawisz blokowania slotu (GLFW), domyślnie L. */
    public int lockKey = 76;
    public int wcMovement = 1, wcStyle = 0;
    public float wcGravity = 0.45f, wcHeight = 0.4f, wcStrafe = 0.4f;
    public java.util.List<String> disabledAddons = new java.util.ArrayList<>();

    /** Pozycje elementów HUD: id → {x 0..1, y 0..1, skala}. */
    public java.util.Map<String, float[]> hudPos = new java.util.HashMap<>();

    /** Skróty klawiszowe modułów (id modułu → kod klawisza GLFW). */
    public java.util.Map<String, Integer> binds = new java.util.HashMap<>();

    // ── Wydajność ──
    /** Prawdziwe chunki (render distance Minecrafta). */
    public int realDistance = 10;
    public boolean unlimitedFps = true;
    /** Ustawienia wydajności zostały już raz nałożone na options.txt. */
    public boolean perfApplied = false;

    /** Item w ręce: rozmiar, miejsce (bloki), obrót (stopnie) i machanie. */
    public static final class Hold {
        public float scale = 1, x, y, z, rx, ry, rz;
        /** 0 jak w grze, 1 góra–dół, 2 płynne, 3 brak, 4 własny ruch. */
        public int swing;
        public float amount = 1, speed = 0.5f;
        /** Własny ruch: czas w sekundach, płynne przejścia i klatki. */
        public float time = 0.35f;
        public boolean smooth = true;
        public List<Key> keys = new ArrayList<>();

        public Hold copy() {
            Hold h = new Hold();
            h.set(this);
            return h;
        }

        public void set(Hold o) {
            scale = o.scale;
            x = o.x;
            y = o.y;
            z = o.z;
            rx = o.rx;
            ry = o.ry;
            rz = o.rz;
            swing = o.swing;
            amount = o.amount;
            speed = o.speed;
            time = o.time;
            smooth = o.smooth;
            keys = new ArrayList<>();
            for (Key k : o.keys) keys.add(new Key(k.t, k.v.clone()));
        }

        private static float safe(float v, float lo, float hi, float def) {
            return Float.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : def;
        }

        /** Ręcznie zmieniony albo uszkodzony plik nie może zepsuć rysowania. */
        void fix() {
            scale = safe(scale, 0.1f, 3, 1);
            x = safe(x, -2, 2, 0);
            y = safe(y, -2, 2, 0);
            z = safe(z, -2, 2, 0);
            rx = safe(rx, -360, 360, 0);
            ry = safe(ry, -360, 360, 0);
            rz = safe(rz, -360, 360, 0);
            amount = safe(amount, 0, 2, 1);
            speed = safe(speed, 0, 1, 0.5f);
            time = safe(time, 0.1f, 1.5f, 0.35f);
            if (keys == null) keys = new ArrayList<>();
            keys.removeIf(k -> k == null || k.v == null || k.v.length != 6 || !Float.isFinite(k.t) || k.t < 0 || k.t >= 1);
            for (Key k : keys) for (int i = 0; i < 6; i++) k.v[i] = safe(k.v[i], i < 3 ? -2 : -720, i < 3 ? 2 : 720, 0);
            keys.sort(java.util.Comparator.comparingDouble(k -> k.t));
            if (!keys.isEmpty()) keys.get(0).t = 0;
        }
    }

    /** Klatka ruchu: chwila 0..1 oraz przesunięcie X/Y/Z i obrót X/Y/Z. */
    public static final class Key {
        public float t;
        public float[] v;

        public Key(float t, float[] v) {
            this.t = t;
            this.v = v;
        }
    }

    /** Przejęcie dotychczasowych ustawień i sprawdzenie wczytanych. */
    private void fixHand() {
        if (vmAll == null) {
            vmAll = new Hold();
            vmAll.scale = vmScale;
            vmAll.x = vmX;
            vmAll.y = vmY;
            vmAll.z = vmZ;
            vmAll.swing = vmSwing;
            vmAll.amount = vmSwingAmount;
            vmAll.speed = vmSwingSpeed;
        }
        if (vmItems == null) vmItems = new java.util.LinkedHashMap<>();
        vmItems.values().removeIf(java.util.Objects::isNull);
        vmAll.fix();
        vmItems.values().forEach(Hold::fix);
    }

    public static final class Server {
        public String name;
        public String ip;

        public Server(String name, String ip) {
            this.name = name;
            this.ip = ip;
        }
    }

    public static MenuConfig get() {
        if (instance == null) {
            try {
                Path src = Files.exists(FILE) ? FILE : LOCAL;
                instance = GSON.fromJson(Files.readString(src).replace("\uFEFF", ""), MenuConfig.class);
            } catch (Exception ignored) {
            }
            if (instance == null) instance = new MenuConfig();
            if (instance.servers == null) instance.servers = new ArrayList<>();
            if (instance.theme == null) instance.theme = "mono";
            if (instance.favorites == null) instance.favorites = new java.util.LinkedHashSet<>();
            if (instance.binds == null) instance.binds = new java.util.HashMap<>();
            if (instance.blurScreens == null) instance.blurScreens = new java.util.HashMap<>();
            if (instance.disabledAddons == null) instance.disabledAddons = new java.util.ArrayList<>();
            if (instance.skyId == null) instance.skyId = "aurora";
            if (instance.skyDayId == null) instance.skyDayId = "clear";
            if (instance.fontPick == null) instance.fontPick = new java.util.LinkedHashMap<>();
            if (instance.countItems == null) instance.countItems = new java.util.ArrayList<>();
            instance.fixHand();
            if (instance.hudPos == null) instance.hudPos = new java.util.HashMap<>();
        }
        return instance;
    }

    public static void save() {
        try {
            String json = GSON.toJson(get());
            for (Path f : FILE.equals(LOCAL) ? java.util.List.of(LOCAL) : java.util.List.of(FILE, LOCAL)) {
                // zapis atomowy: najpierw plik tymczasowy, potem podmiana – przerwany zapis niczego nie psuje
                Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
                Files.writeString(tmp, json);
                Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            }
        } catch (Exception ignored) {
        }
    }
}
