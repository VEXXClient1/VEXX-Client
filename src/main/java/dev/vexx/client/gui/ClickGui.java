package dev.vexx.client.gui;

import dev.vexx.client.core.Category;
import dev.vexx.client.core.HookDependent;
import dev.vexx.client.core.HookStatus;
import dev.vexx.client.core.Module;
import dev.vexx.client.core.ModuleManager;
import dev.vexx.client.core.Setting;
import dev.vexx.client.util.ColorUtil;
import dev.vexx.client.util.Smooth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The Vexx click GUI: categories on the left, modules in the middle, settings on the right.
 * Immediate-mode: render() draws a frame and records the clickable regions, input handlers act on them.
 * Knows nothing about Minecraft; it draws through {@link Renderer}.
 */
public final class ClickGui {
    public static final int OPEN_KEY = 344; // GLFW_KEY_RIGHT_SHIFT

    public static final float W = 580f, H = 340f, HEADER = 38f, NAV_W = 176f, MID_W = 194f;
    public static final float MOD_ROW_H = 34f, MOD_GAP = 4f, PAD = 6f;

    private record AnimKey(Object owner, String kind) {}

    private static final class Hit {
        float x, y, w, h;
        float cx, cy, cw, ch;
        BiConsumer<Float, Float> press;
        Runnable right;
    }

    private final ModuleManager modules;
    public final Setting.Num guiScale = new Setting.Num("GUI scale", "Size of the whole menu.", 1.0, 0.7, 1.6, 0.05);
    public final Setting.Mode themeSetting = new Setting.Mode("Theme", "Colour theme of the menu. Pick Custom to use your own colours.", Theme.VEXX.name(), Theme.names());
    public final Setting.Color customAccent = new Setting.Color("Accent", "Borders, highlights and switches in the Custom theme.", 0xFFB8B8C0);
    public final Setting.Color customBackground = new Setting.Color("Background", "Window background in the Custom theme.", 0xFF050505);
    public final Setting.Color customPanel = new Setting.Color("Panel", "Panel colour in the Custom theme.", 0xFF0D0D0E);

    public static final String PANELS = "Panels", COLUMNS = "Columns";
    public final Setting.Mode layout = new Setting.Mode("Layout", "Menu style: Panels (one window) or Columns (a column per category).", COLUMNS, PANELS, COLUMNS);

    private Theme theme = Theme.VEXX;
    private float curW = W, curH = H;
    private final float[] colScroll = new float[Category.values().length];
    /** What is drawn: eases towards colScroll so the wheel glides instead of jumping. */
    private final float[] colScrollVis = new float[Category.values().length];
    private final float[] colMax = new float[Category.values().length];
    private float[] colX = new float[Category.values().length];
    private float colW, colTop, colBottom;
    private Module colOpen;
    private Previewable gallery;
    /** The gallery just closed, still drawn while it fades out. */
    private Previewable leaving;
    private float galleryProgress;
    /** How long dropdowns, the colour picker, the settings card and the gallery take to open or close, in seconds. */
    public static final float OPEN_SECONDS = 0.18f;
    private final java.util.HashMap<AnimKey, float[]> tweens = new java.util.HashMap<>();
    private final java.util.HashMap<AnimKey, Integer> animFrames = new java.util.HashMap<>();
    private float galleryScroll, galleryMax;
    /** Centres of the gallery cards that are on screen, by item id. For the in-game tests. */
    public final java.util.Map<String, float[]> cardPos = new java.util.LinkedHashMap<>();
    private boolean open;
    private final Smooth openAnim = new Smooth(0f);
    private Category category = Category.values()[0];
    private Module selected;
    private final StringBuilder search = new StringBuilder();
    private boolean searchFocus;
    private boolean uiPanel;
    private float midScroll, rightScroll, midMax, rightMax;
    private Setting<?> expanded;
    private Module listening;
    private boolean listeningAlt;
    private final Map<AnimKey, Smooth> anims = new HashMap<>();
    private final Map<Setting.Color, float[]> hsv = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private BiConsumer<Float, Float> drag;
    private String tooltip;
    /** Settings areas on screen this frame; a tooltip is never drawn on top of one. */
    private final List<float[]> keepClear = new ArrayList<>();
    private float[] tooltipRect;
    /** Set for a module's description: it is docked clear of the module lists, never floated over them. */
    private float[] dockUnder;
    private float viewW, viewH;
    private final java.util.ArrayList<float[]> moduleLists = new java.util.ArrayList<>();
    private int frameNo;
    private float time;
    /** Which game hooks have run; replaced in tests. */
    public HookStatus hooks = HookStatus.GLOBAL;

    // transitions and pooled objects (nothing here allocates in a steady frame)
    private final Smooth listAnim = new Smooth(1f);
    private final Smooth panelAnim = new Smooth(1f);
    private float midScrollVis, rightScrollVis;
    private float fadeMul = 1f;
    private final List<Hit> hitPool = new ArrayList<>();
    private final Scaled scaled = new Scaled();

    // per-frame transform state
    private float dt, lastS = 1f, lastK = 1f, lastCx, lastCy, ox, oy, lmx, lmy;
    private float clipX, clipY, clipW, clipH;

    public ClickGui(ModuleManager modules) {
        this.modules = modules;
        List<Module> first = modules.inCategory(category);
        if (!first.isEmpty()) selected = first.get(0);
    }

    // ---------------------------------------------------------------- state

    /** Called when the person presses "Edit HUD layout" in the interface panel. Set by the game layer. */
    public Runnable onOpenHudEditor = () -> { };

    /** Text for the "permit this server" button, or null to hide it (set by the game layer). */
    public java.util.function.Supplier<String> permitLabel = () -> null;
    public Runnable onTogglePermit = () -> { };

    /** True while a text box or key-capture is waiting for input (so the open/close key must not close the menu). */
    public boolean isTyping() { return searchFocus || listening != null; }

    public boolean isOpen() { return open; }
    /** How far open the menu is, 0 to 1. The in-game test samples this every tick to check the animation. */
    public float openProgress() { return openAnim.get(); }

    public boolean isVisible() { return open || openAnim.get() > 0.001f; }
    public void toggle() { setOpen(!open); }

    public void setOpen(boolean on) {
        open = on;
        if (!on) {
            searchFocus = false;
            listening = null;
            drag = null;
            expanded = null;
            gallery = null;
            releaseGallery();
        }
    }

    public boolean galleryOpen() { return gallery != null; }

    /** Lets go of the preview data once no gallery is on screen. */
    private void releaseGallery() {
        if (leaving == null) return;
        leaving.releasePreviews();
        leaving = null;
        cardPos.clear();
        dev.vexx.client.visual.Scene3D.release();
    }

    /** Everything the menu itself stores (for the config file). */
    public List<Setting<?>> guiSettings() { return List.of(guiScale, themeSetting, layout, customAccent, customBackground, customPanel); }

    /** The theme in effect right now, including the user's Custom colours. */
    public Theme resolveTheme() {
        return themeSetting.get().equals(Theme.CUSTOM)
                ? Theme.custom(customAccent.get(), customBackground.get(), customPanel.get())
                : Theme.byName(themeSetting.get());
    }

    /** Where each module's switch was drawn last frame, in GUI pixels. Used by the in-game test to click it. */
    public final java.util.Map<Module, float[]> switchPos = new java.util.HashMap<>();
    public final float[] searchPos = new float[2];
    /** Where each slider track / colour row (key: the setting) and each open picker ("name#sv", "name#hue") was last drawn, as screen x, y, width, height. Used by the in-game test to use the real mouse. */
    public final java.util.Map<Object, float[]> widgetPos = new java.util.HashMap<>();
    private void recordWidget(Object key, float x, float y, float w, float h) {
        float[] p = widgetPos.computeIfAbsent(key, k -> new float[4]);
        float ss = lastS * lastK;
        p[0] = toScreenX(x); p[1] = toScreenY(y); p[2] = w * ss; p[3] = h * ss;
    }
    /** Shows one module's settings in the panel menu, as clicking its row does. */
    public void inspect(Module m) { select(m); }

    /** Opens the Interface (theme and colours) panel, as the Theme row does. */
    public void openInterfacePanel() { uiPanel = true; expanded = null; rightScroll = 0; }

    public String searchText() { return search.toString(); }
    public Module selectedModule() { return selected; }
    public Category selectedCategory() { return category; }

    // ---------------------------------------------------------------- rendering

    public void render(Renderer base, int screenW, int screenH, float mouseX, float mouseY, float deltaSeconds) {
        if (!isVisible()) return;
        dt = deltaSeconds;
        time += deltaSeconds;
        theme = resolveTheme();
        openAnim.setTarget(open ? 1f : 0f);
        openAnim.update(dt, Motion.OPEN);
        float a = openAnim.get();

        // The menu is laid out for a screen about 1000 units wide. Minecraft's own GUI scale can shrink the screen to a third of
        // that (scale 4 on a 1080p monitor is only 480 wide), so the menu scales itself to stay readable at any GUI scale.
        float s = guiScale.getFloat() * Math.min(1f, screenW / 1000f);
        float k = 0.94f + 0.06f * (1f - (1f - a) * (1f - a));
        lastS = s;
        lastK = k;
        lastCx = screenW / 2f;
        lastCy = screenH / 2f;
        lmx = ((mouseX - lastCx) / k + lastCx) / s;
        lmy = ((mouseY - lastCy) / k + lastCy) / s;
        float lw = screenW / s, lh = screenH / s;
        boolean cols = layout.get().equals(COLUMNS);
        curW = cols ? lw : W;
        curH = cols ? lh : H;
        ox = cols ? 0f : (lw - W) / 2f;
        oy = cols ? 0f : (lh - H) / 2f;

        Renderer r = scaled.set(base, s, k, lastCx, lastCy, a);
        hitPool.addAll(hits);
        hits.clear();
        listAnim.setTarget(1f);
        listAnim.update(dt, Motion.LIST);
        panelAnim.setTarget(1f);
        panelAnim.update(dt, Motion.LIST);
        float glide = 1f - (float) Math.exp(-Motion.SCROLL * Math.max(0f, dt));
        midScrollVis += (midScroll - midScrollVis) * glide;
        rightScrollVis += (rightScroll - rightScrollVis) * glide;
        if (Math.abs(midScroll - midScrollVis) < 0.05f) midScrollVis = midScroll;
        if (Math.abs(rightScroll - rightScrollVis) < 0.05f) rightScrollVis = rightScroll;
        tooltip = null;
        tooltipRect = null;
        dockUnder = null;
        viewW = lw;
        viewH = lh;
        keepClear.clear();
        moduleLists.clear();
        frameNo++;
        clipX = ox;
        clipY = oy;
        clipW = curW;
        clipH = curH;

        if (cols) {
            drawColumns(r, lw, lh);
            drawGallery(r);
            drawTooltip(r);
            return;
        }
        // the world stays visible around and, faintly, through the window
        Ui.panel(r, ox, oy, W, H, 12, ColorUtil.mulAlpha(theme.background(), 0.94f), theme.outline());

        drawHeader(r);
        float by = oy + HEADER, ch = H - HEADER - PAD;
        drawNav(r, by, ch);
        drawModules(r, by, ch);
        drawSettings(r, by, ch);
        drawGallery(r);
        drawTooltip(r);
    }

