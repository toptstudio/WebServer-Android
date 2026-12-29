package studio.topt.webserver.cloudflare;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import studio.topt.webserver.R;
import studio.topt.webserver.SettingsManager;
import studio.topt.webserver.server.AuthManager;

public final class CloudflareSetupActivity extends Activity {
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final ExecutorService executor = Executors.newSingleThreadExecutor();
  private EditText tokenInput;
  private EditText hostnameInput;
  private EditText workerInput;
  private Spinner accountSpinner;
  private Spinner zoneSpinner;
  private CheckBox workersDevCheck;
  private TextView statusText;
  private TextView activityMessageText;
  private TextView logsText;
  private TextView headerStatusText;
  private TextView workerStateText;
  private TextView connectorStateText;
  private TextView websiteStateText;
  private TextView hostHtmlStateText;
  private TextView hostPhpStateText;
  private TextView httpsStateText;
  private TextView phpRuntimeStateText;
  private TextView publicUrlText;
  private LinearLayout logsContainer;
  private Button logsToggleButton;
  private boolean logsExpanded;
  private Button loadButton;
  private Button deployButton;
  private Button hostingActionButton;
  private Button reconnectButton;
  private Button disconnectButton;
  private boolean activityDestroyed;
  private String activeAccountId = "";
  private String activeZoneId = "";
  private final List<CloudflareApiClient.Account> accounts = new ArrayList<>();
  private final List<CloudflareApiClient.Zone> zones = new ArrayList<>();
  private boolean bindingSpinners;
  private final Runnable statusRefresh =
      new Runnable() {
        @Override
        public void run() {
          refreshStatusPanel();
          mainHandler.postDelayed(this, 3000);
        }
      };

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    CloudflareLogger.log(this, "Activity", "Cloudflare configuration screen opening");
    try {
      buildUi();
      loadSavedDisplayState();
      CloudflareLogger.log(this, "Activity", "Cloudflare configuration screen initialized");
    } catch (Throwable error) {
      CloudflareLogger.log(
          this, "Activity", "Cloudflare configuration screen failed during startup", error);
      studio.topt.webserver.util.AppLogger.log("CloudflareSetup", "Startup failure", error);
      if (error instanceof RuntimeException) throw (RuntimeException) error;
      if (error instanceof Error) throw (Error) error;
      throw new RuntimeException(error);
    }
  }

  private void buildUi() {
    setTitle("Configure");
    if (Build.VERSION.SDK_INT >= 21) {
      getWindow().setStatusBarColor(getResources().getColor(R.color.background));
      getWindow().setNavigationBarColor(getResources().getColor(R.color.background));
    }
    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(false);
    scroll.setClipToPadding(false);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setBackgroundColor(getResources().getColor(R.color.background));
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16), dp(8), dp(16), dp(28));
    scroll.addView(
        root,
        new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
    setContentView(scroll);
    setupEdgeToEdge(scroll);
    LinearLayout appBar = new LinearLayout(this);
    appBar.setOrientation(LinearLayout.HORIZONTAL);
    appBar.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams appBarParams = matchWrap();
    appBarParams.bottomMargin = dp(8);
    root.addView(appBar, appBarParams);
    FrameLayout backTarget = new FrameLayout(this);
    backTarget.setContentDescription("Back");
    backTarget.setFocusable(true);
    backTarget.setClickable(true);
    LinearLayout.LayoutParams backTargetParams = new LinearLayout.LayoutParams(dp(48), dp(48));
    backTargetParams.rightMargin = dp(11);
    appBar.addView(backTarget, backTargetParams);
    ImageButton back = new ImageButton(this);
    back.setBackgroundResource(R.drawable.bg_button_tonal);
    back.setImageResource(R.drawable.ic_arrow_back);
    back.setColorFilter(getResources().getColor(R.color.text_primary));
    back.setScaleType(android.widget.ImageView.ScaleType.CENTER);
    back.setPadding(dp(10), dp(10), dp(10), dp(10));
    back.setClickable(false);
    back.setFocusable(false);
    back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    FrameLayout.LayoutParams backVisualParams =
        new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER);
    backTarget.addView(back, backVisualParams);
    backTarget.setOnClickListener(v -> finish());
    LinearLayout titleBlock = new LinearLayout(this);
    titleBlock.setOrientation(LinearLayout.VERTICAL);
    appBar.addView(
        titleBlock, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
    TextView appTitle = text("Cloudflare", 18, true);
    appTitle.setSingleLine(true);
    appTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
    titleBlock.addView(appTitle, matchWrap());
    headerStatusText = text("SETUP REQUIRED", 9, true);
    headerStatusText.setGravity(Gravity.CENTER);
    headerStatusText.setSingleLine(true);
    headerStatusText.setMaxWidth(dp(112));
    headerStatusText.setEllipsize(android.text.TextUtils.TruncateAt.END);
    headerStatusText.setTextColor(getResources().getColor(R.color.text_secondary));
    headerStatusText.setPadding(dp(9), dp(8), dp(9), dp(8));
    headerStatusText.setBackground(
        roundRect(
            getResources().getColor(R.color.surface_container_high),
            getResources().getColor(R.color.card_border),
            100));
    appBar.addView(headerStatusText, wrapWrap());
    LinearLayout hero = new LinearLayout(this);
    hero.setOrientation(LinearLayout.VERTICAL);
    hero.setPadding(dp(16), dp(14), dp(16), dp(14));
    GradientDrawable heroBackground =
        new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[] {
              getResources().getColor(R.color.header_background),
              getResources().getColor(R.color.header_background_dark)
            });
    heroBackground.setCornerRadius(dp(18));
    hero.setBackground(heroBackground);
    addWithBottomMargin(root, hero, 12);
    TextView heroTitle = text("Put your site online", 18, true);
    heroTitle.setTextColor(0xFFFFFFFF);
    heroTitle.setLineSpacing(dp(1), 1.0f);
    LinearLayout.LayoutParams heroTitleParams = matchWrap();
    heroTitleParams.topMargin = 0;
    hero.addView(heroTitle, heroTitleParams);
    TextView heroBody = text("This phone serves your site through Cloudflare.", 12, false);
    heroBody.setTextColor(0xFFE7EEFF);
    heroBody.setLineSpacing(dp(2), 1.0f);
    LinearLayout.LayoutParams heroBodyParams = matchWrap();
    heroBodyParams.topMargin = dp(5);
    hero.addView(heroBody, heroBodyParams);
    LinearLayout sectionColumn = new LinearLayout(this);
    sectionColumn.setOrientation(LinearLayout.VERTICAL);
    root.addView(sectionColumn, matchWrap());
    LinearLayout accountCard = newSectionCard(sectionColumn, "Account");
    addLabel(accountCard, "API TOKEN");
    LinearLayout tokenRow = new LinearLayout(this);
    tokenRow.setOrientation(LinearLayout.HORIZONTAL);
    tokenRow.setGravity(Gravity.CENTER_VERTICAL);
    accountCard.addView(tokenRow, matchWrap());
    tokenInput =
        editField(
            "Paste API token", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    tokenInput.setContentDescription("Cloudflare API token");
    tokenInput.setSingleLine(true);
    tokenInput.setSelectAllOnFocus(false);
    if (Build.VERSION.SDK_INT >= 26) tokenInput.setAutofillHints(View.AUTOFILL_HINT_PASSWORD);
    tokenRow.addView(tokenInput, new LinearLayout.LayoutParams(0, dp(52), 1));
    Button tokenToggle = button("Show", 1);
    LinearLayout.LayoutParams tokenToggleParams = new LinearLayout.LayoutParams(dp(72), dp(52));
    tokenToggleParams.leftMargin = dp(8);
    tokenRow.addView(tokenToggle, tokenToggleParams);
    tokenToggle.setOnClickListener(
        v -> {
          boolean reveal = "Show".contentEquals(tokenToggle.getText());
          tokenInput.setInputType(
              InputType.TYPE_CLASS_TEXT
                  | (reveal
                      ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                      : InputType.TYPE_TEXT_VARIATION_PASSWORD));
          tokenInput.setSelection(tokenInput.getText().length());
          tokenToggle.setText(reveal ? "Hide" : "Show");
          tokenToggle.setContentDescription(reveal ? "Hide API token" : "Show API token");
        });
    Button createTokenButton = button("Create API token", 1);
    createTokenButton.setContentDescription(
        "Open Cloudflare API token creation page in your browser");
    addWithTopMargin(accountCard, createTokenButton, 8);
    createTokenButton.setOnClickListener(v -> openCloudflareApiTokenPage());
    TextView tokenLinkHint =
        text(
            "Return here and tap Verify token. A valid token is saved securely on this device until"
                + " you replace it or disconnect.",
            11,
            false);
    tokenLinkHint.setTextColor(getResources().getColor(R.color.text_secondary));
    tokenLinkHint.setPadding(dp(2), dp(4), dp(2), 0);
    addWithTopMargin(accountCard, tokenLinkHint, 2);
    TextView permissionNote =
        text(
            "Token permissions: Account Settings Read, User Memberships Read, Zone Read, Workers"
                + " Scripts Read + Write, and Workers Routes Write for custom domains. Never use a"
                + " Global API Key.",
            11,
            false);
    permissionNote.setTextColor(getResources().getColor(R.color.text_secondary));
    permissionNote.setLineSpacing(dp(2), 1.0f);
    permissionNote.setPadding(dp(12), dp(10), dp(12), dp(10));
    permissionNote.setBackground(
        roundRect(
            getResources().getColor(R.color.accent_light),
            getResources().getColor(R.color.outline_variant),
            12));
    addWithTopMargin(accountCard, permissionNote, 9);
    addLabel(accountCard, "ACCOUNT");
    accountSpinner = newSpinner("Verify token first");
    accountSpinner.setContentDescription("Cloudflare account");
    accountCard.addView(
        accountSpinner,
        new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
    loadButton = button("Verify token", 0);
    addWithTopMargin(accountCard, loadButton, 14);
    loadButton.setOnClickListener(v -> loadAccountsAndZones());
    LinearLayout domainCard = newSectionCard(sectionColumn, "Domain");
    addLabel(domainCard, "CUSTOM DOMAIN");
    hostnameInput =
        editField("example.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
    hostnameInput.setContentDescription("Custom website hostname");
    domainCard.addView(
        hostnameInput,
        new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
    addLabel(domainCard, "CLOUDFLARE ZONE");
    zoneSpinner = newSpinner("Choose account first");
    zoneSpinner.setContentDescription("Cloudflare domain zone");
    domainCard.addView(
        zoneSpinner, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
    addLabel(domainCard, "WORKER");
    workerInput =
        editField(
            "webserver-android-relay",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
    workerInput.setText("webserver-android-relay");
    workerInput.setContentDescription("Cloudflare Worker name");
    domainCard.addView(
        workerInput, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
    LinearLayout testingOption = new LinearLayout(this);
    testingOption.setOrientation(LinearLayout.VERTICAL);
    testingOption.setPadding(dp(12), dp(8), dp(12), dp(8));
    testingOption.setBackground(
        roundRect(
            getResources().getColor(R.color.field_background),
            getResources().getColor(R.color.card_border),
            12));
    LinearLayout.LayoutParams testingOptionParams = matchWrap();
    testingOptionParams.topMargin = dp(12);
    domainCard.addView(testingOption, testingOptionParams);
    workersDevCheck = new CheckBox(this);
    workersDevCheck.setText("Also enable workers.dev test URL");
    workersDevCheck.setTextSize(14);
    workersDevCheck.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    workersDevCheck.setTextColor(getResources().getColor(R.color.text_primary));
    workersDevCheck.setMinHeight(dp(48));
    workersDevCheck.setPadding(0, 0, 0, 0);
    if (Build.VERSION.SDK_INT >= 21) {
      workersDevCheck.setButtonTintList(
          android.content.res.ColorStateList.valueOf(
              getResources().getColor(R.color.accent_foreground)));
    }
    workersDevCheck.setChecked(true);
    testingOption.addView(workersDevCheck, matchWrap());
    TextView testingNote =
        text(
            "Optional extra test address. Your custom domain remains the primary website.",
            11,
            false);
    testingNote.setTextColor(getResources().getColor(R.color.text_secondary));
    testingNote.setLineSpacing(dp(2), 1.0f);
    LinearLayout.LayoutParams testingNoteParams = matchWrap();
    testingNoteParams.leftMargin = dp(32);
    testingOption.addView(testingNote, testingNoteParams);
    TextView zoneNote =
        text(
            "Choose the active zone that contains this hostname. Existing Worker routes are not"
                + " replaced.",
            11,
            false);
    zoneNote.setTextColor(getResources().getColor(R.color.text_secondary));
    zoneNote.setLineSpacing(dp(2), 1.0f);
    addWithTopMargin(domainCard, zoneNote, 10);
    deployButton = button("Deploy & save configuration", 1);
    addWithTopMargin(domainCard, deployButton, 14);
    deployButton.setOnClickListener(v -> deployAndAttach());
    LinearLayout hostingCard = newSectionCard(sectionColumn, "Hosting");
    LinearLayout statusPanel = new LinearLayout(this);
    statusPanel.setOrientation(LinearLayout.VERTICAL);
    statusPanel.setPadding(dp(14), dp(7), dp(14), dp(7));
    statusPanel.setBackground(
        roundRect(
            getResources().getColor(R.color.field_background),
            getResources().getColor(R.color.card_border),
            14));
    hostingCard.addView(statusPanel, matchWrap());
    workerStateText = text("UNKNOWN", 9, true);
    connectorStateText = text("UNKNOWN", 9, true);
    websiteStateText = text("UNKNOWN", 9, true);
    hostHtmlStateText = text("OFF", 9, true);
    hostPhpStateText = text("OFF", 9, true);
    httpsStateText = text("OFF", 9, true);
    phpRuntimeStateText = text("NOT INSTALLED", 9, true);
    addStatusRow(statusPanel, "Cloudflare Worker", workerStateText);
    addStatusRow(statusPanel, "Android Origin", connectorStateText);
    addStatusRow(statusPanel, "Public Website", websiteStateText);
    addStatusRow(statusPanel, "Host HTML preference", hostHtmlStateText);
    addStatusRow(statusPanel, "Host PHP preference", hostPhpStateText);
    addStatusRow(statusPanel, "Android HTTPS", httpsStateText);
    addStatusRow(statusPanel, "PHP runtime", phpRuntimeStateText);
    statusText = text("Last connected: Not yet\nLast checked: Not yet", 11, false);
    statusText.setTextColor(getResources().getColor(R.color.text_secondary));
    statusText.setLineSpacing(dp(2), 1.0f);
    LinearLayout.LayoutParams statusTextParams = matchWrap();
    statusTextParams.topMargin = dp(10);
    hostingCard.addView(statusText, statusTextParams);
    LinearLayout urlPanel = new LinearLayout(this);
    urlPanel.setOrientation(LinearLayout.VERTICAL);
    urlPanel.setPadding(dp(14), dp(13), dp(14), dp(13));
    urlPanel.setBackground(
        roundRect(
            getResources().getColor(R.color.accent_light),
            getResources().getColor(R.color.outline_variant),
            14));
    LinearLayout.LayoutParams urlParams = matchWrap();
    urlParams.topMargin = dp(12);
    hostingCard.addView(urlPanel, urlParams);
    TextView urlCaption = text("WEBSITE URL", 10, true);
    urlCaption.setTextColor(getResources().getColor(R.color.text_secondary));
    urlCaption.setLetterSpacing(0.05f);
    urlPanel.addView(urlCaption, matchWrap());
    publicUrlText = text("Not configured yet", 14, true);
    publicUrlText.setTextColor(getResources().getColor(R.color.accent_foreground));
    publicUrlText.setPadding(0, dp(7), 0, 0);
    publicUrlText.setLineSpacing(dp(2), 1.0f);
    publicUrlText.setClickable(true);
    publicUrlText.setFocusable(true);
    publicUrlText.setContentDescription("Open the primary website URL");
    publicUrlText.setOnClickListener(v -> openPrimaryUrl());
    urlPanel.addView(publicUrlText, matchWrap());
    urlPanel.setClickable(true);
    urlPanel.setFocusable(true);
    urlPanel.setOnClickListener(v -> openPrimaryUrl());
    hostingActionButton = button("Start hosting", 0);
    addWithTopMargin(hostingCard, hostingActionButton, 14);
    hostingActionButton.setOnClickListener(v -> performHostingAction());
    reconnectButton = button("Reconnect", 1);
    addWithTopMargin(hostingCard, reconnectButton, 8);
    reconnectButton.setVisibility(View.GONE);
    reconnectButton.setOnClickListener(
        v -> {
          String phase = currentHostingPhase(SettingsManager.loadSettings(this));
          if (!"running".equals(phase) && !"reconnecting".equals(phase)) {
            setStatus("Start hosting first.");
            return;
          }
          SettingsManager.updateSetting(this, "cloudflare_hosting_phase", "reconnecting");
          SettingsManager.updateSetting(
              this, "cloudflare_hosting_phase_updated_at", System.currentTimeMillis());
          CloudflareHostingService.reconnect(this);
          updateHostingActionButton("reconnecting");
          setStatus("Reconnecting…");
        });
    LinearLayout urlActions = new LinearLayout(this);
    urlActions.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams urlActionsParams = matchWrap();
    urlActionsParams.topMargin = dp(8);
    hostingCard.addView(urlActions, urlActionsParams);
    Button copy = button("Copy URL", 1);
    urlActions.addView(copy, new LinearLayout.LayoutParams(0, dp(48), 1));
    copy.setOnClickListener(v -> copyPrimaryUrl());
    Button verify = button("Check", 1);
    LinearLayout.LayoutParams verifyParams = new LinearLayout.LayoutParams(0, dp(48), 1);
    verifyParams.leftMargin = dp(8);
    urlActions.addView(verify, verifyParams);
    verify.setOnClickListener(v -> verifyPublicConnection());
    activityMessageText =
        text(
            "Verify your token, choose a domain, then tap Start hosting. Deployment is automatic"
                + " when needed. With Host HTML OFF, configure Secure Mode before public hosting.",
            11,
            false);
    activityMessageText.setTextColor(getResources().getColor(R.color.text_primary));
    activityMessageText.setLineSpacing(dp(2), 1.0f);
    activityMessageText.setPadding(dp(11), dp(9), dp(11), dp(9));
    activityMessageText.setBackground(
        roundRect(
            getResources().getColor(R.color.surface_container_high),
            getResources().getColor(R.color.card_border),
            12));
    addWithTopMargin(hostingCard, activityMessageText, 12);
    LinearLayout logsCard = newCard(root);
    LinearLayout logsHeader = new LinearLayout(this);
    logsHeader.setOrientation(LinearLayout.HORIZONTAL);
    logsHeader.setGravity(Gravity.CENTER_VERTICAL);
    logsCard.addView(logsHeader, matchWrap());
    LinearLayout logsTitleBlock = new LinearLayout(this);
    logsTitleBlock.setOrientation(LinearLayout.VERTICAL);
    logsHeader.addView(
        logsTitleBlock,
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
    TextView logsTitle = text("Logs", 15, true);
    logsTitleBlock.addView(logsTitle, matchWrap());
    logsToggleButton = button("Show", 1);
    LinearLayout.LayoutParams logsToggleParams = new LinearLayout.LayoutParams(dp(88), dp(48));
    logsToggleParams.leftMargin = dp(8);
    logsHeader.addView(logsToggleButton, logsToggleParams);
    logsContainer = new LinearLayout(this);
    logsContainer.setOrientation(LinearLayout.VERTICAL);
    logsContainer.setVisibility(View.GONE);
    LinearLayout.LayoutParams logsContainerParams = matchWrap();
    logsContainerParams.topMargin = dp(12);
    logsCard.addView(logsContainer, logsContainerParams);
    logsText = text("No hosting events yet.", 11, false);
    logsText.setTextColor(getResources().getColor(R.color.text_primary));
    logsText.setTextIsSelectable(true);
    logsText.setLineSpacing(dp(2), 1.0f);
    logsText.setPadding(dp(12), dp(12), dp(12), dp(12));
    logsText.setBackground(
        roundRect(
            getResources().getColor(R.color.field_background),
            getResources().getColor(R.color.card_border),
            12));
    logsContainer.addView(logsText, matchWrap());
    logsToggleButton.setOnClickListener(
        v -> {
          logsExpanded = !logsExpanded;
          logsContainer.setVisibility(logsExpanded ? View.VISIBLE : View.GONE);
          logsToggleButton.setText(logsExpanded ? "Hide" : "Show");
        });
    disconnectButton = button("Disconnect account", 2);
    LinearLayout.LayoutParams disconnectParams = matchWrap();
    disconnectParams.topMargin = dp(4);
    root.addView(disconnectButton, disconnectParams);
    disconnectButton.setOnClickListener(v -> confirmDisconnect());
    accountSpinner.setOnItemSelectedListener(
        new android.widget.AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(
              android.widget.AdapterView<?> parent, View view, int position, long id) {
            if (bindingSpinners || position < 0 || position >= accounts.size()) return;
            String selectedId = accounts.get(position).id;
            if (!selectedId.equals(activeAccountId)) {
              activeAccountId = selectedId;
              activeZoneId = "";
              SettingsManager.updateSetting(
                  CloudflareSetupActivity.this, "cloudflare_account_id", selectedId);
              SettingsManager.updateSetting(CloudflareSetupActivity.this, "cloudflare_zone_id", "");
              loadZonesForSelectedAccount("");
            }
          }

          @Override
          public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    zoneSpinner.setOnItemSelectedListener(
        new android.widget.AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(
              android.widget.AdapterView<?> parent, View view, int position, long id) {
            if (bindingSpinners || position < 0 || position >= zones.size()) return;
            String selectedId = zones.get(position).id;
            if (!selectedId.equals(activeZoneId)) {
              activeZoneId = selectedId;
              SettingsManager.updateSetting(
                  CloudflareSetupActivity.this, "cloudflare_zone_id", selectedId);
              SettingsManager.updateSetting(
                  CloudflareSetupActivity.this, "cloudflare_zone_name", zones.get(position).name);
            }
          }

          @Override
          public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    workersDevCheck.setOnCheckedChangeListener(
        (buttonView, isChecked) ->
            SettingsManager.updateSetting(
                CloudflareSetupActivity.this, "cloudflare_workers_dev_enabled", isChecked));
  }

  private void setupEdgeToEdge(ScrollView scroll) {
    getWindow()
        .clearFlags(
            WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
    View decor = getWindow().getDecorView();
    int flags = decor.getSystemUiVisibility();
    boolean night =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    if (Build.VERSION.SDK_INT >= 23) {
      if (night) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
      else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
    }
    if (Build.VERSION.SDK_INT >= 26) {
      if (night) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
      else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    }
    decor.setSystemUiVisibility(flags);
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      final int baseLeft = scroll.getPaddingLeft();
      final int baseTop = scroll.getPaddingTop();
      final int baseRight = scroll.getPaddingRight();
      final int baseBottom = scroll.getPaddingBottom();
      scroll.setOnApplyWindowInsetsListener(
          (view, insets) -> {
            Insets safe =
                insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(
                baseLeft + safe.left,
                baseTop + safe.top,
                baseRight + safe.right,
                baseBottom + safe.bottom);
            return insets;
          });
      scroll.requestApplyInsets();
    } else {
      flags = decor.getSystemUiVisibility();
      flags &=
          ~(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
              | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
              | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
      decor.setSystemUiVisibility(flags);
    }
  }

  private LinearLayout newCard(LinearLayout parent) {
    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(16), dp(16), dp(16), dp(16));
    card.setBackgroundResource(R.drawable.bg_card);
    removeElevation(card);
    addWithBottomMargin(parent, card, 12);
    return card;
  }

  private LinearLayout newSectionCard(LinearLayout parent, String title) {
    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(16), dp(16), dp(16), dp(16));
    card.setBackgroundResource(R.drawable.bg_card);
    removeElevation(card);
    addWithBottomMargin(parent, card, 12);
    addSectionHeader(card, title);
    return card;
  }

  private void addSectionHeader(LinearLayout card, String title) {
    TextView heading = text(title, 16, true);
    heading.setGravity(Gravity.CENTER_VERTICAL);
    heading.setTextColor(getResources().getColor(R.color.text_primary));
    card.addView(heading, matchWrap());
    View divider = new View(this);
    divider.setBackgroundColor(getResources().getColor(R.color.divider));
    LinearLayout.LayoutParams dividerParams =
        new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
    dividerParams.topMargin = dp(12);
    dividerParams.bottomMargin = dp(12);
    card.addView(divider, dividerParams);
  }

  private void addStatusRow(LinearLayout parent, String label, TextView value) {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams rowParams = matchWrap();
    rowParams.topMargin = dp(4);
    rowParams.bottomMargin = dp(4);
    parent.addView(row, rowParams);
    TextView name = text(label, 13, false);
    name.setTextColor(getResources().getColor(R.color.text_primary));
    row.addView(name, new LinearLayout.LayoutParams(0, dp(36), 1));
    value.setGravity(Gravity.CENTER);
    value.setSingleLine(true);
    value.setPadding(dp(9), dp(6), dp(9), dp(6));
    value.setMinWidth(dp(76));
    value.setBackground(
        roundRect(
            getResources().getColor(R.color.surface_container_high),
            getResources().getColor(R.color.card_border),
            100));
    row.addView(value, wrapWrap());
  }

  private EditText editField(String hint, int inputType) {
    EditText field = new EditText(this);
    field.setSingleLine(true);
    field.setInputType(inputType);
    field.setHint(hint);
    field.setTextSize(14);
    field.setTextColor(getResources().getColor(R.color.text_primary));
    field.setHintTextColor(getResources().getColor(R.color.text_secondary));
    field.setPadding(dp(14), 0, dp(14), 0);
    field.setBackground(
        roundRect(
            getResources().getColor(R.color.field_background),
            getResources().getColor(R.color.outline),
            12));
    field.setMinimumHeight(dp(52));
    field.setSelectAllOnFocus(false);
    return field;
  }

  private Spinner newSpinner(String placeholder) {
    Spinner spinner = new Spinner(this, Spinner.MODE_DROPDOWN);
    spinner.setAdapter(spinnerAdapter(java.util.Collections.singletonList(placeholder)));
    spinner.setBackground(
        roundRect(
            getResources().getColor(R.color.field_background),
            getResources().getColor(R.color.outline),
            12));
    spinner.setPadding(dp(10), 0, dp(10), 0);
    spinner.setEnabled(false);
    spinner.setPrompt(placeholder);
    if (Build.VERSION.SDK_INT >= 16) {
      spinner.setPopupBackgroundDrawable(
          roundRect(
              getResources().getColor(R.color.card_background),
              getResources().getColor(R.color.card_border),
              12));
    }
    return spinner;
  }

  private ArrayAdapter<Object> spinnerAdapter(List<?> items) {
    ArrayAdapter<Object> adapter =
        new ArrayAdapter<Object>(this, android.R.layout.simple_spinner_item) {
          private TextView makeTextView(View convertView, ViewGroup parent, boolean dropdown) {
            TextView view =
                convertView instanceof TextView
                    ? (TextView) convertView
                    : new TextView(CloudflareSetupActivity.this);
            view.setTextSize(14);
            view.setTextColor(getResources().getColor(R.color.text_primary));
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setSingleLine(true);
            view.setEllipsize(android.text.TextUtils.TruncateAt.END);
            view.setIncludeFontPadding(false);
            if (dropdown) {
              view.setMinHeight(dp(48));
              view.setPadding(dp(14), dp(12), dp(14), dp(12));
            } else {
              view.setPadding(dp(10), 0, dp(30), 0);
            }
            return view;
          }

          @Override
          public View getView(int position, View convertView, ViewGroup parent) {
            TextView view = makeTextView(convertView, parent, false);
            view.setText(String.valueOf(getItem(position)));
            return view;
          }

          @Override
          public View getDropDownView(int position, View convertView, ViewGroup parent) {
            TextView view = makeTextView(convertView, parent, true);
            view.setText(String.valueOf(getItem(position)));
            return view;
          }
        };
    for (Object item : items) adapter.add(item);
    return adapter;
  }

  private void removeElevation(View view) {
    if (view == null) return;
    if (Build.VERSION.SDK_INT >= 21) {
      view.setElevation(0f);
      view.setTranslationZ(0f);
      view.setStateListAnimator(null);
    }
  }

  private GradientDrawable roundRect(int fillColor, int strokeColor, int radiusDp) {
    GradientDrawable drawable = new GradientDrawable();
    drawable.setColor(fillColor);
    drawable.setCornerRadius(dp(radiusDp));
    if (strokeColor != 0) drawable.setStroke(dp(1), strokeColor);
    return drawable;
  }

  private void addWithBottomMargin(LinearLayout parent, View child, int marginDp) {
    LinearLayout.LayoutParams params = matchWrap();
    params.bottomMargin = dp(marginDp);
    parent.addView(child, params);
  }

  private void addWithTopMargin(LinearLayout parent, View child, int marginDp) {
    LinearLayout.LayoutParams params = matchWrap();
    params.topMargin = dp(marginDp);
    parent.addView(child, params);
  }

  private TextView text(String value, int size, boolean bold) {
    TextView view = new TextView(this);
    view.setText(value);
    view.setTextSize(size);
    view.setTextColor(getResources().getColor(R.color.text_primary));
    view.setIncludeFontPadding(false);
    if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    else view.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
    return view;
  }

  private void addLabel(LinearLayout parent, String label) {
    TextView view = text(label, 10, true);
    view.setTextColor(getResources().getColor(R.color.text_secondary));
    view.setLetterSpacing(0.06f);
    view.setPadding(dp(1), dp(10), 0, dp(5));
    parent.addView(view, matchWrap());
  }

  private Button button(String value, int style) {
    Button view = new Button(this);
    view.setText(value);
    view.setAllCaps(false);
    view.setTextSize(14);
    view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    view.setGravity(Gravity.CENTER);
    view.setMinHeight(dp(48));
    view.setMinimumHeight(dp(48));
    view.setPadding(dp(10), dp(8), dp(10), dp(8));
    removeElevation(view);
    if (style == 0) {
      view.setTextColor(0xFFFFFFFF);
      view.setBackgroundResource(R.drawable.bg_action_primary);
    } else if (style == 2) {
      view.setTextColor(getResources().getColor(R.color.danger_dark));
      view.setBackground(
          roundRect(
              getResources().getColor(R.color.toggle_off_surface),
              getResources().getColor(R.color.toggle_off_border),
              12));
    } else {
      view.setTextColor(getResources().getColor(R.color.accent_foreground));
      view.setBackground(
          roundRect(
              getResources().getColor(R.color.accent_light),
              getResources().getColor(R.color.outline_variant),
              12));
    }
    return view;
  }

  private LinearLayout.LayoutParams matchWrap() {
    return new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
  }

  private LinearLayout.LayoutParams wrapWrap() {
    return new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
  }

  private void loadAccountsAndZones() {
    loadAccountsAndZones(null);
  }

  private void loadAccountsAndZones(Runnable afterLoaded) {
    final String token = tokenInput.getText().toString().trim();
    if (token.isEmpty()) {
      setStatus("Enter an API token.");
      return;
    }
    final org.json.JSONObject saved = SettingsManager.loadSettings(this);
    final String preferredAccountId = saved.optString("cloudflare_account_id", activeAccountId);
    final String preferredZoneId = saved.optString("cloudflare_zone_id", activeZoneId);
    setBusy(true, "Verifying token…");
    CloudflareLogger.log(this, "Token", "Cloudflare API token verification started");
    executor.execute(
        () -> {
          try {
            CloudflareApiClient api = new CloudflareApiClient(token);
            org.json.JSONObject verified = api.verifyToken();
            String status =
                verified.optJSONObject("result") == null
                    ? "unknown"
                    : verified.optJSONObject("result").optString("status", "unknown");
            if (!"active".equalsIgnoreCase(status))
              throw new IllegalStateException("Cloudflare reports this API token as " + status);
            CloudflareLogger.log(this, "Token", "Cloudflare API token verified successfully");
            setStatusFromBackground("Token verified. Saving credentials securely…");
            CloudflareSecretStore.Credentials previousCredentials =
                loadCredentialsOrNull(getApplicationContext());
            String connectorSecret =
                previousCredentials == null
                    ? CloudflareSecretStore.generateConnectorSecret()
                    : previousCredentials.connectorSecret;
            CloudflareSecretStore.save(
                getApplicationContext(),
                new CloudflareSecretStore.Credentials(token, connectorSecret));
            List<CloudflareApiClient.Account> found = api.listAccounts();
            CloudflareLogger.log(
                this,
                "Accounts",
                "Cloudflare account discovery returned " + found.size() + " account(s)");
            if (found.isEmpty())
              throw new IllegalStateException(
                  "No Cloudflare accounts were returned. Check the token's account permissions.");
            postUi(
                () -> {
                  accounts.clear();
                  accounts.addAll(found);
                  int selected = findAccountIndex(preferredAccountId);
                  if (selected < 0) selected = 0;
                  activeAccountId = accounts.get(selected).id;
                  bindingSpinners = true;
                  accountSpinner.setAdapter(spinnerAdapter(accounts));
                  accountSpinner.setSelection(selected);
                  accountSpinner.setEnabled(true);
                  bindingSpinners = false;
                  SettingsManager.updateSetting(this, "cloudflare_account_id", activeAccountId);
                  activeZoneId = preferredZoneId;
                  zones.clear();
                  zoneSpinner.setAdapter(
                      spinnerAdapter(java.util.Collections.singletonList("Loading domains…")));
                  zoneSpinner.setEnabled(false);
                  setStatus("Token verified. Restoring saved domain…");
                  loadZonesForSelectedAccount(preferredZoneId, afterLoaded);
                });
          } catch (Exception e) {
            CloudflareLogger.log(
                this, "Token", "Cloudflare token verification or account discovery failed", e);
            postUi(() -> setBusy(false, safeMessage(e)));
          }
        });
  }

  private int findAccountIndex(String accountId) {
    if (accountId == null || accountId.isEmpty()) return -1;
    for (int i = 0; i < accounts.size(); i++) {
      if (accountId.equals(accounts.get(i).id)) return i;
    }
    return -1;
  }

  private void loadZonesForSelectedAccount(String preferredZoneId) {
    loadZonesForSelectedAccount(preferredZoneId, null);
  }

  private void loadZonesForSelectedAccount(String preferredZoneId, Runnable afterLoaded) {
    int index = accountSpinner == null ? -1 : accountSpinner.getSelectedItemPosition();
    if (index < 0 || index >= accounts.size()) return;
    final String token = tokenInput.getText().toString().trim();
    final String accountId = accounts.get(index).id;
    setBusy(true, "Loading domains…");
    executor.execute(
        () -> {
          try {
            CloudflareLogger.log(
                this, "Domains", "Loading zones for the selected Cloudflare account");
            List<CloudflareApiClient.Zone> found =
                new CloudflareApiClient(token).listZones(accountId);
            CloudflareLogger.log(
                this, "Domains", "Cloudflare zone discovery returned " + found.size() + " zone(s)");
            postUi(
                () -> {
                  zones.clear();
                  zones.addAll(found);
                  int selected = -1;
                  if (preferredZoneId != null && !preferredZoneId.isEmpty()) {
                    for (int i = 0; i < zones.size(); i++) {
                      if (preferredZoneId.equals(zones.get(i).id)) {
                        selected = i;
                        break;
                      }
                    }
                  }
                  String requestedHost =
                      hostnameInput == null ? "" : hostnameInput.getText().toString().trim();
                  if (selected >= 0
                      && !requestedHost.isEmpty()
                      && !hostnameBelongsToZone(requestedHost, zones.get(selected).name)) {
                    selected = -1;
                  }
                  if (selected < 0 && !requestedHost.isEmpty()) {
                    selected = findMatchingZoneIndex(requestedHost);
                  }
                  if (selected < 0 && requestedHost.isEmpty() && !zones.isEmpty()) selected = 0;
                  activeZoneId = selected >= 0 ? zones.get(selected).id : "";
                  bindingSpinners = true;
                  zoneSpinner.setAdapter(
                      spinnerAdapter(
                          zones.isEmpty()
                              ? java.util.Collections.singletonList("No domains found")
                              : zones));
                  if (selected >= 0) zoneSpinner.setSelection(selected);
                  zoneSpinner.setEnabled(!zones.isEmpty());
                  bindingSpinners = false;
                  SettingsManager.updateSetting(this, "cloudflare_zone_id", activeZoneId);
                  SettingsManager.updateSetting(
                      this, "cloudflare_zone_name", selected >= 0 ? zones.get(selected).name : "");
                  setBusy(
                      false,
                      found.isEmpty()
                          ? "No domains found."
                          : (selected < 0 && !requestedHost.isEmpty()
                              ? "No zone matched this hostname. Choose the zone that owns it."
                              : "Account and domain restored."));
                  if (afterLoaded != null) {
                    if (selected < 0 && !requestedHost.isEmpty()) {
                      setStatus(
                          "Choose the Cloudflare zone that contains "
                              + requestedHost
                              + ", then tap Start hosting.");
                    } else {
                      afterLoaded.run();
                    }
                  }
                });
          } catch (Exception e) {
            CloudflareLogger.log(this, "Domains", "Cloudflare zone lookup failed", e);
            postUi(() -> setBusy(false, safeMessage(e)));
          }
        });
  }

  private int findMatchingZoneIndex(String hostname) {
    if (hostname == null || hostname.trim().isEmpty()) return -1;
    int bestIndex = -1;
    int bestLength = -1;
    for (int i = 0; i < zones.size(); i++) {
      String zoneName = zones.get(i).name;
      if (hostnameBelongsToZone(hostname, zoneName) && zoneName.length() > bestLength) {
        bestIndex = i;
        bestLength = zoneName.length();
      }
    }
    return bestIndex;
  }

  private boolean hostnameBelongsToZone(String hostname, String zoneName) {
    if (hostname == null || zoneName == null) return false;
    String host = hostname.trim().toLowerCase(java.util.Locale.US);
    String zone = zoneName.trim().toLowerCase(java.util.Locale.US);
    return !host.isEmpty() && !zone.isEmpty() && (host.equals(zone) || host.endsWith("." + zone));
  }

  private void deployAndAttach() {
    deployAndAttach(null);
  }

  private void deployAndAttach(Runnable afterConfigured) {
    final String token = tokenInput.getText().toString().trim();
    final int accountIndex = accountSpinner.getSelectedItemPosition();
    final int zoneIndex = zoneSpinner.getSelectedItemPosition();
    final String hostname = hostnameInput.getText().toString().trim();
    final String worker = workerInput.getText().toString().trim().toLowerCase(java.util.Locale.US);
    final boolean workersDevEnabled = workersDevCheck.isChecked();
    if (token.isEmpty()) {
      setStatus("Enter and verify the API token.");
      return;
    }
    if (accountIndex < 0 || accountIndex >= accounts.size()) {
      setStatus("Choose an account.");
      return;
    }
    if (!hostname.isEmpty() && (zoneIndex < 0 || zoneIndex >= zones.size())) {
      setStatus("Choose the domain's zone.");
      return;
    }
    if (hostname.isEmpty() && !workersDevEnabled) {
      setStatus("Enter a domain or enable workers.dev.");
      return;
    }
    if (!worker.matches("[a-z0-9_][a-z0-9_-]{1,55}")) {
      setStatus("Worker name: use 2–56 lowercase letters, numbers, _ or -.");
      return;
    }
    CloudflareApiClient.Account account = accounts.get(accountIndex);
    CloudflareApiClient.Zone zone = hostname.isEmpty() ? null : zones.get(zoneIndex);
    if (zone != null && !"active".equalsIgnoreCase(zone.status)) {
      setStatus("This zone is not active. Finish its nameserver setup first.");
      return;
    }
    setBusy(true, "Preparing deployment…");
    CloudflareLogger.log(
        this,
        "Deployment",
        "Deployment requested for Worker "
            + worker
            + (hostname.isEmpty() ? " using workers.dev" : " with custom hostname " + hostname));
    executor.execute(
        () -> {
          try {
            CloudflareSecretStore.Credentials previous = loadCredentialsOrNull(this);
            String connectorSecret =
                previous == null
                    ? CloudflareSecretStore.generateConnectorSecret()
                    : previous.connectorSecret;
            String source = readWorkerSource();
            CloudflareApiClient api = new CloudflareApiClient(token);
            setStatusFromBackground("Uploading Worker…");
            CloudflareLogger.log(
                this, "Deployment", "Uploading Worker version and reconciling RelayDO export");
            CloudflareApiClient.Deployment deployment =
                api.deployWorker(account.id, worker, source, connectorSecret, workersDevEnabled);
            CloudflareLogger.log(
                this, "Deployment", "Worker version deployed: " + deployment.versionId);
            String primaryUrl;
            if (!hostname.isEmpty()) {
              setStatusFromBackground("Attaching domain and enabling HTTPS…");
              CloudflareLogger.log(this, "Domain", "Attaching custom hostname " + hostname);
              primaryUrl = api.attachCustomDomain(account.id, zone.id, zone.name, worker, hostname);
              CloudflareLogger.log(
                  this, "Domain", "Custom hostname attachment completed for " + hostname);
            } else {
              primaryUrl = deployment.workersDevUrl;
              if (primaryUrl == null || primaryUrl.isEmpty())
                throw new IllegalStateException(
                    "Cloudflare did not return a workers.dev testing URL. Enable workers.dev or"
                        + " enter your custom hostname.");
            }
            CloudflareSecretStore.save(
                this, new CloudflareSecretStore.Credentials(token, connectorSecret));
            SettingsManager.updateSetting(this, "cloudflare_account_id", account.id);
            SettingsManager.updateSetting(this, "cloudflare_zone_id", zone == null ? "" : zone.id);
            SettingsManager.updateSetting(
                this, "cloudflare_zone_name", zone == null ? "" : zone.name);
            SettingsManager.updateSetting(this, "cloudflare_worker_name", worker);
            SettingsManager.updateSetting(this, "cloudflare_worker_source_version", "10.0.31");
            SettingsManager.updateSetting(this, "cloudflare_hostname", hostname);
            SettingsManager.updateSetting(
                this, "cloudflare_workers_dev_enabled", workersDevEnabled);
            SettingsManager.updateSetting(
                this, "cloudflare_relay_host", new URL(primaryUrl).getHost());
            SettingsManager.updateSetting(this, "cloudflare_public_url", primaryUrl);
            SettingsManager.updateSetting(
                this,
                "cloudflare_workers_dev_url",
                deployment.workersDevUrl == null ? "" : deployment.workersDevUrl);
            SettingsManager.updateSetting(this, "cloudflare_connector_state", "configured");
            CloudflareLogger.log(
                this, "Deployment", "Cloudflare setup saved. Public URL: " + primaryUrl);
            postUi(
                () -> {
                  setBusy(
                      false,
                      hostname.isEmpty()
                          ? "Testing URL ready. Add a custom domain for production."
                          : "Worker deployed. Cloudflare HTTPS is being provisioned; verification"
                              + " may take a few minutes.");
                  if (afterConfigured != null) {
                    afterConfigured.run();
                    return;
                  }
                  String message =
                      hostname.isEmpty() ? "Test URL:\n" + primaryUrl : "Website:\n" + primaryUrl;
                  if (deployment.workersDevUrl != null && !hostname.isEmpty())
                    message += "\n\nTest URL:\n" + deployment.workersDevUrl;
                  message += "\n\nTap Start hosting to connect this phone.";
                  new AlertDialog.Builder(this)
                      .setTitle("Deployment ready")
                      .setMessage(message)
                      .setPositiveButton("OK", null)
                      .show();
                });
          } catch (Exception e) {
            CloudflareLogger.log(this, "Deployment", "Cloudflare setup failed", e);
            postUi(() -> setBusy(false, "Setup failed: " + safeMessage(e)));
          }
        });
  }

  private String readWorkerSource() throws Exception {
    try (InputStream input = getResources().openRawResource(R.raw.cloudflare_worker_mjs);
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      int read;
      while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
      return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }
  }

  private CloudflareSecretStore.Credentials loadCredentialsOrNull(
      android.content.Context context) throws Exception {
    try {
      return CloudflareSecretStore.load(context);
    } catch (CloudflareSecretStore.ReconnectRequiredException legacyCredentials) {
      return null;
    }
  }

  private void loadSavedDisplayState() {
    org.json.JSONObject settings = SettingsManager.loadSettings(this);
    hostnameInput.setText(settings.optString("cloudflare_hostname", ""));
    workerInput.setText(settings.optString("cloudflare_worker_name", "webserver-android-relay"));
    workersDevCheck.setChecked(settings.optBoolean("cloudflare_workers_dev_enabled", true));
    activeAccountId = settings.optString("cloudflare_account_id", "");
    activeZoneId = settings.optString("cloudflare_zone_id", "");
    try {
      CloudflareSecretStore.Credentials credentials = CloudflareSecretStore.load(this);
      if (credentials != null && credentials.apiToken != null && !credentials.apiToken.isEmpty()) {
        tokenInput.setText(credentials.apiToken);
        loadAccountsAndZones();
      } else {
        refreshStatusPanel();
      }
    } catch (Exception e) {
      setStatus(
          "Saved Cloudflare credentials could not be unlocked. Reconnect the account: "
              + safeMessage(e));
      refreshStatusPanel();
    }
  }

  private void refreshStatusPanel() {
    if (statusText == null || logsText == null) return;
    org.json.JSONObject settings = SettingsManager.loadSettings(this);
    String phase = currentHostingPhase(settings);
    String url = settings.optString("cloudflare_public_url", "");
    String worker = settings.optString("cloudflare_worker_status", "unknown");
    String connector =
        settings.optString(
            "cloudflare_connector_status",
            settings.optString("cloudflare_connector_state", "unknown"));
    String website = settings.optString("cloudflare_website_status", "unavailable");
    long lastConnected = settings.optLong("cloudflare_last_connected", 0L);
    long lastCheck = settings.optLong("cloudflare_last_health_check", 0L);
    String lastError = settings.optString("cloudflare_last_error", "");
    if ("stopped".equals(phase) || "stopping".equals(phase)) {
      connector = "stopping".equals(phase) ? "stopping" : "stopped";
      website = "unavailable";
    } else if ("starting".equals(phase)) {
      connector = "connecting";
    } else if ("error".equals(phase)) {
      connector = "error";
      website = "unavailable";
    }
    updateStatusChip(workerStateText, worker);
    updateStatusChip(connectorStateText, connector);
    updateStatusChip(websiteStateText, website);
    boolean hostHtml = settings.optBoolean("host_html", false);
    boolean hostPhp = settings.optBoolean("host_php", false);
    boolean https = settings.optBoolean("https_enabled", false);
    updateStatusChip(hostHtmlStateText, hostHtml ? "enabled" : "disabled");
    updateStatusChip(hostPhpStateText, hostPhp ? "enabled" : "disabled");
    updateStatusChip(httpsStateText, https ? "enabled" : "disabled");
    updateStatusChip(phpRuntimeStateText, hostPhp ? "missing" : "not enabled");
    updateHostingActionButton(phase);
    if (publicUrlText != null) {
      publicUrlText.setText(url.isEmpty() ? "Not configured yet" : url);
    }
    if (headerStatusText != null) {
      String headline;
      int background;
      int foreground;
      int border;
      if ("stopping".equals(phase)) {
        headline = "STOPPING";
        background = R.color.header_status_warning_bg;
        foreground = R.color.header_status_warning_text;
        border = R.color.header_status_warning_border;
      } else if ("starting".equals(phase)) {
        headline = "STARTING";
        background = R.color.header_status_info_bg;
        foreground = R.color.header_status_info_text;
        border = R.color.header_status_info_border;
      } else if ("error".equals(phase)) {
        headline = "FAILED";
        background = R.color.header_status_error_bg;
        foreground = R.color.header_status_error_text;
        border = R.color.header_status_error_border;
      } else if ("running".equals(phase)
          && ("ready".equalsIgnoreCase(website) || "online".equalsIgnoreCase(website))) {
        headline = "ONLINE";
        background = R.color.header_status_success_bg;
        foreground = R.color.header_status_success_text;
        border = R.color.header_status_success_border;
      } else if ("running".equals(phase) || "reconnecting".equals(phase)) {
        headline = "CONNECTING";
        background = R.color.header_status_info_bg;
        foreground = R.color.header_status_info_text;
        border = R.color.header_status_info_border;
      } else if (url.isEmpty()) {
        headline = "SETUP";
        background = R.color.header_status_neutral_bg;
        foreground = R.color.header_status_neutral_text;
        border = R.color.header_status_neutral_border;
      } else {
        headline = "STOPPED";
        background = R.color.header_status_neutral_bg;
        foreground = R.color.header_status_neutral_text;
        border = R.color.header_status_neutral_border;
      }
      setHeaderStatus(headline, background, foreground, border);
    }
    String connectionLine =
        "Last connected: " + formatTime(lastConnected) + "\nLast checked: " + formatTime(lastCheck);
    if (!lastError.isEmpty()) connectionLine += "\nIssue: " + lastError;
    statusText.setText(connectionLine);
    String cloudflareLogTail = CloudflareLogger.readLatest(this, 40);
    logsText.setText(
        cloudflareLogTail.isEmpty() ? "No Cloudflare events recorded yet." : cloudflareLogTail);
  }

  private void setHeaderStatus(String label, int backgroundColor, int textColor, int borderColor) {
    headerStatusText.setText(label);
    headerStatusText.setTextColor(getResources().getColor(textColor));
    headerStatusText.setBackground(
        roundRect(
            getResources().getColor(backgroundColor), getResources().getColor(borderColor), 100));
  }

  private String currentHostingPhase(org.json.JSONObject settings) {
    String phase =
        settings.optString("cloudflare_hosting_phase", "").trim().toLowerCase(java.util.Locale.US);
    long updatedAt = settings.optLong("cloudflare_hosting_phase_updated_at", 0L);
    boolean serviceRunning = isHostingServiceRunning();
    if (phase.isEmpty()) {
      if (serviceRunning) {
        String legacy =
            settings.optString("cloudflare_connector_state", "").toLowerCase(java.util.Locale.US);
        phase = "connected".equals(legacy) ? "running" : "starting";
      } else {
        phase = "stopped";
      }
      persistHostingPhase(phase);
    } else if (!serviceRunning
        && ("running".equals(phase) || "reconnecting".equals(phase) || "stopping".equals(phase))) {
      phase = "stopped";
      persistHostingPhase(phase);
      SettingsManager.updateSetting(this, "cloudflare_connector_state", "stopped");
      SettingsManager.updateSetting(this, "cloudflare_connector_status", "stopped");
      SettingsManager.updateSetting(this, "cloudflare_website_status", "unavailable");
    } else if (!serviceRunning
        && "starting".equals(phase)
        && updatedAt > 0L
        && System.currentTimeMillis() - updatedAt > 30_000L) {
      phase = "error";
      persistHostingPhase(phase);
      SettingsManager.updateSetting(
          this,
          "cloudflare_last_error",
          "The hosting service did not remain active. Tap Start hosting to try again.");
    }
    return phase;
  }

  private boolean isHostingServiceRunning() {
    ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
    if (manager == null) return false;
    try {
      for (ActivityManager.RunningServiceInfo info :
          manager.getRunningServices(Integer.MAX_VALUE)) {
        if (info != null
            && info.service != null
            && CloudflareHostingService.class.getName().equals(info.service.getClassName()))
          return true;
      }
    } catch (Exception ignored) {
    }
    return false;
  }

  private void persistHostingPhase(String phase) {
    SettingsManager.updateSetting(this, "cloudflare_hosting_phase", phase);
    SettingsManager.updateSetting(
        this, "cloudflare_hosting_phase_updated_at", System.currentTimeMillis());
  }

  private void updateHostingActionButton(String phase) {
    if (hostingActionButton == null) return;
    if ("starting".equals(phase)) {
      hostingActionButton.setText("Cancel start");
      hostingActionButton.setEnabled(true);
      hostingActionButton.setTextColor(getResources().getColor(R.color.danger_dark));
      hostingActionButton.setBackground(
          roundRect(
              getResources().getColor(R.color.toggle_off_surface),
              getResources().getColor(R.color.toggle_off_border),
              12));
      reconnectButton.setVisibility(View.GONE);
    } else if ("stopping".equals(phase)) {
      hostingActionButton.setText("Stopping…");
      hostingActionButton.setEnabled(false);
      hostingActionButton.setTextColor(getResources().getColor(R.color.text_secondary));
      hostingActionButton.setBackground(
          roundRect(
              getResources().getColor(R.color.surface_container_high),
              getResources().getColor(R.color.card_border),
              12));
      reconnectButton.setVisibility(View.GONE);
    } else if ("running".equals(phase) || "reconnecting".equals(phase)) {
      hostingActionButton.setText("Stop hosting");
      hostingActionButton.setEnabled(true);
      hostingActionButton.setTextColor(getResources().getColor(R.color.danger_dark));
      hostingActionButton.setBackground(
          roundRect(
              getResources().getColor(R.color.toggle_off_surface),
              getResources().getColor(R.color.toggle_off_border),
              12));
      reconnectButton.setVisibility(View.VISIBLE);
      reconnectButton.setEnabled(true);
    } else {
      hostingActionButton.setText("Start hosting");
      hostingActionButton.setEnabled(true);
      hostingActionButton.setTextColor(0xFFFFFFFF);
      hostingActionButton.setBackgroundResource(R.drawable.bg_action_primary);
      reconnectButton.setVisibility(View.GONE);
    }
  }

  private void performHostingAction() {
    org.json.JSONObject settings = SettingsManager.loadSettings(this);
    String phase = currentHostingPhase(settings);
    if ("stopping".equals(phase)) return;
    if ("starting".equals(phase) || "running".equals(phase) || "reconnecting".equals(phase)) {
      persistHostingPhase("stopping");
      SettingsManager.updateSetting(this, "cloudflare_connector_status", "stopping");
      updateHostingActionButton("stopping");
      CloudflareHostingService.stop(this);
      setStatus("Stopping…");
      return;
    }
    if (tokenInput.getText().toString().trim().isEmpty()) {
      setStatus("Enter your Cloudflare API token first.");
      return;
    }
    if (accounts.isEmpty()) {
      loadAccountsAndZones(() -> deployAndAttach(this::startHostingNow));
      return;
    }
    if (!isCloudflareConfigurationCurrent(settings)) {
      deployAndAttach(this::startHostingNow);
      return;
    }
    startHostingNow();
  }

  private boolean isCloudflareConfigurationCurrent(org.json.JSONObject saved) {
    int accountIndex = accountSpinner == null ? -1 : accountSpinner.getSelectedItemPosition();
    int zoneIndex = zoneSpinner == null ? -1 : zoneSpinner.getSelectedItemPosition();
    String selectedAccount =
        accountIndex >= 0 && accountIndex < accounts.size() ? accounts.get(accountIndex).id : "";
    String hostname = hostnameInput.getText().toString().trim();
    String worker = workerInput.getText().toString().trim().toLowerCase(java.util.Locale.US);
    boolean workersDevEnabled = workersDevCheck.isChecked();
    String selectedZone =
        hostname.isEmpty()
            ? ""
            : (zoneIndex >= 0 && zoneIndex < zones.size() ? zones.get(zoneIndex).id : "");
    boolean tokenMatches = false;
    try {
      CloudflareSecretStore.Credentials stored = CloudflareSecretStore.load(this);
      tokenMatches =
          stored != null && tokenInput.getText().toString().trim().equals(stored.apiToken);
    } catch (Exception ignored) {
    }
    return tokenMatches
        && !saved.optString("cloudflare_relay_host", "").trim().isEmpty()
        && !saved.optString("cloudflare_public_url", "").trim().isEmpty()
        && "10.0.31".equals(saved.optString("cloudflare_worker_source_version", ""))
        && selectedAccount.equals(saved.optString("cloudflare_account_id", ""))
        && selectedZone.equals(saved.optString("cloudflare_zone_id", ""))
        && hostname.equals(saved.optString("cloudflare_hostname", ""))
        && worker.equals(saved.optString("cloudflare_worker_name", ""))
        && workersDevEnabled == saved.optBoolean("cloudflare_workers_dev_enabled", true);
  }

  private void startHostingNow() {
    org.json.JSONObject settings = SettingsManager.loadSettings(this);
    if (!settings.optBoolean("host_html", false) && !AuthManager.isAuthRequired()) {
      setStatus(
          "Host HTML is OFF. Set a Secure Mode password before public hosting to protect the file"
              + " manager and stored files.");
      return;
    }
    if (settings.optString("cloudflare_relay_host", "").trim().isEmpty()) {
      setStatus("Complete Cloudflare account and domain setup before hosting.");
      return;
    }
    try {
      if (CloudflareSecretStore.load(this) == null) {
        setStatus("Configure your Cloudflare account first.");
        return;
      }
    } catch (Exception e) {
      setStatus("Saved Cloudflare credentials could not be unlocked: " + safeMessage(e));
      return;
    }
    persistHostingPhase("starting");
    SettingsManager.updateSetting(this, "cloudflare_connector_state", "connecting");
    SettingsManager.updateSetting(this, "cloudflare_connector_status", "connecting");
    updateHostingActionButton("starting");
    CloudflareHostingService.start(this);
    setStatus(
        "Starting hosting… HTML and PHP preferences will be preserved; HTTPS is enabled"
            + " automatically.");
  }

  private void updateStatusChip(TextView view, String value) {
    if (view == null) return;
    String normalized =
        value == null
            ? "unknown"
            : value.trim().toLowerCase(java.util.Locale.US).replace('_', ' ').replace('-', ' ');
    if (normalized.isEmpty()) normalized = "unknown";
    view.setText(normalized.toUpperCase(java.util.Locale.US));
    boolean success =
        "ready".equals(normalized)
            || "connected".equals(normalized)
            || "online".equals(normalized)
            || "running".equals(normalized)
            || "healthy".equals(normalized)
            || "available".equals(normalized)
            || "active".equals(normalized)
            || "ok".equals(normalized)
            || "enabled".equals(normalized);
    boolean inProgress =
        "connecting".equals(normalized)
            || "reconnecting".equals(normalized)
            || "starting".equals(normalized)
            || "pending".equals(normalized)
            || "provisioning".equals(normalized)
            || "deploying".equals(normalized)
            || "stopping".equals(normalized);
    boolean neutral =
        "unknown".equals(normalized)
            || "configured".equals(normalized)
            || "not configured".equals(normalized)
            || "disabled".equals(normalized)
            || "stopped".equals(normalized)
            || "not enabled".equals(normalized)
            || "not installed".equals(normalized)
            || "".equals(normalized);
    if (success) {
      view.setTextColor(getResources().getColor(R.color.toggle_on_text));
      view.setBackground(
          roundRect(
              getResources().getColor(R.color.toggle_on_surface),
              getResources().getColor(R.color.toggle_on_border),
              100));
    } else if (inProgress) {
      view.setTextColor(getResources().getColor(R.color.status_connecting));
      view.setBackground(
          roundRect(
              getResources().getColor(R.color.status_connecting_surface),
              getResources().getColor(R.color.outline_variant),
              100));
    } else if (neutral) {
      view.setTextColor(getResources().getColor(R.color.text_secondary));
      view.setBackground(
          roundRect(
              getResources().getColor(R.color.surface_container_high),
              getResources().getColor(R.color.card_border),
              100));
    } else {
      view.setTextColor(getResources().getColor(R.color.toggle_off_text));
      view.setBackground(
          roundRect(
              getResources().getColor(R.color.toggle_off_surface),
              getResources().getColor(R.color.toggle_off_border),
              100));
    }
  }

  private String formatTime(long millis) {
    if (millis <= 0) return "—";
    return new java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US)
        .format(new java.util.Date(millis));
  }

  @Override
  protected void onResume() {
    super.onResume();
    mainHandler.removeCallbacks(statusRefresh);
    mainHandler.post(statusRefresh);
  }

  @Override
  protected void onPause() {
    mainHandler.removeCallbacks(statusRefresh);
    super.onPause();
  }

  private void copyPrimaryUrl() {
    String url = SettingsManager.loadSettings(this).optString("cloudflare_public_url", "");
    if (url.isEmpty()) {
      setStatus("No website URL configured.");
      return;
    }
    ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
    if (clipboard != null) {
      clipboard.setPrimaryClip(ClipData.newPlainText("Website URL", url));
      Toast.makeText(this, "Primary website URL copied", Toast.LENGTH_SHORT).show();
    }
  }

  private void openPrimaryUrl() {
    String url = SettingsManager.loadSettings(this).optString("cloudflare_public_url", "");
    if (url.isEmpty()) {
      setStatus("No website URL configured.");
      return;
    }
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    } catch (Exception e) {
      setStatus("Could not open the website.");
    }
  }

  private void openCloudflareApiTokenPage() {
    final Uri tokenPage = Uri.parse("https://dash.cloudflare.com/profile/api-tokens");
    Intent browserIntent = new Intent(Intent.ACTION_VIEW, tokenPage);
    browserIntent.addCategory(Intent.CATEGORY_BROWSABLE);
    java.util.List<android.content.pm.ResolveInfo> browsers =
        getPackageManager().queryIntentActivities(browserIntent, 0);
    for (android.content.pm.ResolveInfo browser : browsers) {
      if (browser.activityInfo != null
          && browser.activityInfo.exported
          && !getPackageName().equals(browser.activityInfo.packageName)) {
        browserIntent.setClassName(browser.activityInfo.packageName, browser.activityInfo.name);
        try {
          startActivity(browserIntent);
          return;
        } catch (Exception ignored) {
        }
      }
    }
    Toast.makeText(
            this, "No compatible browser is available to open Cloudflare.", Toast.LENGTH_LONG)
        .show();
  }

  private void verifyPublicConnection() {
    String base = SettingsManager.loadSettings(this).optString("cloudflare_public_url", "");
    if (base.isEmpty()) {
      setStatus("Deploy a domain before checking the connection.");
      return;
    }
    setBusy(true, "Checking public connection…");
    executor.execute(
        () -> {
          HttpsURLConnection connection = null;
          try {
            connection =
                (HttpsURLConnection)
                    new URL(base.replaceAll("/+$", "") + "/__relay_status").openConnection();
            connection.setConnectTimeout(8_000);
            connection.setReadTimeout(8_000);
            connection.setUseCaches(false);
            int code = connection.getResponseCode();
            InputStream stream =
                code >= 200 && code < 400
                    ? connection.getInputStream()
                    : connection.getErrorStream();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (stream != null) {
              try (InputStream in = stream) {
                byte[] buffer = new byte[2048];
                int count;
                while ((count = in.read(buffer)) != -1) {
                  if (output.size() + count > 8192)
                    throw new java.io.IOException("Health response exceeded size limit");
                  output.write(buffer, 0, count);
                }
              }
            }
            org.json.JSONObject response =
                new org.json.JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
            String workerState =
                response.optString("worker", code >= 500 ? "available" : "unavailable");
            String connectorState = response.optString("androidConnector", "unknown");
            String websiteState = response.optString("website", "unknown");
            SettingsManager.updateSetting(this, "cloudflare_worker_status", workerState);
            SettingsManager.updateSetting(this, "cloudflare_connector_status", connectorState);
            SettingsManager.updateSetting(this, "cloudflare_website_status", websiteState);
            SettingsManager.updateSetting(
                this, "cloudflare_last_health_check", System.currentTimeMillis());
            CloudflareLogger.log(
                this,
                "Health",
                "Public relay health check: HTTP "
                    + code
                    + ", worker="
                    + workerState
                    + ", connector="
                    + connectorState
                    + ", website="
                    + websiteState);
            CloudflareLogger.log(
                this,
                "Health",
                "Public relay health check: HTTP "
                    + code
                    + ", worker="
                    + workerState
                    + ", connector="
                    + connectorState
                    + ", website="
                    + websiteState);
            if ("ready".equals(websiteState) && code >= 200 && code < 300) {
              SettingsManager.updateSetting(this, "cloudflare_last_error", "");
            } else {
              SettingsManager.updateSetting(
                  this, "cloudflare_last_error", "Public health check returned HTTP " + code);
            }
            String message =
                "HTTP "
                    + code
                    + "\nWorker: "
                    + workerState
                    + "\nAndroid connector: "
                    + connectorState
                    + "\nWebsite: "
                    + websiteState;
            postUi(
                () -> {
                  setBusy(false, message);
                  refreshStatusPanel();
                });
          } catch (Exception e) {
            SettingsManager.updateSetting(this, "cloudflare_worker_status", "unreachable");
            SettingsManager.updateSetting(this, "cloudflare_connector_status", "unknown");
            SettingsManager.updateSetting(this, "cloudflare_website_status", "unavailable");
            SettingsManager.updateSetting(this, "cloudflare_last_error", safeMessage(e));
            CloudflareLogger.log(this, "Health", "Public relay health check failed", e);
            postUi(() -> setBusy(false, "Check failed: " + safeMessage(e)));
          } finally {
            if (connection != null) connection.disconnect();
          }
        });
  }

  private void confirmDisconnect() {
    new AlertDialog.Builder(this)
        .setTitle("Disconnect Cloudflare account?")
        .setMessage(
            "This stops Android hosting and removes the saved API token and connector secret from"
                + " this device. It does not delete your Worker, custom-domain attachment or DNS"
                + " records from Cloudflare.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Disconnect",
            (dialog, which) ->
                executor.execute(
                    () -> {
                      try {
                        CloudflareLogger.log(
                            this,
                            "Account",
                            "Disconnect requested; stopping local Cloudflare hosting and clearing"
                                + " device credentials");
                        CloudflareHostingService.stop(this);
                        CloudflareSecretStore.clear(this);
                        SettingsManager.updateSetting(this, "cloudflare_account_id", "");
                        SettingsManager.updateSetting(this, "cloudflare_zone_id", "");
                        SettingsManager.updateSetting(this, "cloudflare_zone_name", "");
                        SettingsManager.updateSetting(this, "cloudflare_worker_name", "");
                        SettingsManager.updateSetting(this, "cloudflare_hostname", "");
                        SettingsManager.updateSetting(this, "cloudflare_relay_host", "");
                        SettingsManager.updateSetting(this, "cloudflare_public_url", "");
                        SettingsManager.updateSetting(this, "cloudflare_workers_dev_url", "");
                        SettingsManager.updateSetting(
                            this, "cloudflare_connector_state", "disconnected");
                        SettingsManager.updateSetting(this, "cloudflare_worker_status", "unknown");
                        SettingsManager.updateSetting(
                            this, "cloudflare_connector_status", "disconnected");
                        SettingsManager.updateSetting(
                            this, "cloudflare_website_status", "unavailable");
                        postUi(
                            () -> {
                              tokenInput.setText("");
                              hostnameInput.setText("");
                              workerInput.setText("webserver-android-relay");
                              workersDevCheck.setChecked(true);
                              activeAccountId = "";
                              activeZoneId = "";
                              accounts.clear();
                              zones.clear();
                              bindingSpinners = true;
                              accountSpinner.setAdapter(
                                  spinnerAdapter(
                                      java.util.Collections.singletonList("Verify token first")));
                              zoneSpinner.setAdapter(
                                  spinnerAdapter(
                                      java.util.Collections.singletonList("Choose account first")));
                              accountSpinner.setEnabled(false);
                              zoneSpinner.setEnabled(false);
                              bindingSpinners = false;
                              refreshStatusPanel();
                              setStatus(
                                  "Cloudflare credentials removed from this device. Remote Worker"
                                      + " and domain were left unchanged.");
                            });
                      } catch (Exception e) {
                        CloudflareLogger.log(
                            this, "Account", "Could not disconnect Cloudflare credentials", e);
                        postUi(
                            () ->
                                setStatus(
                                    "Could not clear Cloudflare credentials: " + safeMessage(e)));
                      }
                    }))
        .show();
  }

  private void setBusy(boolean busy, String message) {
    if (loadButton != null) loadButton.setEnabled(!busy);
    if (deployButton != null) deployButton.setEnabled(!busy);
    if (tokenInput != null) tokenInput.setEnabled(!busy);
    if (hostnameInput != null) hostnameInput.setEnabled(!busy);
    if (workerInput != null) workerInput.setEnabled(!busy);
    if (workersDevCheck != null) workersDevCheck.setEnabled(!busy);
    if (accountSpinner != null) accountSpinner.setEnabled(!busy && !accounts.isEmpty());
    if (zoneSpinner != null) zoneSpinner.setEnabled(!busy && !zones.isEmpty());
    if (disconnectButton != null) disconnectButton.setEnabled(!busy);
    if (hostingActionButton != null) hostingActionButton.setEnabled(!busy);
    if (reconnectButton != null) reconnectButton.setEnabled(!busy);
    setStatus(message);
  }

  private void postUi(Runnable action) {
    mainHandler.post(
        () -> {
          if (activityDestroyed || isFinishing()) return;
          if (Build.VERSION.SDK_INT >= 17 && isDestroyed()) return;
          action.run();
        });
  }

  private void setStatusFromBackground(String message) {
    postUi(() -> setStatus(message));
  }

  private void setStatus(String message) {
    if (activityMessageText != null) activityMessageText.setText(message);
  }

  private int dp(int value) {
    return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
  }

  private static String safeMessage(Throwable error) {
    String message = error == null ? null : error.getMessage();
    if (message == null || message.trim().isEmpty()) return "Unknown error";
    return message.replaceAll("(?i)Bearer\\s+\\S+", "Bearer [redacted]");
  }

  @Override
  protected void onDestroy() {
    activityDestroyed = true;
    mainHandler.removeCallbacks(statusRefresh);
    executor.shutdownNow();
    super.onDestroy();
  }
}
