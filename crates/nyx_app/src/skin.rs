//! Skórki: ładowanie tekstur, domyślny skin Nyx i renderer postaci 3D.
//!
//! Renderer jest programowy: każda część ciała to prostopadłościan z UV
//! w formacie skina Minecraft, obracany, rzutowany perspektywicznie i
//! rysowany jako siatka egui (algorytm malarza + odrzucanie tylnych ścian).

use crate::theme;
use eframe::egui::{
    self, epaint::Vertex, pos2, vec2, Color32, ColorImage, Mesh, Pos2, Rect, Response, Sense, Shape, TextureHandle,
    TextureId, TextureOptions, Ui, Vec2,
};

/// Gotowa skórka (tekstury na GPU).
#[derive(Clone)]
pub struct SkinTex {
    pub skin: TextureHandle,
    pub slim: bool,
    pub cape: Option<TextureHandle>,
}

/// Ustawienia jednego widoku modelu (obrót trzymany między klatkami).
#[derive(Clone, Copy)]
pub struct ModelView {
    pub yaw: f32,
    pub pitch: f32,
    pub zoom: f32,
    pub walk: bool,
    pub overlay: bool,
    pub cape: bool,
    pub draggable: bool,
    /// Kółko myszy przybliża postać (wyłączone tam, gdzie przewija stronę).
    pub wheel: bool,
}

impl Default for ModelView {
    fn default() -> Self {
        Self { yaw: -0.45, pitch: 0.12, zoom: 1.0, walk: false, overlay: true, cape: true, draggable: true, wheel: true }
    }
}

// ───────────────────────── tekstury ─────────────────────────

/// PNG skina → tekstura 64×64 (stare skiny 64×32 są konwertowane).
pub fn skin_texture(ctx: &egui::Context, name: &str, png: &[u8]) -> Option<TextureHandle> {
    let img = image::load_from_memory(png).ok()?.to_rgba8();
    let (w, h) = img.dimensions();
    if w != 64 || (h != 64 && h != 32) {
        return None;
    }
    let mut px = vec![0u8; 64 * 64 * 4];
    px[..(64 * h as usize * 4)].copy_from_slice(img.as_raw());
    if h == 32 {
        // stary format: lewa noga/ręka = kopia prawej
        copy_region(&mut px, (0, 16), (16, 48), (16, 16));
        copy_region(&mut px, (40, 16), (32, 48), (16, 16));
    }
    // warstwa podstawowa zawsze nieprzezroczysta
    for (x0, y0, x1, y1) in [(0, 0, 32, 16), (0, 16, 56, 32), (16, 48, 48, 64)] {
        for y in y0..y1 {
            for x in x0..x1 {
                px[(y * 64 + x) * 4 + 3] = 255;
            }
        }
    }
    let image = ColorImage::from_rgba_unmultiplied([64, 64], &px);
    Some(ctx.load_texture(name, image, TextureOptions::NEAREST))
}

pub fn cape_texture(ctx: &egui::Context, name: &str, png: &[u8]) -> Option<TextureHandle> {
    let img = image::load_from_memory(png).ok()?.to_rgba8();
    let size = [img.width() as usize, img.height() as usize];
    let image = ColorImage::from_rgba_unmultiplied(size, img.as_raw());
    Some(ctx.load_texture(name, image, TextureOptions::NEAREST))
}

fn copy_region(px: &mut [u8], from: (usize, usize), to: (usize, usize), size: (usize, usize)) {
    for y in 0..size.1 {
        for x in 0..size.0 {
            let s = ((from.1 + y) * 64 + from.0 + x) * 4;
            let d = ((to.1 + y) * 64 + to.0 + x) * 4;
            for c in 0..4 {
                px[d + c] = px[s + c];
            }
        }
    }
}

