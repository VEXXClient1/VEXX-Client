package dev.vexx.client.models;

import dev.vexx.client.models.ModelDef.Face;
import java.util.List;

/** The built-in characters. All are original designs made of boxes. */
public final class ModelLibrary {
    private ModelLibrary() {}

    private static final int BLACK = 0xFF101014, WHITE = 0xFFF2F2F2;

    private static final List<ModelDef> ALL = List.of(robot(), knight(), astronaut(), ninja(), bonesy(), alien(), penguin(), dino(), cat(), snowman(), samurai(), scarecrow());

    public static List<ModelDef> all() { return ALL; }

    public static ModelDef byId(String id) {
        for (ModelDef m : ALL) if (m.id.equals(id)) return m;
        return ALL.get(0);
    }

    public static ModelDef byName(String name) {
        for (ModelDef m : ALL) if (m.name.equals(name)) return m;
        return ALL.get(0);
    }

    public static String[] names() {
        String[] n = new String[ALL.size()];
        for (int i = 0; i < n.length; i++) n[i] = ALL.get(i).name;
        return n;
    }

    private static ModelDef robot() {
        var b = ModelDef.builder("robot", "Robot", "A grey metal robot with a glowing cyan visor and a red-tipped antenna.")
                .humanoid(0xFF9AA0A8, 0xFF7C828A, 0xFF5E646C, 0xFF4A4F57);
        b.part("head").decal(Face.FRONT, 0.12, 0.32, 0.88, 0.62, 0xFF35E0F0);
        b.box("antenna", 0, 34.5, 0, 1, 3, 1, 0xFF3A3E44);
        b.box("antenna tip", 0, 36.5, 0, 2, 2, 2, 0xFFE03A3A);
        b.part("body").decal(Face.FRONT, 0.25, 0.2, 0.75, 0.55, 0xFFF0A030).decal(Face.FRONT, 0.35, 0.65, 0.65, 0.8, 0xFF35E0F0);
        b.box("belt", 0, 12.5, 0, 8.4, 1.5, 4.4, 0xFF2E3238);
        return b.build();
    }

    private static ModelDef knight() {
        var b = ModelDef.builder("knight", "Knight", "Steel armour, a visored helmet with a red plume and big shoulder plates.")
                .humanoid(0xFFB8BEC8, 0xFF3C5FA8, 0xFF9AA2AE, 0xFF6C7480);
        b.part("head").decal(Face.FRONT, 0.1, 0.38, 0.9, 0.52, BLACK);
        b.box("plume", 0, 33.5, -1, 2, 4, 7, 0xFFC03030);
        b.box("right pauldron", -6, 24.5, 0, 6, 3, 6, 0xFFD2D8E0);
        b.box("left pauldron", 6, 24.5, 0, 6, 3, 6, 0xFFD2D8E0);
        b.part("body").decal(Face.FRONT, 0.42, 0.05, 0.58, 0.95, 0xFFF0D060);
        return b.build();
    }

    private static ModelDef astronaut() {
        var b = ModelDef.builder("astronaut", "Astronaut", "A white spacesuit with a gold visor and an oxygen backpack.")
                .humanoid(0xFFF0F0F0, 0xFFE8E8EC, 0xFFDADADF, 0xFFDADADF);
        b.part("head").decal(Face.FRONT, 0.1, 0.2, 0.9, 0.8, 0xFFE0A830);
        b.box("backpack", 0, 19, -4, 6, 9, 3, 0xFFC8C8CE);
        b.part("body").decal(Face.FRONT, 0.2, 0.15, 0.45, 0.3, 0xFFE05030).decal(Face.FRONT, 0.55, 0.15, 0.8, 0.3, 0xFF3070D0);
        b.part("right leg").decal(Face.FRONT, 0.0, 0.85, 1.0, 1.0, 0xFF909098);
        b.part("left leg").decal(Face.FRONT, 0.0, 0.85, 1.0, 1.0, 0xFF909098);
        return b.build();
    }

