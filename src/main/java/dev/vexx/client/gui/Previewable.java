package dev.vexx.client.gui;

import java.util.List;

/** A module with a gallery: right-click it in the menu to browse its choices as pictures. */
public interface Previewable {
    record Item(String id, String name, String description) {}

    String previewTitle();

    List<Item> previewItems();

    String previewSelected();

    void previewChoose(String id);

    /** Whether this card shows as "In use". Galleries with two kinds of card (shape and colour) mark one of each. */
    default boolean isSelected(String id) { return id.equals(previewSelected()); }

    /** True when picking a card should also switch the module on, so the choice is visible straight away. */
    default boolean enableOnChoose() { return false; }

    /** Forgets anything kept between frames to draw the cards. Called when the gallery has closed. */
    default void releasePreviews() { }

    /** Draws one item inside the given box. {@code seconds} keeps counting up, for spinning previews. */
    void drawPreview(Renderer r, Item item, float x, float y, float w, float h, float seconds);
}
