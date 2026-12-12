//! Okienko logowania Microsoft (WebView2), jak w oficjalnym launcherze.
//!
//! Uruchamiane jako osobny proces: `NyxLauncher.exe --msa-login`. Otwiera stronę logowania i gdy
//! Microsoft przekieruje na `oauth20_desktop.srf?code=…`, wypisuje `CODE:<kod>` na stdout i kończy.
//! (Microsoft ukrywa kod z paska adresu w zwykłej przeglądarce, więc trzeba go przechwycić tutaj.)

use std::io::Write;

const REDIRECT: &str = "https://login.live.com/oauth20_desktop.srf";

fn finish(line: &str) -> ! {
    let mut out = std::io::stdout();
    let _ = writeln!(out, "{line}");
    let _ = out.flush();
    std::process::exit(0);
}

fn param<'a>(url: &'a str, name: &str) -> Option<&'a str> {
    let q = url.split_once('?')?.1;
    q.split(['&', '#']).find_map(|kv| kv.strip_prefix(name)?.strip_prefix('='))
}

/// Jeśli to adres przekierowania z kodem albo błędem – zakończ i przekaż wynik launcherowi.
fn check(url: &str) {
    if !url.starts_with(REDIRECT) {
        return;
    }
    if let Some(code) = param(url, "code") {
        finish(&format!("CODE:{code}"));
    }
    if let Some(err) = param(url, "error_description").or_else(|| param(url, "error")) {
        finish(&format!("ERROR:{}", err.replace('+', " ").replace("%20", " ")));
    }
}

pub fn run() {
    use tao::{
        dpi::LogicalSize,
        event::{Event, WindowEvent},
        event_loop::{ControlFlow, EventLoop},
        window::WindowBuilder,
    };

    let event_loop = EventLoop::new();
    let window = match WindowBuilder::new()
        .with_title("Nyx Launcher – logowanie Microsoft")
        .with_inner_size(LogicalSize::new(500.0, 640.0))
        .build(&event_loop)
    {
        Ok(w) => w,
        Err(e) => finish(&format!("ERROR:okno: {e}")),
    };

    // dane WebView2 w folderze launchera, nie obok exe
    let data = dirs::data_dir().map(|d| d.join("NyxClient").join("webview"));
    let mut ctx = wry::WebContext::new(data);
    // 1) skrypt na stronie przekierowania odsyła swój adres, zanim Microsoft go wyczyści
    let script = format!(
        "(function(){{try{{var h=location.href;if(h.indexOf('{REDIRECT}')===0){{window.ipc.postMessage(h);}}}}catch(e){{}}}})();"
    );
    let webview = wry::WebViewBuilder::new_with_web_context(&mut ctx)
        .with_url(nyx_auth::msa::browser_login_url())
        .with_initialization_script(&script)
        .with_ipc_handler(|req: wry::http::Request<String>| check(req.body()))
        // 2) każda nawigacja (też przekierowania serwera)
        .with_navigation_handler(|url: String| {
            check(&url);
            true
        })
        // 3) początek i koniec ładowania strony
        .with_on_page_load_handler(|_, url: String| check(&url))
        .build(&window);
    let webview = match webview {
        Ok(w) => w,
        Err(e) => finish(&format!("ERROR:WebView2: {e}")),
    };

    event_loop.run(move |event, _, control_flow| {
        // 4) na wszelki wypadek sprawdzaj bieżący adres co chwilę
        *control_flow = ControlFlow::WaitUntil(std::time::Instant::now() + std::time::Duration::from_millis(250));
        if let Ok(url) = webview.url() {
            check(&url);
        }
        if let Event::WindowEvent { event: WindowEvent::CloseRequested, .. } = event {
            finish("CANCEL");
        }
    });
}
