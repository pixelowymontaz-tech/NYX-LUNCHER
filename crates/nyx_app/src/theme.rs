//! WyglÄ…d NyxClient: cztery motywy (Nyx / Minecraft Ă— ciemny / jasny)
//! i jeden kolor akcentu. Wszystko czytane w locie, wiÄ™c zmiana motywu
//! dziaĹ‚a natychmiast.

use eframe::egui::{
    self, epaint::Hsva, pos2, vec2, Align2, Color32, CornerRadius, FontData, FontDefinitions, FontFamily, FontId,
    Frame, Margin, Pos2, Rect, Response, RichText, Sense, Shape, Stroke, StrokeKind, TextStyle, Ui, Vec2,
};
use std::sync::atomic::{AtomicU32, AtomicU8, Ordering};
use std::sync::{Arc, RwLock};

#[derive(Clone, Copy, PartialEq)]
pub struct Palette {
    pub id: &'static str,
    pub name: &'static str,
    pub light: bool,
    /// Motyw â€žMinecraftâ€ť: pikselowy font, kwadratowe rogi.
    pub pixel: bool,
    pub bg: Color32,
    pub bar: Color32,
    pub surface: Color32,
    pub card: Color32,
    pub card_hi: Color32,
    pub border: Color32,
    pub text: Color32,
    pub strong: Color32,
    pub muted: Color32,
    pub dim: Color32,
}

/// Biel o danym kryciu: karty to jasna tafla szkła na ciemnym tle, a nie pełny kolor.
const fn white(a: u8) -> Color32 {
    Color32::from_rgba_premultiplied(a, a, a, a)
}

const fn rgb(r: u8, g: u8, b: u8) -> Color32 {
    Color32::from_rgb(r, g, b)
}

pub const THEMES: [Palette; 4] = [
    Palette {
        id: "nyx-dark",
        name: "Nyx Ciemny",
        light: false,
        pixel: false,
        bg: rgb(8, 8, 10),
        bar: rgb(10, 10, 12),
        surface: rgb(18, 18, 21),
        card: white(13),
        card_hi: white(24),
        border: white(22),
        text: rgb(218, 218, 223),
        strong: rgb(250, 250, 252),
        muted: rgb(150, 150, 158),
        dim: rgb(104, 104, 112),
    },
    Palette {
        id: "nyx-light",
        name: "Nyx Jasny",
        light: true,
        pixel: false,
        bg: rgb(244, 244, 246),
        bar: rgb(250, 250, 251),
        surface: rgb(255, 255, 255),
        card: white(176),
        card_hi: Color32::from_rgba_premultiplied(0, 0, 0, 17),
        border: Color32::from_rgba_premultiplied(0, 0, 0, 20),
        text: rgb(40, 40, 44),
        strong: rgb(14, 14, 16),
        muted: rgb(106, 106, 112),
        dim: rgb(154, 154, 160),
    },
    Palette {
        id: "mc-dark",
        name: "Minecraft Ciemny",
        light: false,
        pixel: true,
        bg: rgb(17, 18, 20),
        bar: rgb(24, 25, 28),
        surface: rgb(30, 31, 35),
        card: rgb(32, 33, 37),
        card_hi: rgb(45, 46, 52),
        border: rgb(58, 59, 66),
        text: rgb(221, 221, 221),
        strong: rgb(255, 255, 255),
        muted: rgb(160, 160, 160),
        dim: rgb(110, 110, 110),
    },
    Palette {
        id: "mc-light",
        name: "Minecraft Jasny",
        light: true,
        pixel: true,
        bg: rgb(198, 198, 198),
        bar: rgb(214, 214, 214),
        surface: rgb(222, 222, 222),
        card: rgb(230, 230, 230),
        card_hi: rgb(200, 200, 200),
        border: rgb(85, 85, 85),
        text: rgb(40, 40, 40),
        strong: rgb(0, 0, 0),
        muted: rgb(80, 80, 80),
        dim: rgb(120, 120, 120),
    },
];

