package com.nexapad.app.input;

import android.view.KeyEvent;

/**
 * Maps Android KeyEvent codes (TV Remote, Air Mouse, Keyboard, Gamepad) to crisp circular-node labels.
 */
public final class KeyLabelMapper {
    private KeyLabelMapper() {}

    public static String labelFor(int keyCode) {
        switch (keyCode) {
            case 0: return "+";
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: return "OK";
            case KeyEvent.KEYCODE_NUMPAD_ENTER: return "ENT";
            case KeyEvent.KEYCODE_DPAD_UP: return "UP";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "DN";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "LT";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "RT";
            case KeyEvent.KEYCODE_BACK: return "BACK";
            case KeyEvent.KEYCODE_MENU: return "MENU";
            case KeyEvent.KEYCODE_HOME: return "HOME";
            case KeyEvent.KEYCODE_SPACE: return "SPC";
            case KeyEvent.KEYCODE_TAB: return "TAB";
            case KeyEvent.KEYCODE_DEL: return "DEL";
            case KeyEvent.KEYCODE_ESCAPE: return "ESC";
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return "SHF";
            case KeyEvent.KEYCODE_CTRL_LEFT:
            case KeyEvent.KEYCODE_CTRL_RIGHT: return "CTL";
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT: return "ALT";
            case KeyEvent.KEYCODE_VOLUME_UP: return "VOL+";
            case KeyEvent.KEYCODE_VOLUME_DOWN: return "VOL-";
            case KeyEvent.KEYCODE_VOLUME_MUTE: return "MUTE";
            case KeyEvent.KEYCODE_CHANNEL_UP: return "CH+";
            case KeyEvent.KEYCODE_CHANNEL_DOWN: return "CH-";
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: return "P/P";
            case KeyEvent.KEYCODE_MEDIA_PLAY: return "PLAY";
            case KeyEvent.KEYCODE_MEDIA_PAUSE: return "PAUS";
            case KeyEvent.KEYCODE_MEDIA_STOP: return "STOP";
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: return "FF";
            case KeyEvent.KEYCODE_MEDIA_REWIND: return "RW";
            case KeyEvent.KEYCODE_PROG_RED: return "RED";
            case KeyEvent.KEYCODE_PROG_GREEN: return "GRN";
            case KeyEvent.KEYCODE_PROG_YELLOW: return "YEL";
            case KeyEvent.KEYCODE_PROG_BLUE: return "BLU";
            case KeyEvent.KEYCODE_INFO: return "INFO";
            case KeyEvent.KEYCODE_GUIDE: return "GDE";
            case KeyEvent.KEYCODE_SEARCH: return "SRCH";
            case KeyEvent.KEYCODE_BUTTON_A: return "A";
            case KeyEvent.KEYCODE_BUTTON_B: return "B";
            case KeyEvent.KEYCODE_BUTTON_X: return "X";
            case KeyEvent.KEYCODE_BUTTON_Y: return "Y";
            case KeyEvent.KEYCODE_BUTTON_L1: return "L1";
            case KeyEvent.KEYCODE_BUTTON_R1: return "R1";
            case KeyEvent.KEYCODE_BUTTON_L2: return "L2";
            case KeyEvent.KEYCODE_BUTTON_R2: return "R2";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "L3";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "R3";
            case KeyEvent.KEYCODE_BUTTON_START: return "STRT";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "SEL";
            default: break;
        }
        if (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z) {
            return String.valueOf((char) ('A' + (keyCode - KeyEvent.KEYCODE_A)));
        }
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            return String.valueOf((char) ('0' + (keyCode - KeyEvent.KEYCODE_0)));
        }
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) {
            return "N" + (keyCode - KeyEvent.KEYCODE_NUMPAD_0);
        }
        if (keyCode >= KeyEvent.KEYCODE_F1 && keyCode <= KeyEvent.KEYCODE_F12) {
            return "F" + (1 + (keyCode - KeyEvent.KEYCODE_F1));
        }
        String raw = KeyEvent.keyCodeToString(keyCode);
        if (raw.startsWith("KEYCODE_")) raw = raw.substring(8);
        return raw.length() > 4 ? raw.substring(0, 4) : raw;
    }
}
