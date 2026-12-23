package com.cmstudio.player;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.preference.PreferenceManager;

// AppCompat screens only; the player has its own dark theme, a TV is always dark
public final class AppTheme {

    static final String PREF_KEY = "appTheme";

    private AppTheme() {
    }

    static void start(final Application app) {
        apply(app);
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityStarted(@NonNull final Activity activity) {
                // the player sets its own bars
                if (activity instanceof AppCompatActivity) {
                    if (isAmoled(activity)) {
                        activity.getTheme().applyStyle(R.style.Theme_Player_OledPureBlack, true);
                    }
                    barIcons(activity);
                }
            }

            @Override
            public void onActivityCreated(@NonNull final Activity activity, @Nullable final Bundle state) {
                if (activity instanceof AppCompatActivity && isAmoled(activity)) {
                    activity.getTheme().applyStyle(R.style.Theme_Player_OledPureBlack, true);
                }
            }

            @Override
            public void onActivityResumed(@NonNull final Activity activity) {
                if (activity instanceof AppCompatActivity) {
                    catchUp(activity);
                }
            }

            @Override
            public void onActivityPaused(@NonNull final Activity activity) {
            }

            @Override
            public void onActivityStopped(@NonNull final Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull final Activity activity, @NonNull final Bundle state) {
            }

            @Override
            public void onActivityDestroyed(@NonNull final Activity activity) {
            }
        });
    }

    public static void apply(final Context context) {
        final String value = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_KEY, "phone");
        AppCompatDelegate.setDefaultNightMode(mode(value, Utils.isTvBox(context)));
    }

    private static long caughtUpAtMs;

    // a screen may come up in the wrong theme; rebuilt, but not twice within
    // seconds
    private static void catchUp(final Activity activity) {
        final int mode = mode(PreferenceManager.getDefaultSharedPreferences(activity)
                .getString(PREF_KEY, "phone"), Utils.isTvBox(activity));
        if (mode == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                || isNight(activity) == (mode == AppCompatDelegate.MODE_NIGHT_YES)) {
            return;
        }
        final long now = android.os.SystemClock.elapsedRealtime();
        if (now - caughtUpAtMs < 5_000) {
            return;
        }
        caughtUpAtMs = now;
        android.util.Log.i(Utils.TAG, "Theme out of step on " + activity.getClass().getSimpleName()
                + ", rebuilt");
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            // recreates the open screens itself
            AppCompatDelegate.setDefaultNightMode(mode);
        } else {
            activity.recreate();
        }
    }

    static int mode(@Nullable final String value, final boolean tv) {
        if (tv) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        if ("light".equals(value)) {
            return AppCompatDelegate.MODE_NIGHT_NO;
        }
        if ("dark".equals(value) || "amoled".equals(value) || value == null) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    public static boolean isAmoled(final Context context) {
        if (context == null) {
            return false;
        }
        try {
            final String value = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(PREF_KEY, "phone");
            return "amoled".equals(value);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean isNight(final Context context) {
        if (context == null) {
            return false;
        }
        try {
            final String value = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(PREF_KEY, "phone");
            if ("light".equals(value)) {
                return false;
            }
            if ("dark".equals(value) || "amoled".equals(value)) {
                return true;
            }
        } catch (Exception ignored) {
        }
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    // dark icons on a light bar, or light icons on dark/edge-to-edge surfaces
    static void barIcons(final Activity activity) {
        final Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        final boolean night = isNight(activity);
        final WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!night);
            controller.setAppearanceLightNavigationBars(!night);
        }
    }
}
