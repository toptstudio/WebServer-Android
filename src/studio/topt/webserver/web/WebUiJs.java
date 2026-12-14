package studio.topt.webserver.web;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.util.AppLogger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Client-side JavaScript for the browser-served web UI.
 *
 * The script itself lives in res/raw/web_ui_script.js (plain, editable JS -
 * open it directly in any editor with normal syntax highlighting). It's read
 * once, on first use, and cached in JS_FUNCTIONS for the lifetime of the
 * process, the same lazy-load-and-cache approach WebIcons.java already uses
 * for this package's SVG icons.
 *
 * This previously stored the script as ~700 chunks of base64 text baked into
 * this .java file (to dodge javac's 65535-byte-per-string-constant limit and
 * the escaping headaches of embedding raw JS - with its quotes, backslashes,
 * template literals, and regex - inside Java string literals). A raw
 * resource sidesteps both problems directly: aapt has no such size limit,
 * and the file is never re-typed as Java source at all, so there's nothing
 * to escape and no encode/decode round trip on every edit.
 */
public final class WebUiJs {
    private WebUiJs() {}

    public static final String JS_FUNCTIONS = load();

    private static String load() {
        try (InputStream is = GlobalVars.appContext.getResources().openRawResource(R.raw.web_ui_script)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] tmp = new byte[4096];
            int n;
            while ((n = is.read(tmp)) != -1) buf.write(tmp, 0, n);
            return buf.toString(StandardCharsets.UTF_8.name());
        } catch (IOException | RuntimeException e) {
            // Missing GlobalVars.appContext or a missing/renamed raw resource should
            // degrade to a blank script (page still renders, just inert) rather than
            // crash the whole server - same fail-open philosophy as WebIcons.load().
            AppLogger.log("WebUiJs", "Failed to load web_ui_script.js resource", e);
            return "";
        }
    }
}
