package cz.vrprojekt.quest;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import java.io.IOException;

/**
 * Popredni sluzba, ktera drzi bezici HTTP server naživu i ve chvili,
 * kdy je hrac v prohlizeci / ve VR a tahle aplikace je na pozadi.
 */
public class ServerService extends Service {

    private static final String TAG = "ServerService";
    private static final String CHANNEL_ID = "vr_server";
    private static final int NOTIFICATION_ID = 1;

    /** Port, na kterem server bezi. -1 = neni spusteny. */
    private static volatile int activePort = -1;

    private AssetHttpServer server;

    static int getActivePort() {
        return activePort;
    }

    static void start(Context context) {
        Intent intent = new Intent(context, ServerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        // Kdyz se popredni rezim nepodari (chybejici opravneni apod.), server spustime stejne.
        try {
            startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.server_starting)));
        } catch (Exception e) {
            Log.w(TAG, "Popredni rezim se nepodaril, bezim jako bezna sluzba", e);
        }
        try {
            server = new AssetHttpServer(getAssets());
            activePort = server.start();
            updateNotification(getString(R.string.server_running, activePort));
        } catch (IOException e) {
            Log.e(TAG, "Server se nepodarilo spustit", e);
            activePort = -1;
            updateNotification(getString(R.string.server_failed));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (server != null) server.stop();
        activePort = -1;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.channel_name),
                    NotificationManager.IMPORTANCE_LOW);
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pending = PendingIntent.getActivity(this, 0, open, flags);

        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return builder
                .setContentTitle(getString(R.string.app_name))
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentIntent(pending)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        try {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification(text));
        } catch (Exception ignored) {
            // Notifikace je jen informativni - jeji selhani nesmi shodit server.
        }
    }
}
