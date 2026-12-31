package com.nablzz.addons;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.sdl.SDLClipboard;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Key and mouse numbers for our own screens. Minecraft 26.3 reads its input with SDL, which numbers them differently from
 * GLFW (the left mouse button is 1 instead of 0, Escape is not 256). The screens and games use the GLFW numbers, so every
 * event goes through here.
 */
public final class Input {
    private Input() {}

    public static final int LEFT = 0, RIGHT = 1, OTHER = 2;
    private static final Map<Integer, Integer> KEYS = new HashMap<>();

    static {
        KEYS.put(InputConstants.KEY_ESCAPE, 256);
        KEYS.put(InputConstants.KEY_RETURN, 257);
        KEYS.put(InputConstants.KEY_NUMPADENTER, 335);
        KEYS.put(InputConstants.KEY_BACKSPACE, 259);
        KEYS.put(InputConstants.KEY_DELETE, 261);
        KEYS.put(InputConstants.KEY_RIGHT, 262);
        KEYS.put(InputConstants.KEY_LEFT, 263);
        KEYS.put(InputConstants.KEY_DOWN, 264);
        KEYS.put(InputConstants.KEY_UP, 265);
        KEYS.put(InputConstants.KEY_PAGEUP, 266);
        KEYS.put(InputConstants.KEY_PAGEDOWN, 267);
        KEYS.put(InputConstants.KEY_HOME, 268);
        KEYS.put(InputConstants.KEY_END, 269);
        KEYS.put(InputConstants.KEY_RSHIFT, 344);
        KEYS.put(InputConstants.KEY_SPACE, 32);
        int[] letters = {InputConstants.KEY_A, InputConstants.KEY_B, InputConstants.KEY_C, InputConstants.KEY_D, InputConstants.KEY_E,
                InputConstants.KEY_F, InputConstants.KEY_G, InputConstants.KEY_H, InputConstants.KEY_I, InputConstants.KEY_J,
                InputConstants.KEY_K, InputConstants.KEY_L, InputConstants.KEY_M, InputConstants.KEY_N, InputConstants.KEY_O,
                InputConstants.KEY_P, InputConstants.KEY_Q, InputConstants.KEY_R, InputConstants.KEY_S, InputConstants.KEY_T,
                InputConstants.KEY_U, InputConstants.KEY_V, InputConstants.KEY_W, InputConstants.KEY_X, InputConstants.KEY_Y,
                InputConstants.KEY_Z};
        for (int i = 0; i < letters.length; i++) KEYS.put(letters[i], 'A' + i);
        int[] digits = {InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4,
                InputConstants.KEY_5, InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8, InputConstants.KEY_9};
        for (int i = 0; i < digits.length; i++) KEYS.put(digits[i], '0' + i);
    }

    /** The GLFW number of the key, or -1 for a key our screens do not use. */
    public static int key(KeyEvent e) {
        return KEYS.getOrDefault(e.key(), -1);
    }

    public static int button(MouseButtonEvent e) {
        return e.button() == InputConstants.MOUSE_BUTTON_LEFT ? LEFT : e.button() == InputConstants.MOUSE_BUTTON_RIGHT ? RIGHT : OTHER;
    }

    /**
     * Copies a text of any length. The game puts the text on a small fixed stack on its way to SDL, and a long report does
     * not fit there: that ended the game with an OutOfMemoryError.
     */
    public static void copy(String text) {
        if (text.length() < 4000) {
            Minecraft.getInstance().keyboardHandler.setClipboard(text);
            return;
        }
        ByteBuffer utf8 = MemoryUtil.memUTF8(text.replace("\0", ""));
        try {
            if (!SDLClipboard.SDL_SetClipboardText(utf8)) throw new IllegalStateException("the clipboard refused the text");
        } finally {
            MemoryUtil.memFree(utf8);
        }
    }
}
