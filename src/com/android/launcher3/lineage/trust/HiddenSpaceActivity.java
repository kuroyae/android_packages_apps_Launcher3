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
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.GridLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.android.launcher3.R;
import com.android.launcher3.util.Executors;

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
        Executors.UI_HELPER_EXECUTOR.execute(this::loadApps);
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = new ArrayList<>();
        for (String pkg : AppLockHelper.getInstance(getApplicationContext()).getHiddenPackages()) {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) continue;
            ResolveInfo info = pm.resolveActivity(launch, 0);
            if (info != null && info.activityInfo.exported) apps.add(info);
        }
        apps.sort(new ResolveInfo.DisplayNameComparator(pm));
        runOnUiThread(() -> showApps(apps));
    }

    private void showApps(List<ResolveInfo> apps) {
        if (isFinishing() || isDestroyed() || !mUnlocked) return;
        setContentView(R.layout.hidden_space);
        findViewById(R.id.manage_hidden).setOnClickListener(v ->
                open(new Intent(this, TrustAppsActivity.class)));
        GridLayout grid = findViewById(R.id.hidden_grid);
        grid.setColumnCount(Math.max(1, Math.min(5,
                (getResources().getConfiguration().screenWidthDp - 32) / 78)));
        if (!apps.isEmpty()) findViewById(R.id.empty_hidden).setVisibility(View.GONE);
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        for (ResolveInfo app : apps) {
            TextView tile = new TextView(this);
            tile.setText(app.loadLabel(getPackageManager()));
            tile.setGravity(Gravity.CENTER);
            tile.setLines(2);
            tile.setPadding(0, size / 3, 0, size / 3);
            Drawable icon = app.loadIcon(getPackageManager());
            icon.setBounds(0, 0, size, size);
            tile.setCompoundDrawables(null, icon, null, null);
            tile.setCompoundDrawablePadding(size / 6);
            tile.setOnClickListener(v -> open(getPackageManager()
                    .getLaunchIntentForPackage(app.activityInfo.packageName)));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            grid.addView(tile, params);
        }
        // Keep a partial first row aligned with the full grid.
        for (int i = apps.size(); i < grid.getColumnCount(); i++) {
            GridLayout.LayoutParams spacer = new GridLayout.LayoutParams();
            spacer.width = 0;
            spacer.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            grid.addView(new View(this), spacer);
        }
        grid.setScaleX(0.9f);
        grid.setScaleY(0.9f);
        grid.animate().scaleX(1).scaleY(1).setDuration(180).start();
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
