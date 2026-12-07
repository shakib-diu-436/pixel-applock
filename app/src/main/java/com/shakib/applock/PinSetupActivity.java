package com.shakib.applock;

import android.os.Bundle;
import android.view.animation.TranslateAnimation;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.shakib.applock.databinding.ActivityPinSetupBinding;

public class PinSetupActivity extends AppCompatActivity {
    public static final String EXTRA_CHANGE_PIN = "extra_change_pin";

    private enum Stage {
        VERIFY_OLD,
        ENTER_NEW,
        CONFIRM_NEW
    }

    private ActivityPinSetupBinding binding;
    private PrefManager prefs;
    private final StringBuilder currentPin = new StringBuilder();
    private ImageView[] dots;
    private Stage stage = Stage.ENTER_NEW;
    private String pendingPin = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPinSetupBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = new PrefManager(this);
        dots = new ImageView[]{binding.dot1, binding.dot2, binding.dot3, binding.dot4};

        boolean changePin = getIntent().getBooleanExtra(EXTRA_CHANGE_PIN, false);
        if (changePin && prefs.hasPin()) {
            stage = Stage.VERIFY_OLD;
        } else {
            stage = Stage.ENTER_NEW;
        }
        updateHeader();
        setupKeypad();
    }

    private void updateHeader() {
        switch (stage) {
            case VERIFY_OLD:
                binding.tvTitle.setText("Enter Current PIN");
                binding.tvSubtitle.setText("Verify your existing 4-digit PIN");
                break;
            case ENTER_NEW:
                binding.tvTitle.setText("Set a 4-digit PIN");
                binding.tvSubtitle.setText("This PIN unlocks your protected apps");
                break;
            case CONFIRM_NEW:
                binding.tvTitle.setText("Confirm PIN");
                binding.tvSubtitle.setText("Re-enter your 4-digit PIN");
                break;
        }
    }

    private void setupKeypad() {
        MaterialButton[] numButtons = new MaterialButton[]{
                binding.btn0, binding.btn1, binding.btn2, binding.btn3, binding.btn4,
                binding.btn5, binding.btn6, binding.btn7, binding.btn8, binding.btn9
        };
        for (int i = 0; i < numButtons.length; i++) {
            final String digit = String.valueOf(i);
            numButtons[i].setOnClickListener(v -> appendDigit(digit));
        }
        binding.btnBackspace.setOnClickListener(v -> {
            if (currentPin.length() > 0) {
                currentPin.deleteCharAt(currentPin.length() - 1);
                updateDots();
            }
        });
    }

    private void appendDigit(String digit) {
        if (currentPin.length() >= 4) return;
        currentPin.append(digit);
        updateDots();
        if (currentPin.length() == 4) {
            handleCompletedPin(currentPin.toString());
        }
    }

    private void handleCompletedPin(String pin) {
        if (stage == Stage.VERIFY_OLD) {
            if (prefs.verifyPin(pin)) {
                currentPin.setLength(0);
                updateDots();
                stage = Stage.ENTER_NEW;
                updateHeader();
            } else {
                shakeAndClear("Wrong current PIN");
            }
        } else if (stage == Stage.ENTER_NEW) {
            pendingPin = pin;
            currentPin.setLength(0);
            updateDots();
            stage = Stage.CONFIRM_NEW;
            updateHeader();
        } else if (stage == Stage.CONFIRM_NEW) {
            if (pin.equals(pendingPin)) {
                prefs.setPin(pin);
                LockState.setMainUnlocked(true);
                Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                pendingPin = null;
                stage = Stage.ENTER_NEW;
                updateHeader();
                shakeAndClear("PINs did not match. Try again.");
            }
        }
    }

    private void shakeAndClear(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        TranslateAnimation shake = new TranslateAnimation(-18f, 18f, 0f, 0f);
        shake.setDuration(60);
        shake.setRepeatCount(4);
        shake.setRepeatMode(TranslateAnimation.REVERSE);
        binding.llDots.startAnimation(shake);
        currentPin.setLength(0);
        updateDots();
    }

    private void updateDots() {
        for (int i = 0; i < dots.length; i++) {
            dots[i].setImageResource(
                    i < currentPin.length() ? R.drawable.pin_dot_filled : R.drawable.pin_dot_empty
            );
        }
    }
}
