package studio.topt.webserver.ui;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.server.CustomDomainManager;
import studio.topt.webserver.server.ServerService;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.graphics.Insets;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

/**
 * Dedicated settings screen. Preference values remain stored in the same
 * webserver_settings.json file, so this UI does not migrate or reset user data.
 */
public class SettingsActivity extends Activity {
    private JSONObject settingsJson;
    private TextView hostHtmlState;
    private TextView httpsState;
    private TextView highSpeedState;
    private TextView lockedNotice;
    private TextView domainsSummary;
    private View hostHtmlRow;
    private View httpsRow;
    private View highSpeedRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        setupSystemBarsAndInsets();

        ImageButton back = findViewById(R.id.settingsBackButton);
        back.setOnClickListener(v -> finish());

        hostHtmlState = findViewById(R.id.settingsHostHtmlState);
        httpsState = findViewById(R.id.settingsHttpsState);
        highSpeedState = findViewById(R.id.settingsHighSpeedState);
        lockedNotice = findViewById(R.id.settingsLockedNotice);
        domainsSummary = findViewById(R.id.settingsDomainsSummary);
        hostHtmlRow = findViewById(R.id.settingsHostHtmlRow);
        httpsRow = findViewById(R.id.settingsHttpsRow);
        highSpeedRow = findViewById(R.id.settingsHighSpeedRow);

        IconTextButton manageDomains = findViewById(R.id.settingsManageDomainsButton);
        if (manageDomains != null) {
            manageDomains.setIconResource(R.drawable.ic_globe, 16, 2);
            manageDomains.setIconTint(getResources().getColor(R.color.accent_foreground));
            manageDomains.setOnClickListener(v -> {
                settingsJson = SettingsManager.loadSettings(this);
                CustomDomainsDialogHelper.show(this, settingsJson, this::refreshDomainsSummary);
            });
        }