static PALETTE: RwLock<Palette> = RwLock::new(THEMES[0]);
static FONT_MODE: AtomicU8 = AtomicU8::new(0);
static ACCENT: AtomicU32 = AtomicU32::new(0x7C7F86);

pub fn palette() -> Palette {
    *PALETTE.read().unwrap()
}
pub fn find(id: &str) -> Palette {
    THEMES.iter().copied().find(|p| p.id == id).unwrap_or(THEMES[0])
}

pub fn bg() -> Color32 { palette().bg }
pub fn bar() -> Color32 { palette().bar }
pub fn surface() -> Color32 { palette().surface }
pub fn card() -> Color32 { palette().card }
pub fn card_hi() -> Color32 { palette().card_hi }
pub fn border() -> Color32 { palette().border }
pub fn text() -> Color32 { palette().text }
/// NagĹ‚Ăłwki i waĹĽny tekst.
pub fn strong() -> Color32 { palette().strong }
pub fn muted() -> Color32 { palette().muted }
pub fn dim() -> Color32 { palette().dim }
pub fn pixel() -> bool { palette().pixel }

pub const DANGER: Color32 = Color32::from_rgb(240, 82, 98);
pub const OK: Color32 = Color32::from_rgb(52, 199, 140);
pub const WARN: Color32 = Color32::from_rgb(234, 179, 8);

pub const ACCENTS: [[u8; 3]; 9] = [
    [124, 127, 134],
    [139, 92, 246],
    [99, 102, 241],
    [59, 130, 246],
    [20, 184, 166],
    [34, 197, 94],
    [245, 158, 11],
    [244, 63, 94],
    [236, 72, 153],
];

pub fn set_accent(rgb: [u8; 3]) {
    ACCENT.store(u32::from_be_bytes([0, rgb[0], rgb[1], rgb[2]]), Ordering::Relaxed);
}
pub fn accent() -> Color32 {
    let [_, r, g, b] = ACCENT.load(Ordering::Relaxed).to_be_bytes();
    Color32::from_rgb(r, g, b)
}
/// Akcent czytelny jako tekst na tle motywu.
pub fn accent_text() -> Color32 {
    if palette().light {
        lerp(accent(), Color32::BLACK, 0.15)
    } else {
        lerp(accent(), Color32::WHITE, 0.35)
    }
}

/// PromieĹ„ rogĂłw â€“ 0 w motywach Minecraft.
pub fn r(n: u8) -> CornerRadius {
    CornerRadius::same(if pixel() { 0 } else { n })
}

pub fn lerp(a: Color32, b: Color32, t: f32) -> Color32 {
    // kolory są premultiplikowane (karty bywają półprzezroczyste), więc mieszamy wprost składowe
    let f = |x: u8, y: u8| (x as f32 + (y as f32 - x as f32) * t).round().clamp(0.0, 255.0) as u8;
    Color32::from_rgba_premultiplied(f(a.r(), b.r()), f(a.g(), b.g()), f(a.b(), b.b()), f(a.a(), b.a()))
}
pub fn alpha(c: Color32, a: f32) -> Color32 {
    // from_rgba_unmultiplied mnoży liniowo i rozjaśnia kolor (blade etykiety i poświaty)
    c.gamma_multiply(a.clamp(0.0, 1.0))
}
/// Czytelny kolor treści na tle `bg`: prawie czarny na jasnym, biały na ciemnym.
pub fn on(bg: Color32) -> Color32 {
    let lum = 0.299 * bg.r() as f32 + 0.587 * bg.g() as f32 + 0.114 * bg.b() as f32;
    if lum > 160.0 { rgb(11, 11, 15) } else { Color32::WHITE }
}