/// Domyślny skin „Nyx” – generowany, żeby nie kopiować Steve’a.
pub fn default_skin(ctx: &egui::Context) -> TextureHandle {
    let mut img = ColorImage::new([64, 64], Color32::TRANSPARENT);
    let accent = theme::accent();
    let hoodie = theme::lerp(accent, Color32::from_rgb(20, 18, 34), 0.55);
    let hoodie_dark = theme::lerp(hoodie, Color32::BLACK, 0.25);
    let skin = Color32::from_rgb(232, 190, 160);
    let hair = Color32::from_rgb(35, 30, 48);
    let pants = Color32::from_rgb(30, 32, 46);
    let shoes = Color32::from_rgb(230, 230, 240);

    let mut fill = |x0: usize, y0: usize, w: usize, h: usize, c: Color32| {
        for y in y0..y0 + h {
            for x in x0..x0 + w {
                img[(x, y)] = c;
            }
        }
    };
    // głowa (8×8×8 @ 0,0)
    fill(0, 0, 32, 16, skin);
    fill(8, 0, 8, 8, hair); // góra
    fill(0, 8, 32, 2, hair); // grzywka dookoła
    fill(24, 8, 8, 8, hair); // tył
    fill(0, 10, 3, 3, hair);
    fill(16, 10, 8, 3, hair);
    fill(10, 12, 1, 2, Color32::WHITE); // oczy
    fill(11, 12, 1, 2, accent);
    fill(13, 12, 1, 2, accent);
    fill(14, 12, 1, 2, Color32::WHITE);
    fill(11, 14, 2, 1, Color32::from_rgb(200, 150, 130));
    // tułów (8×12×4 @ 16,16)
    fill(16, 16, 24, 16, hoodie);
    fill(23, 22, 2, 6, hoodie_dark); // zamek
    fill(20, 20, 8, 1, theme::lerp(hoodie, Color32::WHITE, 0.2));
    // ręce (4×12×4 @ 40,16 i 32,48)
    for (u, v) in [(40, 16), (32, 48)] {
        fill(u, v, 16, 16, hoodie);
        fill(u, v + 13, 16, 3, skin);
        fill(u + 8, v, 4, 4, skin);
        fill(u + 4, v + 4, 4, 1, hoodie_dark);
    }
    // nogi (4×12×4 @ 0,16 i 16,48)
    for (u, v) in [(0, 16), (16, 48)] {
        fill(u, v, 16, 16, pants);
        fill(u, v + 14, 16, 2, shoes);
        fill(u + 8, v, 4, 4, shoes);
    }
    ctx.load_texture("nyx-default-skin", img, TextureOptions::NEAREST)
}

// ───────────────────────── geometria ─────────────────────────

#[derive(Clone, Copy)]
struct V3 {
    x: f32,
    y: f32,
    z: f32,
}

const fn v3(x: f32, y: f32, z: f32) -> V3 {
    V3 { x, y, z }
}

impl V3 {
    fn sub(self, o: V3) -> V3 {
        v3(self.x - o.x, self.y - o.y, self.z - o.z)
    }
    fn add(self, o: V3) -> V3 {
        v3(self.x + o.x, self.y + o.y, self.z + o.z)
    }
    fn rot_x(self, a: f32) -> V3 {
        let (s, c) = a.sin_cos();
        v3(self.x, self.y * c - self.z * s, self.y * s + self.z * c)
    }
    fn rot_y(self, a: f32) -> V3 {
        let (s, c) = a.sin_cos();
        v3(self.x * c + self.z * s, self.y, -self.x * s + self.z * c)
    }
    fn rot_z(self, a: f32) -> V3 {
        let (s, c) = a.sin_cos();
        v3(self.x * c - self.y * s, self.x * s + self.y * c, self.z)
    }
}

/// Prostopadłościan części ciała.
struct Cuboid {
    min: V3,
    max: V3,
    /// Lewy górny róg układu UV i wymiary w pikselach tekstury.
    uv: (f32, f32),
    size: (f32, f32, f32),
    tex: TextureId,
    tex_size: Vec2,
    pivot: V3,
    rot: (f32, f32, f32),
    /// Peleryna: zamiana przodu z tyłem.
    flip_z: bool,
}

struct Face {
    corners: [V3; 4],
    normal: V3,
    uv: Rect,
}

