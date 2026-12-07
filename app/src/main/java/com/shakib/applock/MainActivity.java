package com.shakib.applock;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.shakib.applock.databinding.ActivityMainBinding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private PrefManager prefs;
    private AppAdapter adapter;
    private final List<AppAdapter.AppItem> allApps = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private DevicePolicyManager devicePolicyManager;
    private ComponentName adminComponent;
    private boolean navigatingInternally = false;

    private final ActivityResultLauncher<Intent> deviceAdminLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                navigatingInternally = false;
                if (devicePolicyManager != null && devicePolicyManager.isAdminActive(adminComponent)) {
                    ensureSettingsLocked();
                }
                refreshStatusUi();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = new PrefManager(this);
        devicePolicyManager = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        adminComponent = AppLockDeviceAdminReceiver.getComponentName(this);
        adapter = new AppAdapter((item, locked) -> {
            prefs.setPackageLocked(item.packageName, locked);
            updateLockedCount();
        });

        binding.rvApps.setLayoutManager(new LinearLayoutManager(this));
        binding.rvApps.setAdapter(adapter);

        setupControls();
        loadInstalledApps();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!prefs.hasPin()) {
            navigatingInternally = true;
            startActivity(new Intent(this, PinSetupActivity.class));
            return;
        }
        if (!LockState.isMainUnlocked() && !LockState.isLockScreenActive()) {
            navigatingInternally = true;
            Intent lockIntent = new Intent(this, LockActivity.class);
            lockIntent.putExtra(LockActivity.EXTRA_FOR_MAIN, true);
            lockIntent.putExtra(LockActivity.EXTRA_TARGET_PACKAGE, getPackageName());
            startActivity(lockIntent);
            return;
        }
        navigatingInternally = false;
        refreshStatusUi();
    }

    private void setupControls() {
        binding.btnChangePin.setOnClickListener(v -> {
            navigatingInternally = true;
            Intent intent = new Intent(this, PinSetupActivity.class);
            intent.putExtra(PinSetupActivity.EXTRA_CHANGE_PIN, true);
            startActivity(intent);
        });

        binding.btnEnableAccessibility.setOnClickListener(v -> {
            navigatingInternally = true;
            LockState.markPackageUnlocked("com.android.settings");
            Toast.makeText(this, "Turn on \"Pixel AppLock Guard\"", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });

        binding.switchFingerprint.setChecked(prefs.isFingerprintEnabled());
        binding.switchFingerprint.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                BiometricManager bm = BiometricManager.from(this);
                int auth = bm.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                );
                if (auth != BiometricManager.BIOMETRIC_SUCCESS) {
                    Toast.makeText(
                            this,
                            "No fingerprint enrolled in Phone Settings -> Security",
                            Toast.LENGTH_LONG
                    ).show();
                    buttonView.setChecked(false);
                    return;
                }
            }
            prefs.setFingerprintEnabled(isChecked);
        });

        binding.tvRelockValue.setText(prefs.getRelockSummary());
        binding.rowRelockTiming.setOnClickListener(v -> showRelockOptionsDialog());
        binding.btnRelockTiming.setOnClickListener(v -> showRelockOptionsDialog());
        bindPreventUninstallListener();

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void refreshStatusUi() {
        boolean accEnabled = AppLockAccessibilityService.isServiceEnabled(this);
        if (accEnabled) {
            binding.tvServiceStatus.setText("Protection: Active");
            binding.tvServiceStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_teal));
            binding.btnEnableAccessibility.setText("Settings");
        } else {
            binding.tvServiceStatus.setText("Protection: Inactive (Enable Accessibility)");
            binding.tvServiceStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber));
            binding.btnEnableAccessibility.setText("Enable");
        }

        boolean adminActive = devicePolicyManager != null && devicePolicyManager.isAdminActive(adminComponent);
        binding.switchPreventUninstall.setOnCheckedChangeListener(null);
        binding.switchPreventUninstall.setChecked(adminActive);
        bindPreventUninstallListener();
        binding.tvUninstallStatus.setText(
                adminActive
                        ? "Active: Uninstall blocked & Settings protected"
                        : "Blocks uninstall via Device Admin & protects Settings"
        );
        binding.tvUninstallStatus.setTextColor(ContextCompat.getColor(
                this, adminActive ? R.color.accent_teal : R.color.text_secondary
        ));

        binding.tvRelockValue.setText(prefs.getRelockSummary());
        updateLockedCount();
    }

    private void bindPreventUninstallListener() {
        binding.switchPreventUninstall.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                if (!devicePolicyManager.isAdminActive(adminComponent)) {
                    navigatingInternally = true;
                    Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                    intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent);
                    intent.putExtra(
                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Prevents anyone from uninstalling Pixel AppLock without your PIN or Fingerprint."
                    );
                    deviceAdminLauncher.launch(intent);
                } else {
                    ensureSettingsLocked();
                }
            } else {
                if (devicePolicyManager.isAdminActive(adminComponent)) {
                    devicePolicyManager.removeActiveAdmin(adminComponent);
                    Toast.makeText(
                            this,
                            "Uninstall protection disabled. You can now uninstall the app if needed.",
                            Toast.LENGTH_LONG
                    ).show();
                }
                refreshStatusUi();
            }
        });
    }

    private void ensureSettingsLocked() {
        String settingsPkg = "com.android.settings";
        if (!prefs.isPackageLocked(settingsPkg)) {
            prefs.setPackageLocked(settingsPkg, true);
            for (AppAdapter.AppItem item : allApps) {
                if (settingsPkg.equals(item.packageName)) {
                    item.locked = true;
                    break;
                }
            }
            applyFilter(binding.etSearch.getText() == null
                    ? "" : binding.etSearch.getText().toString());
            updateLockedCount();
        }
    }

    private void showRelockOptionsDialog() {
        final String[] labels = new String[]{
                "Immediately (on app exit)",
                "30 seconds after exit",
                "1 minute after exit",
                "5 minutes after exit",
                "Until screen turns off",
                "Custom time..."
        };
        final long[] values = new long[]{
                PrefManager.RELOCK_IMMEDIATE,
                30_000L,
                60_000L,
                300_000L,
                PrefManager.RELOCK_SCREEN_OFF,
                -2L
        };

        long current = prefs.getRelockDelayMs();
        int checked = 5;
        for (int i = 0; i < values.length - 1; i++) {
            if (values[i] == current) {
                checked = i;
                break;
            }
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle("Relock timing")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    if (which == values.length - 1) {
                        dialog.dismiss();
                        showCustomRelockDialog();
                    } else {
                        prefs.setRelockDelayMs(values[which]);
                        LockState.clearSessionOnSettingChange();
                        binding.tvRelockValue.setText(prefs.getRelockSummary());
                        dialog.dismiss();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCustomRelockDialog() {
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Enter duration (e.g. 15)");
        long currentMs = prefs.getRelockDelayMs();
        if (currentMs > 0) {
            long sec = currentMs / 1000L;
            input.setText(String.valueOf(sec % 60 == 0 ? sec / 60 : sec));
        }
        container.addView(input);

        RadioGroup unitGroup = new RadioGroup(this);
        unitGroup.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton rbSeconds = new RadioButton(this);
        rbSeconds.setText("Seconds");
        rbSeconds.setId(View.generateViewId());
        RadioButton rbMinutes = new RadioButton(this);
        rbMinutes.setText("Minutes");
        rbMinutes.setId(View.generateViewId());
        unitGroup.addView(rbSeconds);
        unitGroup.addView(rbMinutes);

        boolean defaultMinutes = currentMs > 0 && (currentMs / 1000L) % 60 == 0;
        unitGroup.check(defaultMinutes ? rbMinutes.getId() : rbSeconds.getId());
        container.addView(unitGroup);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Custom relock timer")
                .setView(container)
                .setPositiveButton("Save", (dialog, which) -> {
                    String raw = input.getText() == null ? "" : input.getText().toString().trim();
                    if (raw.isEmpty()) {
                        Toast.makeText(this, "Enter a number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        long value = Long.parseLong(raw);
                        if (value <= 0 || value > 1440) {
                            Toast.makeText(this, "Enter a value between 1 and 1440", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        long multiplier = unitGroup.getCheckedRadioButtonId() == rbMinutes.getId()
                                ? 60_000L : 1000L;
                        prefs.setRelockDelayMs(value * multiplier);
                        LockState.clearSessionOnSettingChange();
                        binding.tvRelockValue.setText(prefs.getRelockSummary());
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid number", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateLockedCount() {
        int count = prefs.getLockedPackages().size();
        binding.tvLockedCount.setText(count + " locked");
    }

    private void loadInstalledApps() {
        executor.execute(() -> {
            PackageManager pm = getPackageManager();
            Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);

            List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
            Set<String> locked = prefs.getLockedPackages();
            Map<String, AppAdapter.AppItem> unique = new HashMap<>();
            String myPkg = getPackageName();

            for (ResolveInfo info : resolved) {
                String pkg = info.activityInfo.packageName;
                if (pkg.equals(myPkg) || unique.containsKey(pkg)) {
                    continue;
                }
                String label = info.loadLabel(pm).toString();
                unique.put(pkg, new AppAdapter.AppItem(
                        label,
                        pkg,
                        info.loadIcon(pm),
                        locked.contains(pkg)
                ));
            }

            List<AppAdapter.AppItem> sorted = new ArrayList<>(unique.values());
            Collections.sort(sorted, (a, b) -> {
                if (a.locked != b.locked) {
                    return a.locked ? -1 : 1;
                }
                return a.label.compareToIgnoreCase(b.label);
            });

            runOnUiThread(() -> {
                allApps.clear();
                allApps.addAll(sorted);
                applyFilter(binding.etSearch.getText() == null
                        ? "" : binding.etSearch.getText().toString());
                updateLockedCount();
            });
        });
    }

    private void applyFilter(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            adapter.setItems(allApps);
            return;
        }
        List<AppAdapter.AppItem> filtered = new ArrayList<>();
        for (AppAdapter.AppItem item : allApps) {
            if (item.label.toLowerCase(Locale.ROOT).contains(q)
                    || item.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(item);
            }
        }
        adapter.setItems(filtered);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations() && !navigatingInternally) {
            LockState.setMainUnlocked(false);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        if (isFinishing()) {
            LockState.setMainUnlocked(false);
        }
    }
}
