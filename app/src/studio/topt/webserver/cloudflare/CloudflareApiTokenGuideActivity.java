package studio.topt.webserver.cloudflare;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import studio.topt.webserver.R;

public final class CloudflareApiTokenGuideActivity extends Activity {
    private static final String TOKEN_PAGE = "https://dash.cloudflare.com/profile/api-tokens";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("API token guide");
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(getResources().getColor(R.color.background));
            getWindow().setNavigationBarColor(getResources().getColor(R.color.background));
        }
        setContentView(R.layout.activity_cloudflare_api_token_guide);

        View back = findViewById(R.id.tokenGuideBack);
        View done = findViewById(R.id.tokenGuideDone);
        View openTokenPage = findViewById(R.id.openCloudflareTokenPage);

        back.setOnClickListener(view -> finish());
        done.setOnClickListener(view -> finish());
        openTokenPage.setOnClickListener(view -> openCloudflareTokenPage());
    }

    private void openCloudflareTokenPage() {
        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(TOKEN_PAGE));
        browserIntent.addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            startActivity(browserIntent);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(
                    this,
                    "No browser is available to open Cloudflare.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }
}
