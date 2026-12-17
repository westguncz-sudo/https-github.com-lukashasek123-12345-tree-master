package cz.vrprojekt.quest;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;


/**
 * Uvodni 2D panel: spusti lokalni server a otevre scenu v prohlizeci Questu,
 * kde uz funguje WebXR (tlacitko "Enter VR") i ovladani rukama.
 */
public class MainActivity extends Activity {

    /** Prohlizec v Meta Quest headsetech. */
    private static final String QUEST_BROWSER = "com.oculus.browser";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private Button openButton;
    private boolean alreadyLaunched;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        status = findViewById(R.id.status);
        openButton = findViewById(R.id.open_button);
        openButton.setEnabled(false);
        openButton.setOnClickListener(v -> openScene());

        ServerService.start(this);
        waitForServer(0);
    }

    /** Server startuje ve vlastnim vlakne, takze si pockame, az obsadi port. */
    private void waitForServer(final int attempt) {
        int port = ServerService.getActivePort();
        if (port > 0) {
            status.setText(getString(R.string.status_ready, port));
            openButton.setEnabled(true);
            if (!alreadyLaunched) {
                alreadyLaunched = true;
                openScene();
            }
            return;
        }
        if (attempt > 40) {
            status.setText(R.string.status_failed);
            return;
        }
        handler.postDelayed(() -> waitForServer(attempt + 1), 150);
    }

    private void openScene() {
        int port = ServerService.getActivePort();
        if (port <= 0) {
            Toast.makeText(this, R.string.status_failed, Toast.LENGTH_LONG).show();
            return;
        }
        Uri url = Uri.parse("http://127.0.0.1:" + port + "/index.html");
        Intent intent = new Intent(Intent.ACTION_VIEW, url);

        // V headsetu miri primo do prohlizece Questu - jen ten umi WebXR.
        if (isInstalled(QUEST_BROWSER)) {
            intent.setPackage(QUEST_BROWSER);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        try {
            startActivity(intent);
        } catch (Exception noBrowser) {
            // Zadny prohlizec s timhle balickem - zkusime vychozi.
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, url)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception stillNothing) {
                Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show();
            }
        }
    }

    private boolean isInstalled(String packageName) {
        PackageManager pm = getPackageManager();
        try {
            pm.getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
