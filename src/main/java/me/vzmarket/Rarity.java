package me.vzmarket;

import net.kyori.adventure.text.format.NamedTextColor;

/** El peso decide que tan seguido sale: cuanto mayor, mas comun. */
enum Rarity {
    COMUN("Comun", NamedTextColor.WHITE, 50),
    RARO("Raro", NamedTextColor.AQUA, 30),
    EPICO("Epico", NamedTextColor.LIGHT_PURPLE, 14),
    LEGENDARIO("Legendario", NamedTextColor.GOLD, 5),
    MITICO("Mitico", NamedTextColor.RED, 1);

    final String label;
    final NamedTextColor color;
    final int weight;

    Rarity(String label, NamedTextColor color, int weight) {
        this.label = label;
        this.color = color;
        this.weight = weight;
    }
}
