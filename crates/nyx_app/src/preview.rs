//! Podgląd launchera bez okna: rysuje strony programowo do PNG, na sztucznych danych w katalogu tymczasowym.
//! NYX_SHOTS=katalog cargo test -p nyx_app --bins preview -- --ignored

use crate::app::{CopyDialog, NyxApp, SettingsPage, View};
use eframe::egui::{self, pos2, vec2, Color32, Rect};
use eframe::App;
use nyx_core::instance::{self, Loader};
use nyx_core::paths::Paths;
use std::collections::HashMap;

struct Tex {
    size: [usize; 2],
    px: Vec<Color32>,
    nearest: bool,
}

#[derive(Default)]
struct Raster {
    tex: HashMap<egui::TextureId, Tex>,
}

impl Raster {
    fn update(&mut self, delta: &egui::TexturesDelta) {
        for (id, d) in &delta.set {
            let (size, px): ([usize; 2], Vec<Color32>) = match &d.image {
                egui::ImageData::Color(c) => (c.size, c.pixels.clone()),
                egui::ImageData::Font(f) => (f.size, f.srgba_pixels(None).collect()),
            };
            match d.pos {
                None => {
                    self.tex.insert(*id, Tex { size, px, nearest: d.options.magnification == egui::TextureFilter::Nearest });
                }
                Some([x, y]) => {
                    let t = self.tex.get_mut(id).unwrap();
                    for row in 0..size[1] {
                        let at = (y + row) * t.size[0] + x;
                        t.px[at..at + size[0]].copy_from_slice(&px[row * size[0]..(row + 1) * size[0]]);
                    }
                }
            }
        }
    }

    fn sample(t: &Tex, u: f32, v: f32) -> [f32; 4] {
        let at = |x: i32, y: i32| {
            let c = t.px[y.clamp(0, t.size[1] as i32 - 1) as usize * t.size[0] + x.clamp(0, t.size[0] as i32 - 1) as usize].to_array();
            c.map(|v| v as f32)
        };
        let (x, y) = (u * t.size[0] as f32, v * t.size[1] as f32);
        if t.nearest {
            return at(x.floor() as i32, y.floor() as i32);
        }
        let (x, y) = (x - 0.5, y - 0.5);
        let (x0, y0) = (x.floor(), y.floor());
        let (fx, fy) = (x - x0, y - y0);
        let (a, b, c, d) = (at(x0 as i32, y0 as i32), at(x0 as i32 + 1, y0 as i32), at(x0 as i32, y0 as i32 + 1), at(x0 as i32 + 1, y0 as i32 + 1));
        std::array::from_fn(|i| (a[i] * (1.0 - fx) + b[i] * fx) * (1.0 - fy) + (c[i] * (1.0 - fx) + d[i] * fx) * fy)
    }

    fn draw(&self, prims: &[egui::ClippedPrimitive], w: usize, h: usize) -> image::RgbImage {
        let mut out = vec![[0f32; 3]; w * h];
        for p in prims {
            let egui::epaint::Primitive::Mesh(m) = &p.primitive else { continue };
            let Some(tex) = self.tex.get(&m.texture_id) else { continue };
            let clip = p.clip_rect.intersect(Rect::from_min_size(pos2(0.0, 0.0), vec2(w as f32, h as f32)));
            for tri in m.indices.chunks(3) {
                let v = [0, 1, 2].map(|i| m.vertices[tri[i] as usize]);
                let area = (v[1].pos - v[0].pos).x * (v[2].pos - v[0].pos).y - (v[1].pos - v[0].pos).y * (v[2].pos - v[0].pos).x;
                if area.abs() < 1e-6 {
                    continue;
                }
                let bb = Rect::from_points(&[v[0].pos, v[1].pos, v[2].pos]).intersect(clip);
                if bb.is_negative() {
                    continue;
                }
                for y in bb.top().floor().max(0.0) as usize..(bb.bottom().ceil() as usize).min(h) {
                    for x in bb.left().floor().max(0.0) as usize..(bb.right().ceil() as usize).min(w) {
                        let q = pos2(x as f32 + 0.5, y as f32 + 0.5);
                        if !clip.contains(q) {
                            continue;
                        }
                        let e = |a: egui::Pos2, b: egui::Pos2| ((b - a).x * (q - a).y - (b - a).y * (q - a).x) / area;
                        let (k0, k1, k2) = (e(v[1].pos, v[2].pos), e(v[2].pos, v[0].pos), e(v[0].pos, v[1].pos));
                        // reguła krawędzi: piksel na wspólnym boku należy tylko do jednego trójkąta
                        if k0 < 0.0 || k1 < 0.0 || k2 <= 0.0 && k2 < -1e-7 {
                            continue;
                        }
                        let k = [k0, k1, k2];
                        let uv = (0..3).fold(vec2(0.0, 0.0), |s, i| s + v[i].uv.to_vec2() * k[i]);
                        let t = Self::sample(tex, uv.x, uv.y);
                        let c: [f32; 4] = std::array::from_fn(|n| (0..3).map(|i| v[i].color.to_array()[n] as f32 * k[i]).sum::<f32>() * t[n] / 255.0);
                        let dst = &mut out[y * w + x];
                        for n in 0..3 {
                            dst[n] = c[n] + dst[n] * (1.0 - c[3] / 255.0);
                        }
                    }
                }
            }
        }
        image::RgbImage::from_fn(w as u32, h as u32, |x, y| image::Rgb(out[y as usize * w + x as usize].map(|v| v.round().clamp(0.0, 255.0) as u8)))
    }
}