    private void drawHeader(Renderer r) {
        r.drawImage("mark", ox + 10, oy + 6, 26, 26, 1f);
        r.strokeRoundRect(ox + 10, oy + 6, 26, 26, 6, 1f, theme.outline());
        float lh = r.lineHeight(1.1f);
        r.drawText("VEXX CLIENT", ox + 42, oy + (HEADER - lh) / 2f, theme.text(), 1.1f);
        r.drawText("v1.0.0", ox + 42 + r.textWidth("VEXX CLIENT", 1.1f) + 8, oy + (HEADER - r.lineHeight(0.75f)) / 2f + 1,
                theme.textDim(), 0.75f);

        float sx = ox + W - 196, sy = oy + 7, sw = 186, sh = 24;
        r.fillRoundRect(sx, sy, sw, sh, 7, theme.panelAlt());
        r.strokeRoundRect(sx, sy, sw, sh, 7, 1f, searchFocus ? theme.accent() : theme.outline());
        String shown = search.length() == 0 && !searchFocus ? "Search modules" : search.toString();
        int col = search.length() == 0 ? theme.textDim() : theme.text();
        r.drawText(shown, sx + 9, sy + (sh - r.lineHeight(0.9f)) / 2f, col, 0.9f);
        if (searchFocus && (int) (time * 2) % 2 == 0) {
            float cx = sx + 9 + (search.length() == 0 ? 0 : r.textWidth(search.toString(), 0.9f)) + 1;
            r.fillRoundRect(cx, sy + 6, 1, sh - 12, 0, theme.text());
        }
        searchPos[0] = toScreenX(sx + sw / 2f); searchPos[1] = toScreenY(sy + sh / 2f);
        addHit(sx, sy, sw, sh, (mx, my) -> searchFocus = true, null);

        float bx = sx - 66, bw = 58;
        boolean hb = hov(bx, sy, bw, sh);
        r.fillRoundRect(bx, sy, bw, sh, 7, uiPanel ? ColorUtil.mulAlpha(theme.accent(), 0.25f) : hb ? theme.hover() : theme.panelAlt());
        r.strokeRoundRect(bx, sy, bw, sh, 7, 1f, uiPanel ? theme.accent() : theme.outline());
        String bt = "Theme";
        r.drawText(bt, bx + (bw - r.textWidth(bt, 0.88f)) / 2f, sy + (sh - r.lineHeight(0.88f)) / 2f,
                uiPanel ? theme.text() : theme.textDim(), 0.88f);
        addHit(bx, sy, bw, sh, (mx, my) -> {
            uiPanel = !uiPanel;
            expanded = null;
        }, null);
        if (hb) tooltip = "Change the theme, colours and menu size.";

        float lbw = 66, lbx = bx - lbw - 8;
        boolean hl = hov(lbx, sy, lbw, sh);
        r.fillRoundRect(lbx, sy, lbw, sh, 7, hl ? theme.hover() : theme.panelAlt());
        r.strokeRoundRect(lbx, sy, lbw, sh, 7, 1f, theme.outline());
        r.drawText("Columns", lbx + (lbw - r.textWidth("Columns", 0.88f)) / 2f, sy + (sh - r.lineHeight(0.88f)) / 2f, theme.textDim(), 0.88f);
        addHit(lbx, sy, lbw, sh, (mx, my) -> setLayout(COLUMNS), null);
        if (hl) tooltip = "Switch to the column menu.";
    }

    private void drawNav(Renderer r, float by, float ch) {
        float x = ox + PAD, w = NAV_W - PAD - 3;
        card(r, x, by, w, ch);
        float y = by + 8;
        Category[] cats = Category.values();
        int at = search.length() == 0 ? category.ordinal() : -1;
        float glide = anim("nav", "pill", Math.max(0, at), Motion.EXPAND);
        float shown = anim("nav", "pillShown", at >= 0 ? 1f : 0f, Motion.HOVER);
        r.fillRoundRect(x + 6, y + glide * 26, w - 12, 24, 7, ColorUtil.mulAlpha(theme.accent(), 0.16f * shown));
        r.strokeRoundRect(x + 6, y + glide * 26, w - 12, 24, 7, 1f, ColorUtil.mulAlpha(theme.accent(), 0.35f * shown));
        r.fillRoundRect(x + 6, y + glide * 26 + 6, 2.5f, 12, 1.2f, ColorUtil.mulAlpha(theme.accent(), shown));
        for (Category c : cats) {
            boolean sel = c == category && search.length() == 0;
            boolean hov = hov(x + 6, y, w - 12, 24);
            float t = anim(c, "nav", hov && !sel ? 1f : 0f, Motion.HOVER);
            if (t > 0.01f) r.fillRoundRect(x + 6, y, w - 12, 24, 7, ColorUtil.mulAlpha(theme.hover(), t));
            Ui.icon(r, c, x + 14, y + 7, 10, sel ? theme.text() : theme.textDim());
            float lh = r.lineHeight(0.88f);
            drawFitted(r, c.displayName, x + 29 + 2 * t, y + (24 - lh) / 2f, w - 12 - 20 - 22, 0.88f, sel ? theme.text() : theme.textDim());
            String n = String.valueOf(modules.inCategory(c).size());
            r.drawText(n, x + w - 12 - r.textWidth(n, 0.72f), y + (24 - r.lineHeight(0.72f)) / 2f, theme.textDim(), 0.72f);
            addHit(x + 6, y, w - 12, 24, (mx, my) -> selectCategory(c), null);
            y += 26;
        }

        float ty = by + ch - 84;
        boolean hov = hov(x + 6, ty, w - 12, 24);
        r.fillRoundRect(x + 6, ty, w - 12, 24, 6, hov ? theme.hover() : theme.panelAlt());
        r.drawText("Theme", x + 14, ty + (24 - r.lineHeight(0.82f)) / 2f, theme.textDim(), 0.82f);
        String tn = themeSetting.get();
        r.drawText(tn, x + w - 14 - r.textWidth(tn, 0.82f), ty + (24 - r.lineHeight(0.82f)) / 2f, theme.accent(), 0.82f);
        addHit(x + 6, ty, w - 12, 24, (mx, my) -> {
            uiPanel = true;
            expanded = null;
        }, null);
        if (hov) tooltip = "Open theme and menu settings.";

        double span = guiScale.max - guiScale.min;
        slider(r, x + 10, by + ch - 50, w - 20, "GUI scale", String.format("%.2fx", guiScale.get()),
                (float) ((guiScale.get() - guiScale.min) / span),
                t -> guiScale.set(guiScale.min + t * span), guiScale, guiScale.description);
    }

    private void drawModules(Renderer r, float by, float ch) {
        float x = ox + NAV_W + 3, w = MID_W - 6;
        card(r, x, by, w, ch);
        moduleLists.add(new float[]{x, by, w, ch});
        boolean searching = search.length() > 0;
        List<Module> list = searching ? modules.search(search.toString()) : modules.inCategory(category);
        float la = listAnim.get();
        if (la < 0.995f) r = new Fade(r, la);
        String title = searching ? "Results" : category.displayName;
        r.drawText(title, x + 12, by + 8, theme.text(), 0.9f);
        String count = list.size() + (list.size() == 1 ? " module" : " modules");
        r.drawText(count, x + w - 12 - r.textWidth(count, 0.72f), by + 10, theme.textDim(), 0.72f);

        float vy = by + 28, vh = ch - 34;
        midMax = Math.max(0, list.size() * (MOD_ROW_H + MOD_GAP) - MOD_GAP + 4 - vh);
        midScroll = Math.max(0, Math.min(midScroll, midMax));
        pushClip(r, x, vy, w, vh);
        if (list.isEmpty()) {
            r.drawText("No modules found", x + 14, vy + 10, theme.textDim(), 0.85f);
        }
        float y = vy + 2 - midScrollVis;
        int row = 0;
        for (Module m : list) {
            // each row arrives a moment after the one above it
            float in = Math.max(0f, Math.min(1f, la * 1.6f - Math.min(row++, 8) * 0.07f));
            if (y + MOD_ROW_H < vy - 2 || y > vy + vh + 2) { // off screen: no point drawing it
                y += MOD_ROW_H + MOD_GAP;
                continue;
            }
            float rx = x + 8 + (1f - in) * (1f - in) * 18f, rw = w - 16;
            boolean sel = m == selected;
            boolean hov = hov(rx, y, rw, MOD_ROW_H);
            float t = anim(m, "row", sel ? 1f : hov ? 0.6f : 0f, Motion.HOVER);
            r.fillRoundRect(rx, y, rw, MOD_ROW_H, 7, ColorUtil.lerp(theme.panelAlt(), theme.hover(), t));
            float on = anim(m, "on", m.isEnabled() ? 1f : 0f, Motion.HOVER);
            r.strokeRoundRect(rx, y, rw, MOD_ROW_H, 7, 1f, ColorUtil.lerp(sel ? theme.accentDim() : theme.outline() & 0x70FFFFFF, theme.accent(), on * 0.6f));
            boolean restricted = m.restriction != Module.Restriction.NONE;
            float nameY = y + 5;
            r.drawText(fit(r, m.name, rw - 10 - 46, 0.92f), rx + 10, nameY, theme.text(), 0.92f);
            if (restricted) {
                String tag = m.restriction == Module.Restriction.SINGLEPLAYER_ONLY ? "Singleplayer only" : "Permitted worlds only";
                r.drawText(tag, rx + 10, y + MOD_ROW_H - 6 - r.lineHeight(0.68f), theme.textDim(), 0.68f);
            } else {
                r.drawText(fit(r, m.description, rw - 10 - 46, 0.62f), rx + 10, y + MOD_ROW_H - 6 - r.lineHeight(0.62f), theme.textDim(), 0.62f);
            }
            float sx = rx + rw - 38, sy = y + (MOD_ROW_H - 14) / 2f;
            if (m.hasSwitch()) drawSwitch(r, sx, sy, on);
            else r.drawText("\u203a", sx + 10, y + (MOD_ROW_H - r.lineHeight(1.1f)) / 2f, theme.textDim(), 1.1f);
            float[] sp = switchPos.computeIfAbsent(m, k -> new float[2]);
            sp[0] = toScreenX(sx + 12); sp[1] = toScreenY(sy + 7);
            addHit(sx - 4, y, rw - (sx - 4 - rx), MOD_ROW_H, (mx, my) -> { if (m.hasSwitch()) m.toggle(); else openGallery(m); }, null);
            addHit(rx, y, sx - 4 - rx, MOD_ROW_H, (mx, my) -> select(m), () -> { select(m); openGallery(m); });
            if (hov) {
                tooltip = m.description;
                dockUnder = new float[]{ox, oy, W, H};
            }
            y += MOD_ROW_H + MOD_GAP;
        }
        popClip(r);
        scrollbar(r, "mid", x + w - 4, vy + 2, vh - 4, midScrollVis, midMax, Math.abs(midScroll - midScrollVis) > 0.3f || hov(x, vy, w, vh));
    }