/// Sprężyna zapamiętana pod `id`: dojeżdża do celu z lekkim przeskokiem i sama prosi o klatki, póki się rusza.
pub fn spring(ctx: &egui::Context, id: egui::Id, target: f32) -> f32 {
    let dt = ctx.input(|i| i.stable_dt).min(0.05);
    let (mut x, mut v) = ctx.data(|d| d.get_temp::<(f32, f32)>(id)).unwrap_or((target, 0.0));
    // jeden krok na klatkę, nawet gdy egui liczy układ dwa razy; drobne kroki trzymają stabilność
    let steps = (dt / 0.004).ceil().max(1.0);
    let h = dt / steps;
    for _ in 0..steps as u32 {
        v += (320.0 * (target - x) - 24.0 * v) * h;
        x += v * h;
    }
    let eps = 0.002 * target.abs().max(1.0);
    if (x - target).abs() < eps && v.abs() < eps * 10.0 {
        (x, v) = (target, 0.0);
    } else {
        ctx.request_repaint_after(std::time::Duration::from_millis(8));
    }
    ctx.data_mut(|d| d.insert_temp(id, (x, v)));
    x
}
/// Delikatne podĹ›wietlenie (biel na ciemnym, czerĹ„ na jasnym).
pub fn hover_fill(t: f32) -> Color32 {
    if palette().light { alpha(Color32::BLACK, 0.05 * t) } else { alpha(Color32::WHITE, 0.05 * t) }
}

pub fn hash_color(s: &str) -> Color32 {
    let h = s.bytes().fold(2166136261u32, |a, b| (a ^ b as u32).wrapping_mul(16777619));
    Hsva::new((h % 360) as f32 / 360.0, 0.5, 0.75, 1.0).into()
}

// â”€â”€ Fonty â”€â”€

pub const SEMIBOLD: &str = "semibold";
pub const BOLD: &str = "bold";

pub fn semibold(size: f32) -> FontId {
    FontId::new(size, FontFamily::Name(SEMIBOLD.into()))
}
pub fn bold(size: f32) -> FontId {
    FontId::new(size, FontFamily::Name(BOLD.into()))
}

fn install_fonts(ctx: &egui::Context, pixel: bool) {
    let mut fonts = FontDefinitions::default();
    let mut add = |name: &str, bytes: &'static [u8]| {
        fonts.font_data.insert(name.into(), Arc::new(FontData::from_static(bytes)));
    };
    add("poppins", include_bytes!("../assets/fonts/Poppins-Regular.ttf"));
    add("poppins-semibold", include_bytes!("../assets/fonts/Poppins-SemiBold.ttf"));
    add("poppins-bold", include_bytes!("../assets/fonts/Poppins-Bold.ttf"));
    add("monocraft", include_bytes!("../assets/fonts/Monocraft.ttf"));
    add("monocraft-bold", include_bytes!("../assets/fonts/Monocraft-Bold.ttf"));

    let (regular, semi, heavy) = if pixel {
        ("monocraft", "monocraft", "monocraft-bold")
    } else {
        ("poppins", "poppins-semibold", "poppins-bold")
    };
    let fallback = fonts.families[&FontFamily::Proportional].clone();
    fonts.families.get_mut(&FontFamily::Proportional).unwrap().insert(0, regular.into());
    if pixel {
        fonts.families.get_mut(&FontFamily::Monospace).unwrap().insert(0, "monocraft".into());
    }
    for (family, main) in [(SEMIBOLD, semi), (BOLD, heavy)] {
        let mut list = vec![main.to_string()];
        list.extend(fallback.iter().cloned());
        fonts.families.insert(FontFamily::Name(family.into()), list);
    }
    ctx.set_fonts(fonts);
}

