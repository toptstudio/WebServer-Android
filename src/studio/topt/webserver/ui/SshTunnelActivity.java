package studio.topt.webserver.ui;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.server.ServerService;

import org.json.JSONObject;

public class SshTunnelActivity extends Activity {
    private TextView statusText;
    private TextView progressText;
    private TextView infoText;
    private Button toggleButton;
    private Button closeButton;
    private Button copyUrlButton;

    private boolean running = false;
    private boolean connecting = false;
    private String tunnelUrl = null;

    private final BroadcastReceiver readyReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String info = intent.getStringExtra(ServerService.EXTRA_SSH_TUNNEL_INFO);
            String url = intent.getStringExtra(ServerService.EXTRA_SSH_TUNNEL_URL);
            running = true;
            connecting = false;
            setProgress(null);
            tunnelUrl = url;
            renderState(info);
        }
    };

    private final BroadcastReceiver stoppedReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            running = false;
            connecting = false;
            tunnelUrl = null;
            setProgress(null);
            renderState(null);
            String reason = intent.getStringExtra(ServerService.EXTRA_SSH_TUNNEL_REASON);
            if (reason != null && !reason.isEmpty()) {
                Toast.makeText(SshTunnelActivity.this, reason, Toast.LENGTH_LONG).show();
            }
        }
    };

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String message = intent.getStringExtra(ServerService.EXTRA_SSH_TUNNEL_STATUS);
            setProgress(message);
            if (!running) connecting = message != null && !message.trim().isEmpty();
            renderState(null);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ssh_tunnel);
        setupSystemBarsAndInsets();

        statusText = findViewById(R.id.sshStatusText);
        progressText = findViewById(R.id.sshProgressText);
        infoText = findViewById(R.id.sshInfoText);
        toggleButton = findViewById(R.id.sshToggleButton);
        closeButton = findViewById(R.id.sshCloseButton);

        copyUrlButton = new Button(this);
        copyUrlButton.setText(R.string.ssh_tunnel_copy_url_button);
        copyUrlButton.setAllCaps(false);
        int density = (int) (getResources().getDisplayMetrics().density + 0.5f);
        copyUrlButton.setMinHeight(44 * density);
        copyUrlButton.setMinWidth(136 * density);
        copyUrlButton.setTextSize(13);
        copyUrlButton.setPadding(20 * density, 0, 20 * density, 0);
        copyUrlButton.setBackgroundResource(R.drawable.bg_button_soft);
        copyUrlButton.setElevation(0f);
        copyUrlButton.setStateListAnimator(null);
        copyUrlButton.setTextColor(getResources().getColor(R.color.accent_foreground));
        copyUrlButton.setOnClickListener(v -> copyCurrentUrl());
        if (infoText != null && infoText.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) infoText.getParent();
            LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, 44 * density);
            copyParams.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            copyParams.topMargin = 10 * density;
            parent.addView(copyUrlButton, parent.indexOfChild(infoText) + 1, copyParams);
        }

        if (closeButton != null) {
            closeButton.setAllCaps(false);
        }

        if (toggleButton != null) {
            toggleButton.setOnClickListener(v -> {
                if (running || connecting) stopTunnel(); else startTunnel();
            });
        }
        if (closeButton != null) closeButton.setOnClickListener(v -> finish());
    }

    private void setupSystemBarsAndInsets() {
        Window window = getWindow();
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        int surfaceColor = getResources().getColor(R.color.background);
        window.setStatusBarColor(surfaceColor);
        window.setNavigationBarColor(surfaceColor);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }

        boolean isNight = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(isNight ? 0 : mask, mask);
            }
            window.setDecorFitsSystemWindows(false);
            View root = findViewById(R.id.sshRoot);
            final int baseLeft = root.getPaddingLeft();
            final int baseTop = root.getPaddingTop();
            final int baseRight = root.getPaddingRight();
            final int baseBottom = root.getPaddingBottom();
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                view.setPadding(baseLeft + safe.left, baseTop + safe.top,
                        baseRight + safe.right, baseBottom + safe.bottom);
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
                if (isNight) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                if (isNight) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    /** Reloads running/info/url from persisted settings and re-renders. Called from onResume,
     *  which covers both a fresh launch (onResume always follows onCreate) and every return
     *  to this screen - the tunnel can reconnect, find its URL, or drop entirely via the
     *  background health check while this screen isn't open to receive the broadcasts for
     *  any of that, so trusting whatever was last held in memory would show stale state
     *  instead of what's actually true now. */
    private void syncStateFromSettings() {
        JSONObject settings = SettingsManager.loadSettings(this);
        running = settings.optBoolean("ssh_tunnel_running", false);
        connecting = !running && settings.optBoolean("ssh_tunnel_connecting", false);
        String savedInfo = settings.optString("ssh_tunnel_status", "");
        String savedUrl = settings.optString("ssh_tunnel_url", "");
        tunnelUrl = savedUrl.isEmpty() ? null : savedUrl;
        renderState(savedInfo.isEmpty() ? null : savedInfo);
    }

    @Override protected void onResume() {
        super.onResume();
        // Register first, then read persisted state. This closes the race where a
        // ready/failed broadcast could arrive between the initial read and registration.
        IntentFilter readyFilter = new IntentFilter(ServerService.ACTION_SSH_TUNNEL_READY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(readyReceiver, readyFilter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(readyReceiver, readyFilter);

        IntentFilter stopFilter = new IntentFilter(ServerService.ACTION_SSH_TUNNEL_STOPPED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(stoppedReceiver, stopFilter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(stoppedReceiver, stopFilter);

        IntentFilter statusFilter = new IntentFilter(ServerService.ACTION_SSH_TUNNEL_STATUS);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(statusReceiver, statusFilter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(statusReceiver, statusFilter);
        syncStateFromSettings();
    }

    @Override protected void onPause() {
        super.onPause();
        try { unregisterReceiver(readyReceiver); } catch (Exception ignored) {}
        try { unregisterReceiver(stoppedReceiver); } catch (Exception ignored) {}
        try { unregisterReceiver(statusReceiver); } catch (Exception ignored) {}
    }

    private void renderState(String info) {
        boolean active = running || connecting;
        if (statusText != null) {
            statusText.setText(connecting ? R.string.status_connecting
                    : (running ? R.string.status_running : R.string.status_stopped));
            statusText.setTextColor(getResources().getColor(connecting ? R.color.status_connecting
                    : (running ? R.color.status_running : R.color.status_stopped)));
            statusText.setBackgroundResource(connecting ? R.drawable.bg_tunnel_status_connecting
                    : (running ? R.drawable.bg_tunnel_status_running : R.drawable.bg_tunnel_status_stopped));
            int density = (int) (getResources().getDisplayMetrics().density + 0.5f);
            statusText.setPadding(11 * density, 6 * density, 11 * density, 6 * density);
        }
        if (infoText != null) {
            String base;
            if (connecting) {
                base = "Connecting to a public relay. Your public link will appear here when the provider assigns it.";
            } else if (!running) {
                base = getString(R.string.ssh_tunnel_waiting);
            } else if (tunnelUrl != null && !tunnelUrl.isEmpty()) {
                base = tunnelUrl + "\n" + getString(R.string.ssh_tunnel_browser_warning_note);
            } else if (info != null && !info.isEmpty()) {
                base = info + " - waiting for the public link...";
            } else {
                base = "The tunnel is connected, but no public URL is available yet.";
            }
            infoText.setText(base);
            infoText.setTextColor(getResources().getColor(
                    tunnelUrl != null && !tunnelUrl.isEmpty()
                            ? R.color.text_primary : R.color.text_secondary));
        }
        if (toggleButton != null) {
            toggleButton.setText(active ? R.string.ssh_tunnel_stop_button : R.string.ssh_tunnel_start_button);
            toggleButton.setBackgroundResource(active
                    ? R.drawable.bg_action_danger : R.drawable.bg_action_primary);
        }
        if (copyUrlButton != null) {
            copyUrlButton.setVisibility(tunnelUrl != null && !tunnelUrl.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void setProgress(String message) {
        if (progressText == null) return;
        if (message == null || message.trim().isEmpty()) {
            progressText.setText("");
            progressText.setVisibility(android.view.View.GONE);
        } else {
            progressText.setText(message);
            progressText.setVisibility(android.view.View.VISIBLE);
        }
    }

    private void startTunnel() {
        Intent intent = new Intent(this, ServerService.class);
        intent.setAction(ServerService.ACTION_START_SSH_TUNNEL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        running = false;
        connecting = true;
        tunnelUrl = null;
        setProgress(getString(R.string.tunnel_starting_status));
        renderState(null);
    }

    private void stopTunnel() {
        Intent intent = new Intent(this, ServerService.class);
        intent.setAction(ServerService.ACTION_STOP_SSH_TUNNEL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        running = false;
        connecting = false;
        tunnelUrl = null;
        setProgress(null);
        renderState(null);
    }

    private void copyCurrentUrl() {
        if (tunnelUrl == null || tunnelUrl.isEmpty()) {
            Toast.makeText(this, R.string.ssh_tunnel_no_url_yet, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Tunnel URL", tunnelUrl));
            Toast.makeText(this, R.string.ssh_tunnel_url_copied, Toast.LENGTH_SHORT).show();
        }
    }
}
