# NyxClient

Minimalistyczny launcher Minecraft: Java Edition napisany w Rust (egui).

![Start](docs/start.png)

## Funkcje

- **Kreator pierwszego uruchomienia**: Witaj → Język → Konto → Wygląd → Pierwsza gra → Gotowe. Obok widać Twoją postać 3D, a w tle jej duże, rozmyte odbicie.
- **Postać 3D**: własny renderer skina z drugą warstwą, peleryną, animacją chodu, obracaniem myszą i przybliżaniem.
- **Garderoba**: podgląd i zmiana skina (Klasyczny / Smukły) prosto na koncie Minecraft.
- **4 motywy**: Nyx Ciemny, Nyx Jasny, Minecraft Ciemny i Minecraft Jasny (pikselowy font, kwadratowe rogi). Do tego dowolny kolor akcentu.
- **Języki**: polski i angielski.
- **Logowanie Microsoft kodem** (microsoft.com/link), bez Azure i bez karty kredytowej. Są też konta offline.
- **Instancje**: Vanilla i Fabric, każda z własnymi modami i światami, z licznikiem czasu gry.
- **Mody z Modrinth**: wyszukiwarka z ikonami, zależności instalują się same, pakiety (Wydajność, Mapa, Zoom, Shadery, Wygoda).
- **Import z Modrinth App i oficjalnego launchera**: mody są rozpoznawane po SHA-1 i instalowane w wersjach pasujących do wybranej wersji MC (np. 1.21.8 → 1.21.11).
- **Zmiana wersji instancji**: mody podmieniają się same, a stare pliki lądują w `mods/.nyx-old`.
- **Ustawienia**:
  - pamięć (suwak z RAM-em systemu), rozdzielczość, pełny ekran
  - argumenty JVM i gry, komenda opakowująca, komendy przed startem i po wyjściu
  - Java automatyczna albo własna
  - zachowanie podczas gry (zostaw / minimalizuj / zamknij)
- **Konsola** z kolorowanymi logami i filtrem.

| Kreator | Wersje | Garderoba |
|---|---|---|
| ![](docs/kreator.png) | ![](docs/wersje.png) | ![](docs/garderoba.png) |

## Mod Nyx (w grze)

> Licencja moda: **GPL-3.0** (`nyx-mod/LICENSE`). Sceny menu (`desert_village`, `snowy_village`, `cherry_grove`) pochodzą z moda [PolyPlus](https://github.com/Polyfrost/PolyPlus) od Polyfrost (GPL-3.0). Szczegóły są w `assets/nyx/scenes/ATTRIBUTION.txt`.

**Menu lobby**: przy starcie gry mod po cichu ładuje ukryty świat-pustkę i wkleja do niego scenę (wioskę). Twoja postać podchodzi na swoje miejsce, staje, macha i patrzy za kursorem. Kamera jest stała, z kadrem i FOV 34 jak w lobby PolyPlus. Na wierzchu jest panel Nyx w stylu launchera (Poppins, zaokrąglenia). Świat menu jest ukryty na liście światów.

Mod Fabric w `nyx-mod/` (Java, mapowania Mojang, Minecraft 1.21.11). Launcher ma go wbudowanego i sam dokłada go do instancji Fabric:

- **Menu Nyx**: własne menu główne z obracającą się panoramą 3D, poświatą w kolorze akcentu z launchera, zaokrąglonymi przyciskami i Twoją postacią 3D. Jedno kliknięcie „Klasyczne menu” otwiera zwykłe menu Minecrafta, a całe menu Nyx można wyłączyć.
- **Niski ogień**: płomienie na ekranie nie zasłaniają widoku.
- **Bez trzęsienia kamery** przy obrażeniach.
- **Licznik FPS** w rogu ekranu.
- **Tryb FPS**: szybka grafika, bez VSync i bez limitu FPS (także przy AFK), bez chmur i cieni, zero blendowania biomów.
- **☾ Nyx** w menu pauzy i w menu głównym otwiera te same ustawienia co strona „Mod Nyx” w launcherze. Launcher zapisuje je do `config/nyx.json` przed każdym startem.
- **Optymalizacja**: przy pierwszym starcie instancji launcher instaluje Sodium, Lithium, FerriteCore, EntityCulling, ImmediatelyFast, ModernFix i MoreCulling oraz włącza tryb FPS.

Budowanie moda (JDK 21+):

```powershell
cd nyx-mod; .\gradlew build
```

Launcher wkleja `nyx-mod/build/libs/nyx-1.0.0.jar` do pliku wykonywalnego, więc mod trzeba zbudować przed `cargo build`.

## Struktura

```
crates/
  nyx_auth/   Microsoft → Xbox → XSTS → Minecraft, konta offline, skiny (pobieranie/upload)
  nyx_core/   wersje Mojang, Fabric, pobieranie, Java, instancje, uruchamianie,
              Modrinth (szukanie, instalacja, rozpoznawanie po hashu, migracja), import
  nyx_app/    UI: motywy, renderer 3D, kreator, strony, tłumaczenia (i18n_en.in)
```

Układ jest inspirowany OneClient (podział auth / core / app, górny pasek z zakładkami, kreator startowy, ustawienia w sekcjach). Kod jest napisany od zera.

## Budowanie

```powershell
cargo build --release
```

Plik wynikowy: `target\release\NyxClient.exe`. Dane trzymane są w `%APPDATA%\NyxClient`.

Do testów można otworzyć wybrany ekran: `NYX_VIEW=onboarding:3 | home | versions | browse | wardrobe | settings:N | console`, opcjonalnie z `NYX_THEME` i `NYX_LANG`.

## Licencje fontów

Poppins i Monocraft są na licencji SIL Open Font License 1.1 (pliki w `crates/nyx_app/assets/fonts`).