    private void drawSettings(Renderer r, float by, float ch) {
        float x = ox + NAV_W + MID_W + 3, w = W - NAV_W - MID_W - PAD - 3;
        card(r, x, by, w, ch);
        keepClear.add(new float[]{x, by, w, ch});
        float pa = panelAnim.get();
        if (pa < 0.995f) r = new Fade(r, pa);
        pushClip(r, x, by + 2, w, ch - 4);
        float y = by + 10 - rightScrollVis + (1f - pa) * Motion.SLIDE;
        float start = y;
        float ix = x + 10, iw = w - 20;

        if (uiPanel) {
            y = drawUiPanel(r, ix, y, iw);
        } else if (selected == null) {
            r.drawText("Select a module", ix, y, theme.textDim(), 0.9f);
        } else {
            Module m = selected;
            r.drawText(m.name, ix, y, theme.text(), 1.1f);
            y += r.lineHeight(1.1f) + 4;
            for (String line : wrap(r, m.description, iw, 0.76f)) {
                r.drawText(line, ix, y, theme.textDim(), 0.76f);
                y += r.lineHeight(0.76f) + 1;
            }
            y = hookNote(r, m, ix, y, iw, 0.76f);
            y += 8;
            r.fillRoundRect(ix, y - 4, iw, 1, 0, theme.outline());
            y += 4;

            y = keybindRow(r, m, ix, y, iw);
            for (Setting<?> s : m.settings()) {
                if (!s.visible()) continue;
                if (s instanceof Setting.Bool b) y = boolRow(r, b, ix, y, iw);
                else if (s instanceof Setting.Num n) y = numRow(r, n, ix, y, iw);
                else if (s instanceof Setting.Mode md) y = modeRow(r, md, ix, y, iw);
                else if (s instanceof Setting.Color c) y = colorRow(r, c, ix, y, iw);
                else if (s instanceof Setting.Action ac) y = actionRow(r, ac, ix, y, iw);
            }
            if (m.settings().isEmpty()) {
                r.drawText("No extra settings.", ix, y + 2, theme.textDim(), 0.8f);
                y += 20;
            }
        }
        rightMax = Math.max(0, (y - start) + 20 - (ch - 4));
        rightScroll = Math.max(0, Math.min(rightScroll, rightMax));
        popClip(r);
        scrollbar(r, "right", x + w - 4, by + 6, ch - 12, rightScrollVis, rightMax, Math.abs(rightScroll - rightScrollVis) > 0.3f || hov(x, by, w, ch));
    }


    // ---------------------------------------------------------------- column layout

    private void setLayout(String name) {
        layout.set(name);
        uiPanel = false;
        expanded = null;
        colOpen = null;
        listening = null;
        searchFocus = false;
    }

