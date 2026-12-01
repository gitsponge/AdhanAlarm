package islam.adhanalarm.debug;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.MediaDescription;
import android.media.browse.MediaBrowser;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import java.util.List;

import islam.adhanalarm.auto.AutoMediaService;

/**
 * Connects to the Android Auto service as Android Auto does, as an older media browser, and logs what the car
 * would list. Debug builds only, for example:
 *
 * adb shell am broadcast -a islam.adhanalarm.debug.BROWSE_AUTO -n islam.adhanalarm.dev/islam.adhanalarm.debug.AutoBrowseReceiver
 * adb logcat -d -s AdhanAlarm
 *
 * With --ez recent true it asks as the phone does after a restart, for something to resume, which the app declines.
 */
public class AutoBrowseReceiver extends BroadcastReceiver {

    private static final String TAG = "AdhanAlarm";
    private static final long WAIT_MS = 10000;

    @Override
    public void onReceive(Context context, Intent intent) {
        PendingResult pending = goAsync();
        Bundle hints = null;
        if (intent.getBooleanExtra("recent", false)) {
            hints = new Bundle();
            hints.putBoolean("android.service.media.extra.RECENT", true); // MediaBrowserService.BrowserRoot.EXTRA_RECENT, from Android 7
        }
        Handler handler = new Handler(Looper.getMainLooper());
        MediaBrowser[] browser = new MediaBrowser[1];
        Runnable done = () -> {
            handler.removeCallbacksAndMessages(null);
            browser[0].disconnect();
            pending.finish();
        };
        browser[0] = new MediaBrowser(context, new ComponentName(context, AutoMediaService.class), new MediaBrowser.ConnectionCallback() {
            @Override
            public void onConnected() {
                String root = browser[0].getRoot();
                Log.i(TAG, "Auto browse: connected, root " + root);
                browser[0].subscribe(root, new MediaBrowser.SubscriptionCallback() {
                    @Override
                    public void onChildrenLoaded(@NonNull String parentId, @NonNull List<MediaBrowser.MediaItem> children) {
                        for (MediaBrowser.MediaItem child : children) {
                            MediaDescription description = child.getDescription();
                            Log.i(TAG, "Auto browse: " + description.getMediaId() + " | " + description.getTitle() + " | " + description.getSubtitle()
                                    + (description.getIconBitmap() != null ? " | icon " + description.getIconBitmap().getWidth() + " px" : "")
                                    + (child.isPlayable() ? " | playable" : ""));
                        }
                        done.run();
                    }

                    @Override
                    public void onError(@NonNull String parentId) {
                        Log.w(TAG, "Auto browse: the list didn't load");
                        done.run();
                    }
                });
            }

            @Override
            public void onConnectionFailed() {
                Log.w(TAG, "Auto browse: turned away");
                handler.removeCallbacksAndMessages(null);
                pending.finish();
            }
        }, hints);
        browser[0].connect();
        handler.postDelayed(() -> {
            Log.w(TAG, "Auto browse: no answer in " + WAIT_MS / 1000 + " s, so the car would show nothing");
            done.run();
        }, WAIT_MS);
    }
}
