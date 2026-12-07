package com.shakib.applock;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.view.animation.TranslateAnimation;
import android.widget.ImageView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.shakib.applock.databinding.ActivityLockBinding;

import java.util.concurrent.Executor;

public class LockActivity extends AppCompatActivity {
    public static final String EXTRA_TARGET_PACKAGE = "extra_target_package";
    public static final String EXTRA_FOR_MAIN = "extra_for_main";

    private ActivityLockBinding binding;
    private PrefManager prefs;
    private final StringBuilder enteredPin = new StringBuilder();
    private ImageView[] dots;

    private String targetPackage;
    private boolean forMain;
    private BiometricPrompt biometricPrompt;
    private BiometricPrompt.PromptInfo promptInfo;
    private boolean biometricPromptShowing = false;
    private boolean unlocked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LockState.setLockScreenActive(true);
        binding = ActivityLockBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = new PrefManager(this);
        dots = new ImageView[]{binding.dot1, binding.dot2, binding.dot3, binding.dot4};

        readIntent(getIntent());
        setupKeypad();
        setupBiometrics();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (forMain) {
                    finishAffinity();
                } else {
                    Intent home = new Intent(Intent.ACTION_MAIN);
                    home.addCategory(Intent.CATEGORY_HOME);
                    home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(home);
                    finishAndRemoveTask();
                }
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        enteredPin.setLength(0);
        updateDots();
        readIntent(intent);
    }

    private void readIntent(Intent intent) {
        forMain = intent.getBooleanExtra(EXTRA_FOR_MAIN, false);
        targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE);
        if (targetPackage == null) {
            targetPackage = getPackageName();
        }
        loadTargetAppUi();
    }

    private void loadTargetAppUi() {
        if (forMain) {
            binding.ivTargetIcon.setImageResource(R.drawable.ic_lock);
            binding.tvTargetApp.setText("Pixel AppLock");
            binding.tvLockHint.setText("Unlock to manage locked apps");
            return;
        }
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(targetPackage, 0);
            binding.ivTargetIcon.setImageDrawable(pm.getApplicationIcon(info));
            binding.tvTargetApp.setText(pm.getApplicationLabel(info));
        } catch (PackageManager.NameNotFoundException e) {
            binding.ivTargetIcon.setImageResource(R.drawable.ic_lock);
            binding.tvTargetApp.setText("Locked App");
        }
        binding.tvLockHint.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        binding.tvLockHint.setText("Enter PIN or use Fingerprint");
    }

    private void setupKeypad() {
        MaterialButton[] numButtons = new MaterialButton[]{
                binding.btn0, binding.btn1, binding.btn2, binding.btn3, binding.btn4,
                binding.btn5, binding.btn6, binding.btn7, binding.btn8, binding.btn9
        };
        for (int i = 0; i < numButtons.length; i++) {
            final String digit = String.valueOf(i);
            numButtons[i].setOnClickListener(v -> {
                if (enteredPin.length() >= 4) return;
                enteredPin.append(digit);
                updateDots();
                if (enteredPin.length() == 4) {
                    if (prefs.verifyPin(enteredPin.toString())) {
                        onUnlockSuccess();
                    } else {
                        onWrongPin();
                    }
                }
            });
        }
        binding.btnBackspace.setOnClickListener(v -> {
            if (enteredPin.length() > 0) {
                enteredPin.deleteCharAt(enteredPin.length() - 1);
                updateDots();
            }
        });
    }

    private void setupBiometrics() {
        BiometricManager bm = BiometricManager.from(this);
        int auth = bm.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG
                        | BiometricManager.Authenticators.BIOMETRIC_WEAK
        );
        boolean canUseBiometric = prefs.isFingerprintEnabled()
                && auth == BiometricManager.BIOMETRIC_SUCCESS;

        if (!canUseBiometric) {
            binding.btnFingerprint.setVisibility(View.INVISIBLE);
            binding.btnFingerprint.setEnabled(false);
            return;
        }

        binding.btnFingerprint.setVisibility(View.VISIBLE);
        binding.btnFingerprint.setEnabled(true);

        Executor executor = ContextCompat.getMainExecutor(this);
        biometricPrompt = new BiometricPrompt(this, executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(
                            @NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        biometricPromptShowing = false;
                        onUnlockSuccess();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        biometricPromptShowing = false;
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                    }
                });

        promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock " + binding.tvTargetApp.getText())
                .setSubtitle("Touch the fingerprint sensor")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
                .build();

        binding.btnFingerprint.setOnClickListener(v -> showFingerprintPrompt());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!unlocked && biometricPrompt != null && !biometricPromptShowing) {
            binding.getRoot().postDelayed(this::showFingerprintPrompt, 120);
        }
    }

    private void showFingerprintPrompt() {
        if (unlocked || isFinishing() || isDestroyed() || biometricPrompt == null || biometricPromptShowing) {
            return;
        }
        promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock " + binding.tvTargetApp.getText())
                .setSubtitle("Touch the fingerprint sensor")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
                .build();
        biometricPromptShowing = true;
        biometricPrompt.authenticate(promptInfo);
    }

    private void onWrongPin() {
        binding.tvLockHint.setTextColor(ContextCompat.getColor(this, R.color.accent_red));
        binding.tvLockHint.setText("Wrong PIN. Try again.");
        TranslateAnimation shake = new TranslateAnimation(-18f, 18f, 0f, 0f);
        shake.setDuration(55);
        shake.setRepeatCount(4);
        shake.setRepeatMode(TranslateAnimation.REVERSE);
        binding.llDots.startAnimation(shake);
        enteredPin.setLength(0);
        updateDots();
    }

    private void onUnlockSuccess() {
        if (unlocked) return;
        unlocked = true;
        if (forMain) {
            LockState.setMainUnlocked(true);
        } else {
            LockState.markPackageUnlocked(targetPackage);
        }
        LockState.setLockScreenActive(false);
        if (forMain) {
            finish();
        } else {
            finishAndRemoveTask();
        }
        overridePendingTransition(0, 0);
    }

    private void updateDots() {
        for (int i = 0; i < dots.length; i++) {
            dots[i].setImageResource(
                    i < enteredPin.length() ? R.drawable.pin_dot_filled : R.drawable.pin_dot_empty
            );
        }
    }

    @Override
    protected void onDestroy() {
        LockState.setLockScreenActive(false);
        super.onDestroy();
    }
}
