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
    let handler = |url: String| -> bool {
        if url.starts_with(REDIRECT) {
            if let Some(code) = param(&url, "code") {
                finish(&format!("CODE:{code}"));
            }
            if let Some(err) = param(&url, "error_description").or_else(|| param(&url, "error")) {
                finish(&format!("ERROR:{}", err.replace('+', " ").replace("%20", " ")));
            }
        }
        true
    };
    let webview = wry::WebViewBuilder::new_with_web_context(&mut ctx)
        .with_url(nyx_auth::msa::browser_login_url())
        .with_navigation_handler(handler)
        .build(&window);
    let _webview = match webview {
        Ok(w) => w,
        Err(e) => finish(&format!("ERROR:WebView2: {e}")),
    };

    event_loop.run(move |event, _, control_flow| {
        *control_flow = ControlFlow::Wait;
        if let Event::WindowEvent { event: WindowEvent::CloseRequested, .. } = event {
            finish("CANCEL");
        }
    });
}