    private static ModelDef ninja() {
        var b = ModelDef.builder("ninja", "Ninja", "All black with a red headband and only the eyes showing.")
                .humanoid(0xFF2A2A36, 0xFF262632, 0xFF262632, 0xFF1E1E28);
        b.part("head").decal(Face.FRONT, 0.1, 0.35, 0.9, 0.6, 0xFFE8C8A0).decal(Face.FRONT, 0.2, 0.42, 0.4, 0.52, BLACK).decal(Face.FRONT, 0.6, 0.42, 0.8, 0.52, BLACK);
        b.box("headband", 0, 30.5, 0, 8.6, 1.6, 8.6, 0xFFC82828);
        b.box("tail", 0, 30.5, -5.5, 1.5, 1.5, 3, 0xFFC82828);
        b.box("sash", 0, 13, 0, 8.4, 2, 4.4, 0xFFC82828);
        return b.build();
    }

    private static ModelDef bonesy() {
        var b = ModelDef.builder("bonesy", "Bonesy", "A cheerful skeleton: thin bones, dark eye sockets and a ribcage.")
                .humanoid(0xFFE6E2D4, 0xFFD8D4C4, 0xFFE6E2D4, 0xFFE6E2D4);
        b.drop("right arm").drop("left arm").drop("right leg").drop("left leg");
        b.limb("right arm", ModelDef.Limb.ARM_R, -5, 18, 0, 2, 12, 2, 0xFFE6E2D4);
        b.limb("left arm", ModelDef.Limb.ARM_L, 5, 18, 0, 2, 12, 2, 0xFFE6E2D4);
        b.limb("right leg", ModelDef.Limb.LEG_R, -2, 6, 0, 2, 12, 2, 0xFFE6E2D4);
        b.limb("left leg", ModelDef.Limb.LEG_L, 2, 6, 0, 2, 12, 2, 0xFFE6E2D4);
        b.part("head").decal(Face.FRONT, 0.15, 0.3, 0.4, 0.55, BLACK).decal(Face.FRONT, 0.6, 0.3, 0.85, 0.55, BLACK).decal(Face.FRONT, 0.3, 0.72, 0.7, 0.85, 0xFF4A4A40);
        b.part("body").decal(Face.FRONT, 0.1, 0.15, 0.9, 0.25, 0xFF4A4A40).decal(Face.FRONT, 0.1, 0.4, 0.9, 0.5, 0xFF4A4A40).decal(Face.FRONT, 0.1, 0.65, 0.9, 0.75, 0xFF4A4A40);
        return b.build();
    }

    private static ModelDef alien() {
        var b = ModelDef.builder("alien", "Alien", "Green skin, a huge head with big black eyes and long thin limbs.")
                .humanoid(0xFF5CC868, 0xFF4CB058, 0xFF5CC868, 0xFF4CB058);
        b.drop("head").drop("right arm").drop("left arm");
        b.box("head", 0, 30, 0, 11, 11, 10, 0xFF5CC868).decal(Face.FRONT, 0.1, 0.3, 0.42, 0.68, BLACK).decal(Face.FRONT, 0.58, 0.3, 0.9, 0.68, BLACK);
        b.limb("right arm", ModelDef.Limb.ARM_R, -5, 18, 0, 2, 13, 2, 0xFF5CC868);
        b.limb("left arm", ModelDef.Limb.ARM_L, 5, 18, 0, 2, 13, 2, 0xFF5CC868);
        b.part("body").decal(Face.FRONT, 0.3, 0.3, 0.7, 0.45, 0xFF8AF09A);
        return b.build();
    }

