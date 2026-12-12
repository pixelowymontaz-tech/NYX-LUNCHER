//! Pakiety modów do wyboru w kreatorze – te same, o które pyta OneClient
//! (Performance / HUD / QoL / Utility). Biblioteki dociągają się same jako zależności.

pub struct Bundle {
    pub id: &'static str,
    pub name_pl: &'static str,
    pub name_en: &'static str,
    /// (projekt Modrinth, nazwa)
    pub mods: &'static [(&'static str, &'static str)],
}

/// Pominięte z pakietów OneClient: C2ME (wymaga Javy 25, a 1.21.11 działa na 21),
/// macOS Input Fixes i Fix Keyboard on Linux (inne systemy) oraz mody wymagające
/// OneConfig (EvergreenHUD, Chatting, Poly* …) – mają własne menu pod Prawym Shiftem,
/// które zasłaniało menu Nyx.
pub const BUNDLES: &[Bundle] = &[
    Bundle { id: "performance", name_pl: "Wydajność", name_en: "Performance", mods: &[
        ("5eVpQJSP", "FastServerPings"),
        ("7MoE34WK", "Gnetum"),
        ("5ZwdcRci", "ImmediatelyFast"),
        ("g96Z4WVZ", "BadOptimizations"),
        ("p8RJPJIC", "Ixeris"),
        ("CrZpD5qF", "OptiPainting"),
        ("Ps1zyz6x", "ScalableLux"),
        ("7ZoK90Xo", "WindowsPriorityBoost"),
        ("zvNzKfGF", "asynclogger"),
        ("alhWWxax", "cull-fewer-leaves"),
        ("QwxR6Gcd", "debugify"),
        ("NNAgCjsB", "entityculling"),
        ("x1hIzbuY", "fastquit"),
        ("uXXizFIs", "ferritecore"),
        ("YL57xq9U", "iris"),
        ("uLbm7CG6", "language-reload"),
        ("gvQqBUqZ", "lithium"),
        ("hwRo6mwQ", "logcleaner"),
        ("TjSm1wrD", "modernfix"),
        ("mOgUt4GM", "modmenu"),
        ("Kw7Sm3Xf", "noxesium"),
        ("AtOSAunf", "obe+"),
        ("RSeLon5O", "particle_core"),
        ("pSISfJ4O", "quick-pack"),
        ("UlfKEvQE", "sciophobia"),
        ("XDGYMuZ6", "slipstream"),
        ("PtjYWJkn", "sodium-extra"),
        ("AANobbMI", "sodium"),
        ("EIa1eiMm", "sodium-shadowy-path-blocks"),
        ("wnEe9KBa", "vmp-fabric-mc"),
    ] },
    Bundle { id: "hud", name_pl: "HUD", name_en: "HUD", mods: &[
        ("Si9Uim4y", "DetailArmorBarReconstructed"),
        ("EsAfCjCV", "appleskin-fabric-mc"),
        ("kqJFAPU9", "bettermounthud"),
        ("wF189hn9", "ukus-armor-hud"),
    ] },
    Bundle { id: "qol", name_pl: "Wygoda", name_en: "QoL", mods: &[
        ("xv94TkTM", "Controlling"),
        ("4das1Fjq", "Flashback"),
        ("L4u8Yt14", "Hold-That-Chunk-V"),
        ("OuyCgP8t", "ItemPhysicLite"),
        ("UR0ocuEt", "NBTac"),
        ("z440MEwJ", "NoChatRestrictions-Fabric-MC"),
        ("fuuu3xnx", "Searchables"),
        ("trr0scVt", "SmoothScrollingRefurbished+"),
        ("dpkYdLu5", "TierTagger"),
        ("xEyZuswh", "animatica"),
        ("xIpcAYJL", "better-selection"),
        ("PBbfPJZN", "betterscreens"),
        ("OpQzuo63", "blackbarconcealer"),
        ("NK39zBp2", "blur"),
        ("qyu2y7wG", "confirmdisconnect"),
        ("1IjD5062", "continuity"),
        ("ETlrkaYF", "cwb"),
        ("E7uiJ5bx", "dark-graph"),
        ("JIUF2Wb5", "effecttimerplus"),
        ("4I1XuqiY", "entity_model_features"),
        ("IMuO8COj", "entity_sound_features"),
        ("BVzZfTc1", "entity_texture_features"),
        ("2Uev7LdA", "lambdabettergrass"),
        ("yBW8D80W", "lambdynamiclights"),
        ("sGmHWmeL", "mixintrace"),
        ("ranjG9Zq", "mountopacity"),
        ("HeyHGg62", "numericalenchantments"),
        ("JuksLGBQ", "optigui"),
        ("8Pq6Exn2", "packed_packs"),
        ("3qAYkBMB", "polytone"),
        ("8MEn1Qsz", "scrolltweaks"),
        ("4C4XkPCE", "secureskins"),
        ("plzVz20Z", "shaketweaks"),
        ("90Bv2iLE", "simplenickhider"),
        ("zV5r3pPn", "skinlayers"),
        ("DWuwk8aA", "skyboxify"),
        ("uvlgIwBD", "smoothskies"),
        ("x02cBj9Y", "status-effect-bars"),
        ("wySVd6d8", "tooltip-scroll"),
        ("eQke7g17", "wWaypoints"),
        ("kYuIpRLv", "waveycapes"),
    ] },
    Bundle { id: "utility", name_pl: "Narzędzia", name_en: "Utility", mods: &[
        ("8iQcgjQ2", "BetterCommandBlockUI"),
        ("wdLuzzEP", "Gamma-Utils"),
        ("nvQzSEkH", "Jade"),
        ("RLzHAoZe", "Resourcify ("),
        ("HfLFMeJe", "ShieldFixes"),
        ("NusMqsjF", "StackDeobfuscator"),
        ("f63ZlDVt", "betternarratorerror"),
        ("CaQ3SZNi", "betternightvision"),
        ("n6PXGAoM", "betterstats"),
        ("Eps2maQC", "blockhighlight"),
        ("M08ruV16", "bobby"),
        ("DOUdJVEm", "controlify"),
        ("yM94ont6", "notenoughcrashes"),
        ("2GLXmVz9", "remember-my-txt"),
        ("TiF5QWZY", "respackopts"),
        ("2M01OLQq", "shulkerboxtooltip"),
        ("l6YH9Als", "spark"),
        ("9eGKb6K1", "voicechat"),
        ("w7ThoJFB", "zoomify"),
    ] },
];

