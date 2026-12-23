package com.android.launcher3.lineage.trust;

import static android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG;
import static android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Process;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.WindowManager;
import android.widget.GridLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import com.android.launcher3.LauncherAppState;
import com.android.launcher3.R;
import com.android.launcher3.icons.BitmapInfo;
import com.android.launcher3.icons.IconCache;
import com.android.launcher3.model.data.AppInfo;
import com.android.launcher3.util.Executors;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;

public final class HiddenSpaceActivity extends Activity {
    private final CancellationSignal mCancel = new CancellationSignal();
    private boolean mUnlocked;
    private boolean mResumed;
    private boolean mLoading;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (!getSystemService(KeyguardManager.class).isDeviceSecure()) {
            Toast.makeText(this, R.string.trust_apps_no_lock_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        new BiometricPrompt.Builder(this)
                .setTitle(getString(R.string.hidden_space_title))
                .setAllowedAuthenticators(BIOMETRIC_STRONG | DEVICE_CREDENTIAL)
                .build().authenticate(mCancel, getMainExecutor(),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(
                                    BiometricPrompt.AuthenticationResult result) {
                                if (isFinishing() || isDestroyed()) return;
                                mUnlocked = true;
                                loadIfReady();
                            }

                            @Override
                            public void onAuthenticationError(int code, CharSequence error) {
                                finish();
                            }
                        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        mResumed = true;
        loadIfReady();
    }

    // Device credential confirmation can complete before the activity resumes.
    private void loadIfReady() {
        if (!mUnlocked || !mResumed || mLoading || isFinishing()) return;
        if (getSystemService(KeyguardManager.class).isDeviceLocked()) {
            finish();
            return;
        }
        mLoading = true;
        Executors.MODEL_EXECUTOR.execute(this::loadApps);
    }

    // Runs on the model thread, which IconCache requires.
    private void loadApps() {
        PackageManager pm = getPackageManager();
        IconCache iconCache = LauncherAppState.getInstance(this).getIconCache();
        List<AppInfo> apps = new ArrayList<>();
        for (String pkg : AppLockHelper.getInstance(getApplicationContext()).getHiddenPackages()) {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) continue;
            ResolveInfo info = pm.resolveActivity(launch, 0);
            if (info == null || !info.activityInfo.exported) continue;
            AppInfo app = new AppInfo(launch.getComponent(), info.loadLabel(pm),
                    Process.myUserHandle(), launch);
            iconCache.getTitleAndIcon(app, false /* useLowResIcon */);
            if (TextUtils.isEmpty(app.title)) app.title = info.loadLabel(pm);
            apps.add(app);
        }
        Collator collator = Collator.getInstance();
        apps.sort((a, b) -> collator.compare(a.title.toString(), b.title.toString()));
        runOnUiThread(() -> showApps(apps));
    }

    private void showApps(List<AppInfo> apps) {
        if (isFinishing() || isDestroyed() || !mUnlocked) return;
        setContentView(R.layout.hidden_space);
        findViewById(R.id.manage_hidden).setOnClickListener(v ->
                open(new Intent(this, TrustAppsActivity.class)));
        fillGrid(apps);
        GridLayout grid = findViewById(R.id.hidden_grid);
        grid.setScaleX(0.9f);
        grid.setScaleY(0.9f);
        grid.animate().scaleX(1).scaleY(1).setDuration(180).start();
    }

    private void fillGrid(List<AppInfo> apps) {
        findViewById(R.id.empty_hidden).setVisibility(apps.isEmpty() ? View.VISIBLE : View.GONE);
        findViewById(R.id.hidden_hint).setVisibility(apps.isEmpty() ? View.GONE : View.VISIBLE);
        GridLayout grid = findViewById(R.id.hidden_grid);
        grid.removeAllViews();
        grid.setColumnCount(Math.max(1, Math.min(5,
                (getResources().getConfiguration().screenWidthDp - 32) / 78)));
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        for (AppInfo app : apps) {
            TextView tile = (TextView) getLayoutInflater().inflate(
                    R.layout.hidden_space_item, grid, false);
            tile.setText(app.title);
            Drawable icon = app.newIcon(this, BitmapInfo.FLAG_THEMED);
            icon.setBounds(0, 0, size, size);
            tile.setCompoundDrawables(null, icon, null, null);
            tile.setOnClickListener(v -> open(app.intent));
            tile.setOnLongClickListener(v -> {
                PopupMenu menu = new PopupMenu(this, v);
                menu.getMenu().add(R.string.hidden_space_unhide);
                menu.setOnMenuItemClickListener(item -> {
                    unhide(app, apps);
                    return true;
                });
                menu.show();
                return true;
            });
            grid.addView(tile, cellParams());
        }
        // Keep a partial first row aligned with the full grid.
        for (int i = apps.size(); i < grid.getColumnCount(); i++) {
            grid.addView(new View(this), cellParams());
        }
    }

    private static GridLayout.LayoutParams cellParams() {
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        return params;
    }

    private void unhide(AppInfo app, List<AppInfo> apps) {
        if (!mUnlocked || !apps.remove(app)) return;
        fillGrid(apps);
        AppLockHelper helper = AppLockHelper.getInstance(getApplicationContext());
        String pkg = app.componentName.getPackageName();
        Executors.UI_HELPER_EXECUTOR.execute(() -> {
            helper.setShouldHideApp(pkg, false);
            // AppLock applies the change asynchronously, reloading too early keeps the app hidden.
            for (int i = 0; i < 20 && helper.isPackageHidden(pkg); i++) {
                SystemClock.sleep(50);
            }
            boolean done = !helper.isPackageHidden(pkg);
            Executors.MAIN_EXECUTOR.execute(() -> {
                Toast.makeText(getApplicationContext(), done
                        ? getString(R.string.hidden_space_unhidden, app.title)
                        : getString(R.string.hidden_space_unhide_error), Toast.LENGTH_SHORT).show();
                LauncherAppState state = LauncherAppState.getInstanceNoCreate();
                if (done && state != null) state.getModel().forceReload();
            });
        });
    }

    private void open(Intent intent) {
        try {
            if (intent == null) throw new ActivityNotFoundException();
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.hidden_space_error, Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    @Override
    protected void onPause() {
        mResumed = false;
        if (mUnlocked) {
            mUnlocked = false;
            getWindow().getDecorView().setVisibility(View.INVISIBLE);
            finish();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mCancel.cancel();
        super.onDestroy();
    }
}