/// Zastosuj motyw + akcent do caĹ‚ego UI.
pub fn apply(ctx: &egui::Context, theme_id: &str, accent_rgb: [u8; 3]) {
    let p = find(theme_id);
    *PALETTE.write().unwrap() = p;
    set_accent(accent_rgb);
    let mode = if p.pixel { 2 } else { 1 };
    if FONT_MODE.swap(mode, Ordering::Relaxed) != mode {
        install_fonts(ctx, p.pixel);
    }

    let mut v = if p.light { egui::Visuals::light() } else { egui::Visuals::dark() };
    v.panel_fill = p.bg;
    v.window_fill = p.surface;
    v.window_stroke = Stroke::new(1.0_f32, p.border);
    v.window_corner_radius = r(20);
    v.menu_corner_radius = r(16);
    v.window_shadow = egui::Shadow { offset: [0, 10], blur: 30, spread: 0, color: alpha(Color32::BLACK, if p.light { 0.12 } else { 0.5 }) };
    v.popup_shadow = v.window_shadow;
    v.extreme_bg_color = if p.light { lerp(p.bg, Color32::WHITE, 0.5) } else { if p.pixel { lerp(p.bg, Color32::BLACK, 0.2) } else { alpha(Color32::BLACK, 0.38) } };
    v.faint_bg_color = p.card;
    v.override_text_color = Some(p.text);
    v.hyperlink_color = accent_text();
    v.selection.bg_fill = alpha(accent(), 0.4);
    v.selection.stroke = Stroke::new(1.0_f32, accent_text());
    v.slider_trailing_fill = true;

    for w in [&mut v.widgets.noninteractive, &mut v.widgets.inactive, &mut v.widgets.hovered, &mut v.widgets.active, &mut v.widgets.open] {
        w.corner_radius = r(11);
    }
    v.widgets.noninteractive.bg_stroke = Stroke::new(1.0_f32, p.border);
    v.widgets.noninteractive.fg_stroke = Stroke::new(1.0_f32, p.text);
    v.widgets.inactive.bg_fill = p.card_hi;
    v.widgets.inactive.weak_bg_fill = p.card_hi;
    v.widgets.inactive.bg_stroke = if p.pixel { Stroke::NONE } else { Stroke::new(1.0_f32, p.border) };
    v.widgets.inactive.fg_stroke = Stroke::new(1.0_f32, p.text);
    v.widgets.hovered.bg_fill = lerp(p.card_hi, p.strong, 0.06);
    v.widgets.hovered.weak_bg_fill = lerp(p.card_hi, p.strong, 0.06);
    v.widgets.hovered.bg_stroke = Stroke::new(1.0_f32, alpha(p.strong, 0.08));
    v.widgets.hovered.fg_stroke = Stroke::new(1.0_f32, p.strong);
    v.widgets.active.bg_fill = accent();
    v.widgets.active.weak_bg_fill = accent();
    v.widgets.active.fg_stroke = Stroke::new(1.0_f32, on(accent()));
    v.widgets.open.weak_bg_fill = p.card_hi;
    ctx.set_visuals(v);

    let scale = if p.pixel { 0.92 } else { 1.0 };
    ctx.style_mut(|s| {
        s.spacing.item_spacing = vec2(8.0, 8.0);
        s.spacing.button_padding = vec2(14.0, 7.0);
        s.spacing.interact_size.y = 32.0;
        s.spacing.slider_width = 260.0;
        s.spacing.scroll = egui::style::ScrollStyle::thin();
        s.text_styles.insert(TextStyle::Body, FontId::proportional(14.0 * scale));
        s.text_styles.insert(TextStyle::Button, FontId::proportional(14.0 * scale));
        s.text_styles.insert(TextStyle::Heading, bold(26.0 * scale));
        s.text_styles.insert(TextStyle::Small, FontId::proportional(12.0 * scale));
        s.text_styles.insert(TextStyle::Monospace, FontId::monospace(12.5));
    });
}

// â”€â”€ Kontenery â”€â”€

pub fn card_frame() -> Frame {
    Frame::new().fill(card()).stroke(Stroke::new(1.0_f32, border())).corner_radius(r(18)).inner_margin(Margin::same(18))
}