impl Cuboid {
    fn faces(&self) -> [Face; 6] {
        let (a, b) = (self.min, self.max);
        let (u, v) = self.uv;
        let (w, h, d) = self.size;
        let r = |x: f32, y: f32, rw: f32, rh: f32| Rect::from_min_size(pos2(x, y), vec2(rw, rh));
        let (mut front, mut back) = (r(u + d, v + d, w, h), r(u + 2.0 * d + w, v + d, w, h));
        if self.flip_z {
            std::mem::swap(&mut front, &mut back);
        }
        [
            Face { corners: [v3(a.x, b.y, b.z), v3(b.x, b.y, b.z), v3(b.x, a.y, b.z), v3(a.x, a.y, b.z)], normal: v3(0.0, 0.0, 1.0), uv: front },
            Face { corners: [v3(b.x, b.y, a.z), v3(a.x, b.y, a.z), v3(a.x, a.y, a.z), v3(b.x, a.y, a.z)], normal: v3(0.0, 0.0, -1.0), uv: back },
            Face { corners: [v3(a.x, b.y, a.z), v3(a.x, b.y, b.z), v3(a.x, a.y, b.z), v3(a.x, a.y, a.z)], normal: v3(-1.0, 0.0, 0.0), uv: r(u, v + d, d, h) },
            Face { corners: [v3(b.x, b.y, b.z), v3(b.x, b.y, a.z), v3(b.x, a.y, a.z), v3(b.x, a.y, b.z)], normal: v3(1.0, 0.0, 0.0), uv: r(u + d + w, v + d, d, h) },
            Face { corners: [v3(a.x, b.y, a.z), v3(b.x, b.y, a.z), v3(b.x, b.y, b.z), v3(a.x, b.y, b.z)], normal: v3(0.0, 1.0, 0.0), uv: r(u + d, v, w, d) },
            Face { corners: [v3(a.x, a.y, b.z), v3(b.x, a.y, b.z), v3(b.x, a.y, a.z), v3(a.x, a.y, a.z)], normal: v3(0.0, -1.0, 0.0), uv: r(u + d + w, v, w, d) },
        ]
    }

    fn local(&self, p: V3) -> V3 {
        let (rx, ry, rz) = self.rot;
        p.sub(self.pivot).rot_x(rx).rot_z(rz).rot_y(ry).add(self.pivot)
    }
}

#[allow(clippy::too_many_arguments)]
fn part(
    tex: &TextureHandle,
    min: V3,
    size: (f32, f32, f32),
    uv: (f32, f32),
    inflate: f32,
    pivot: V3,
    rot: (f32, f32, f32),
) -> Cuboid {
    Cuboid {
        min: v3(min.x - inflate, min.y - inflate, min.z - inflate),
        max: v3(min.x + size.0 + inflate, min.y + size.1 + inflate, min.z + size.2 + inflate),
        uv,
        size,
        tex: tex.id(),
        tex_size: tex.size_vec2(),
        pivot,
        rot,
        flip_z: false,
    }
}

// ───────────────────────── widget ─────────────────────────

/// Narysuj postać 3D. Przeciąganie myszą obraca, kółko przybliża.
pub fn player_model(ui: &mut Ui, size: Vec2, skin: &SkinTex, view: &mut ModelView) -> Response {
    let (rect, response) = ui.allocate_exact_size(size, Sense::click_and_drag());
    let time = ui.input(|i| i.time) as f32;

    if view.draggable {
        if response.dragged() {
            let d = response.drag_delta();
            view.yaw += d.x * 0.012;
            view.pitch = (view.pitch + d.y * 0.008).clamp(-0.6, 0.8);
        }
        if response.hovered() && view.wheel {
            let scroll = ui.input(|i| i.smooth_scroll_delta.y);
            view.zoom = (view.zoom + scroll * 0.002).clamp(0.6, 2.2);
        }
        if response.hovered() || response.dragged() {
            ui.ctx().set_cursor_icon(if response.dragged() { egui::CursorIcon::Grabbing } else { egui::CursorIcon::Grab });
        }
    }

    paint_model(&ui.painter_at(rect), rect, skin, view, time, response.dragged(), Color32::WHITE, Vec2::ZERO, true);
    crate::theme::animate(ui.ctx());
    response
}


