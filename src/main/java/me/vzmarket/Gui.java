package me.vzmarket;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/** Dibuja las tres ventanas. */
final class Gui {
    static final int HEAD = 4, EXIT = 49, PREV = 48, NEXT = 50;
    static final int ITEM = 13, PRICE = 22, RARITY = 30, TIME = 32, SAVE = 48, DELETE = 50;
    static final int[] PRICE_SLOTS = {19, 20, 21, 23, 24, 25};
    static final long[] PRICE_STEPS = {-1000, -100, -10, 10, 100, 1000};
    // Horas disponibles; 0 = nunca se elimina.
    static final int[] HOURS = {0, 1, 6, 12, 24, 72, 168, 720};

    private final VzMarket plugin;

    Gui(VzMarket plugin) {
        this.plugin = plugin;
    }

    void openShop(Player player) {
        Menu menu = new Menu(Menu.Type.SHOP);
        menu.inventory = Bukkit.createInventory(menu, 54, text("BlackMarket Shop", NamedTextColor.DARK_RED));
        draw(menu, player);
        player.openInventory(menu.inventory);
    }

    void openList(Player player, int page) {
        Menu menu = new Menu(Menu.Type.LIST);
        menu.page = page;
        menu.inventory = Bukkit.createInventory(menu, 54, text("VzMarket - Items", NamedTextColor.DARK_RED));
        draw(menu, player);
        player.openInventory(menu.inventory);
    }

    void openEditor(Player player, Offer offer) {
        Menu menu = new Menu(Menu.Type.EDIT);
        menu.draft = offer == null ? new Offer() : offer.copy();
        menu.inventory = Bukkit.createInventory(menu, 54,
                text(offer == null ? "VzMarket - Nuevo item" : "VzMarket - Editar item", NamedTextColor.DARK_RED));
        draw(menu, player);
        player.openInventory(menu.inventory);
    }

    void draw(Menu menu, Player player) {
        switch (menu.type) {
            case SHOP -> drawShop(menu, player);
            case LIST -> drawList(menu);
            case EDIT -> drawEditor(menu);
        }
    }

    private void drawShop(Menu menu, Player player) {
        frame(menu);
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skull = (SkullMeta) head.getItemMeta();
        skull.setPlayerProfile(player.getPlayerProfile());
        skull.displayName(text(player.getName(), NamedTextColor.YELLOW));
        skull.lore(List.of(
                text("Tu dinero: " + plugin.money(plugin.economy() == null ? 0
                        : plugin.economy().getBalance(player)), NamedTextColor.GREEN),
                text("Cierra en: " + time(plugin.store().untilChange()), NamedTextColor.GRAY)));
        head.setItemMeta(skull);
        menu.inventory.setItem(HEAD, head);

        int index = 0;
        for (String id : plugin.store().rotation) {
            Offer o = plugin.store().offers.get(id);
            if (o == null || index >= Store.MAX_SHOWN) continue;
            place(menu, index++, o, text("Clic para comprar", NamedTextColor.YELLOW));
        }
        menu.inventory.setItem(EXIT, button(Material.BARRIER, text("Salir", NamedTextColor.RED)));
    }

    private void drawList(Menu menu) {
        frame(menu);
        List<Offer> all = new ArrayList<>(plugin.store().offers.values());
        int pages = Math.max(1, (all.size() + Store.MAX_SHOWN - 1) / Store.MAX_SHOWN);
        menu.page = Math.max(0, Math.min(menu.page, pages - 1));
        int start = menu.page * Store.MAX_SHOWN;
        for (int i = start; i < all.size() && i < start + Store.MAX_SHOWN; i++) {
            place(menu, i - start, all.get(i), text("Clic para editar", NamedTextColor.YELLOW));
        }
        menu.inventory.setItem(HEAD, button(Material.EMERALD, text("Agregar item", NamedTextColor.GREEN)));
        if (menu.page > 0) {
            menu.inventory.setItem(PREV, button(Material.ARROW, text("Pagina anterior", NamedTextColor.WHITE)));
        }
        if (menu.page < pages - 1) {
            menu.inventory.setItem(NEXT, button(Material.ARROW, text("Pagina siguiente", NamedTextColor.WHITE)));
        }
        menu.inventory.setItem(EXIT, button(Material.BARRIER, text("Salir", NamedTextColor.RED)));
    }

