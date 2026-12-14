package studio.topt.webserver.web;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.util.AppLogger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * SVG icon markup for the browser-served web UI, extracted out of hardcoded
 * Java string literals (WebUiHtml previously embedded ~24 raw <svg> blocks,
 * some of them repeated at multiple call sites) and into individual raw
 * resources under res/raw/. Each icon is loaded from res/raw once, on first
 * use, and cached for the lifetime of the process.
 */
public final class WebIcons {
    private WebIcons() {}

    public static final String ACTION_CHUNKED = load(R.raw.ic_web_action_chunked);
    public static final String ACTION_FOLDER = load(R.raw.ic_web_action_folder);
    public static final String ACTION_TEXT = load(R.raw.ic_web_action_text);
    public static final String ACTION_UPLOAD = load(R.raw.ic_web_action_upload);
    public static final String CLOSE_SIDEBAR_BTN = load(R.raw.ic_web_close_sidebar_btn);
    public static final String GRID_VIEW_BTN = load(R.raw.ic_web_grid_view_btn);
    public static final String LIST_VIEW_BTN = load(R.raw.ic_web_list_view_btn);
    public static final String MENU_TOGGLE = load(R.raw.ic_web_menu_toggle);
    public static final String MODAL_CLOSE = load(R.raw.ic_web_modal_close);
    public static final String NEW_BTN = load(R.raw.ic_web_new_btn);
    public static final String PANEL_CLOSE_BTN = load(R.raw.ic_web_panel_close_btn);
    public static final String PREVIEW_CLOSE = load(R.raw.ic_web_preview_close);
    public static final String PREVIEW_DOWNLOAD = load(R.raw.ic_web_preview_download);
    public static final String PREVIEW_EDIT_TOGGLE = load(R.raw.ic_web_preview_edit_toggle);
    public static final String PREVIEW_OPEN_TAB = load(R.raw.ic_web_preview_open_tab);
    public static final String SEARCH_ICON = load(R.raw.ic_web_search_icon);
    public static final String SIDEBAR_MY_DRIVE = load(R.raw.ic_web_sidebar_my_drive);
    public static final String SIDEBAR_SERVER_BTN = load(R.raw.ic_web_sidebar_server_btn);
    public static final String SIDEBAR_STARRED = load(R.raw.ic_web_sidebar_starred);
    public static final String SORT_ORDER_BTN = load(R.raw.ic_web_sort_order_btn);
    public static final String STORAGE_WRAP = load(R.raw.ic_web_storage_wrap);
    public static final String THEME_TOGGLE = load(R.raw.ic_web_theme_toggle);
    public static final String UPLOAD_PANEL_CLOSE = load(R.raw.ic_web_upload_panel_close);
    public static final String UPLOAD_PANEL_ICON = load(R.raw.ic_web_upload_panel_icon);

    private static String load(int resId) {
        try (InputStream is = GlobalVars.appContext.getResources().openRawResource(resId)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] tmp = new byte[1024];
            int n;
            while ((n = is.read(tmp)) != -1) buf.write(tmp, 0, n);
            return buf.toString(StandardCharsets.UTF_8.name()).trim();
        } catch (IOException | RuntimeException e) {
            // Missing GlobalVars.appContext or a missing/renamed raw resource should
            // degrade to a blank icon rather than crash the whole page.
            AppLogger.log("WebIcons", "Failed to load icon resource id " + resId, e);
            return "";
        }
    }
}