pub fn panel<R>(ui: &mut Ui, add: impl FnOnce(&mut Ui) -> R) -> R {
    card_frame().show(ui, add).inner
}

pub fn page_title(ui: &mut Ui, title: &str, subtitle: &str) {
    ui.label(RichText::new(title).font(bold(28.0)).color(strong()));
    if !subtitle.is_empty() {
        ui.add_space(2.0);
        ui.label(RichText::new(subtitle).size(13.5).color(muted()));
    }
    ui.add_space(18.0);
}

pub fn section(ui: &mut Ui, text: &str) {
    ui.add_space(14.0);
    ui.label(RichText::new(text).font(semibold(13.0)).color(muted()));
    ui.add_space(4.0);
}

pub fn setting_row(ui: &mut Ui, title: &str, desc: &str, control: impl FnOnce(&mut Ui)) {
    Frame::new()
        .fill(card())
        .stroke(Stroke::new(1.0_f32, border()))
        .corner_radius(r(16))
        .inner_margin(Margin::symmetric(18, 13))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal(|ui| {
                ui.vertical(|ui| {
                    ui.set_max_width((ui.available_width() * 0.55).max(200.0));
                    ui.label(RichText::new(title).font(semibold(14.0)).color(strong()));
                    if !desc.is_empty() {
                        ui.label(RichText::new(desc).size(12.0).color(muted()));
                    }
                });
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), control);
            });
        });
    ui.add_space(2.0);
}

// â”€â”€ Kontrolki â”€â”€