    private static ModelDef penguin() {
        var b = ModelDef.builder("penguin", "Penguin", "A round little penguin with a white belly, orange beak and flippers.")
                .humanoid(0xFF303446, 0xFF303446, 0xFF303446, 0xFFF09820);
        b.drop("head").drop("body").drop("right arm").drop("left arm").drop("right leg").drop("left leg");
        b.box("body", 0, 11, 0, 12, 14, 8, 0xFF303446).decal(Face.FRONT, 0.2, 0.15, 0.8, 0.9, WHITE);
        b.box("head", 0, 22.5, 0, 9, 8, 8, 0xFF303446).decal(Face.FRONT, 0.2, 0.3, 0.38, 0.5, WHITE).decal(Face.FRONT, 0.62, 0.3, 0.8, 0.5, WHITE);
        b.box("beak", 0, 21.5, 4.8, 4, 2, 2.4, 0xFFF09820);
        b.limb("right flipper", ModelDef.Limb.ARM_R, -7.5, 11, 0, 2, 9, 5, 0xFF303446);
        b.limb("left flipper", ModelDef.Limb.ARM_L, 7.5, 11, 0, 2, 9, 5, 0xFF303446);
        b.limb("right foot", ModelDef.Limb.LEG_R, -3, 2, 1.5, 4, 4, 6, 0xFFF09820);
        b.limb("left foot", ModelDef.Limb.LEG_L, 3, 2, 1.5, 4, 4, 6, 0xFFF09820);
        return b.build();
    }

    private static ModelDef dino() {
        var b = ModelDef.builder("dino", "Dino", "A friendly green dinosaur with a snout, yellow back spikes and a long tail.")
                .humanoid(0xFF58B84C, 0xFF4CA840, 0xFF58B84C, 0xFF3C9030);
        b.part("head").decal(Face.FRONT, 0.15, 0.2, 0.35, 0.4, WHITE).decal(Face.FRONT, 0.65, 0.2, 0.85, 0.4, WHITE);
        b.part("head").decal(Face.FRONT, 0.22, 0.26, 0.3, 0.38, BLACK).decal(Face.FRONT, 0.7, 0.26, 0.78, 0.38, BLACK);
        b.box("snout", 0, 27, 5.5, 6, 3.5, 3, 0xFF68C85C);
        b.box("tail", 0, 11, -7, 4, 4, 10, 0xFF4CA840);
        b.box("tail tip", 0, 10, -13, 2.5, 2.5, 4, 0xFF4CA840);
        b.box("belly", 0, 17, 2.2, 6, 8, 0.8, 0xFFE8E0A0);
        for (int i = 0; i < 4; i++) b.box("spike" + i, 0, 25 - i * 4, -3, 2, 2, 2.5, 0xFFF0C840);
        return b.build();
    }

    private static ModelDef cat() {
        var b = ModelDef.builder("cat", "Cat", "An orange cat person with pointy ears, a pink nose and a long tail.")
                .humanoid(0xFFE8943C, 0xFFE8943C, 0xFFE8943C, 0xFFD8842C);
        b.part("head").decal(Face.FRONT, 0.15, 0.3, 0.35, 0.5, 0xFF60C060).decal(Face.FRONT, 0.65, 0.3, 0.85, 0.5, 0xFF60C060)
                .decal(Face.FRONT, 0.42, 0.55, 0.58, 0.68, 0xFFF08A9A);
        b.box("ear right", -2.5, 33.5, 0, 2.5, 3, 1.5, 0xFFE8943C);
        b.box("ear left", 2.5, 33.5, 0, 2.5, 3, 1.5, 0xFFE8943C);
        b.box("tail", 0, 13, -4, 2, 2, 8, 0xFFE8943C);
        b.box("tail tip", 0, 13, -9, 2.2, 2.2, 2, WHITE);
        b.part("body").decal(Face.FRONT, 0.25, 0.1, 0.75, 0.85, 0xFFF4DCB0);
        return b.build();
    }

