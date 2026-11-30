package me.vzmarket;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Identifica las ventanas del plugin sin depender del titulo. */
final class Menu implements InventoryHolder {
    enum Type { SHOP, LIST, EDIT }

    final Type type;
    Inventory inventory;
    final String[] slots = new String[54];
    int page;
    Offer draft;
    boolean expiryChanged;
    int duration;
    String pending;
    long pendingUntil;

    Menu(Type type) {
        this.type = type;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
