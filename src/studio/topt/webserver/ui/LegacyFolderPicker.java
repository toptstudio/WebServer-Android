package studio.topt.webserver.ui;

import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.storage.StaticTreeProvider;
import studio.topt.webserver.util.RootChecker;

import android.app.Activity;
import android.app.Dialog;
import android.os.Environment;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.BaseAdapter;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;

public class LegacyFolderPicker {
    public interface OnFolderSelectedListener {
        void onFolderSelected(String absolutePath);
    }

    private final Activity activity;
    private final OnFolderSelectedListener folderListener;
    private static final String LAST_PATH_KEY = "legacy_picker_last_path";
    private Dialog dialog;
    private String currentPath = "/";

    public LegacyFolderPicker(Activity activity, OnFolderSelectedListener folderListener) {
        this.activity = activity;
        this.folderListener = folderListener;
    }

    public void show() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        currentPath = loadInitialPath();
        // Seed the JSON key on the first open as well, so even opening and dismissing
        // the picker preserves the actual directory displayed on screen.
        persistCurrentPath();
        showDialog();
    }

    /** Reopens the last directory visited in this picker, independently of the
     * currently selected storage root. The path is kept in the existing JSON file. */
    private String loadInitialPath() {
        JSONObject settings = SettingsManager.loadSettings(activity);
        String lastVisited = normalizeDirectory(settings.optString(LAST_PATH_KEY, ""));
        if (isUsableRememberedPath(lastVisited)) return lastVisited;

        String selected = normalizeDirectory(settings.optString("storage_path", ""));
        if (isUsableRememberedPath(selected)) return selected;

        // A fresh install has no user-selected root or previous browsing location.
        // Start at filesystem root; the user can then navigate to /storage/emulated/0/.
        return "/";
    }

    private String normalizeDirectory(String path) {
        if (path == null || path.trim().isEmpty()) return "";
        String clean = path.trim();
        try { clean = new File(clean).getCanonicalPath(); }
        catch (Exception ignored) { clean = new File(clean).getAbsolutePath(); }
        if (!clean.startsWith("/")) clean = "/" + clean;
        if (!clean.endsWith("/")) clean += "/";
        return clean;
    }

    /**
     * Do not use File.isDirectory() to reject a remembered path. On Android, scoped-storage
     * visibility can make that call return false for a folder the legacy picker successfully
     * browsed previously. The picker can still display the path and let the user navigate up;
     * its normal listing logic (including StaticTreeProvider/root fallback) decides what is
     * visible. Settings are app-owned, so require a normalized absolute path only.
     */
    private boolean isUsableRememberedPath(String path) {
        return path != null && !path.isEmpty() && path.startsWith("/") && path.length() <= 4096;
    }

    private void persistCurrentPath() {
        SettingsManager.updateSetting(activity, LAST_PATH_KEY, normalizeDirectory(currentPath));
    }

    public void dismiss() {
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    private void showDialog() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = new Dialog(activity);
        try { dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); } catch (Exception ignored) {}
        dialog.setContentView(R.layout.selector);

        TextView tvPath = (TextView) dialog.findViewById(R.id.pathTitle);
        ListView lv = (ListView) dialog.findViewById(R.id.folderListView);
        Button btnOK = (Button) dialog.findViewById(R.id.dialogButtonOK);
        Button btnStor = (Button) dialog.findViewById(R.id.dialogButtonStorage);
        // bg_button_primary stays a saturated indigo gradient in both themes (it
        // reuses header_background, not the M3 "primary" role, so it never flips
        // to a light fill) - header_text is white in both palettes to match.
        // bg_button_outline shows the dialog's card_background through it, which
        // DOES flip dark, so its text needs the theme-aware accent_foreground
        // rather than a fixed color - hardcoding black here left it unreadable
        // against the dark-mode card.
        btnOK.setTextColor(activity.getResources().getColor(R.color.header_text));
        btnStor.setTextColor(activity.getResources().getColor(R.color.accent_foreground));
        if (btnOK instanceof IconTextButton) {
            ((IconTextButton) btnOK).setIconResource(R.drawable.ic_check, 16, 7);
        }
        if (btnStor instanceof IconTextButton) {
            ((IconTextButton) btnStor).setIconResource(R.drawable.ic_storage, 16, 2);
        }

        updateFileList(tvPath, lv);
        lv.setOnItemClickListener((parent, view, pos, id) -> {
            String name = ((TextView) view.findViewById(R.id.gridItemLabel)).getText().toString();
            if (!name.equals("..")) {
                // The list may come from StaticTreeProvider for protected Android
                // directories, so do not require File.isDirectory() here: the picker
                // intentionally supports navigation where ordinary listFiles() is denied.
                File child = new File(currentPath, name);
                currentPath = normalizeDirectory(child.getAbsolutePath());
            } else {
                File pf = new File(currentPath).getAbsoluteFile().getParentFile();
                if (pf != null) currentPath = normalizeDirectory(pf.getAbsolutePath());
            }
            persistCurrentPath();
            updateFileList(tvPath, lv);
        });
        btnOK.setOnClickListener(v -> {
            String path = currentPath;
            if (path.endsWith("/") && path.length() > 1) path = path.substring(0, path.length() - 1);
            persistCurrentPath();
            folderListener.onFolderSelected(path);
            dialog.dismiss();
        });
        btnStor.setOnClickListener(v -> {
            currentPath = normalizeDirectory(Environment.getExternalStorageDirectory().getAbsolutePath());
            persistCurrentPath();
            updateFileList(tvPath, lv);
        });
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(R.drawable.bg_dialog_surface);
            android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
            int width = Math.min(metrics.widthPixels - dp(28), dp(520));
            int height = Math.min((int) (metrics.heightPixels * 0.82f), dp(680));
            window.setLayout(Math.max(dp(280), width), height);
        }
        dialog.setCanceledOnTouchOutside(true);
    }

    private int dp(float value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private void updateFileList(TextView title, ListView listView) {
        title.setText(currentPath);
        List<String> dirs = new ArrayList<>();
        String lookupPath = currentPath;
        if (lookupPath.endsWith("/") && lookupPath.length() > 1) {
            lookupPath = lookupPath.substring(0, lookupPath.length() - 1);
        }

        if (lookupPath.equals("") || lookupPath.equals("/") || lookupPath.equals("/storage")) {
            try {
                File storageDir = new File("/storage");
                File[] volumes = storageDir.listFiles();
                if (volumes != null) {
                    for (File f : volumes) {
                        if (f.isDirectory() && f.getName().matches("[A-F0-9]{4}-[A-F0-9]{4}")) {
                            dirs.add(f.getName());
                        }
                    }
                }
            } catch (SecurityException ignored) {
                // The static tree below still offers safe navigation from "/".
            }
        }

        List<String> staticList = null;
        try { staticList = StaticTreeProvider.getChildren(lookupPath); }
        catch (RuntimeException ignored) { /* Fall back to File listing below. */ }
        if (staticList != null) {
            for (String s : staticList) {
                if (!dirs.contains(s)) dirs.add(s);
            }
        } else {
            try {
                File dir = new File(currentPath);
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isDirectory() && !f.getName().startsWith(".")) dirs.add(f.getName());
                    }
                }
            } catch (SecurityException ignored) {
                // Keep the folder dialog usable even when this path is not visible.
            }
            if (dirs.isEmpty() && RootChecker.isDeviceRooted()) {
                final WeakReference<Activity> activityRef = new WeakReference<>(activity);
                final WeakReference<ListView> listViewRef = new WeakReference<>(listView);
                final WeakReference<TextView> titleRef = new WeakReference<>(title);
                new Thread(() -> {
                    try {
                        Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "ls -1p " + escapeShellArg(currentPath)});
                        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                        List<String> rootDirs = new ArrayList<>();
                        String line;
                        while ((line = r.readLine()) != null) {
                            if (line.endsWith("/")) {
                                String nm = line.substring(0, line.length() - 1);
                                if (!nm.startsWith(".")) rootDirs.add(nm);
                            }
                        }
                        p.waitFor();
                        Activity act = activityRef.get();
                        if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                            act.runOnUiThread(() -> {
                                dirs.addAll(rootDirs);
                                if (!currentPath.equals("/")) dirs.add("..");
                                Collections.sort(dirs, String.CASE_INSENSITIVE_ORDER);
                                ListView lv = listViewRef.get();
                                if (lv != null) {
                                    lv.setAdapter(new PickerAdapter(act, dirs));
                                }
                            });
                        }
                    } catch (Exception ignored) {}
                }).start();
                return;
            }
        }

        if (!currentPath.equals("/")) dirs.add("..");
        Collections.sort(dirs, String.CASE_INSENSITIVE_ORDER);
        listView.setAdapter(new PickerAdapter(activity, dirs));
    }

    private String escapeShellArg(String arg) {
        return "'" + arg.replace("'", "'\\''") + "'";
    }

    private static class PickerAdapter extends BaseAdapter {
        private final Activity activity;
        private final List<String> items;

        PickerAdapter(Activity activity, List<String> items) {
            this.activity = activity;
            this.items = new ArrayList<>(items);
        }

        @Override public int getCount() { return items.size(); }
        @Override public String getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(activity).inflate(R.layout.row, parent, false);
            }
            ImageView imageView = (ImageView) convertView.findViewById(R.id.gridItemImage);
            TextView textView = (TextView) convertView.findViewById(R.id.gridItemLabel);
            imageView.setImageResource(R.drawable.folder_icon);
            textView.setText(items.get(pos));
            return convertView;
        }
    }
}