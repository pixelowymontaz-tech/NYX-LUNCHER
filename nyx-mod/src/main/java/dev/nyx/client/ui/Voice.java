package dev.nyx.client.ui;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Locale;

/** Głos lektora: syntezator mowy Windows w jednym procesie w tle (uruchamiany raz, potem tylko wysyłamy tekst). */
public final class Voice {
    private static Process process;
    private static OutputStream out;
    private static String lang;
    private static boolean failed;

    private Voice() {
    }

    /** Uruchom syntezator zawczasu, żeby pierwsze ostrzeżenie nie czekało na start. */
    public static void warm(String language) {
        if (failed || !System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return;
        if (process != null && process.isAlive() && language.equals(lang)) return;
        stop();
        lang = language;
        try {
            Path dir = Files.createTempDirectory("nyx-voice");
            Path script = dir.resolve("voice.ps1");
            try (InputStream in = Voice.class.getResourceAsStream("/nyx/voice.ps1")) {
                if (in == null) {
                    failed = true;
                    return;
                }
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }
            process = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                    "-File", script.toString(), "-Lang", language).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            out = process.getOutputStream();
            Process p = process;
            Runtime.getRuntime().addShutdownHook(new Thread(p::destroyForcibly));
        } catch (Exception e) {
            failed = true;
            System.err.println("[Nyx] Głos: " + e);
        }
    }

    public static void say(String text, String language, float volume) {
        warm(language);
        if (out == null) return;
        try {
            String line = Math.round(Math.max(0, Math.min(1, volume)) * 100) + "|"
                    + Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)) + "\n";
            out.write(line.getBytes(StandardCharsets.US_ASCII));
            out.flush();
        } catch (Exception e) {
            stop();
        }
    }

    public static void stop() {
        if (process != null) process.destroy();
        process = null;
        out = null;
    }
}
