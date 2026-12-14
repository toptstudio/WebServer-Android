package studio.topt.webserver.ui;

import studio.topt.webserver.R;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * Wi-Fi/router troubleshooting checklist shown from the "Server Unreachable" help
 * action. Was previously one big hand-built TextView with manual "\n\n\n\n" spacing
 * hacks holding the whole thing together; now inflates dialog_help.xml, with each
 * checklist line as its own row_help_item.xml instance so the visual structure
 * lives in layout, not in string concatenation.
 */
public class HelpDialogHelper {

    public static void show(Activity activity) {
        LayoutInflater inflater = LayoutInflater.from(activity);
        View view = inflater.inflate(R.layout.dialog_help, null, false);

        int good = activity.getResources().getColor(R.color.status_running);
        int attention = activity.getResources().getColor(R.color.status_stopped);
        int neutral = activity.getResources().getColor(R.color.text_secondary);

        bindItem(view, R.id.helpItemApIsolation, "\u2715", attention,
                "AP / Client / Station Isolation", "DISABLED", attention,
                "Allows wireless devices to talk to each other");
        bindItem(view, R.id.helpItemIgmp, "\u2713", good,
                "IGMP Snooping (if enabled, allow multicast forwarding)", "ALLOWED", good,
                "Prevents the router from dropping local discovery traffic");
        bindItem(view, R.id.helpItemMulticast, "\u2713", good,
                "Multicast Forwarding / Broadcast Traffic", "ENABLED", good,
                "Needed for this device's server to be discoverable at all");

        bindItem(view, R.id.helpItemLanFirewall, "\u2715", attention,
                "LAN-to-LAN Firewall", "DISABLED", attention,
                "Some routers block traffic between LAN clients by default");
        bindItem(view, R.id.helpItemMacFilter, "\u2715", attention,
                "MAC Filtering / Access Control", "DISABLED", attention,
                "If it must stay on, add both devices to the allow list");
        bindItem(view, R.id.helpItemUpnp, "\u2713", good,
                "UPnP", "ENABLED", good,
                "Helps devices discover each other automatically");

        bindItem(view, R.id.helpItemSubnet, "\u2022", neutral,
                "Subnet Mask", "e.g. 255.255.255.0", neutral,
                "Must be identical on all devices");
        bindItem(view, R.id.helpItemIpPool, "\u2022", neutral,
                "IP Pool", "e.g. all 192.168.1.x", neutral,
                "All devices must get addresses from the same DHCP range - no mixing ranges");

        bindItem(view, R.id.helpItemLocationPerm, "\u2713", good,
                "Location Permission", "GRANTED", good,
                "Required for Wi-Fi scanning on Android 8+");
        bindItem(view, R.id.helpItemBatteryOpt, "\u2713", good,
                "Battery Optimisation", "EXCLUDED", good,
                "Prevents Android from pausing the server in the background");
        bindItem(view, R.id.helpItemWifiBand, "\u2022", neutral,
                "Both Devices on the Same Wi-Fi Band", "2.4 GHz vs 5 GHz", neutral,
                "Some routers isolate the two bands from each other");

        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setView(view);
        builder.setPositiveButton("OK", (DialogInterface.OnClickListener) null);

        AlertDialog dialog = builder.create();
        dialog.show();
        try {
            int primaryColor = activity.getResources().getColor(R.color.text_primary);
            ((TextView) dialog.getButton(AlertDialog.BUTTON_POSITIVE)).setTextColor(primaryColor);
        } catch (Exception ignored) {}
    }

    private static void bindItem(View root, int includeId, String mark, int markColor,
                                  String label, String status, int statusColor, String description) {
        View row = root.findViewById(includeId);
        if (row == null) return;
        TextView markView = row.findViewById(R.id.rowHelpMark);
        TextView labelView = row.findViewById(R.id.rowHelpLabel);
        TextView statusView = row.findViewById(R.id.rowHelpStatus);
        TextView descView = row.findViewById(R.id.rowHelpDesc);
        if (markView != null) { markView.setText(mark); markView.setTextColor(markColor); }
        if (labelView != null) labelView.setText(label);
        if (statusView != null) { statusView.setText(status); statusView.setTextColor(statusColor); }
        if (descView != null) {
            if (description == null || description.isEmpty()) {
                descView.setVisibility(View.GONE);
            } else {
                descView.setText(description);
                descView.setVisibility(View.VISIBLE);
            }
        }
    }
}
