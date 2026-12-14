package studio.topt.webserver.web;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.util.AppLogger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

                                                                  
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
                                                                                     
            AppLogger.log("WebUiJs", "Failed to load web_ui_script.js resource", e);
            return "";
        }
    }
}
