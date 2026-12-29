//! Okładki instancji: małe pikselowe krajobrazy rysowane w kodzie (bez plików graficznych).
//! Każda instancja ma swój, zawsze ten sam – wynika z jej identyfikatora.

use eframe::egui::{self, pos2, vec2, Color32, ColorImage, CornerRadius, Mesh, Rect, Shape, TextureHandle};

const W: usize = 240;
const H: usize = 80;

#[derive(Clone, Copy, PartialEq)]
enum Tree {
    None,
    Oak,
    Pine,
    Cactus,
    Spire,
}

struct Biome {
    /// Niebo: góra, środek, horyzont.
    sky: [u32; 3],
    sun: u32,
    /// Bok kwadratowego słońca / księżyca.
    size: i32,
    stars: bool,
    /// Wzgórza od najdalszych do najbliższych.
    hills: [u32; 4],
    amp: f32,
    tree: Tree,
    leaf: u32,
    trunk: u32,
    /// Woda albo lawa w dolinie.
    water: Option<u32>,
}

const BIOMES: &[Biome] = &[
    // nocne wzgórza
    Biome { sky: [0x0B1030, 0x232A66, 0x5A4C9E], sun: 0xF1F0FF, size: 9, stars: true, hills: [0x3B3A7C, 0x2A2C60, 0x1D2148, 0x121530], amp: 1.0, tree: Tree::Pine, leaf: 0x171B3C, trunk: 0x0E1026, water: None },
    // zachód słońca
    Biome { sky: [0x2B1B4D, 0xB0476C, 0xFFB36B], sun: 0xFFE9A8, size: 13, stars: false, hills: [0x96466F, 0x6B3560, 0x46264C, 0x281634], amp: 0.8, tree: Tree::Oak, leaf: 0x341C40, trunk: 0x1E1028, water: None },
    // ośnieżone góry
    Biome { sky: [0x3F78B5, 0x7FB4DD, 0xD9EEF8], sun: 0xFFFFFF, size: 9, stars: false, hills: [0xA9C8E2, 0x86A9CB, 0xE6F2FA, 0xC5DBEA], amp: 1.7, tree: Tree::Pine, leaf: 0x2F5B62, trunk: 0x3A3330, water: None },
    // pustynia
    Biome { sky: [0x3C86C4, 0x8FC6DC, 0xFFE3B0], sun: 0xFFF6CF, size: 11, stars: false, hills: [0xE3B77A, 0xD8A260, 0xC98C4B, 0xB47639], amp: 0.55, tree: Tree::Cactus, leaf: 0x4E8A3E, trunk: 0x3D7031, water: None },
    // nether
    Biome { sky: [0x1D0508, 0x4C0D12, 0x9A2316], sun: 0xFFB13B, size: 0, stars: false, hills: [0x6E1A17, 0x521214, 0x380C10, 0x22070A], amp: 1.5, tree: Tree::Spire, leaf: 0x2A080C, trunk: 0x2A080C, water: Some(0xFF7A1E) },
    // end
    Biome { sky: [0x07050F, 0x150D28, 0x34204F], sun: 0xD9C6FF, size: 7, stars: true, hills: [0x5B5470, 0x8E8A72, 0xC9C68C, 0xE0DDA3], amp: 0.8, tree: Tree::Spire, leaf: 0x2A1838, trunk: 0x2A1838, water: None },
    // ocean w świetle księżyca
    Biome { sky: [0x071A33, 0x12416A, 0x3E8FA8], sun: 0xEAFBFF, size: 11, stars: true, hills: [0x1E5B78, 0x17475F, 0x103448, 0x0A2231], amp: 0.8, tree: Tree::None, leaf: 0, trunk: 0, water: Some(0x2C86A6) },
    // wiśniowy gaj
    Biome { sky: [0x6C8FD6, 0xB9B6EE, 0xFFD9E6], sun: 0xFFFFFF, size: 9, stars: false, hills: [0x9FA5D8, 0x8AB58A, 0x6DA268, 0x4F8650], amp: 0.9, tree: Tree::Oak, leaf: 0xF3A6C8, trunk: 0x5A3340, water: None },
    // las w dzień
    Biome { sky: [0x3B82D0, 0x79B5EA, 0xCDE9F7], sun: 0xFFF3B0, size: 11, stars: false, hills: [0x7FB0C0, 0x5E9A6E, 0x44803F, 0x2F612E], amp: 1.0, tree: Tree::Oak, leaf: 0x2B6B2F, trunk: 0x54381F, water: None },
    // zorza
    Biome { sky: [0x05121F, 0x0E3A44, 0x2F8F7A], sun: 0xEFFFF8, size: 7, stars: true, hills: [0x1F5560, 0x17404B, 0x102D38, 0x0A1C25], amp: 1.4, tree: Tree::Pine, leaf: 0x0C2530, trunk: 0x081820, water: None },
];

