package dev.vexx.client.gui;

import java.util.List;

/** A module with a gallery: right-click it in the menu to browse its choices as pictures. */
public interface Previewable {
    record Item(String id, String name, String description) {}

    String previewTitle();

    List<Item> previewItems();

    String previewSelected();

    void previewChoose(String id);

    /** Draws one item inside the given box. {@code seconds} keeps counting up, for spinning previews. */
    void drawPreview(Renderer r, Item item, float x, float y, float w, float h, float seconds);
}