/// Domyślny wybór: cała Wydajność i HUD.
pub fn default_picks() -> Vec<String> {
    BUNDLES
        .iter()
        .filter(|b| b.id == "performance" || b.id == "hud")
        .flat_map(|b| b.mods.iter().map(|m| m.0.to_string()))
        .collect()
}

/// Mody z pakietu Wydajność (minimum dla wysokich FPS).
pub fn performance() -> Vec<String> {
    BUNDLES.iter().filter(|b| b.id == "performance").flat_map(|b| b.mods.iter().map(|m| m.0.to_string())).collect()
}

/// Mody, które ciągną OneConfig – usuwane z instancji (menu Nyx ma być jedyne).
pub const ONECONFIG_MODS: &[&str] = &["hbSfT032", "1yIQcc2b", "pWXJaKrX", "aMcWnMHI", "Gapz72zt", "8pJYUDNi", "8LNT47ZH", "fLNnSWgM", "pQFm0mAJ", "6zatK8W5", "8sg2XRWF", "JyeqOA7R", "S1v2ASLQ", "61g97TVF", "wql2D9Gj", "xT45UG5o", "obfJASPU", "HK3p7LMj", "m3kNp1iP", "r8Cr8YRg", "1je3wJFn", "yzNFLSqx", "SIRG6coC", "nZ3E8WQz", "sAFPANmp", "4Hfmgaef", "Mptc0jo6", "i9xRThb3", "N5EQhK31", "7hJZhArg"];
