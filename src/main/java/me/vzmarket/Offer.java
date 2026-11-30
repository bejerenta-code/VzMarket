package me.vzmarket;

import org.bukkit.inventory.ItemStack;

/** Un item a la venta. expiresAt = 0 significa que nunca se elimina. */
final class Offer {
    String id;
    ItemStack item;
    long price = 100;
    Rarity rarity = Rarity.COMUN;
    long expiresAt;

    Offer copy() {
        Offer o = new Offer();
        o.id = id;
        o.item = item == null ? null : item.clone();
        o.price = price;
        o.rarity = rarity;
        o.expiresAt = expiresAt;
        return o;
    }

    boolean expired(long now) {
        return expiresAt > 0 && now >= expiresAt;
    }
}