pub fn toggle(ui: &mut Ui, on: &mut bool) -> Response {
    let (rect, mut response) = ui.allocate_exact_size(vec2(42.0, 24.0), Sense::click());
    if response.clicked() {
        *on = !*on;
        response.mark_changed();
    }
    let t = spring(ui.ctx(), response.id, if *on { 1.0 } else { 0.0 });
    let off = if palette().light { rgb(210, 210, 216) } else { rgb(46, 46, 52) };
    let k = t.clamp(0.0, 1.0);
    let p = ui.painter();
    p.rect_filled(rect, r(12), lerp(off, accent(), k));
    let x = rect.left() + 12.0 + (rect.width() - 24.0) * t.clamp(-0.06, 1.06);
    if pixel() {
        p.rect_filled(Rect::from_center_size(pos2(x, rect.center().y), vec2(16.0, 16.0)), 0.0, Color32::WHITE);
    } else {
        // gałka rozciąga się w połowie drogi
        let w = 18.0 + 5.0 * (4.0 * k * (1.0 - k));
        p.rect_filled(Rect::from_center_size(pos2(x, rect.center().y), vec2(w, 18.0)), r(9), Color32::WHITE);
    }
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

pub fn primary(ui: &mut Ui, text: &str, size: Vec2) -> Response {
    let (rect, response) = ui.allocate_exact_size(size, Sense::click());
    let enabled = ui.is_enabled();
    let hover = ui.ctx().animate_bool_with_time(response.id, response.hovered() && enabled, 0.12);
    let fill = if enabled { lerp(accent(), lerp(accent(), Color32::WHITE, 0.10), hover) } else { lerp(accent(), bg(), 0.6) };
    let grow = if pixel() { 0.0 } else { 2.0 * spring(ui.ctx(), response.id.with("grow"), if response.is_pointer_button_down_on() { -1.0 } else if response.hovered() && enabled { 1.0 } else { 0.0 }) };
    let rect = rect.expand2(vec2(grow, grow * 0.6));
    let p = ui.painter();
    if !pixel() && enabled {
        // miękka poświata pod pigułką
        p.add(egui::Shadow { offset: [0, 4], blur: 18, spread: 0, color: alpha(accent(), 0.16 + 0.18 * hover) }.as_shape(rect, r(99)));
    }
    p.rect_filled(rect, r(99), fill);
    if pixel() {
        // obramowanie jak przycisk w grze
        p.rect_stroke(rect, 0.0, Stroke::new(2.0_f32, lerp(accent(), Color32::BLACK, 0.45)), StrokeKind::Inside);
        p.hline(rect.x_range().shrink(2.0), rect.top() + 3.0, Stroke::new(2.0_f32, alpha(Color32::WHITE, 0.25)));
    }
    p.text(rect.center(), Align2::CENTER_CENTER, text, semibold((size.y * 0.3).clamp(12.0, 17.0)), on(fill));
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

pub fn secondary(ui: &mut Ui, text: &str) -> Response {
    ui.add(
        egui::Button::new(RichText::new(text).font(semibold(13.5)).color(text_color()))
            .fill(card_hi())
            .stroke(if pixel() { Stroke::NONE } else { Stroke::new(1.0_f32, border()) })
            .corner_radius(r(99)),
    )
}

fn text_color() -> Color32 {
    text()
}

pub fn danger(ui: &mut Ui, text: &str) -> Response {
    ui.add(
        egui::Button::new(RichText::new(text).font(semibold(13.5)).color(DANGER))
            .fill(alpha(DANGER, 0.12))
            .stroke(Stroke::NONE)
            .corner_radius(r(99)),
    )
}

pub fn icon_button(ui: &mut Ui, icon: &str, active: bool, tooltip: &str) -> Response {
    let (rect, response) = ui.allocate_exact_size(vec2(36.0, 36.0), Sense::click());
    let hover = ui.ctx().animate_bool_with_time(response.id, response.hovered(), 0.12);
    let fill = if active { alpha(accent(), 0.22) } else { hover_fill(hover * 1.4) };
    ui.painter().rect_filled(rect, r(18), fill);
    let color = if active { accent_text() } else { lerp(muted(), strong(), hover) };
    ui.painter().text(rect.center(), Align2::CENTER_CENTER, icon, FontId::proportional(17.0), color);
    response.on_hover_text(tooltip).on_hover_cursor(egui::CursorIcon::PointingHand)
}

pub fn chip(ui: &mut Ui, text: &str, color: Color32) {
    Frame::new()
        .fill(alpha(color, 0.14))
        .corner_radius(r(20))
        .inner_margin(Margin::symmetric(10, 3))
        .show(ui, |ui| {
            let c = if palette().light { lerp(color, Color32::BLACK, 0.3) } else { lerp(color, Color32::WHITE, 0.3) };
            ui.label(RichText::new(text).font(semibold(11.5)).color(c));
        });
}

pub fn segmented<T: PartialEq + Copy>(ui: &mut Ui, value: &mut T, options: &[(T, &str)]) -> bool {
    let mut changed = false;
    Frame::new()
        .fill(if pixel() { lerp(card_hi(), bg(), 0.5) } else if palette().light { alpha(Color32::BLACK, 0.06) } else { alpha(Color32::BLACK, 0.3) })
        .stroke(Stroke::new(1.0_f32, border()))
        .corner_radius(r(99))
        .inner_margin(Margin::same(3))
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.x = 2.0;
            ui.horizontal(|ui| {
                for (v, label) in options {
                    let selected = *value == *v;
                    let text = RichText::new(*label).font(semibold(12.5)).color(if selected { on(accent()) } else { muted() });
                    let b = egui::Button::new(text).fill(if selected { accent() } else { Color32::TRANSPARENT }).stroke(Stroke::NONE).corner_radius(r(99));
                    if ui.add(b).clicked() && !selected {
                        *value = *v;
                        changed = true;
                    }
                }
            });
        });
    changed
}

/// Pole tekstowe z ramkÄ… w stylu motywu.
pub fn text_field(ui: &mut Ui, value: &mut String, hint: &str, width: f32) -> Response {
    ui.add(egui::TextEdit::singleline(value).hint_text(hint).desired_width(width).margin(vec2(10.0, 8.0)))
}

// â”€â”€ Grafika â”€â”€