    private static ModelDef snowman() {
        var b = ModelDef.builder("snowman", "Snowman", "A snowman in a top hat with a carrot nose, coal eyes and a red scarf.")
                .humanoid(WHITE, 0xFFEAF2F8, 0xFFB08050, 0xFFEAF2F8);
        b.part("head").decal(Face.FRONT, 0.2, 0.3, 0.32, 0.42, BLACK).decal(Face.FRONT, 0.68, 0.3, 0.8, 0.42, BLACK)
                .decal(Face.FRONT, 0.25, 0.7, 0.3, 0.78, BLACK).decal(Face.FRONT, 0.4, 0.78, 0.6, 0.84, BLACK).decal(Face.FRONT, 0.7, 0.7, 0.75, 0.78, BLACK);
        b.box("nose", 0, 27.5, 5.5, 1.5, 1.5, 3, 0xFFF08020);
        b.box("hat brim", 0, 32.5, 0, 10, 1, 10, 0xFF18181C);
        b.box("hat", 0, 36, 0, 6, 6, 6, 0xFF18181C);
        b.box("hat band", 0, 33.7, 0, 6.2, 1.4, 6.2, 0xFFC03030);
        b.box("scarf", 0, 24, 0, 9, 2, 5, 0xFFD02828);
        b.box("scarf tail", 2.5, 20.5, 2.6, 2, 5, 0.8, 0xFFD02828);
        b.part("body").decal(Face.FRONT, 0.4, 0.2, 0.6, 0.32, BLACK).decal(Face.FRONT, 0.4, 0.5, 0.6, 0.62, BLACK);
        return b.build();
    }

    private static ModelDef samurai() {
        var b = ModelDef.builder("samurai", "Cyber Samurai", "Black armour with red plates, a horned helmet and a neon cyan visor.")
                .humanoid(0xFF202028, 0xFF1A1A22, 0xFF26262E, 0xFF1A1A22);
        b.part("head").decal(Face.FRONT, 0.1, 0.4, 0.9, 0.58, 0xFF35E0F0);
        b.box("horn right", -3.5, 34, 1, 1.5, 4, 1.5, 0xFFE8C040);
        b.box("horn left", 3.5, 34, 1, 1.5, 4, 1.5, 0xFFE8C040);
        b.box("helmet crest", 0, 32.6, 0, 2, 1.5, 8.4, 0xFFC02830);
        b.box("right plate", -6, 24.5, 0, 6, 3, 6, 0xFFC02830);
        b.box("left plate", 6, 24.5, 0, 6, 3, 6, 0xFFC02830);
        b.part("body").decal(Face.FRONT, 0.2, 0.15, 0.8, 0.3, 0xFFC02830).decal(Face.FRONT, 0.42, 0.4, 0.58, 0.8, 0xFF35E0F0);
        b.box("belt", 0, 12.5, 0, 8.4, 1.5, 4.4, 0xFFC02830);
        return b.build();
    }

    private static ModelDef scarecrow() {
        var b = ModelDef.builder("scarecrow", "Pumpkin Scarecrow", "A scarecrow with a carved pumpkin head, a patched jacket and straw hands.")
                .humanoid(0xFFE87818, 0xFF7A5230, 0xFF7A5230, 0xFF5A4028);
        b.drop("head");
        b.box("head", 0, 29, 0, 10, 10, 10, 0xFFE87818)
                .decal(Face.FRONT, 0.2, 0.25, 0.4, 0.45, 0xFF2A1A08).decal(Face.FRONT, 0.6, 0.25, 0.8, 0.45, 0xFF2A1A08)
                .decal(Face.FRONT, 0.25, 0.65, 0.75, 0.82, 0xFF2A1A08);
        b.box("stem", 0, 35.5, 0, 2, 3, 2, 0xFF4C7A28);
        b.box("hat brim", 0, 34, 0, 13, 1, 13, 0xFF5A4028);
        b.box("hat", 0, 37, 0, 7, 5, 7, 0xFF5A4028);
        b.box("straw right", -6, 11, 0, 4, 2, 4, 0xFFE8C860);
        b.box("straw left", 6, 11, 0, 4, 2, 4, 0xFFE8C860);
        b.part("body").decal(Face.FRONT, 0.55, 0.5, 0.9, 0.85, 0xFF4C7A9A).decal(Face.FRONT, 0.1, 0.1, 0.4, 0.35, 0xFFB03030);
        return b.build();
    }
}
