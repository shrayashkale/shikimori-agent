package com.shikimori.assistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * After reboot, bring the wake word back if senpai left it on.
 * Some ROMs (Vivo included) refuse mic foreground services straight
 * from boot — WakeWordService.start swallows that, the toggle stays
 * saved, and ShikimoriHomeActivity restarts it when the app is opened.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && WakeWordService.isEnabled(ctx)) {
            WakeWordService.start(ctx);
        }
    }
}