fn mix(a: u32, b: u32, t: f32) -> u32 {
    let t = t.clamp(0.0, 1.0);
    let ch = |s: u32| {
        let (x, y) = ((a >> s & 255) as f32, (b >> s & 255) as f32);
        ((x + (y - x) * t) as u32) << s
    };
    ch(16) | ch(8) | ch(0)
}

fn seed_of(key: &str) -> u32 {
    let h = key.bytes().fold(2166136261u32, |a, b| (a ^ b as u32).wrapping_mul(16777619));
    (h ^ h >> 15).wrapping_mul(0x2C1B_3C6D) ^ h >> 12
}

fn noise(x: i32, y: i32, seed: u32) -> f32 {
    let mut h = (x as u32).wrapping_mul(374761393) ^ (y as u32).wrapping_mul(668265263) ^ seed;
    h = (h ^ h >> 13).wrapping_mul(1274126177);
    ((h ^ h >> 16) & 0xFFFF) as f32 / 65535.0
}

fn render(seed: u32) -> ColorImage {
    let b = &BIOMES[seed as usize % BIOMES.len()];
    let (w, h) = (W as i32, H as i32);
    let mut px = vec![0u32; W * H];
    let sun = (w / 2 + (noise(1, 1, seed) * 90.0) as i32 - 30, h - 40);
    for y in 0..h {
        // niebo w paskach jak w niskiej rozdzielczości, z lekkim rozproszeniem na granicach
        for x in 0..w {
            let dither = ((x + y) % 2) as f32 * 0.5;
            let f = (((y as f32 / (h as f32 - 18.0)) * 18.0 + dither).floor() / 18.0).min(1.0);
            let mut c = if f < 0.5 { mix(b.sky[0], b.sky[1], f * 2.0) } else { mix(b.sky[1], b.sky[2], f * 2.0 - 1.0) };
            if b.stars && noise(x, y, seed) > 0.988 {
                c = mix(c, 0xFFFFFF, 0.35 + 0.6 * noise(y, x, seed));
            }
            if b.size > 0 {
                // poświata w kwadratowych pierścieniach i samo słońce
                let d = (x - sun.0).abs().max((y - sun.1).abs());
                if d <= b.size / 2 {
                    c = b.sun;
                } else if d <= b.size / 2 + 12 {
                    c = mix(c, b.sun, 0.26 * (1.0 - ((d - b.size / 2) / 3) as f32 / 4.0));
                }
            }
            px[(y * w + x) as usize] = c;
        }
    }
    for (i, &color) in b.hills.iter().enumerate() {
        let near = i as f32 / 3.0;
        let base = 30.0 - near * 20.0;
        let (p1, p2, p3) = (noise(i as i32, 2, seed) * 6.3, noise(i as i32, 3, seed) * 6.3, noise(i as i32, 4, seed) * 6.3);
        let height = |x: i32| -> i32 {
            // schodki co 2 piksele – bloki
            let u = (x / 2 * 2) as f32;
            let k = b.amp * (1.0 - near * 0.45);
            (base + k * (5.0 * (u * 0.035 + p1).sin() + 3.0 * (u * 0.083 + p2).sin() + 1.5 * (u * 0.21 + p3).sin())) as i32 / 2 * 2
        };
        // woda przed ostatnim wzgórzem
        if i == 3 {
            if let Some(water) = b.water {
                for y in h - 15..h {
                    for x in 0..w {
                        let shine = (x - sun.0).abs() < 7 + (y - (h - 15)) / 2 && noise(x / 3, y, seed) > 0.45;
                        let wave = noise(x / 4, y, seed ^ 7) > 0.8;
                        let base = mix(water, b.hills[3], (y - (h - 15)) as f32 / 24.0);
                        px[(y * w + x) as usize] = if shine && b.size > 0 { mix(base, b.sun, 0.6) } else if wave { mix(base, 0xFFFFFF, 0.18) } else { base };
                    }
                }
            }
        }
        let height = |x: i32| if i == 3 && b.water.is_some() { height(x) - 5 } else { height(x) };
        for x in 0..w {
            let top = h - height(x);
            for y in top.max(0)..h {
                let depth = y - top;
                // jaśniejsza krawędź, ciemniej w głąb, drobna faktura bloków
                let mut c = if depth < 2 { mix(color, 0xFFFFFF, 0.10) } else { mix(color, 0x000000, (depth as f32 / 90.0).min(0.3)) };
                if noise(x / 2, y / 2, seed ^ i as u32) > 0.86 {
                    c = mix(c, 0x000000, 0.07);
                }
                px[(y * w + x) as usize] = c;
            }
        }
        // drzewa na dwóch najbliższych wzgórzach
        if i < 2 || b.tree == Tree::None {
            continue;
        }
        let mut set = |x: i32, y: i32, c: u32| {
            if (0..w).contains(&x) && (0..h).contains(&y) {
                px[(y * w + x) as usize] = c;
            }
        };
        let step = if b.tree == Tree::Cactus { 34 } else if i == 2 { 15 } else { 21 };
        for n in 0..w / step + 1 {
            let r = noise(n, i as i32 + 10, seed);
            if r < 0.3 {
                continue;
            }
            let x = n * step + (r * step as f32) as i32;
            let y = h - height(x);
            let big = if i == 3 { 1 } else { 0 };
            let (leaf, trunk) = if i == 2 { (mix(b.leaf, b.hills[2], 0.35), mix(b.trunk, b.hills[2], 0.35)) } else { (b.leaf, b.trunk) };
            let lit = mix(leaf, 0xFFFFFF, 0.12);
            match b.tree {
                Tree::Oak => {
                    let t = 4 + big * 2;
                    for k in 0..t {
                        set(x, y - 1 - k, trunk);
                        set(x + 1, y - 1 - k, trunk);
                    }
                    let rad = 3 + big;
                    for dy in 0..rad * 2 {
                        let half = if dy == 0 { rad - 1 } else { rad };
                        for dx in -half..=half + 1 {
                            set(x + dx, y - t - rad * 2 + 1 + dy, if dy < 2 { lit } else if noise(x + dx, dy, seed) > 0.8 { mix(leaf, 0, 0.15) } else { leaf });
                        }
                    }
                }
                Tree::Pine => {
                    let t = 10 + big * 4 + (r * 4.0) as i32;
                    set(x, y - 1, trunk);
                    set(x, y - 2, trunk);
                    for k in 0..t {
                        let half = ((t - k) / 3 + (t - k) % 3 / 2).min(5);
                        for dx in -half..=half {
                            set(x + dx, y - 2 - k, if dx < 0 && k % 3 == 2 { lit } else { leaf });
                        }
                    }
                }
                Tree::Cactus => {
                    for k in 0..8 + big * 3 {
                        for dx in 0..2 {
                            set(x + dx, y - k, if dx == 0 { lit } else { leaf });
                        }
                    }
                    for k in 0..3 {
                        set(x - 2, y - 5 - k, leaf);
                        set(x + 3, y - 4 - k, leaf);
                    }
                    set(x - 1, y - 5, leaf);
                    set(x + 2, y - 4, leaf);
                }
                Tree::Spire => {
                    let t = 7 + (r * 12.0) as i32 + big * 3;
                    for k in 0..t {
                        let half = 1 + (t - k) / 6;
                        for dx in -half..=half {
                            set(x + dx, y - k, if dx == -half { lit } else { leaf });
                        }
                    }
                }
                Tree::None => {}
            }
        }
    }
    let pixels = px.into_iter().map(|c| Color32::from_rgb((c >> 16) as u8, (c >> 8) as u8, c as u8)).collect();
    ColorImage { size: [W, H], pixels }
}

