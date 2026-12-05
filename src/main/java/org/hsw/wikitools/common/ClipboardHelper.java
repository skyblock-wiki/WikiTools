package org.hsw.wikitools.common;

import net.minecraft.client.Minecraft;

public class ClipboardHelper {
    public static void setClipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }
}