        refreshFromSavedSettings();
        bindPreferenceRow(hostHtmlRow, hostHtmlState, "host_html");
        bindPreferenceRow(httpsRow, httpsState, "https_enabled");
        bindPreferenceRow(highSpeedRow, highSpeedState, "high_speed");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hostHtmlRow != null) refreshFromSavedSettings();
    }

    /** Only the visible ON/OFF badge is an action. The surrounding preference row,
     * icon, title and description remain informational and never toggle the setting. */
    private void bindPreferenceRow(View row, TextView state, String key) {
        if (row == null || state == null) return;
        row.setClickable(false);
        row.setFocusable(false);
        row.setOnClickListener(null);
        state.setClickable(true);
        state.setFocusable(true);
        state.setOnClickListener(v -> {
            if (ServerService.isRunning()) {
                Toast.makeText(this, "Stop the server before changing this setting.", Toast.LENGTH_SHORT).show();
                refreshFromSavedSettings();
                return;
            }
            JSONObject latest = SettingsManager.loadSettings(this);
            boolean enabled = !latest.optBoolean(key, false);
            try {
                latest.put(key, enabled);
            } catch (JSONException e) {
                Toast.makeText(this, "Could not save this setting.", Toast.LENGTH_SHORT).show();
                refreshFromSavedSettings();
                return;
            }
            SettingsManager.saveSettings(this, latest);
            settingsJson = latest;
            if ("host_html".equals(key)) GlobalVars.hostHtmlEnabled = enabled;
            else if ("https_enabled".equals(key)) GlobalVars.httpsEnabled = enabled;
            else if ("high_speed".equals(key)) GlobalVars.highSpeedMode = enabled;
            updateStateBadge(state, enabled);
            updateToggleAccessibility(state, key, enabled, true);
        });
    }

    private void refreshFromSavedSettings() {
        settingsJson = SettingsManager.loadSettings(this);
        boolean hostHtml = settingsJson.optBoolean("host_html", false);
        boolean https = settingsJson.optBoolean("https_enabled", false);
        boolean highSpeed = settingsJson.optBoolean("high_speed", false);

        updateStateBadge(hostHtmlState, hostHtml);
        updateStateBadge(httpsState, https);
        updateStateBadge(highSpeedState, highSpeed);
        updateToggleAccessibility(hostHtmlState, "host_html", hostHtml, !ServerService.isRunning());
        updateToggleAccessibility(httpsState, "https_enabled", https, !ServerService.isRunning());
        updateToggleAccessibility(highSpeedState, "high_speed", highSpeed, !ServerService.isRunning());

        GlobalVars.hostHtmlEnabled = hostHtml;
        GlobalVars.httpsEnabled = https;
        GlobalVars.highSpeedMode = highSpeed;

        boolean serverRunning = ServerService.isRunning();
        lockedNotice.setVisibility(serverRunning ? View.VISIBLE : View.GONE);
        setPreferenceRowEnabled(hostHtmlRow, hostHtmlState, !serverRunning);
        setPreferenceRowEnabled(httpsRow, httpsState, !serverRunning);
        setPreferenceRowEnabled(highSpeedRow, highSpeedState, !serverRunning);
        refreshDomainsSummary();
    }

    private void setPreferenceRowEnabled(View row, TextView state, boolean enabled) {
        if (row != null) {
            row.setEnabled(true);
            row.setClickable(false);
            row.setFocusable(false);
            row.setAlpha(enabled ? 1f : 0.58f);
        }
        if (state != null) state.setEnabled(enabled);
    }

    private void updateToggleAccessibility(TextView state, String key, boolean enabled, boolean canChange) {
        if (state == null) return;
        String label;
        if ("host_html".equals(key)) label = "Host HTML";
        else if ("https_enabled".equals(key)) label = "HTTPS";
        else label = "High Speed Mode";
        state.setContentDescription(canChange
                ? "Toggle " + label + ". Currently " + (enabled ? "on" : "off")
                : label + " is " + (enabled ? "on" : "off") + ". Stop the server before changing this setting.");
    }

    private void updateStateBadge(TextView badge, boolean enabled) {
        if (badge == null) return;
        badge.setText(enabled ? "ON" : "OFF");
        badge.setTextColor(getResources().getColor(
                enabled ? R.color.toggle_on_text : R.color.toggle_off_text));
        badge.setBackgroundResource(enabled
                ? R.drawable.bg_toggle_state_on : R.drawable.bg_toggle_state_off);
    }

    private void refreshDomainsSummary() {
        if (domainsSummary == null) return;
        List<CustomDomainManager.DomainEntry> entries = CustomDomainManager.getAll(this);
        int enabled = 0;
        for (CustomDomainManager.DomainEntry entry : entries) {
            if (entry.enabled) enabled++;
        }
        if (entries.isEmpty()) {
            domainsSummary.setText("Host additional named websites");
        } else {
            domainsSummary.setText(enabled + " active of " + entries.size() + " configured domains");
        }
        settingsJson = SettingsManager.loadSettings(this);
    }

    private void setupSystemBarsAndInsets() {
        Window window = getWindow();
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        int surface = getResources().getColor(R.color.background);
        window.setStatusBarColor(surface);
        window.setNavigationBarColor(surface);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }

        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(night ? 0 : mask, mask);
            }
            window.setDecorFitsSystemWindows(false);
            View root = findViewById(R.id.settingsScrollRoot);
            final int left = root.getPaddingLeft();
            final int top = root.getPaddingTop();
            final int right = root.getPaddingRight();
            final int bottom = root.getPaddingBottom();
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                view.setPadding(left + safe.left, top + safe.top,
                        right + safe.right, bottom + safe.bottom);
                return insets;
            });
            root.requestApplyInsets();
        } else {
            View decor = window.getDecorView();
            int flags = decor.getSystemUiVisibility();
            flags &= ~(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            if (Build.VERSION.SDK_INT >= 23) {
                if (night) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                if (night) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }
}
