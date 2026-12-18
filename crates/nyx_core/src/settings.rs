use crate::paths::{read_json, write_json, Paths};
use serde::{Deserialize, Serialize};

/// Co robi launcher, gdy gra działa.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum WhilePlaying {
    Keep,
    Minimize,
    Close,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct Settings {
    /// pl | en
    pub language: String,
    // ── Wygląd ──
    /// nyx-dark | nyx-light | mc-dark | mc-light
    pub theme: String,
    /// Kolor akcentu RGB.
    pub accent: [u8; 3],
    pub animations: bool,
    pub starfield: bool,

    // ── Minecraft: gra ──
    pub width: u32,
    pub height: u32,
    pub fullscreen: bool,
    // ── Minecraft: proces ──
    pub min_ram_mb: u32,
    pub max_ram_mb: u32,
    pub jvm_args: String,
    pub game_args: String,
    pub wrapper_cmd: String,
    pub pre_launch_cmd: String,
    pub post_exit_cmd: String,

    // ── Java ──
    /// Własna Java; pusta = automatyczna Java od Mojang.
    pub java_path: String,

    // ── Mod Nyx (w grze) ──
    /// Dodawaj mod Nyx do instancji Fabric.
    pub nyx_mod: bool,
    /// Przy pierwszym starcie instaluj mody wydajnościowe i tryb FPS.
    pub optimize: bool,
    /// Distant Horizons (daleki teren). Ciężki dla słabszych komputerów – domyślnie wyłączony.
    pub far_chunks: bool,
    /// Uruchamiaj grę na mocnej karcie graficznej (laptopy z dwiema kartami).
    pub high_perf_gpu: bool,
    /// Mody wybrane w kreatorze (projekty Modrinth) – instalowane w nowych instancjach.
    pub picked_mods: Vec<String>,
    pub nyx_menu: bool,
    pub live_world: bool,
    pub low_fire: bool,
    pub no_hurt_cam: bool,
    pub fps_hud: bool,

    // ── Launcher ──
    pub while_playing: WhilePlaying,
    /// Nick konta offline dla „drugiego Minecrafta”.
    pub second_nick: String,
    pub open_console_on_launch: bool,
    pub start_maximized: bool,

    // ── Stan ──
    pub selected_instance: Option<String>,
    pub onboarded: bool,
}

impl Default for Settings {
    fn default() -> Self {
        Self {
            language: "pl".into(),
            theme: "nyx-dark".into(),
            accent: [124, 127, 134],
            animations: true,
            starfield: true,
            width: 1280,
            height: 720,
            fullscreen: false,
            min_ram_mb: 1024,
            max_ram_mb: 4096,
            jvm_args: DEFAULT_JVM_ARGS.into(),
            game_args: String::new(),
            wrapper_cmd: String::new(),
            pre_launch_cmd: String::new(),
            post_exit_cmd: String::new(),
            java_path: String::new(),
            nyx_mod: true,
            optimize: true,
            far_chunks: false,
            high_perf_gpu: true,
            picked_mods: crate::bundles::default_picks(),
            nyx_menu: true,
            live_world: true,
            low_fire: true,
            no_hurt_cam: false,
            fps_hud: true,
            while_playing: WhilePlaying::Minimize,
            second_nick: "Gracz2".into(),
            open_console_on_launch: false,
            start_maximized: false,
            selected_instance: None,
            onboarded: false,
        }
    }
}

/// Argumenty Javy pod wysokie i równe FPS: G1 z krótkimi pauzami, młodsza generacja dobrana pod grę
/// (dużo krótko żyjących obiektów co klatkę), bez zapisu statystyk JVM na dysk. Działają na Javie 8, 17, 21 i 25.
pub const DEFAULT_JVM_ARGS: &str = "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=37 \
-XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1ReservePercent=20 -XX:G1HeapRegionSize=16M -XX:G1MixedGCCountTarget=4 \
-XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 -XX:SurvivorRatio=32 -XX:MaxTenuringThreshold=1 \
-XX:+PerfDisableSharedMem";

/// Poprzednie domyślne argumenty – kto ich nie zmieniał, dostaje nowe.
const OLD_JVM_ARGS: &[&str] = &["-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:MaxGCPauseMillis=50"];

impl Settings {
    pub fn load(paths: &Paths) -> Self {
        let mut s: Self = read_json(&paths.settings_file()).unwrap_or_default();
        if OLD_JVM_ARGS.contains(&s.jvm_args.trim()) {
            s.jvm_args = DEFAULT_JVM_ARGS.into();
        }
        s.picked_mods.retain(|p| !crate::bundles::ONECONFIG_MODS.contains(&p.as_str()));
        s
    }

    pub fn save(&self, paths: &Paths) {
        let _ = write_json(&paths.settings_file(), self);
    }
}

/// Uruchom komendę powłoki i poczekaj na nią (pre-launch / post-exit).
pub fn run_shell(cmd: &str, cwd: &std::path::Path) -> std::io::Result<std::process::ExitStatus> {
    let mut c = if cfg!(windows) {
        let mut c = std::process::Command::new("cmd");
        c.args(["/C", cmd]);
        c
    } else {
        let mut c = std::process::Command::new("sh");
        c.args(["-c", cmd]);
        c
    };
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        c.creation_flags(0x0800_0000);
    }
    c.current_dir(cwd).status()
}
