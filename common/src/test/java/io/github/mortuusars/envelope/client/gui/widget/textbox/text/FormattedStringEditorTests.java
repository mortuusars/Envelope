package io.github.mortuusars.envelope.client.gui.widget.textbox.text;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.*;

class FormattedStringEditorTests {
    private final FormattedStringEditor editor = new FormattedStringEditor(text -> text.length() < 1024);

    @Test
    void acceptsKoreanCommitsAtTheStart() {
        editor.charTyped('한', 0);
        editor.charTyped('글', 0);
        assertEquals("한글", editor.getText().toString());
    }

    @Test
    void acceptsConsecutiveKoreanCommitsAfterEnglish() {
        editor.keyPressed(InputConstants.KEY_A, 0);
        editor.charTyped('a', 0);
        editor.charTyped('가', 0);
        editor.charTyped('나', 0);
        assertEquals("a가나", editor.getText().toString());
    }

    @Test
    void acceptsCommitsImmediatelyAfterEditingKeysWithoutAnotherKeyPress() {
        editor.charTyped('a', 0);
        editor.keyPressed(InputConstants.KEY_BACKSPACE, 0);
        editor.charTyped('한', 0);
        editor.charTyped('글', 0);
        assertEquals("한글", editor.getText().toString());

        editor.keyPressed(InputConstants.KEY_LEFT, 0);
        editor.charTyped('국', 0);
        editor.keyPressed(InputConstants.KEY_DELETE, 0);
        editor.charTyped('어', 0);
        editor.keyPressed(InputConstants.KEY_RETURN, 0);
        editor.charTyped('씀', 0);
        assertEquals("한국어\n씀", editor.getText().toString());
    }

    @Test
    void formattingShortcutIgnoresItsOwnCharacterButNotTheNextCommit() {
        int shortcut = Util.getPlatform() == Util.OS.OSX ? GLFW.GLFW_MOD_SUPER : GLFW.GLFW_MOD_CONTROL;
        editor.charTyped('a', 0);
        editor.keyPressed(InputConstants.KEY_A, shortcut);
        editor.keyPressed(InputConstants.KEY_1, shortcut);
        editor.charTyped('1', shortcut);
        assertEquals("a", editor.getText().toStringWithoutFormatting());
        assertEquals(Formatting.Color.BLACK, editor.getText().getFirst().formatting().color());

        editor.charTyped('한', 0);
        assertEquals("한", editor.getText().toString());
    }

    @Test
    void acceptsAltGrTextButRejectsControlCharacters() {
        editor.charTyped('@', GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT);
        editor.charTyped('\b', 0);
        assertEquals("@", editor.getText().toString());
    }
}
