package com.edgepanel.inject;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** Dipanggil dari Application.onCreate MiuiHome (hasil patch smali). */
public final class EdgePanelHook {
    private static final String TAG = "EdgePanel";
    private static boolean started;

    private EdgePanelHook() {}

    public static void init(Context ctx) {
        try {
            if (started || ctx == null) return;
            // hanya jalan di proses utama launcher
            if (!ctx.getPackageName().equals(Application.getProcessName())) return;
            started = true;
            final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        EdgePanelController.get(app).start();
                    } catch (Throwable t) {
                        Log.e(TAG, "start gagal", t);
                    }
                }
            }, 3000);
        } catch (Throwable t) {
            Log.e(TAG, "init gagal", t);
        }
    }
}