    /** A renderer that draws nothing, used to measure how tall an expanded module will be. */
    private static final class Measure implements Renderer {
        private final Renderer d;
        Measure(Renderer d) { this.d = d; }
        @Override public void fillRoundRect(float x, float y, float w, float h, float r, int c) { }
        @Override public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int c) { }
        @Override public void drawLine(float x1, float y1, float x2, float y2, float t, int c) { }
        @Override public void fillGradientH(float x, float y, float w, float h, int l, int r) { }
        @Override public void fillGradientV(float x, float y, float w, float h, int t, int b) { }
        @Override public void drawText(String t, float x, float y, int c, float s) { }
        @Override public float textWidth(String t, float s) { return d.textWidth(t, s); }
        @Override public float lineHeight(float s) { return d.lineHeight(s); }
        @Override public void drawImage(String id, float x, float y, float w, float h, float a) { }
        @Override public void pushClip(float x, float y, float w, float h) { }
        @Override public void popClip() { }
    }

    private float moduleSettings(Renderer r, Module m, float x, float y, float w) {
        for (String line : wrap(r, m.description, w, 0.7f)) {
            r.drawText(line, x, y, theme.textDim(), 0.7f);
            y += r.lineHeight(0.7f) + 1;
        }
        y = hookNote(r, m, x, y, w, 0.7f);
        y += 6;
        y = keybindRow(r, m, x, y, w);
        for (Setting<?> st : m.settings()) {
            if (!st.visible()) continue;
            if (st instanceof Setting.Bool b) y = boolRow(r, b, x, y, w);
            else if (st instanceof Setting.Num n) y = numRow(r, n, x, y, w);
            else if (st instanceof Setting.Mode md) y = modeRow(r, md, x, y, w);
            else if (st instanceof Setting.Color c) y = colorRow(r, c, x, y, w);
            else if (st instanceof Setting.Action ac) y = actionRow(r, ac, x, y, w);
        }
        return y;
    }

    private void pill(Renderer r, float x, float y, float w, float h, String text, boolean on, Runnable click, String tip) {
        boolean hv = hov(x, y, w, h);
        r.fillRoundRect(x, y, w, h, h / 2f, on ? ColorUtil.mulAlpha(theme.accent(), 0.25f) : hv ? theme.hover() : theme.panelAlt());
        r.strokeRoundRect(x, y, w, h, h / 2f, 1f, on ? theme.accent() : theme.outline());
        r.drawText(text, x + (w - r.textWidth(text, 0.8f)) / 2f, y + (h - r.lineHeight(0.8f)) / 2f, on ? theme.text() : theme.textDim(), 0.8f);
        addHit(x, y, w, h, (mx, my) -> click.run(), null);
        if (hv && tip != null) tooltip = tip;
    }

    private void drawColumns(Renderer r, float lw, float lh) {
        r.fillRoundRect(0, 0, lw, lh, 0, ColorUtil.mulAlpha(theme.background(), 0.66f));

        // top bar
        r.drawImage("mark", 24, 12, 28, 28, 1f);
        r.strokeRoundRect(24, 12, 28, 28, 6, 1f, theme.outline());
        r.drawText("VEXX", 60, 26 - r.lineHeight(1.1f) / 2f, theme.text(), 1.1f);
        float sw = Math.min(360f, lw * 0.4f), sx = (lw - sw) / 2f, sy = 13, sh = 26;
        r.fillRoundRect(sx, sy, sw, sh, 13, theme.panelAlt());
        r.strokeRoundRect(sx, sy, sw, sh, 13, 1f, searchFocus ? theme.accent() : theme.outline());
        String shown = search.length() == 0 && !searchFocus ? "Search modules" : search.toString();
        r.drawText(shown, sx + 14, sy + (sh - r.lineHeight(0.85f)) / 2f, search.length() == 0 ? theme.textDim() : theme.text(), 0.85f);
        if (searchFocus && (int) (time * 2) % 2 == 0) {
            float cx = sx + 14 + (search.length() == 0 ? 0 : r.textWidth(search.toString(), 0.85f)) + 1;
            r.fillRoundRect(cx, sy + 6, 1, sh - 12, 0, theme.text());
        }
        searchPos[0] = toScreenX(sx + sw / 2f); searchPos[1] = toScreenY(sy + sh / 2f);
        addHit(sx, sy, sw, sh, (mx, my) -> searchFocus = true, null);
        float rx = lw - 24;
        String lt = "Layout: Columns";
        float lbw = r.textWidth(lt, 0.8f) + 26;
        pill(r, rx - lbw, 13, lbw, 26, lt, false, () -> setLayout(PANELS), "Switch to the panel menu.");
        String tt = "Theme: " + themeSetting.get();
        float tbw = r.textWidth(tt, 0.8f) + 26;
        pill(r, rx - lbw - 8 - tbw, 13, tbw, 26, tt, false, themeSetting::cycle, "Click to cycle through the themes. Settings has Custom colours.");

        // columns
        Category[] cats = Category.values();
        int n = cats.length;
        float margin = 40, gap = 14;
        colW = Math.min(190f, (lw - 2 * margin - (n - 1) * gap) / n);
        float total = n * colW + (n - 1) * gap, x0 = (lw - total) / 2f;
        colTop = 60;
        colBottom = lh - 56;
        java.util.Set<Module> match = search.length() > 0 ? new java.util.HashSet<>(modules.search(search.toString())) : null;
        for (int i = 0; i < n; i++) {
            Category c = cats[i];
            float x = x0 + i * (colW + gap);
            colX[i] = x;
            // columns glide up one after another when the menu opens
            float p = Math.max(0f, Math.min(1f, openAnim.get() * 1.8f - i * 0.1f));
            float sl = (1f - p) * (1f - p) * (1f - p) * 22f;
            colScrollVis[i] += (colScroll[i] - colScrollVis[i]) * (1f - (float) Math.exp(-Motion.SCROLL * Math.max(0f, dt)));
            if (Math.abs(colScroll[i] - colScrollVis[i]) < 0.05f) colScrollVis[i] = colScroll[i];
            List<Module> all = modules.inCategory(c);
            int on = 0;
            for (Module m : all) if (m.isEnabled()) on++;
            Ui.panel(r, x - 6, colTop - 8 + sl, colW + 12, colBottom - colTop + 12, 9, ColorUtil.mulAlpha(theme.panel(), 0.80f), ColorUtil.mulAlpha(theme.outline(), 0.75f));
            moduleLists.add(new float[]{x - 6, colTop - 8 + sl, colW + 12, colBottom - colTop + 12});
            Ui.icon(r, c, x + colW - 11, colTop + sl + 1, 10, theme.textDim());
            drawFitted(r, c.displayName, x + 2, colTop + sl, colW - 16, 1.0f, theme.text());
            String sub = on + " of " + all.size() + " on";
            r.drawText(sub, x + 2, colTop + sl + r.lineHeight(1.0f) + 1, theme.textDim(), 0.62f);
            float ly = colTop + 34 + sl;
            r.fillRoundRect(x, ly, colW, 1, 0, theme.outline());
            if (!all.isEmpty()) r.fillRoundRect(x, ly, colW * on / all.size(), 1.5f, 0, theme.accent());

            float vy = ly + 6, vh = colBottom - vy;
            pushClip(r, x - 2, vy, colW + 4, vh);
            float y = vy - colScrollVis[i];
            float start = y;
            float rowFade = listAnim.get();
            fadeMul = rowFade;
            if (rowFade < 0.995f) y += (1f - rowFade) * Motion.SLIDE;
            for (Module m : all) {
                if (match != null && !match.contains(m)) continue;
                boolean isOpen = m == colOpen;
                if (!isOpen && (y + 19 < vy - 2 || y > vy + vh + 2) && !expanding(m)) { // off screen: skip
                    y += 21;
                    continue;
                }
                float et = anim(m, "exp", isOpen ? 1f : 0f, Motion.EXPAND);
                boolean open = et > 0.002f;
                boolean hv = hov(x, y, colW, 19);
                float t = anim(m, "on", m.isEnabled() ? 1f : 0f, Motion.HOVER);
                float ht = anim(m, "hover", hv || isOpen ? 1f : 0f, Motion.HOVER);
                if (ht > 0.01f) {
                    r.fillRoundRect(x - 2, y, colW + 4, 19, 5, ColorUtil.mulAlpha(theme.hover(), 0.8f * ht * fadeMul));
                    r.fillRoundRect(x - 2, y + 9.5f - 6f * ht, 1.5f, 12f * ht, 0.75f, ColorUtil.mulAlpha(theme.accent(), ht * fadeMul));
                }
                int nameCol = ColorUtil.mulAlpha(ColorUtil.lerp(theme.textDim(), theme.text(), t), fadeMul);
                r.drawText(fit(r, m.name, colW - 44, 0.8f), x + 4 + 2f * ht, y + (19 - r.lineHeight(0.8f)) / 2f, nameCol, 0.8f);
                float swx = x + colW - 30;
                if (m.hasSwitch()) drawSwitch(r, swx, y + 2.5f, t);
                else r.drawText("\u203a", swx + 10, y + (19 - r.lineHeight(1.1f)) / 2f, ColorUtil.mulAlpha(theme.textDim(), fadeMul), 1.1f);
                float[] sp = switchPos.computeIfAbsent(m, k -> new float[2]);
                sp[0] = toScreenX(swx + 12); sp[1] = toScreenY(y + 9.5f);
                addHit(swx - 4, y, colW - (swx - 4 - x), 19, (mx, my) -> { if (m.hasSwitch()) m.toggle(); else openGallery(m); }, null);
                addHit(x, y, swx - 4 - x, 19, (mx, my) -> toggleOpen(m), () -> { if (m instanceof Previewable) openGallery(m); else toggleOpen(m); });
                if (hv) {
                    tooltip = m.description + (m.restriction == Module.Restriction.NONE ? ""
                            : m.restriction == Module.Restriction.SINGLEPLAYER_ONLY ? " (Singleplayer only)" : " (Permitted worlds only)");
                    // below the columns, over the footer: every list stays readable
                    dockUnder = new float[]{(viewW - Math.min(560, viewW - 40)) / 2f, 0, Math.min(560, viewW - 40), colBottom + 6};
                }
                y += 21;
                if (open) {
                    float ix = x + 6, iw = colW - 12;
                    int hs = hits.size();
                    float end = moduleSettings(new Measure(r), m, ix, y + 6, iw);
                    while (hits.size() > hs) hits.remove(hits.size() - 1);
                    float h = end - y + 6;
                    r.pushClip(x - 1, y, colW + 2, Math.max(1f, h * et)); // opens like a drawer
                    r.fillRoundRect(x, y, colW, h, 6, theme.panelAlt());
                    r.strokeRoundRect(x, y, colW, h, 6, 1f, theme.outline());
                    int hs2 = hits.size();
                    float ease = et * et * (3f - 2f * et);
                    moduleSettings(et < 0.995f ? new Fade(r, ease) : r, m, ix, y + 6 - (1f - ease) * 5f, iw);
                    if (et < 0.95f) while (hits.size() > hs2) hits.remove(hits.size() - 1); // not clickable mid-animation
                    r.popClip();
                    keepClear.add(new float[]{x, y, colW, h * et});
                    y += (h + 4) * et;
                }
            }
            fadeMul = 1f;
            colMax[i] = Math.max(0, (y - start) + 10 - vh);
            colScroll[i] = Math.max(0, Math.min(colScroll[i], colMax[i]));
            popClip(r);
            scrollbar(r, "col" + i, x + colW + 4, vy, vh, colScrollVis[i], colMax[i], Math.abs(colScroll[i] - colScrollVis[i]) > 0.3f || hov(x - 2, vy, colW + 8, vh));
        }

        // bottom bar
        float bh = 28, by = lh - 44;
        String permit = permitLabel.get();
        String[] labels = permit == null ? new String[]{"Edit HUD", "Settings"} : new String[]{"Edit HUD", permit, "Settings"};
        float barW = 16;
        for (String l : labels) barW += r.textWidth(l, 0.8f) + 30;
        float bx = (lw - barW) / 2f;
        r.fillRoundRect(bx, by, barW, bh, bh / 2f, ColorUtil.mulAlpha(theme.panel(), 0.95f));
        r.strokeRoundRect(bx, by, barW, bh, bh / 2f, 1f, theme.outline());
        float px = bx + 8;
        for (String l : labels) {
            float w = r.textWidth(l, 0.8f) + 30;
            Runnable act = l.equals("Edit HUD") ? onOpenHudEditor : l.equals("Settings") ? () -> { uiPanel = !uiPanel; expanded = null; rightScroll = 0; } : onTogglePermit;
            pill(r, px, by + 2, w - 4, bh - 4, l, l.equals("Settings") && uiPanel, act,
                    l.equals("Edit HUD") ? "Drag HUD elements to where you want them." : l.equals("Settings") ? "Theme, colours, menu size and layout." : "Lets restricted modules run on this server. Only use servers you own or have permission to test on.");
            px += w;
        }
        r.drawText("Right Shift to close", 24, by + (bh - r.lineHeight(0.72f)) / 2f, theme.textDim(), 0.72f);
        int onAll = 0, allCount = modules.all().size();
        for (Module m : modules.all()) if (m.isEnabled()) onAll++;
        String cnt = onAll + " / " + allCount + " on";
        r.drawText(cnt, lw - 24 - r.textWidth(cnt, 0.72f), by + (bh - r.lineHeight(0.72f)) / 2f, theme.textDim(), 0.72f);

        // settings card
        float card = tween("ui-card", "open", uiPanel);
        if (uiPanel || card > 0.001f) {
            int firstHit = hits.size();
            if (card < 0.995f) r = new Fade(r, card);
            float cw = 320, cx = (lw - cw) / 2f, cy = colTop + 4 + (1f - card) * 2f * Motion.SLIDE, chh = by - 10 - cy;
            Ui.panel(r, cx, cy, cw, chh, 10, theme.panel(), theme.accentDim());
            addHit(cx, cy, cw, chh, (mx, my) -> { }, null); // swallow clicks on the card
            pushClip(r, cx, cy + 2, cw, chh - 4);
            float y = cy + 12 - rightScroll, start = y;
            y = drawUiPanel(r, cx + 14, y, cw - 28);
            rightMax = Math.max(0, (y - start) + 16 - (chh - 4));
            rightScroll = Math.max(0, Math.min(rightScroll, rightMax));
            popClip(r);
            // a card on its way out catches no clicks and raises no tooltips
            if (!uiPanel) { while (hits.size() > firstHit) hits.remove(hits.size() - 1); tooltip = null; }
            else keepClear.add(new float[]{cx, cy, cw, chh});
        }
    }

    private void toggleOpen(Module m) {
        colOpen = colOpen == m ? null : m;
        expanded = null;
        listening = null;
    }


    // ---------------------------------------------------------------- gallery

    /** Opens a module's moving preview pictures (what right-clicking its row does). */
    public void openGallery(Module m) {
        if (!(m instanceof Previewable p)) return;
        if (leaving != null && leaving != p) releaseGallery();
        gallery = p;
        galleryScroll = 0;
        galleryProgress = 0f;
        expanded = null;
        listening = null;
        searchFocus = false;
    }

    private void drawGallery(Renderer r) {
        if (gallery != null) leaving = gallery;
        float step = Math.min(dt, 0.05f) / OPEN_SECONDS;
        galleryProgress = gallery != null ? Math.min(1f, galleryProgress + step) : Math.max(0f, galleryProgress - step);
        float ga = smooth(galleryProgress);
        if (gallery == null && (ga <= 0f || leaving == null)) { releaseGallery(); return; }
        Previewable g = leaving;
        boolean live = gallery != null;
        int firstHit = hits.size();
        if (ga < 0.995f) r = new Fade(r, ga);
        // the rows behind the gallery must not keep showing their tooltips over it
        if (live) { tooltip = null; keepClear.clear(); }
        List<Previewable.Item> items = g.previewItems();
        r.fillRoundRect(ox, oy, curW, curH, layout.get().equals(COLUMNS) ? 0 : 10, 0xC0000000);
        addHit(ox, oy, curW, curH, (mx, my) -> gallery = null, null); // clicking outside the card closes it

        int cols = 4;
        float gap = 8, titleH = 34;
        float cw = Math.max(86f, Math.min(150f, (Math.min(curW - 40, 760f) - gap * (cols + 1)) / cols));
        float ch = cw * 1.22f;
        float cardW = cols * cw + (cols + 1) * gap;
        int rows = (items.size() + cols - 1) / cols;
        float full = titleH + rows * (ch + gap) + gap;
        float cardH = Math.min(curH - 24, full);
        float cx = ox + (curW - cardW) / 2f, cy = oy + (curH - cardH) / 2f + (1f - ga) * 2f * Motion.SLIDE;
        Ui.panel(r, cx, cy, cardW, cardH, 10, theme.panel(), theme.accentDim());
        addHit(cx, cy, cardW, cardH, (mx, my) -> { }, null);

        r.drawText(g.previewTitle(), cx + 14, cy + 11, theme.text(), 1.0f);
        String hint = "Click one to use it   -   Esc to close";
        r.drawText(hint, cx + cardW - 40 - r.textWidth(hint, 0.7f), cy + 13, theme.textDim(), 0.7f);
        boolean hx = hov(cx + cardW - 28, cy + 8, 20, 20);
        r.fillRoundRect(cx + cardW - 28, cy + 8, 20, 20, 6, hx ? theme.hover() : theme.panelAlt());
        r.drawText("x", cx + cardW - 28 + (20 - r.textWidth("x", 0.85f)) / 2f, cy + 8 + (20 - r.lineHeight(0.85f)) / 2f, theme.textDim(), 0.85f);
        addHit(cx + cardW - 28, cy + 8, 20, 20, (mx, my) -> gallery = null, null);

        float vy = cy + titleH, vh = cardH - titleH - 4;
        galleryMax = Math.max(0, full - titleH - vh);
        galleryScroll = Math.max(0, Math.min(galleryScroll, galleryMax));
        pushClip(r, cx, vy, cardW, vh);
        cardPos.clear();
        for (int i = 0; i < items.size(); i++) {
            Previewable.Item it = items.get(i);
            float x = cx + gap + (i % cols) * (cw + gap), y = vy + gap - galleryScroll + (i / cols) * (ch + gap);
            if (y + ch < vy || y > vy + vh) continue; // not on screen: skip the expensive 3D picture
            boolean sel = g.isSelected(it.id());
            if (live && y + ch * 0.4f > vy && y + ch * 0.4f < vy + vh) cardPos.put(it.id(), new float[]{toScreenX(x + cw / 2f), toScreenY(y + ch * 0.4f)});
            boolean hv = hov(x, y, cw, ch);
            float t = anim(it, "cell", sel ? 1f : hv ? 0.6f : 0f, Motion.HOVER);
            r.fillRoundRect(x, y, cw, ch, 8, ColorUtil.lerp(theme.panelAlt(), theme.hover(), t));
            r.strokeRoundRect(x, y, cw, ch, 8, sel ? 1.6f : 1f, sel ? theme.accent() : theme.outline());
            g.drawPreview(r, it, x + 4, y + 4, cw - 8, ch - 30, time);
            r.drawText(fit(r, it.name(), cw - 12, 0.8f), x + (cw - Math.min(cw - 12, r.textWidth(it.name(), 0.8f))) / 2f,
                    y + ch - 22, sel ? theme.text() : theme.textDim(), 0.8f);
            if (sel) r.drawText("In use", x + (cw - r.textWidth("In use", 0.62f)) / 2f, y + ch - 11, theme.accent(), 0.62f);
            addHit(x, y, cw, ch, (mx, my) -> {
                g.previewChoose(it.id());
                if (g.enableOnChoose() && g instanceof Module chosen) chosen.setEnabled(true);
            }, null);
            if (hv) tooltip = it.description();
        }
        popClip(r);
        // a gallery that is fading out must not catch clicks
        if (!live) while (hits.size() > firstHit) hits.remove(hits.size() - 1);
    }

    // ---------------------------------------------------------------- setting rows

    private float keybindRow(Renderer r, Module m, float x, float y, float w) {
        y = keyRow(r, m, false, "Keybind", x, y, w);
        if (m.altKeyLabel() != null) y = keyRow(r, m, true, m.altKeyLabel(), x, y, w);
        return y;
    }

    private float keyRow(Renderer r, Module m, boolean alt, String caption, float x, float y, float w) {
        boolean listen = listening == m && listeningAlt == alt;
        String label = listen ? "Press a key..." : keyName(alt ? m.altKeybind() : m.keybind());
        float bw = Math.max(54, r.textWidth(label, 0.8f) + 18);
        r.drawText(caption, x, y + (24 - r.lineHeight(0.85f)) / 2f, theme.text(), 0.85f);
        r.fillRoundRect(x + w - bw, y + 2, bw, 20, 6, theme.panelAlt());
        r.strokeRoundRect(x + w - bw, y + 2, bw, 20, 6, 1f, listen ? theme.accent() : theme.outline());
        r.drawText(label, x + w - bw + (bw - r.textWidth(label, 0.8f)) / 2f, y + 2 + (20 - r.lineHeight(0.8f)) / 2f,
                listen ? theme.accent() : theme.textDim(), 0.8f);
        addHit(x + w - bw, y + 2, bw, 20, (mx, my) -> { listening = m; listeningAlt = alt; },
                () -> { if (alt) m.setAltKeybind(-1); else m.setKeybind(-1); });
        if (hov(x, y, w, 24)) tooltip = "Click to set a key. Right-click to clear.";
        return y + 28;
    }

    /** A caption with its buttons underneath, wrapped to the width available. */
    private float actionRow(Renderer r, Setting.Action a, float x, float y, float w) {
        r.drawText(a.name, x, y + 3, theme.textDim(), 0.72f);
        if (hov(x, y, w, 12)) tooltip = a.description;
        y += 14;
        float bx = x;
        for (int i = 0; i < a.buttons.size(); i++) {
            String label = a.buttons.get(i);
            float bw = Math.min(w, r.textWidth(label, 0.72f) + 14);
            if (bx + bw > x + w + 0.5f) {
                bx = x;
                y += 19;
            }
            int button = i;
            pill(r, bx, y, bw, 16, label, false, () -> a.press(button), a.description);
            float[] p = widgetPos.computeIfAbsent(a.name + "#" + label, k -> new float[4]);
            p[0] = toScreenX(bx); p[1] = toScreenY(y); p[2] = bw * lastS * lastK; p[3] = 16 * lastS * lastK;
            bx += bw + 4;
        }
        return y + 22;
    }

    private float boolRow(Renderer r, Setting.Bool b, float x, float y, float w) {
        r.drawText(b.name, x, y + (24 - r.lineHeight(0.85f)) / 2f, theme.text(), 0.85f);
        drawSwitch(r, x + w - 28, y + 5, anim(b, "on", b.get() ? 1f : 0f, Motion.HOVER));
        addHit(x, y, w, 24, (mx, my) -> b.set(!b.get()), null);
        if (hov(x, y, w, 24)) tooltip = b.description;
        return y + 28;
    }

    private float numRow(Renderer r, Setting.Num n, float x, float y, float w) {
        double span = n.max - n.min;
        String v = n.step >= 1 ? String.valueOf(n.getInt()) : String.format("%.2f", n.get());
        slider(r, x, y, w, n.name, v, (float) ((n.get() - n.min) / span), t -> n.set(n.min + t * span), n, n.description);
        return y + 42;
    }

    private float modeRow(Renderer r, Setting.Mode md, float x, float y, float w) {
        boolean open = expanded == md;
        r.drawText(md.name, x, y + (24 - r.lineHeight(0.85f)) / 2f, theme.text(), 0.85f);
        recordWidget(md, x + w / 2f, y + 12, w, 24);
        float bw = Math.max(70, r.textWidth(md.get(), 0.8f) + 26);
        r.fillRoundRect(x + w - bw, y + 2, bw, 20, 6, theme.panelAlt());
        r.strokeRoundRect(x + w - bw, y + 2, bw, 20, 6, 1f, open ? theme.accent() : theme.outline());
        r.drawText(md.get(), x + w - bw + 8, y + 2 + (20 - r.lineHeight(0.8f)) / 2f, theme.accent(), 0.8f);
        r.drawText(open ? "^" : "v", x + w - 14, y + 2 + (20 - r.lineHeight(0.7f)) / 2f, theme.textDim(), 0.7f);
        addHit(x, y, w, 24, (mx, my) -> expanded = open ? null : md, null);
        if (hov(x, y, w, 24)) tooltip = md.description;
        y += 28;
        float t = tween(md, "drop", open);
        if (open || t > 0.01f) {
            float oh = md.options.size() * 22 + 6;
            int firstHit = hits.size();
            float top = y;
            r.pushClip(x - 1, y - 3, w + 2, Math.max(1f, (oh + 2) * t));
            if (t < 0.995f) r = new Fade(r, t);
            r.fillRoundRect(x, y - 2, w, oh, 7, theme.panelAlt());
            r.strokeRoundRect(x, y - 2, w, oh, 7, 1f, theme.outline());
            float oy2 = y + 1;
            for (String opt : md.options) {
                boolean cur = opt.equals(md.get());
                boolean hov = hov(x + 3, oy2, w - 6, 22);
                if (cur || hov) r.fillRoundRect(x + 3, oy2, w - 6, 22, 5, cur ? ColorUtil.mulAlpha(theme.accent(), 0.22f) : theme.hover());
                r.drawText(opt, x + 12, oy2 + (22 - r.lineHeight(0.82f)) / 2f, cur ? theme.text() : theme.textDim(), 0.82f);
                addHit(x + 3, oy2, w - 6, 22, (mx, my) -> {
                    md.set(opt);
                    expanded = null;
                }, null);
                oy2 += 22;
            }
            r.popClip();
            if (!open || t < 0.6f) while (hits.size() > firstHit) hits.remove(hits.size() - 1);
            y = top + (oh + 2) * t;
        }
        return y;
    }

    private float colorRow(Renderer r, Setting.Color c, float x, float y, float w) {
        boolean open = expanded == c;
        r.drawText(c.name, x, y + (24 - r.lineHeight(0.85f)) / 2f, theme.text(), 0.85f);
        recordWidget(c, x + w / 2f, y + 12, w, 24);
        r.fillRoundRect(x + w - 36, y + 4, 36, 16, 5, ColorUtil.withAlpha(c.get(), 255));
        r.strokeRoundRect(x + w - 36, y + 4, 36, 16, 5, 1f, open ? theme.accent() : theme.outline());
        addHit(x, y, w, 24, (mx, my) -> {
            if (open) {
                expanded = null;
            } else {
                expanded = c;
                hsv.put(c, ColorUtil.toHsv(c.get()));
            }
        }, null);
        if (hov(x, y, w, 24)) tooltip = c.description;
        y += 28;
        float t = tween(c, "pick", open);
        if (open || t > 0.001f) {
            float full = 72 + 8 + 12 + 8 + 18, top = y;
            int firstHit = hits.size();
            r.pushClip(x - 5, y - 5, w + 10, Math.max(1f, (full + 5) * t));
            if (t < 0.995f) r = new Fade(r, t);
            float[] hv = hsv.computeIfAbsent(c, k -> ColorUtil.toHsv(k.get()));
            float sh = 72, sw = w;
            int hue = ColorUtil.fromHsv(hv[0], 1f, 1f, 255);
            r.pushClip(x, y, sw, sh);
            r.fillGradientH(x, y, sw, sh, 0xFFFFFFFF, hue);
            r.fillGradientV(x, y, sw, sh, 0x00000000, 0xFF000000);
            r.popClip();
            r.strokeRoundRect(x, y, sw, sh, 3, 1f, theme.outline());
            float px = x + hv[1] * sw, py = y + (1f - hv[2]) * sh;
            r.strokeRoundRect(px - 4, py - 4, 8, 8, 4, 1.5f, 0xFFFFFFFF);
            final float svY = y;
            recordWidget(c.name + "#sv", x, y, sw, sh);
            addHit(x, y, sw, sh, (mx, my) -> {
                float sx0 = toScreenX(x), sy0 = toScreenY(svY), ss = lastS * lastK;
                BiConsumer<Float, Float> upd = (ax, ay) -> {
                    hv[1] = ColorUtil.clamp01((ax - sx0) / (sw * ss));
                    hv[2] = 1f - ColorUtil.clamp01((ay - sy0) / (sh * ss));
                    c.set(ColorUtil.fromHsv(hv[0], hv[1], hv[2], ColorUtil.a(c.get())));
                };
                upd.accept(mx, my);
                drag = upd;
            }, null);
            y += sh + 8;

            float hh = 12;
            float seg = sw / 6f;
            for (int i = 0; i < 6; i++) {
                r.fillGradientH(x + seg * i, y, seg + 0.5f, hh,
                        ColorUtil.fromHsv(i / 6f, 1f, 1f, 255), ColorUtil.fromHsv((i + 1) / 6f, 1f, 1f, 255));
            }
            r.strokeRoundRect(x, y, sw, hh, 3, 1f, theme.outline());
            float hx = x + hv[0] * sw;
            r.fillRoundRect(hx - 2, y - 2, 4, hh + 4, 2, 0xFFFFFFFF);
            final float hueY = y;
            recordWidget(c.name + "#hue", x, y, sw, hh);
            addHit(x, y - 3, sw, hh + 6, (mx, my) -> {
                float sx0 = toScreenX(x), ss = lastS * lastK;
                BiConsumer<Float, Float> upd = (ax, ay) -> {
                    hv[0] = Math.min(0.999f, ColorUtil.clamp01((ax - sx0) / (sw * ss)));
                    c.set(ColorUtil.fromHsv(hv[0], hv[1], hv[2], ColorUtil.a(c.get())));
                };
                upd.accept(mx, my);
                drag = upd;
            }, null);
            y += hh + 8;
            String hex = String.format("#%06X", c.get() & 0xFFFFFF);
            r.drawText(hex, x, y, theme.textDim(), 0.78f);
            r.popClip();
            if (!open || t < 0.6f) while (hits.size() > firstHit) hits.remove(hits.size() - 1);
            y = top + full * t;
        }
        return y;
    }

    private float drawUiPanel(Renderer r, float x, float y, float w) {
        r.drawText("Interface", x, y, theme.text(), 1.1f);
        y += r.lineHeight(1.1f) + 4;
        for (String line : wrap(r, "Change the theme and size of this menu. Pick Custom to choose your own colours.", w, 0.76f)) {
            r.drawText(line, x, y, theme.textDim(), 0.76f);
            y += r.lineHeight(0.76f) + 1;
        }
        y += 8;
        r.fillRoundRect(x, y - 4, w, 1, 0, theme.outline());
        y += 4;
        y = modeRow(r, themeSetting, x, y, w);
        if (themeSetting.get().equals(Theme.CUSTOM)) {
            y = colorRow(r, customAccent, x, y, w);
            y = colorRow(r, customBackground, x, y, w);
            y = colorRow(r, customPanel, x, y, w);
        }
        y = numRow(r, guiScale, x, y, w);
        boolean hv2 = hov(x, y, w, 26);
        r.fillRoundRect(x, y, w, 26, 7, hv2 ? theme.hover() : theme.panelAlt());
        r.strokeRoundRect(x, y, w, 26, 7, 1f, theme.outline());
        String he = "Edit HUD layout";
        r.drawText(he, x + (w - r.textWidth(he, 0.85f)) / 2f, y + (26 - r.lineHeight(0.85f)) / 2f, theme.text(), 0.85f);
        addHit(x, y, w, 26, (mx, my) -> onOpenHudEditor.run(), null);
        if (hv2) tooltip = "Drag HUD elements to where you want them.";
        y += 32;
        String pl = permitLabel.get();
        if (pl != null) {
            boolean hp = hov(x, y, w, 26);
            r.fillRoundRect(x, y, w, 26, 7, hp ? theme.hover() : theme.panelAlt());
            r.strokeRoundRect(x, y, w, 26, 7, 1f, theme.outline());
            r.drawText(pl, x + (w - r.textWidth(pl, 0.85f)) / 2f, y + (26 - r.lineHeight(0.85f)) / 2f, theme.text(), 0.85f);
            addHit(x, y, w, 26, (mx, my) -> onTogglePermit.run(), null);
            if (hp) tooltip = "Lets restricted modules run on this server. Only use servers you own or have permission to test on.";
            y += 32;
        }
        boolean hov = hov(x, y, w, 26);
        r.fillRoundRect(x, y, w, 26, 7, hov ? theme.hover() : theme.panelAlt());
        r.strokeRoundRect(x, y, w, 26, 7, 1f, theme.outline());
        String t = "Reset interface";
        r.drawText(t, x + (w - r.textWidth(t, 0.85f)) / 2f, y + (26 - r.lineHeight(0.85f)) / 2f, theme.text(), 0.85f);
        addHit(x, y, w, 26, (mx, my) -> {
            for (Setting<?> st : guiSettings()) if (st != layout) st.reset(); // keep the chosen layout
            expanded = null;
        }, null);
        if (hov) tooltip = "Back to the Vexx theme, default colours and 1.00x size.";
        return y + 34;
    }

    // ---------------------------------------------------------------- widgets

    private static final int NOTE_COLOUR = 0xFFC9A35C; // muted amber

    /** A short warning under the description when the game has never called the hook this module depends on. */
    private float hookNote(Renderer r, Module m, float x, float y, float w, float scale) {
        if (!(m instanceof HookDependent d) || hooks.state(d.hook()) != HookStatus.State.MISSING) return y;
        y += 3;
        for (String line : wrap(r, "Not connected: the game has not used this feature's hook yet, so it has no effect in this build. See STATUS.md.", w, scale)) {
            r.drawText(line, x, y, NOTE_COLOUR, scale);
            y += r.lineHeight(scale) + 1;
        }
        return y;
    }

    /** A thin bar showing how far a list is scrolled. It appears while the list is in use. */
    private void scrollbar(Renderer r, String key, float x, float y, float h, float scroll, float max, boolean busy) {
        float a = anim(key, "bar", max > 0.5f && busy ? 1f : 0f, Motion.HOVER);
        if (a < 0.02f || max <= 0.5f) return;
        float thumb = Math.max(14f, h * h / (h + max)), ty = y + (h - thumb) * ColorUtil.clamp01(scroll / max);
        r.fillRoundRect(x, y, 2f, h, 1f, ColorUtil.mulAlpha(theme.outline(), 0.6f * a));
        r.fillRoundRect(x, ty, 2f, thumb, 1f, ColorUtil.mulAlpha(theme.accent(), a));
    }

    private void card(Renderer r, float x, float y, float w, float h) {
        Ui.panel(r, x, y, w, h, 8, theme.panel(), theme.outline());
    }

    private void drawSwitch(Renderer r, float x, float y, float t) {
        r.fillRoundRect(x, y, 28, 14, 7, ColorUtil.mulAlpha(ColorUtil.lerp(0xFF2B2B34, theme.accent(), t), fadeMul));
        r.strokeRoundRect(x, y, 28, 14, 7, 1f, ColorUtil.mulAlpha(ColorUtil.lerp(theme.outline(), theme.accent(), t), fadeMul));
        // the knob stretches while it travels, like a drop of water
        float stretch = 5f * 4f * t * (1f - t);
        r.fillRoundRect(x + 2 + t * 14 - stretch * t, y + 2, 10 + stretch, 10, 5, ColorUtil.mulAlpha(ColorUtil.lerp(0xFFA2A2AC, 0xFFFDFDFF, t), fadeMul));
    }

    private boolean expanding(Module m) {
        Smooth sm = anims.get(new AnimKey(m, "exp"));
        return sm != null && sm.get() > 0.002f;
    }

    private static void restart(Smooth s) {
        s.snap(0f);
        s.setTarget(1f);
    }

    private void slider(Renderer r, float x, float y, float w, String label, String value, float t,
                        Consumer<Float> set, Object key, String desc) {
        r.drawText(label, x, y, theme.text(), 0.85f);
        r.drawText(value, x + w - r.textWidth(value, 0.82f), y, theme.accent(), 0.82f);
        float ty = y + 23, th = 4;
        float grow = anim(key, "knob", hov(x - 4, y + 14, w + 8, 22) ? 1f : 0f, Motion.HOVER);
        float vis = anim(key, "slider", t, Motion.SLIDER);
        recordWidget(key, x, y + 25, w, 0);
        r.fillRoundRect(x, ty, w, th, 3, theme.panelAlt());
        r.fillRoundRect(x, ty, Math.max(th, w * vis), th, 2, theme.accent());
        float d = 9 + 2 * grow;
        r.fillRoundRect(x + w * vis - d / 2, ty + th / 2 - d / 2, d, d, d / 2, 0xFFF4F4F8);
        r.fillRoundRect(x + w * vis - 2, ty + th / 2 - 2, 4, 4, 2, theme.panel());
        addHit(x - 4, y + 14, w + 8, 22, (mx, my) -> {
            float sx0 = toScreenX(x), sw = w * lastS * lastK;
            BiConsumer<Float, Float> upd = (ax, ay) -> set.accept(ColorUtil.clamp01((ax - sx0) / sw));
            upd.accept(mx, my);
            drag = upd;
        }, null);
        if (hov(x, y, w, 34) && desc != null) tooltip = desc;
    }

    private boolean covers(float x, float y, float w, float h) {
        for (float[] a : keepClear) if (x < a[0] + a[2] && x + w > a[0] && y < a[1] + a[3] && y + h > a[1]) return true;
        return false;
    }

    private void drawTooltip(Renderer r) {
        if (tooltip == null || tooltip.isEmpty()) return;
        if (dockUnder != null) {
            drawDocked(r, dockUnder);
            return;
        }
        float maxW = 200;
        List<String> lines = wrap(r, tooltip, maxW - 16, 0.78f);
        float lh = r.lineHeight(0.78f) + 1;
        float tw = 0;
        for (String l : lines) tw = Math.max(tw, r.textWidth(l, 0.78f));
        float bw = tw + 16, bh = lines.size() * lh + 12;
        float bx = Math.min(lmx + 14, ox + curW - bw - 4), by = Math.min(lmy + 14, oy + curH - bh - 4);
        if (covers(bx, by, bw, bh)) {
            // move it beside the settings it would hide; if there is no room on either side, leave it out
            float sideY = Math.max(oy + 4, Math.min(lmy - bh / 2f, oy + curH - bh - 4));
            boolean placed = false;
            for (float[] a : keepClear) {
                for (float cand : new float[]{a[0] + a[2] + 6, a[0] - bw - 6}) {
                    if (cand >= ox + 4 && cand + bw <= ox + curW - 4 && !covers(cand, sideY, bw, bh)) { bx = cand; by = sideY; placed = true; break; }
                }
                if (placed) break;
            }
            if (!placed) return;
        }
        tooltipRect = new float[]{bx, by, bw, bh};
        r.fillRoundRect(bx, by, bw, bh, 6, theme.background());
        r.strokeRoundRect(bx, by, bw, bh, 6, 1f, theme.accent());
        float ty = by + 6;
        for (String l : lines) {
            r.drawText(l, bx + 8, ty, theme.text(), 0.78f);
            ty += lh;
        }
    }

    /** A description bar as wide as {@code at}, below it, or above it, or not at all if neither fits. */
    private void drawDocked(Renderer r, float[] at) {
        float bw = at[2];
        List<String> lines = wrap(r, tooltip, bw - 20, 0.78f);
        float lh = r.lineHeight(0.78f) + 1, bh = lines.size() * lh + 10;
        float below = at[1] + at[3] + 4, above = at[1] - bh - 4;
        float by = below + bh <= viewH - 2 ? below : above;
        if (by < 2 || lines.isEmpty()) return;
        tooltipRect = new float[]{at[0], by, bw, bh};
        r.fillRoundRect(at[0], by, bw, bh, 6, theme.background());
        r.strokeRoundRect(at[0], by, bw, bh, 6, 1f, theme.outline());
        float ty = by + 5;
        for (String l : lines) {
            r.drawText(l, at[0] + 10, ty, theme.text(), 0.78f);
            ty += lh;
        }
    }

    /** Text shrunk a little, down to 0.7, before it is ever cut short. */
    private void drawFitted(Renderer r, String text, float x, float y, float room, float scale, int colour) {
        float w = r.textWidth(text, scale);
        float s = w <= room ? scale : Math.max(0.7f, scale * room / w);
        r.drawText(fit(r, text, room, s), x, y + (r.lineHeight(scale) - r.lineHeight(s)) / 2f, colour, s);
    }

    /** Remembers the last answer for one string, so text that is drawn every frame is measured once, not every frame. */
    private static final class Memo { float w, s; String fitted; List<String> lines; }
    private final java.util.HashMap<String, Memo> fitCache = new java.util.HashMap<>(), wrapCache = new java.util.HashMap<>();

    /** Shortens text with ".." so it never runs into neighbouring elements. */
    private String fit(Renderer r, String text, float maxW, float scale) {
        Memo m = fitCache.get(text);
        if (m != null && m.w == maxW && m.s == scale) return m.fitted;
        String result = text;
        if (r.textWidth(text, scale) > maxW) {
            String t = text;
            while (t.length() > 1 && r.textWidth(t + "..", scale) > maxW) t = t.substring(0, t.length() - 1);
            result = t + "..";
        }
        if (m == null) {
            if (fitCache.size() > 512) fitCache.clear();
            m = new Memo();
            fitCache.put(text, m);
        }
        m.w = maxW; m.s = scale; m.fitted = result;
        return result;
    }

    private List<String> wrap(Renderer r, String text, float maxW, float scale) {
        Memo m = wrapCache.get(text);
        if (m != null && m.w == maxW && m.s == scale) return m.lines;
        List<String> out = wrapUncached(r, text, maxW, scale);
        if (m == null) {
            if (wrapCache.size() > 512) wrapCache.clear();
            m = new Memo();
            wrapCache.put(text, m);
        }
        m.w = maxW; m.s = scale; m.lines = out;
        return out;
    }

    private List<String> wrapUncached(Renderer r, String text, float maxW, float scale) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String test = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && r.textWidth(test, scale) > maxW) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(test);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    // ---------------------------------------------------------------- hit testing helpers

    private void pushClip(Renderer r, float x, float y, float w, float h) {
        r.pushClip(x, y, w, h);
        clipX = x;
        clipY = y;
        clipW = w;
        clipH = h;
    }

    private void popClip(Renderer r) {
        r.popClip();
        clipX = ox;
        clipY = oy;
        clipW = curW;
        clipH = curH;
    }

    private boolean hov(float x, float y, float w, float h) {
        return lmx >= x && lmx < x + w && lmy >= y && lmy < y + h
                && lmx >= clipX && lmx < clipX + clipW && lmy >= clipY && lmy < clipY + clipH;
    }

    private void addHit(float x, float y, float w, float h, BiConsumer<Float, Float> press, Runnable right) {
        Hit hit = hitPool.isEmpty() ? new Hit() : hitPool.remove(hitPool.size() - 1);
        hit.x = x;
        hit.y = y;
        hit.w = w;
        hit.h = h;
        hit.cx = clipX;
        hit.cy = clipY;
        hit.cw = clipW;
        hit.ch = clipH;
        hit.press = press;
        hit.right = right;
        hits.add(hit);
    }

    private float toScreenX(float lx) { return lastCx + (lx * lastS - lastCx) * lastK; }

    private float toScreenY(float ly) { return lastCy + (ly * lastS - lastCy) * lastK; }

    private float anim(Object owner, String kind, float target, float speed) {
        AnimKey key = new AnimKey(owner, kind);
        Smooth sm = anims.get(key);
        if (sm == null) {
            sm = new Smooth(target);
            anims.put(key, sm);
        }
        sm.setTarget(target);
        Integer seen = animFrames.put(key, frameNo);
        if (seen == null || seen != frameNo) sm.update(dt, speed);
        return sm.get();
    }

    private static float smooth(float t) { return t * t * (3f - 2f * t); }

    /** A timed open/close: eases away from rest and into place, the same length at any frame rate. */
    private float tween(Object owner, String kind, boolean open) {
        float[] s = tweens.computeIfAbsent(new AnimKey(owner, kind), k -> new float[]{open ? 1f : 0f, -1f});
        if (s[1] != frameNo) {
            s[1] = frameNo;
            float step = Math.min(dt, 0.05f) / OPEN_SECONDS;
            s[0] = open ? Math.min(1f, s[0] + step) : Math.max(0f, s[0] - step);
        }
        return smooth(s[0]);
    }

    /** Where the tooltip was last drawn (x, y, w, h), or null. */
    public float[] tooltipRect() { return tooltipRect; }
    /** True if the last tooltip was a module's description, which must stay off the module lists. */
    public boolean moduleTooltip() { return tooltipRect != null && dockUnder != null; }
    public java.util.List<float[]> moduleListAreas() { return moduleLists; }
    /** The settings areas a tooltip must stay off, as drawn in the last frame. */
    public List<float[]> keepClearAreas() { return keepClear; }
    /** Progress of the gallery's open animation, 0 to 1. */
    public float galleryOpenAmount() { return smooth(galleryProgress); }
    /** Progress of the settings card's open animation in the column menu, 0 to 1. */
    public float cardOpenAmount() { float[] s = tweens.get(new AnimKey("ui-card", "open")); return s == null ? 0f : smooth(s[0]); }

    // ---------------------------------------------------------------- selection

    public void selectCategory(Category c) {
        category = c;
        search.setLength(0);
        restart(listAnim);
        midScroll = 0;
        midScrollVis = 0;
        List<Module> l = modules.inCategory(c);
        select(l.isEmpty() ? null : l.get(0));
    }

    private void select(Module m) {
        if (selected != m || uiPanel) restart(panelAnim);
        uiPanel = false;
        selected = m;
        rightScroll = 0;
        rightScrollVis = 0;
        expanded = null;
        listening = null;
    }

    // ---------------------------------------------------------------- input

    private boolean interactive() { return open && openAnim.get() > 0.9f; }

    /** @return true if the click landed inside the menu. */
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!interactive()) return false;
        float lx = ((float) mouseX - lastCx) / lastK + lastCx;
        lx /= lastS;
        float ly = (((float) mouseY - lastCy) / lastK + lastCy) / lastS;
        if (lx < ox || lx > ox + curW || ly < oy || ly > oy + curH) return false;
        searchFocus = false;
        Module wasListening = listening;
        boolean wasAlt = listeningAlt;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (lx < h.x || lx >= h.x + h.w || ly < h.y || ly >= h.y + h.h) continue;
            if (lx < h.cx || lx >= h.cx + h.cw || ly < h.cy || ly >= h.cy + h.ch) continue;
            if (button == 0) {
                h.press.accept((float) mouseX, (float) mouseY);
            } else if (button == 1 && h.right != null) {
                h.right.run();
            } else {
                continue;
            }
            if (listening == wasListening && listeningAlt == wasAlt) listening = null;
            return true;
        }
        listening = null;
        return true;
    }

    public void mouseDragged(double mouseX, double mouseY) {
        if (drag != null) drag.accept((float) mouseX, (float) mouseY);
    }

    public void mouseReleased() { drag = null; }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!interactive()) return false;
        float lx = ((((float) mouseX - lastCx) / lastK) + lastCx) / lastS;
        float step = (float) -amount * 24f;
        if (gallery != null) {
            galleryScroll = Math.max(0, Math.min(galleryMax, galleryScroll + step));
            return true;
        }
        if (layout.get().equals(COLUMNS)) {
            if (uiPanel) {
                rightScroll = Math.max(0, Math.min(rightMax, rightScroll + step));
                return true;
            }
            for (int i = 0; i < colX.length; i++) {
                if (lx >= colX[i] && lx < colX[i] + colW) colScroll[i] = Math.max(0, Math.min(colMax[i], colScroll[i] + step));
            }
            return true;
        }
        if (lx >= ox + NAV_W && lx < ox + NAV_W + MID_W) {
            midScroll = Math.max(0, Math.min(midMax, midScroll + step));
        } else if (lx >= ox + NAV_W + MID_W) {
            rightScroll = Math.max(0, Math.min(rightMax, rightScroll + step));
        }
        return true;
    }

    /** @return true if the key was consumed. Open/close on {@link #OPEN_KEY} is handled by the caller. */
    public boolean keyPressed(int key) {
        if (!open) return false;
        if (gallery != null) {
            if (key == 256) gallery = null;
            return true;
        }
        if (listening != null) {
            if (key == 256) { /* escape cancels */ }
            else if (listeningAlt) listening.setAltKeybind(key == 259 ? -1 : key);
            else listening.setKeybind(key == 259 ? -1 : key);
            listening = null;
            return true;
        }
        if (searchFocus) {
            if (key == 259) {
                if (search.length() > 0) search.setLength(search.length() - 1);
                restart(listAnim);
                midScroll = 0;
                return true;
            }
            if (key == 256) {
                searchFocus = false;
                return true;
            }
            return false;
        }
        if (key == 256) {
            setOpen(false);
            return true;
        }
        return false;
    }

    public void charTyped(char c) {
        if (!open || !searchFocus || c < 32 || c == 127 || search.length() >= 24) return;
        search.append(c);
        restart(listAnim);
        midScroll = 0;
    }

    public static String keyName(int key) {
        if (key < 0) return "None";
        if (key >= 65 && key <= 90) return String.valueOf((char) key);
        if (key >= 48 && key <= 57) return String.valueOf((char) key);
        if (key >= 290 && key <= 301) return "F" + (key - 289);
        return switch (key) {
            case 32 -> "Space";
            case 257 -> "Enter";
            case 258 -> "Tab";
            case 262 -> "Right";
            case 263 -> "Left";
            case 264 -> "Down";
            case 265 -> "Up";
            case 340 -> "L Shift";
            case 341 -> "L Ctrl";
            case 342 -> "L Alt";
            case 344 -> "R Shift";
            case 345 -> "R Ctrl";
            case 346 -> "R Alt";
            case 96 -> "`";
            default -> "Key " + key;
        };
    }

    // ---------------------------------------------------------------- scaling wrapper

    /** Maps logical GUI coordinates to screen pixels (scale, open-pop zoom around the screen centre, fade). */
    private static final class Scaled implements Renderer {
        private Renderer d;
        private float s = 1f, k = 1f, cx, cy, alpha = 1f, f = 1f;

        Scaled set(Renderer d, float s, float k, float cx, float cy, float alpha) {
            this.d = d;
            this.s = s;
            this.k = k;
            this.cx = cx;
            this.cy = cy;
            this.alpha = alpha;
            this.f = s * k;
            return this;
        }

        private float sx(float x) { return cx + (x * s - cx) * k; }
        private float sy(float y) { return cy + (y * s - cy) * k; }
        private int c(int color) { return ColorUtil.mulAlpha(color, alpha); }

        @Override public void fillRoundRect(float x, float y, float w, float h, float r, int col) {
            d.fillRoundRect(sx(x), sy(y), w * f, h * f, r * f, c(col));
        }
        @Override public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int col) {
            d.strokeRoundRect(sx(x), sy(y), w * f, h * f, r * f, t * f, c(col));
        }
        @Override public void drawLine(float x1, float y1, float x2, float y2, float t, int col) {
            d.drawLine(sx(x1), sy(y1), sx(x2), sy(y2), t * f, c(col));
        }
        @Override public void fillQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int col) {
            d.fillQuad(sx(x1), sy(y1), sx(x2), sy(y2), sx(x3), sy(y3), sx(x4), sy(y4), c(col));
        }
        /** Keeps a batch a batch. Without this every quad of a preview reaches the game as its own element. */
        @Override public void fillQuads(float[] xy, int[] colors, int count) {
            float[] moved = new float[count * 8];
            int[] faded = new int[count];
            for (int i = 0; i < count * 8; i += 2) {
                moved[i] = sx(xy[i]);
                moved[i + 1] = sy(xy[i + 1]);
            }
            for (int i = 0; i < count; i++) faded[i] = c(colors[i]);
            d.fillQuads(moved, faded, count);
        }
        @Override public void fillGradientH(float x, float y, float w, float h, int l, int rr) {
            d.fillGradientH(sx(x), sy(y), w * f, h * f, c(l), c(rr));
        }
        @Override public void fillGradientV(float x, float y, float w, float h, int t, int b) {
            d.fillGradientV(sx(x), sy(y), w * f, h * f, c(t), c(b));
        }
        @Override public void drawText(String t, float x, float y, int col, float sc) {
            d.drawText(t, sx(x), sy(y), c(col), sc * f);
        }
        @Override public float textWidth(String t, float sc) { return d.textWidth(t, sc * f) / f; }
        @Override public float lineHeight(float sc) { return d.lineHeight(sc * f) / f; }
        @Override public void drawImage(String id, float x, float y, float w, float h, float a) {
            d.drawImage(id, sx(x), sy(y), w * f, h * f, a * alpha);
        }
        @Override public void pushClip(float x, float y, float w, float h) { d.pushClip(sx(x), sy(y), w * f, h * f); }
        @Override public void popClip() { d.popClip(); }
    }

    /** Draws through another renderer with every colour made more transparent: used for fade-in transitions. */
    private static final class Fade implements Renderer {
        private final Renderer d;
        private final float a;

        Fade(Renderer d, float a) {
            this.d = d;
            this.a = a;
        }

        private int c(int color) { return ColorUtil.mulAlpha(color, a); }

        @Override public void fillRoundRect(float x, float y, float w, float h, float r, int col) { d.fillRoundRect(x, y, w, h, r, c(col)); }
        @Override public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int col) { d.strokeRoundRect(x, y, w, h, r, t, c(col)); }
        @Override public void drawLine(float x1, float y1, float x2, float y2, float t, int col) { d.drawLine(x1, y1, x2, y2, t, c(col)); }
        @Override public void fillQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int col) {
            d.fillQuad(x1, y1, x2, y2, x3, y3, x4, y4, c(col));
        }
        @Override public void fillQuads(float[] xy, int[] colors, int count) {
            int[] faded = new int[count];
            for (int i = 0; i < count; i++) faded[i] = c(colors[i]);
            d.fillQuads(xy, faded, count);
        }
        @Override public void fillGradientH(float x, float y, float w, float h, int l, int rr) { d.fillGradientH(x, y, w, h, c(l), c(rr)); }
        @Override public void fillGradientV(float x, float y, float w, float h, int t, int b) { d.fillGradientV(x, y, w, h, c(t), c(b)); }
        @Override public void drawText(String t, float x, float y, int col, float sc) { d.drawText(t, x, y, c(col), sc); }
        @Override public float textWidth(String t, float sc) { return d.textWidth(t, sc); }
        @Override public float lineHeight(float sc) { return d.lineHeight(sc); }
        @Override public void drawImage(String id, float x, float y, float w, float h, float al) { d.drawImage(id, x, y, w, h, al * a); }
        @Override public void pushClip(float x, float y, float w, float h) { d.pushClip(x, y, w, h); }
        @Override public void popClip() { d.popClip(); }
    }
}