pub fn logo(ui: &mut Ui, size: f32) {
    let (rect, _) = ui.allocate_exact_size(vec2(size, size), Sense::hover());
    paint_logo(ui.painter(), rect.center(), size);
}

pub fn paint_logo(p: &egui::Painter, c: Pos2, size: f32) {
    static TEX: std::sync::OnceLock<Option<egui::TextureHandle>> = std::sync::OnceLock::new();
    let tex = TEX.get_or_init(|| {
        let img = image::load_from_memory(include_bytes!("../assets/logo/logo.png")).ok()?.into_rgba8();
        let (w, h) = img.dimensions();
        let ci = egui::ColorImage::from_rgba_unmultiplied([w as usize, h as usize], img.as_raw());
        Some(p.ctx().load_texture("nyx_logo", ci, egui::TextureOptions::LINEAR))
    });
    let rad = size * 0.4;
    p.circle_filled(c, rad * 1.35, alpha(accent(), 0.12));
    match tex {
        Some(t) => {
            let half = size * 0.5;
            let r = Rect::from_center_size(c, vec2(half * 2.0, half * 2.0));
            p.image(t.id(), r, Rect::from_min_max(pos2(0.0, 0.0), pos2(1.0, 1.0)), accent());
        }
        None => {
            p.circle_filled(c, rad, accent());
            p.circle_filled(c + vec2(rad * 0.42, -rad * 0.32), rad * 0.82, bar());
        }
    }
}

/// TĹ‚o: gradient, poĹ›wiata w kolorze akcentu i (opcjonalnie) gwiazdy.
/// `parallax` przesuwa warstwy za kursorem.
pub fn backdrop(painter: &egui::Painter, rect: Rect, time: f64, stars: bool, parallax: Vec2) {
    let p = palette();
    let top = if p.light { lerp(p.bg, accent(), 0.06) } else { lerp(rgb(9, 9, 11), accent(), 0.03) };
    let mut mesh = egui::Mesh::default();
    for (pos, color) in [
        (rect.left_top(), top),
        (rect.right_top(), lerp(top, accent(), if p.light { 0.08 } else { 0.09 })),
        (rect.right_bottom(), p.bg),
        (rect.left_bottom(), p.bg),
    ] {
        mesh.colored_vertex(pos, color);
    }
    mesh.add_triangle(0, 1, 2);
    mesh.add_triangle(0, 2, 3);
    painter.add(Shape::mesh(mesh));

    let glow = pos2(rect.right() - rect.width() * 0.27, rect.top() + rect.height() * 0.42) + parallax * 10.0;
    radial_glow(painter, glow, rect.height() * 0.85, alpha(accent(), if p.light { 0.10 } else { 0.17 }));
    radial_glow(painter, pos2(rect.left() + rect.width() * 0.15, rect.bottom()) - parallax * 6.0, rect.height() * 0.6, alpha(accent(), if p.light { 0.04 } else { 0.09 }));

    if stars && !p.light {
        let mut seed = 0x9E3779B9u32;
        let mut rnd = move || {
            seed ^= seed << 13;
            seed ^= seed >> 17;
            seed ^= seed << 5;
            seed as f32 / u32::MAX as f32
        };
        for _ in 0..90 {
            let (x, y, s, phase) = (rnd(), rnd(), rnd(), rnd());
            let tw = 0.55 + 0.45 * ((time as f32 * (0.6 + s) + phase * 6.28).sin());
            let pos = pos2(rect.left() + x * rect.width(), rect.top() + y * rect.height() * 0.85) + parallax * (4.0 + s * 14.0);
            if !rect.contains(pos) {
                continue;
            }
            let a = 0.15 + 0.55 * tw * s;
            if p.pixel {
                let sz = if s > 0.7 { 3.0 } else { 2.0 };
                painter.rect_filled(Rect::from_center_size(pos, vec2(sz, sz)), 0.0, alpha(Color32::WHITE, a));
            } else {
                painter.circle_filled(pos, 0.6 + s * 1.1, alpha(Color32::WHITE, a));
            }
        }
    }
}

