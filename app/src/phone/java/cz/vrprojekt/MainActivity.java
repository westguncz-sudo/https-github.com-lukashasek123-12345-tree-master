package cz.vrprojekt;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

/**
 * Varianta pro telefon a tablet: scenu vykresli primo ve WebView.
 *
 * WebView neumi WebXR, takze tady zadne stereo VR nebude - scena bezi "naplocho".
 * Rozhlizet se da tazenim prstem, pripadne gyroskopem.
 *
 * Stranku i tak bereme z lokalniho serveru na 127.0.0.1, ne z file://.
 * Duvod: z file:// by prohlizec zablokoval nacitani .glb modelu kvuli CORS
 * a stranka by nebyla "secure context".
 */
public class MainActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private TextView status;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        status = findViewById(R.id.status);
        web = findViewById(R.id.web);

        // Obrazovka nesmi behem hrani zhasnout.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        goFullscreen();

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        // Scena si velikost resi sama, zoom gesta by jen prekazela.
        settings.setBuiltInZoomControls(false);
        settings.setSupportZoom(false);

        web.setWebViewClient(new WebViewClient());
        // Bez tohohle A-Frame neziska WebGL kontext v nekterych WebView buildech.
        web.setWebChromeClient(new WebChromeClient());
        web.setBackgroundColor(0xFF101522);

        ServerService.start(this);
        waitForServer(0);
    }

    /** Server startuje ve vlastnim vlakne, tak si pockame, az obsadi port. */
    private void waitForServer(final int attempt) {
        int port = ServerService.getActivePort();
        if (port > 0) {
            status.setVisibility(View.GONE);
            web.setVisibility(View.VISIBLE);
            web.loadUrl("http://127.0.0.1:" + port + "/index.html");
            return;
        }
        if (attempt > 40) {
            status.setText(R.string.status_failed);
            return;
        }
        handler.postDelayed(() -> waitForServer(attempt + 1), 150);
    }

    private void goFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.systemBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goFullscreen();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