/// Samo rysowanie modelu (bez obsługi myszy). `tint` z alfą pozwala robić
/// półprzezroczyste kopie – z kilku przesuniętych powstaje „rozmycie”.
#[allow(clippy::too_many_arguments)]
pub fn paint_model(
    painter: &egui::Painter,
    rect: Rect,
    skin: &SkinTex,
    view: &ModelView,
    time: f32,
    dragged: bool,
    tint: Color32,
    offset: Vec2,
    shadow: bool,
) {
    // animacja
    let (swing, breathe) = if view.walk {
        ((time * 5.0).sin() * 0.7, 0.0)
    } else {
        ((time * 1.4).sin() * 0.06, (time * 1.8).sin() * 0.03)
    };
    let head_look = if dragged { 0.0 } else { (time * 0.7).sin() * 0.12 };
    let cape_angle = 0.12 + if view.walk { 0.35 + (time * 5.0).sin().abs() * 0.15 } else { (time * 1.3).sin() * 0.03 };

    let aw = if skin.slim { 3.0 } else { 4.0 };
    let t = &skin.skin;
    let mut parts = vec![
        // głowa
        part(t, v3(-4.0, 24.0, -4.0), (8.0, 8.0, 8.0), (0.0, 0.0), 0.0, v3(0.0, 24.0, 0.0), (0.0, head_look, 0.0)),
        // tułów
        part(t, v3(-4.0, 12.0, -2.0), (8.0, 12.0, 4.0), (16.0, 16.0), 0.0, v3(0.0, 12.0, 0.0), (0.0, 0.0, 0.0)),
        // prawa ręka (po lewej stronie widza)
        part(t, v3(-4.0 - aw, 12.0, -2.0), (aw, 12.0, 4.0), (40.0, 16.0), 0.0, v3(-4.0 - aw / 2.0, 22.0, 0.0), (swing, 0.0, -0.05 - breathe)),
        // lewa ręka
        part(t, v3(4.0, 12.0, -2.0), (aw, 12.0, 4.0), (32.0, 48.0), 0.0, v3(4.0 + aw / 2.0, 22.0, 0.0), (-swing, 0.0, 0.05 + breathe)),
        // nogi
        part(t, v3(-4.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.0, 16.0), 0.0, v3(-2.0, 12.0, 0.0), (-swing, 0.0, 0.0)),
        part(t, v3(0.0, 0.0, -2.0), (4.0, 12.0, 4.0), (16.0, 48.0), 0.0, v3(2.0, 12.0, 0.0), (swing, 0.0, 0.0)),
    ];
    if view.overlay {
        let base: Vec<(f32, f32, f32)> = parts.iter().map(|p| p.rot).collect();
        let overlay = [
            (v3(-4.0, 24.0, -4.0), (8.0, 8.0, 8.0), (32.0, 0.0), 0.5, v3(0.0, 24.0, 0.0), base[0]),
            (v3(-4.0, 12.0, -2.0), (8.0, 12.0, 4.0), (16.0, 32.0), 0.25, v3(0.0, 12.0, 0.0), base[1]),
            (v3(-4.0 - aw, 12.0, -2.0), (aw, 12.0, 4.0), (40.0, 32.0), 0.25, v3(-4.0 - aw / 2.0, 22.0, 0.0), base[2]),
            (v3(4.0, 12.0, -2.0), (aw, 12.0, 4.0), (48.0, 48.0), 0.25, v3(4.0 + aw / 2.0, 22.0, 0.0), base[3]),
            (v3(-4.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.0, 32.0), 0.25, v3(-2.0, 12.0, 0.0), base[4]),
            (v3(0.0, 0.0, -2.0), (4.0, 12.0, 4.0), (0.0, 48.0), 0.25, v3(2.0, 12.0, 0.0), base[5]),
        ];
        for (min, size, uv, inflate, pivot, rot) in overlay {
            parts.push(part(t, min, size, uv, inflate, pivot, rot));
        }
    }
    if let (true, Some(cape)) = (view.cape, &skin.cape) {
        let mut c = part(cape, v3(-5.0, 8.0, -3.0), (10.0, 16.0, 1.0), (0.0, 0.0), 0.0, v3(0.0, 24.0, -2.0), (-cape_angle, 0.0, 0.0));
        c.flip_z = true;
        parts.push(c);
    }

    // rzutowanie
    let scale = rect.height() / 42.0 * view.zoom;
    let center = rect.center() + vec2(0.0, rect.height() * 0.02);
    let (yaw, pitch) = (view.yaw, view.pitch);
    let world = |p: V3| p.sub(v3(0.0, 16.0, 0.0)).rot_y(yaw).rot_x(pitch);
    let project = |p: V3| -> Pos2 {
        let f = 90.0 / (90.0 - p.z);
        center + vec2(p.x, -p.y) * scale * f
    };
    let light = {
        let l = v3(0.35, 0.65, 0.7);
        let n = (l.x * l.x + l.y * l.y + l.z * l.z).sqrt();
        v3(l.x / n, l.y / n, l.z / n)
    };

    // cień pod stopami
    let feet = project(world(v3(0.0, 0.0, 0.0)));
    if shadow {
        theme::shadow_under(painter, feet, vec2(9.0, 2.6) * scale);
    }

    let mut quads: Vec<(f32, Mesh)> = Vec::with_capacity(parts.len() * 6);
    for c in &parts {
        for face in c.faces() {
            let n = c.local(face.normal).sub(c.local(v3(0.0, 0.0, 0.0))).rot_y(yaw).rot_x(pitch);
            let pts: Vec<V3> = face.corners.iter().map(|&p| world(c.local(p))).collect();
            // odrzucanie tylnych ścian (w przestrzeni ekranu – działa z perspektywą)
            let s: Vec<Pos2> = pts.iter().map(|&p| project(p)).collect();
            let cross = (s[1].x - s[0].x) * (s[3].y - s[0].y) - (s[1].y - s[0].y) * (s[3].x - s[0].x);
            if cross <= 0.0 {
                continue;
            }
            let shade = 0.55 + 0.45 * (n.x * light.x + n.y * light.y + n.z * light.z).max(0.0);
            let g = shade * 255.0;
            let color = Color32::from_rgba_premultiplied(
                (g * tint.r() as f32 / 255.0) as u8,
                (g * tint.g() as f32 / 255.0) as u8,
                (g * tint.b() as f32 / 255.0) as u8,
                tint.a(),
            );
            let inset = 0.02;
            let uv = face.uv.shrink(inset);
            let ts = c.tex_size;
            let uvs = [uv.left_top(), uv.right_top(), uv.right_bottom(), uv.left_bottom()].map(|p| pos2(p.x / ts.x, p.y / ts.y));
            let mut mesh = Mesh::with_texture(c.tex);
            for i in 0..4 {
                mesh.vertices.push(Vertex { pos: s[i] + offset, uv: uvs[i], color });
            }
            mesh.add_triangle(0, 1, 2);
            mesh.add_triangle(0, 2, 3);
            let depth = pts.iter().map(|p| p.z).sum::<f32>() / 4.0;
            quads.push((depth, mesh));
        }
    }
    quads.sort_by(|a, b| a.0.total_cmp(&b.0));
    painter.extend(quads.into_iter().map(|(_, m)| Shape::mesh(m)));

}