/// GĹ‚adka poĹ›wiata: gradient od `color` w Ĺ›rodku do przezroczystoĹ›ci.
pub fn radial_glow(painter: &egui::Painter, center: Pos2, radius: f32, color: Color32) {
    let mut mesh = egui::Mesh::default();
    mesh.colored_vertex(center, color);
    let rings = [(0.35, 0.55), (0.7, 0.18), (1.0, 0.0)];
    let seg = 64;
    for (ri, &(r_frac, a)) in rings.iter().enumerate() {
        for i in 0..seg {
            let ang = i as f32 / seg as f32 * std::f32::consts::TAU;
            let c = Color32::from_rgba_premultiplied(
                (color.r() as f32 * a) as u8,
                (color.g() as f32 * a) as u8,
                (color.b() as f32 * a) as u8,
                (color.a() as f32 * a) as u8,
            );
            mesh.colored_vertex(center + vec2(ang.cos(), ang.sin()) * radius * r_frac, c);
            let _ = ri;
        }
    }
    let seg = seg as u32;
    for i in 0..seg {
        let n = (i + 1) % seg;
        mesh.add_triangle(0, 1 + i, 1 + n);
        for ring in 0..2u32 {
            let a = 1 + ring * seg;
            let b = 1 + (ring + 1) * seg;
            mesh.add_triangle(a + i, b + i, b + n);
            mesh.add_triangle(a + i, b + n, a + n);
        }
    }
    painter.add(Shape::mesh(mesh));
}

pub fn progress(ui: &mut Ui, fraction: Option<f32>, width: f32, time: f64) {
    let (rect, _) = ui.allocate_exact_size(vec2(width, 6.0), Sense::hover());
    let p = ui.painter();
    p.rect_filled(rect, r(3), hover_fill(2.0));
    let bar = match fraction {
        Some(f) => Rect::from_min_size(rect.min, vec2(rect.width() * f.clamp(0.0, 1.0), rect.height())),
        None => {
            let t = (time * 0.8).fract() as f32;
            let w = rect.width() * 0.3;
            let x = rect.left() - w + (rect.width() + w) * t;
            Rect::from_min_max(pos2(x.max(rect.left()), rect.top()), pos2((x + w).min(rect.right()), rect.bottom()))
        }
    };
    p.rect_filled(bar, r(3), accent());
}

pub fn stroke_rect(painter: &egui::Painter, rect: Rect, radius: u8, stroke: Stroke) {
    painter.rect_stroke(rect, r(radius), stroke, StrokeKind::Inside);
}

pub fn shadow_under(painter: &egui::Painter, center: Pos2, radius: Vec2) {
    for k in 0..16 {
        let s = 1.0 - k as f32 * 0.055;
        painter.add(Shape::ellipse_filled(center, radius * s, alpha(Color32::BLACK, 0.028)));
    }
}

/// Gra jest uruchomiona (ustawiane przez aplikację co klatkę).
pub static GAME_RUNNING: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

/// Odśwież animację z limitem: ~60 FPS gdy okno jest aktywne (30 FPS, gdy w tle działa gra),
/// a w tle / zminimalizowane – wcale (rysujemy tylko po zdarzeniach), żeby nie zabierać mocy grze.
/// (zamiast `request_repaint()`, które rysuje z pełną częstotliwością monitora)
pub fn animate(ctx: &egui::Context) {
    let (focused, minimized) = ctx.input(|i| (i.viewport().focused.unwrap_or(true), i.viewport().minimized.unwrap_or(false)));
    if minimized || !focused {
        return;
    }
    let ms = if GAME_RUNNING.load(std::sync::atomic::Ordering::Relaxed) { 33 } else { 16 };
    ctx.request_repaint_after(std::time::Duration::from_millis(ms));
}