struct Shot {
    ctx: egui::Context,
    raster: Raster,
    app: NyxApp,
    time: f64,
}

impl Shot {
    fn frame(&mut self, size: egui::Vec2, events: Vec<egui::Event>) -> egui::FullOutput {
        self.time += 0.25;
        let input = egui::RawInput { screen_rect: Some(Rect::from_min_size(pos2(0.0, 0.0), size)), time: Some(self.time), events, ..Default::default() };
        let (ctx, app) = (self.ctx.clone(), &mut self.app);
        let out = ctx.run(input, |ctx| app.update(ctx, &mut eframe::Frame::_new_kittest()));
        self.raster.update(&out.textures_delta);
        out
    }

    /// Kilka klatek (żeby animacje doszły do końca), przewinięcie i zapis.
    fn save(&mut self, name: &str, w: f32, h: f32, scroll: f32, at: Option<egui::Pos2>) {
        let size = vec2(w, h);
        for i in 0..14 {
            let mut ev = Vec::new();
            if let Some(p) = at.or((scroll > 0.0).then(|| pos2(w * 0.4, h * 0.6))) {
                ev.push(egui::Event::PointerMoved(p));
            }
            if i == 6 && scroll > 0.0 {
                ev.push(egui::Event::MouseWheel { unit: egui::MouseWheelUnit::Point, delta: vec2(0.0, -scroll), modifiers: Default::default() });
            }
            self.frame(size, ev);
        }
        let out = self.frame(size, vec![]);
        let prims = self.ctx.tessellate(out.shapes, 1.0);
        let dir = std::env::var("NYX_SHOTS").unwrap();
        self.raster.draw(&prims, w as usize, h as usize).save(format!("{dir}/{name}.png")).unwrap();
    }
}

#[test]
#[ignore = "podgląd wyglądu – uruchamiany ręcznie"]
fn preview() {
    let root = std::env::temp_dir().join(format!("nyx-preview-{}", std::process::id()));
    std::env::set_var("NYX_DATA", &root);
    std::env::set_var("NYX_NO_UPDATE", "1");
    std::env::set_var("NYX_VIEW", "home");
    let paths = Paths::new();
    assert_eq!(paths.root, root);
    let fabric = || Loader::Fabric { version: "0.18.4".into() };
    let mut first = None;
    for (i, (name, ver, loader)) in [("PvP", "1.21.11", fabric()), ("Survival ze znajomymi", "1.21.4", fabric()), ("Hypixel", "1.21.11", fabric()), ("Vanilla", "1.20.1", Loader::Vanilla), ("Budowanie", "1.21.8", fabric()), ("Bardzo długa nazwa instancji do testów", "1.19.4", fabric())].into_iter().enumerate() {
        let mut inst = instance::create(&paths, name, ver, loader).unwrap();
        inst.play_time_secs = 5000 * (i as u64 * 7 % 5 + 1);
        inst.last_played = Some(nyx_core::now() - 4000 * (i as u64 + 1));
        inst.save().unwrap();
        for n in 0..14 {
            std::fs::write(inst.dir.join(format!("mods/przykladowy-mod-{n}.jar")), vec![0u8; 200_000]).unwrap();
        }
        first.get_or_insert(inst);
    }
    let first = first.unwrap();
    let ctx = egui::Context::default();
    let app = NyxApp::new(&eframe::CreationContext::_new_kittest(ctx.clone()));
    let mut s = Shot { ctx, raster: Raster::default(), app, time: 0.0 };
    s.app.splash_done = true;
    s.app.news = None;
    s.app.settings.animations = false;
    s.app.opt_sources = Some(Vec::new());
    s.app.select_instance(&first.id);

    let only = std::env::var("NYX_ONLY").unwrap_or_default();
    for theme in ["nyx-dark", "nyx-light", "mc-dark"].iter().take(if only == "all" { 3 } else { 1 }) {
        let found = crate::theme::find(theme).id;
        s.app.settings.theme = found.into();
        crate::theme::apply(&s.ctx, found, s.app.settings.accent);
        let n = |x: &str| format!("{theme}-{x}");
        s.app.go(View::Versions);
        s.save(&n("versions"), 1080.0, 680.0, 0.0, Some(pos2(500.0, 400.0)));
        s.save(&n("versions-small"), 700.0, 460.0, 300.0, None);
        s.app.go(View::Home);
        s.save(&n("home"), 1080.0, 680.0, 0.0, None);
        s.save(&n("home-small"), 700.0, 460.0, 0.0, None);
        s.app.instance_tab = 0;
        s.app.go(View::Instance(first.id.clone()));
        s.save(&n("instance"), 1080.0, 680.0, 0.0, None);
        s.app.instance_tab = 1;
        s.save(&n("manage-small"), 700.0, 460.0, 2000.0, None);
        s.app.go(View::Settings(SettingsPage::Minecraft));
        s.save(&n("settings-small"), 700.0, 460.0, 0.0, None);
        s.app.go(View::Wardrobe);
        s.save(&n("wardrobe-small"), 700.0, 460.0, 0.0, None);
        s.app.go(View::Versions);
        s.app.copy = Some(CopyDialog { inst: first.clone(), name: "PvP – kopia".into(), worlds: true, size: std::sync::Arc::new(std::sync::Mutex::new(Some((312 << 20, 1430 << 20)))) });
        s.save(&n("copy"), 700.0, 460.0, 0.0, None);
        s.app.copy = None;
    }
    std::fs::remove_dir_all(&root).unwrap();
}
