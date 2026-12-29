package com.nexapad.app.core;

import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;

/**
 * Auto-detects connected USB/Bluetooth mice, TV air-remotes, keyboards, and gamepads.
 */
public final class InputDeviceWatcher implements InputManager.InputDeviceListener {
    public interface Listener {
        void onDevicesChanged(DeviceSummary summary);
    }

    public static final class DeviceSummary {
        public final boolean hasMouseOrAirRemote;
        public final boolean hasGamepad;
        public final boolean hasKeyboard;
        public final boolean hasDpad;
        public final String primaryMouseName;
        public final String badgeText;

        public DeviceSummary(boolean mouse, boolean gamepad, boolean keyboard, boolean dpad, String mouseName) {
            this.hasMouseOrAirRemote = mouse;
            this.hasGamepad = gamepad;
            this.hasKeyboard = keyboard;
            this.hasDpad = dpad;
            this.primaryMouseName = mouseName == null ? "" : mouseName;
            if (mouse) {
                this.badgeText = "Mouse / Air Remote";
            } else if (gamepad) {
                this.badgeText = "Gamepad Connected";
            } else if (keyboard) {
                this.badgeText = "Keyboard Ready";
            } else if (dpad) {
                this.badgeText = "TV Remote / D-Pad";
            } else {
                this.badgeText = "Touch Only";
            }
        }
    }

    private final InputManager inputManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Listener listener;
    private DeviceSummary current;

    public InputDeviceWatcher(Context ctx) {
        this.inputManager = (InputManager) ctx.getSystemService(Context.INPUT_SERVICE);
        this.current = scanDevices();
    }

    public void start(Listener listener) {
        this.listener = listener;
        if (inputManager != null) {
            inputManager.registerInputDeviceListener(this, handler);
        }
        current = scanDevices();
        if (listener != null) listener.onDevicesChanged(current);
    }

    public void stop() {
        if (inputManager != null) {
            try { inputManager.unregisterInputDeviceListener(this); } catch (Throwable ignored) {}
        }
        this.listener = null;
    }

    public DeviceSummary getCurrent() {
        return current;
    }

    public DeviceSummary scanDevices() {
        boolean mouse = false;
        boolean gamepad = false;
        boolean keyboard = false;
        boolean dpad = false;
        String mouseName = "";

        if (inputManager != null) {
            int[] ids = inputManager.getInputDeviceIds();
            for (int id : ids) {
                InputDevice dev = inputManager.getInputDevice(id);
                if (dev == null || dev.isVirtual()) continue;
                int sources = dev.getSources();
                if ((sources & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
                        || (sources & InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE) {
                    mouse = true;
                    if (mouseName.isEmpty()) mouseName = dev.getName();
                }
                if ((sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                        || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
                    gamepad = true;
                }
                if ((sources & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD) {
                    dpad = true;
                }
                if ((sources & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
                        && dev.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC) {
                    keyboard = true;
                }
            }
        }
        return new DeviceSummary(mouse, gamepad, keyboard, dpad, mouseName);
    }

    private void notifyChanged() {
        current = scanDevices();
        if (listener != null) listener.onDevicesChanged(current);
    }

    @Override public void onInputDeviceAdded(int deviceId) { notifyChanged(); }
    @Override public void onInputDeviceRemoved(int deviceId) { notifyChanged(); }
    @Override public void onInputDeviceChanged(int deviceId) { notifyChanged(); }
}