fn texture(ctx: &egui::Context, key: &str) -> TextureHandle {
    let id = egui::Id::new(("scene", key));
    if let Some(t) = ctx.data(|d| d.get_temp::<TextureHandle>(id)) {
        return t;
    }
    let t = ctx.load_texture(format!("scene {key}"), render(seed_of(key)), egui::TextureOptions::NEAREST);
    ctx.data_mut(|d| d.insert_temp(id, t.clone()));
    t
}

/// Wycinek krajobrazu dla prostokąta: piksele obrazka mają całkowitą wielkość i nic się nie rozciąga.
fn uv(rect: Rect) -> Rect {
    let texel = (rect.width() / W as f32).max(rect.height() / H as f32).ceil().max(2.0);
    let (w, h) = (rect.width() / texel / W as f32, rect.height() / texel / H as f32);
    let bottom = h.max(0.97);
    // środek lekko w prawo (tam jest słońce), ale bez wychodzenia poza obrazek
    let left = (0.55 - w * 0.5).clamp(0.0, (1.0 - w).max(0.0));
    Rect::from_min_max(pos2(left, bottom - h), pos2(left + w, bottom))
}

/// Krajobraz instancji w prostokącie z zaokrąglonymi rogami.
pub fn paint(ctx: &egui::Context, p: &egui::Painter, rect: Rect, corner: CornerRadius, key: &str, tint: Color32) {
    let tex = texture(ctx, key);
    p.add(egui::epaint::RectShape::filled(rect, corner, tint).with_texture(tex.id(), uv(rect)));
}