/// Rozmyta (miękka) kopia modelu – tło kreatora.
pub fn paint_blurred(painter: &egui::Painter, rect: Rect, skin: &SkinTex, view: &ModelView, time: f32, alpha: f32, radius: f32) {
    let n = 10;
    let a = ((alpha / n as f32) * 255.0) as u8;
    let tint = Color32::from_rgba_premultiplied(a, a, a, a);
    for i in 0..n {
        let ang = i as f32 / n as f32 * std::f32::consts::TAU;
        let off = vec2(ang.cos(), ang.sin()) * radius;
        paint_model(painter, rect, skin, view, time, false, tint, off, false);
    }
}

/// Kwadratowa twarz gracza (z czapką) – awatar.
pub fn face(ui: &mut Ui, skin: &TextureHandle, size: f32) -> Response {
    let (rect, response) = ui.allocate_exact_size(vec2(size, size), Sense::click());
    paint_face(ui.painter(), rect, skin);
    response
}

pub fn paint_face(painter: &egui::Painter, rect: Rect, skin: &TextureHandle) {
    let uv = |x: f32, y: f32| Rect::from_min_size(pos2(x / 64.0, y / 64.0), vec2(8.0 / 64.0, 8.0 / 64.0));
    painter.rect_filled(rect, 6.0, theme::card_hi());
    let inner = rect.shrink(rect.width() * 0.06);
    painter.image(skin.id(), inner, uv(8.0, 8.0), Color32::WHITE);
    painter.image(skin.id(), rect, uv(40.0, 8.0), Color32::WHITE);
}
