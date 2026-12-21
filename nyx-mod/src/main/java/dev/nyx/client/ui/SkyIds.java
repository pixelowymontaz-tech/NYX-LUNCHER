package dev.nyx.client.ui;

import java.util.List;

/** Lista nieb Nyx (wspólna dla wszystkich wersji gry). Tekstury: assets/nyx/textures/sky/&lt;id&gt;.png + miniatura gui/sky_&lt;id&gt;_thumb.png. */
public final class SkyIds {
    public static final List<String> NIGHT = List.of("milkyway", "borealis", "pink_aurora", "cosmic", "twilight", "bloodmoon",
            "aurora", "galaxy", "nebula", "moonlit", "synth", "sunset", "space", "mono");
    public static final List<String> DAY = List.of("cumulus", "cotton_candy", "sunrise", "cirrus", "lavender", "tropical",
            "clear", "anime", "pastel", "golden", "mono_day");

    private SkyIds() {
    }
}