    private void drawEditor(Menu menu) {
        Inventory inv = menu.inventory;
        Offer o = menu.draft;
        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "));
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(ITEM, o.item != null ? o.item.clone()
                : button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, text("Sin item", NamedTextColor.YELLOW),
                        text("Haz clic en un item de tu inventario", NamedTextColor.GRAY)));
        inv.setItem(4, button(Material.OAK_SIGN, text("Como poner tu item", NamedTextColor.AQUA),
                text("Haz clic en el item de tu inventario.", NamedTextColor.GRAY),
                text("Se copia: no se gasta el tuyo.", NamedTextColor.GRAY)));

        for (int i = 0; i < PRICE_SLOTS.length; i++) {
            long step = PRICE_STEPS[i];
            inv.setItem(PRICE_SLOTS[i], button(step < 0 ? Material.RED_STAINED_GLASS_PANE
                            : Material.LIME_STAINED_GLASS_PANE,
                    text((step > 0 ? "+" : "") + step, step < 0 ? NamedTextColor.RED : NamedTextColor.GREEN),
                    text("Shift + clic: x100", NamedTextColor.GRAY)));
        }
        inv.setItem(PRICE, button(Material.GOLD_INGOT,
                text("Precio: " + plugin.money(o.price), NamedTextColor.GOLD)));
        inv.setItem(RARITY, button(Material.NETHER_STAR,
                text("Rareza: " + o.rarity.label, o.rarity.color),
                text("Clic para cambiar", NamedTextColor.GRAY)));
        String expiry;
        if (menu.expiryChanged) {
            int hours = HOURS[menu.duration];
            expiry = hours == 0 ? "Nunca" : time(hours * 3_600_000L);
        } else {
            expiry = remaining(o);
        }
        inv.setItem(TIME, button(Material.CLOCK, text("Se elimina en: " + expiry, NamedTextColor.AQUA),
                text("Clic: mas tiempo / clic derecho: menos", NamedTextColor.GRAY)));

        inv.setItem(SAVE, button(Material.LIME_CONCRETE, text("Guardar", NamedTextColor.GREEN)));
        inv.setItem(EXIT, button(Material.BARRIER, text("Volver sin guardar", NamedTextColor.RED)));
        if (o.id != null) {
            inv.setItem(DELETE, button(Material.LAVA_BUCKET, text("Eliminar", NamedTextColor.RED),
                    text("Shift + clic para eliminar", NamedTextColor.GRAY)));
        }
    }

    private void frame(Menu menu) {
        menu.inventory.clear();
        java.util.Arrays.fill(menu.slots, null);
        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "));
        for (int i = 0; i < 54; i++) {
            int row = i / 9, col = i % 9;
            if (row == 0 || row == 5 || col == 0 || col == 8) menu.inventory.setItem(i, filler);
        }
    }

    /** Coloca un item en uno de los 28 huecos centrales. */
    private void place(Menu menu, int index, Offer o, Component action) {
        int slot = (index / 7 + 1) * 9 + index % 7 + 1;
        ItemStack display = o.item.clone();
        ItemMeta meta = display.getItemMeta();
        List<Component> lore = meta.hasLore() ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        lore.add(Component.empty());
        lore.add(text("Rareza: " + o.rarity.label, o.rarity.color));
        lore.add(text("Precio: " + plugin.money(o.price), NamedTextColor.GOLD));
        lore.add(text("Se elimina en: " + remaining(o), NamedTextColor.GRAY));
        lore.add(action);
        meta.lore(lore);
        display.setItemMeta(meta);
        menu.inventory.setItem(slot, display);
        menu.slots[slot] = o.id;
    }

    private static String remaining(Offer o) {
        return o.expiresAt == 0 ? "Nunca" : time(o.expiresAt - System.currentTimeMillis());
    }

    static String time(long millis) {
        long s = Math.max(0, millis / 1000);
        long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60;
        if (d > 0) return d + "d " + h + "h";
        if (h > 0) return h + "h " + m + "m";
        return m + "m " + s % 60 + "s";
    }

    static Component text(String value, NamedTextColor color) {
        return Component.text(value, color).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack button(Material material, Component name, Component... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        if (lore.length > 0) meta.lore(List.of(lore));
        item.setItemMeta(meta);
        return item;
    }
}
