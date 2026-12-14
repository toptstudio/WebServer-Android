package studio.topt.webserver.ui;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.server.CustomDomainManager;
import studio.topt.webserver.server.ServerService;
import studio.topt.webserver.util.RootChecker;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;

import java.util.List;
import java.util.regex.Pattern;

/**
 * "Manage Domains" dialog: the Local DNS toggle (plus its upstream-resolver
 * setting) and the list of configured custom domains (add / enable-disable /
 * remove). Inflates dialog_custom_domains.xml / row_custom_domain.xml /
 * dialog_add_domain.xml rather than building views by hand - was previously all
 * programmatic, which is what made it inconsistent with the rest of the app's
 * theming and hard to maintain.
 *
 * settingsJson is the SAME JSONObject instance MainActivity holds, passed in and
 * mutated in place - not a fresh read - so a change made here can't be silently
 * overwritten the next time MainActivity saves its own copy for an unrelated
 * toggle.
 */
public class CustomDomainsDialogHelper {
    private static final Pattern IPV4_LITERAL = Pattern.compile(
            "^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}$");

    public static void show(Activity activity, JSONObject settingsJson, Runnable onChanged) {
        int primaryColor = activity.getResources().getColor(R.color.text_primary);
        int secondaryColor = activity.getResources().getColor(R.color.text_secondary);

        View root = LayoutInflater.from(activity).inflate(R.layout.dialog_custom_domains, null, false);
        TextView dnsSubtitle = root.findViewById(R.id.dnsEnabledSubtitle);
        Switch dnsSwitch = root.findViewById(R.id.dnsEnabledSwitch);
        EditText dnsUpstreamInput = root.findViewById(R.id.dnsUpstreamInput);
        LinearLayout listContainer = root.findViewById(R.id.domainListContainer);
        Button addButton = root.findViewById(R.id.addDomainButton);

        setupDnsRow(activity, settingsJson, dnsSwitch, dnsSubtitle, onChanged);
        if (dnsUpstreamInput != null) {
            dnsUpstreamInput.setText(settingsJson.optString("dns_upstream", "8.8.8.8"));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setView(root);
        builder.setPositiveButton("Done", (DialogInterface.OnClickListener) null);
        AlertDialog dialog = builder.create();

        // No explicit Save button for this field (the dialog only has Close), so the
        // natural place to commit it is on dismiss - matches how the DNS switch above
        // commits immediately on toggle, just deferred until the field stops being edited.
        dialog.setOnDismissListener(d -> saveDnsUpstream(activity, settingsJson, dnsUpstreamInput));

        // Array-boxed so the refresh lambda can call itself indirectly from a
        // per-row callback defined inside its own body.
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            listContainer.removeAllViews();
            List<CustomDomainManager.DomainEntry> entries = CustomDomainManager.getAll(activity);
            if (entries.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText("No custom domains yet. Add one to host it alongside your main folder.");
                empty.setTextColor(secondaryColor);
                empty.setTextSize(12);
                empty.setBackgroundResource(R.drawable.bg_field_container);
                int pad = dp(activity, 14);
                empty.setPadding(pad, pad, pad, pad);
                listContainer.addView(empty, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            } else {
                for (CustomDomainManager.DomainEntry entry : entries) {
                    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rowParams.bottomMargin = dp(activity, 7);
                    listContainer.addView(buildDomainRow(activity, entry, primaryColor, secondaryColor, () -> {
                        refresh[0].run();
                        if (onChanged != null) onChanged.run();
                    }), rowParams);
                }
            }
        };
        refresh[0].run();

        if (addButton instanceof IconTextButton) {
            ((IconTextButton) addButton).setIconResource(R.drawable.ic_add, 17, 7);
        }
        if (addButton != null) {
            addButton.setOnClickListener(v -> showAddDomainDialog(activity, () -> {
                refresh[0].run();
                if (onChanged != null) onChanged.run();
            }));
        }

        dialog.show();
        applyDialogColors(activity, dialog, primaryColor);
    }

    private static void saveDnsUpstream(Activity activity, JSONObject settingsJson, EditText input) {
        if (input == null) return;
        String value = input.getText().toString().trim();
        if (value.isEmpty()) {
            value = "8.8.8.8";
        } else if (!IPV4_LITERAL.matcher(value).matches()) {
            Toast.makeText(activity, "Upstream DNS wasn't a valid IP address - keeping the previous value", Toast.LENGTH_LONG).show();
            return;
        }
        try { settingsJson.put("dns_upstream", value); } catch (Exception ignored) {}
        GlobalVars.dnsUpstream = value;
        SettingsManager.saveSettings(activity, settingsJson);
    }

    private static void setupDnsRow(Activity activity, JSONObject settingsJson, Switch dnsSwitch,
                                     TextView subtitle, Runnable onChanged) {
        if (dnsSwitch == null || subtitle == null) return;
        dnsSwitch.setChecked(settingsJson.optBoolean("local_dns_enabled", false));

        boolean rooted = RootChecker.isDeviceRooted();
        boolean running = ServerService.isRunning();
        if (!rooted) {
            dnsSwitch.setEnabled(false);
            subtitle.setText("Requires root access on this device");
        } else if (running) {
            dnsSwitch.setEnabled(false);
            subtitle.setText(dnsSwitch.isChecked()
                    ? (GlobalVars.localDnsActive ? "Running \u2014 stop the server to change this"
                                                  : "Enabled, but the port redirect failed \u2014 check root access")
                    : "Stop the server to change this");
        } else {
            subtitle.setText("Lets guests type your domain names instead of an IP (needs root)");
        }

        // setChecked() above runs before this listener is attached, so it can't
        // fire from our own initial state - only real taps reach here.
        dnsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            try { settingsJson.put("local_dns_enabled", isChecked); } catch (Exception ignored) {}
            GlobalVars.localDnsEnabled = isChecked;
            SettingsManager.saveSettings(activity, settingsJson);
            if (onChanged != null) onChanged.run();
        });
    }

    private static View buildDomainRow(Activity activity, CustomDomainManager.DomainEntry entry,
                                        int primaryColor, int secondaryColor, Runnable onRowChanged) {
        View row = LayoutInflater.from(activity).inflate(R.layout.row_custom_domain, null, false);
        TextView nameView = row.findViewById(R.id.domainRowName);
        TextView pathView = row.findViewById(R.id.domainRowPath);
        Switch enabledSwitch = row.findViewById(R.id.domainRowEnabledSwitch);
        ImageButton deleteButton = row.findViewById(R.id.domainRowDeleteButton);

        if (nameView != null) nameView.setText(entry.domain);
        if (pathView != null) pathView.setText(entry.path);
        if (enabledSwitch != null) {
            enabledSwitch.setChecked(entry.enabled);
            enabledSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                CustomDomainManager.setEnabled(activity, entry.domain, isChecked);
                if (onRowChanged != null) onRowChanged.run();
            });
        }
        if (deleteButton != null) {
            deleteButton.setOnClickListener(v -> {
                AlertDialog confirm = new AlertDialog.Builder(activity)
                        .setTitle("Remove domain?")
                        .setMessage(entry.domain + " will stop being served.")
                        .setPositiveButton("Remove", (d, w) -> {
                            CustomDomainManager.remove(activity, entry.domain);
                            if (onRowChanged != null) onRowChanged.run();
                        })
                        .setNegativeButton("Cancel", (DialogInterface.OnClickListener) null)
                        .create();
                confirm.show();
                applyDialogColors(activity, confirm, primaryColor);
                Button remove = confirm.getButton(AlertDialog.BUTTON_POSITIVE);
                if (remove != null) remove.setTextColor(activity.getResources().getColor(R.color.danger));
            });
        }
        return row;
    }

    private static void showAddDomainDialog(Activity activity, Runnable onAdded) {
        int primaryColor = activity.getResources().getColor(R.color.text_primary);
        View layout = LayoutInflater.from(activity).inflate(R.layout.dialog_add_domain, null, false);
        EditText domainInput = layout.findViewById(R.id.addDomainNameInput);
        TextView pathView = layout.findViewById(R.id.addDomainPathView);
        Button chooseButton = layout.findViewById(R.id.addDomainChooseButton);
        if (domainInput != null) domainInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);

        final String[] chosenPath = new String[1];
        if (chooseButton instanceof IconTextButton) {
            ((IconTextButton) chooseButton).setIconResource(R.drawable.ic_folder_open, 16, 2);
        }
        if (chooseButton != null) {
            chooseButton.setOnClickListener(v -> new LegacyFolderPicker(activity, path -> {
                chosenPath[0] = path;
                if (pathView != null) {
                    pathView.setText(path);
                    pathView.setTextColor(primaryColor);
                }
            }).show());
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setView(layout);
        builder.setPositiveButton("Save", (DialogInterface.OnClickListener) null);
        builder.setNegativeButton("Cancel", (DialogInterface.OnClickListener) null);
        AlertDialog dialog = builder.create();
        dialog.show();
        applyDialogColors(activity, dialog, primaryColor);

        // Overridden after show() so an invalid submission keeps the dialog open
        // (the default positive-button behavior is to always dismiss).
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String domain = domainInput != null ? domainInput.getText().toString().trim() : "";
            if (!CustomDomainManager.isValidDomainName(domain)) {
                Toast.makeText(activity, "Enter a valid domain name, e.g. mywebsite.local", Toast.LENGTH_SHORT).show();
                return;
            }
            if (chosenPath[0] == null || chosenPath[0].isEmpty()) {
                Toast.makeText(activity, "Choose a folder to serve", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!CustomDomainManager.add(activity, domain, chosenPath[0])) {
                Toast.makeText(activity, "Could not save that domain", Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            if (onAdded != null) onAdded.run();
        });
    }

    private static void applyDialogColors(Activity activity, AlertDialog dialog, int primaryColor) {
        try {
            TextView titleView = dialog.findViewById(android.R.id.title);
            if (titleView != null) titleView.setTextColor(primaryColor);
            TextView messageView = dialog.findViewById(android.R.id.message);
            if (messageView != null) messageView.setTextColor(activity.getResources().getColor(R.color.text_secondary));
        } catch (Exception ignored) {}
        try {
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos != null) pos.setTextColor(activity.getResources().getColor(R.color.accent_foreground));
            Button neg = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (neg != null) neg.setTextColor(primaryColor);
        } catch (Exception ignored) {}
        try {
            android.view.Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawableResource(R.drawable.bg_dialog_surface);
                int width = Math.min(activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 32),
                        dp(activity, 520));
                window.setLayout(Math.max(dp(activity, 280), width), android.view.WindowManager.LayoutParams.WRAP_CONTENT);
                window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        } catch (Exception ignored) {}
    }

    private static int dp(Activity activity, float value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