/// Krajobraz, który u dołu przechodzi w tło strony (baner).
pub fn paint_faded(ctx: &egui::Context, p: &egui::Painter, rect: Rect, key: &str, strength: f32) {
    let tex = texture(ctx, key);
    let uv = uv(rect);
    let mut mesh = Mesh::with_texture(tex.id());
    for (y, a) in [(0.0, 1.0), (0.35, 0.85), (0.7, 0.4), (1.0, 0.0)] {
        let c = Color32::WHITE.gamma_multiply(a * strength);
        for x in [0.0, 1.0] {
            mesh.vertices.push(egui::epaint::Vertex { pos: rect.min + rect.size() * vec2(x, y), uv: uv.min + uv.size() * vec2(x, y), color: c });
        }
    }
    for i in 0..3u32 {
        mesh.add_triangle(i * 2, i * 2 + 1, i * 2 + 2);
        mesh.add_triangle(i * 2 + 1, i * 2 + 2, i * 2 + 3);
    }
    p.add(Shape::mesh(mesh));
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_biome_renders_and_crop_stays_inside() {
        for s in 0..BIOMES.len() as u32 * 3 {
            assert_eq!(render(s).pixels.len(), W * H);
        }
        for (w, h) in [(200.0, 104.0), (420.0, 104.0), (64.0, 64.0), (720.0, 190.0), (1920.0, 190.0), (3840.0, 190.0)] {
            let r = uv(Rect::from_min_size(pos2(0.0, 0.0), vec2(w, h)));
            assert!(r.min.x >= -0.001 && r.min.y >= -0.001 && r.max.x <= 1.001 && r.max.y <= 1.001, "{w}x{h}: {r:?}");
        }
    }
}
