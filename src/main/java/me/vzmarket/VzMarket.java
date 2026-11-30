package me.vzmarket;

import java.io.IOException;
import java.util.List;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class VzMarket extends JavaPlugin implements Listener {

    private Store store;
    private Gui gui;
    private boolean wasOpen;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new Store(this);
        gui = new Gui(this);
        try {
            store.load();
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
            // No arrancar: guardar encima borraria los items de la tienda.
            getLogger().log(Level.SEVERE, "data.yml esta danado", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        store.update();
        wasOpen = store.isOpen();
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 20L);
    }

    @Override
    public void onDisable() {
        closeMenus(null);
    }

    Store store() {
        return store;
    }

    Economy economy() {
        RegisteredServiceProvider<Economy> provider =
                getServer().getServicesManager().getRegistration(Economy.class);
        return provider == null ? null : provider.getProvider();
    }

    String money(double amount) {
        Economy economy = economy();
        return economy == null ? "$" + amount : economy.format(amount);
    }

    private static Component prefixed(String message, NamedTextColor color) {
        return Gui.text("VzMarket", NamedTextColor.DARK_RED)
                .append(Gui.text(" > ", NamedTextColor.DARK_GRAY))
                .append(Gui.text(message, color));
    }

    private static void send(CommandSender to, String message, NamedTextColor color) {
        to.sendMessage(prefixed(message, color));
    }

    private void tick() {
        store.update();
        boolean open = store.isOpen();
        if (open != wasOpen) {
            wasOpen = open;
            if (!open) closeMenus(Menu.Type.SHOP);
            if (getConfig().getBoolean("anunciar", true)) {
                Bukkit.broadcast(open
                        ? prefixed("El BlackMarket abrio por " + Gui.time(store.untilChange()) + ". /vzmarket", NamedTextColor.GREEN)
                        : prefixed("El BlackMarket cerro. Vuelve en " + Gui.time(store.untilChange()) + ".", NamedTextColor.RED));
            }
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu menu
                    && menu.type == Menu.Type.SHOP) {
                gui.draw(menu, player);
            }
        }
    }

    /** Cierra las ventanas del plugin (type null = todas). */
    private void closeMenus(Menu.Type type) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu menu
                    && (type == null || menu.type == type)) {
                player.closeInventory();
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
        boolean admin = sender.hasPermission("vzmarket.admin");

        if (List.of("admin", "open", "close", "reload").contains(sub) && !admin) {
            send(sender, "No tienes permiso.", NamedTextColor.RED);
            return true;
        }
        switch (sub) {
            case "" -> {
                if (!(sender instanceof Player player)) {
                    send(sender, "Solo para jugadores.", NamedTextColor.RED);
                } else if (!player.hasPermission("vzmarket.use")) {
                    send(player, "No tienes permiso.", NamedTextColor.RED);
                } else if (economy() == null) {
                    send(player, "No hay un plugin de economia.", NamedTextColor.RED);
                } else {
                    store.update();
                    if (store.isOpen()) gui.openShop(player);
                    else send(player, "Cerrado. Abre en " + Gui.time(store.untilChange()) + ".", NamedTextColor.RED);
                }
            }
            case "admin" -> {
                if (sender instanceof Player player) gui.openList(player, 0);
                else send(sender, "Solo para jugadores.", NamedTextColor.RED);
            }
            case "open" -> {
                store.forceOpen();
                send(sender, "Tienda abierta.", NamedTextColor.GREEN);
                tick();
            }
            case "close" -> {
                store.forceClose();
                send(sender, "Tienda cerrada.", NamedTextColor.YELLOW);
                tick();
            }
            case "reload" -> {
                reloadConfig();
                closeMenus(null);
                tick();
                send(sender, "Plugin recargado.", NamedTextColor.GREEN);
            }
            case "info" -> send(sender, (store.isOpen() ? "Abierto, cierra en " : "Cerrado, abre en ")
                    + Gui.time(store.untilChange()) + ".", NamedTextColor.YELLOW);
            default -> send(sender, "Usa /vzmarket [admin|open|close|reload|info]", NamedTextColor.YELLOW);
        }
        return true;
    }

    // ---------------- Clics ----------------

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        // Nunca se mueven items: asi no hay forma de duplicarlos ni perderlos.
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT
                && click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT) return;
        int slot = event.getRawSlot();
        if (slot < 0) return;
        ItemStack clicked = event.getCurrentItem() == null ? null : event.getCurrentItem().clone();
        // Abrir o cerrar ventanas dentro del propio evento no es seguro.
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory() != menu.inventory) return;
            switch (menu.type) {
                case SHOP -> shopClick(player, menu, slot);
                case LIST -> listClick(player, menu, slot);
                case EDIT -> editClick(player, menu, slot, click, clicked);
            }
        });
    }

    private void shopClick(Player player, Menu menu, int slot) {
        if (slot >= 54) return;
        if (slot == Gui.EXIT) {
            player.closeInventory();
            return;
        }
        String id = menu.slots[slot];
        if (id == null) return;
        store.update();
        Offer offer = store.offers.get(id);
        if (!store.isOpen() || offer == null || !store.rotation.contains(id)) {
            send(player, "Ese item ya no esta disponible.", NamedTextColor.RED);
            gui.draw(menu, player);
            return;
        }
        // La confirmacion incluye el precio: si cambia, hay que confirmar otra vez.
        String key = id + ":" + offer.price;
        long now = System.currentTimeMillis();
        if (!key.equals(menu.pending) || now > menu.pendingUntil) {
            menu.pending = key;
            menu.pendingUntil = now + 5000;
            send(player, "Haz clic otra vez para comprar por " + money(offer.price) + ".", NamedTextColor.YELLOW);
            return;
        }
        menu.pending = null;
        buy(player, offer);
        gui.draw(menu, player);
    }

    private void buy(Player player, Offer offer) {
        Economy economy = economy();
        if (economy == null || !economy.has(player, offer.price)) {
            send(player, "No tienes suficiente dinero.", NamedTextColor.RED);
            return;
        }
        ItemStack item = offer.item.clone();
        int max = item.getMaxStackSize();
        int space = 0;
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) space += max;
            else if (slot.isSimilar(item)) space += Math.max(0, max - slot.getAmount());
        }
        if (space < item.getAmount()) {
            send(player, "No tienes espacio en el inventario.", NamedTextColor.RED);
            return;
        }
        EconomyResponse response = economy.withdrawPlayer(player, offer.price);
        if (!response.transactionSuccess()) {
            send(player, "No se pudo cobrar: " + response.errorMessage, NamedTextColor.RED);
            return;
        }
        player.getInventory().addItem(item);
        getLogger().info(player.getName() + " compro " + offer.id + " (" + offer.item.getType() + ") por " + offer.price);
        send(player, "Compra realizada por " + money(offer.price) + ".", NamedTextColor.GREEN);
    }

    private void listClick(Player player, Menu menu, int slot) {
        if (slot >= 54 || !player.hasPermission("vzmarket.admin")) return;
        if (slot == Gui.EXIT) player.closeInventory();
        else if (slot == Gui.HEAD) gui.openEditor(player, null);
        else if (slot == Gui.PREV || slot == Gui.NEXT) {
            menu.page += slot == Gui.NEXT ? 1 : -1;
            gui.draw(menu, player);
        } else if (menu.slots[slot] != null) {
            Offer offer = store.offers.get(menu.slots[slot]);
            if (offer != null) gui.openEditor(player, offer);
            else gui.draw(menu, player);
        }
    }

    private void editClick(Player player, Menu menu, int slot, ClickType click, ItemStack clicked) {
        if (!player.hasPermission("vzmarket.admin")) return;
        Offer draft = menu.draft;
        if (slot >= 54) {
            // Clic en el inventario propio: copiar ese item (con su cantidad).
            if (clicked != null && !clicked.getType().isAir()) draft.item = clicked;
        } else if (slot == Gui.EXIT) {
            gui.openList(player, 0);
            return;
        } else if (slot == Gui.RARITY) {
            Rarity[] all = Rarity.values();
            draft.rarity = all[(draft.rarity.ordinal() + 1) % all.length];
        } else if (slot == Gui.TIME) {
            int step = click.isRightClick() ? -1 : 1;
            menu.duration = menu.expiryChanged ? Math.floorMod(menu.duration + step, Gui.HOURS.length)
                    : (step > 0 ? 1 : 0);
            menu.expiryChanged = true;
        } else if (slot == Gui.SAVE) {
            if (draft.item == null) {
                send(player, "Primero pon un item.", NamedTextColor.RED);
                return;
            }
            if (draft.id != null && !store.offers.containsKey(draft.id)) {
                send(player, "Ese item ya fue eliminado.", NamedTextColor.RED);
                gui.openList(player, 0);
                return;
            }
            if (menu.expiryChanged) {
                int hours = Gui.HOURS[menu.duration];
                draft.expiresAt = hours == 0 ? 0 : System.currentTimeMillis() + hours * 3_600_000L;
            }
            store.put(draft);
            send(player, "Item guardado.", NamedTextColor.GREEN);
            gui.openList(player, 0);
            return;
        } else if (slot == Gui.DELETE && draft.id != null && click.isShiftClick()) {
            store.remove(draft.id);
            send(player, "Item eliminado.", NamedTextColor.YELLOW);
            gui.openList(player, 0);
            return;
        } else {
            for (int i = 0; i < Gui.PRICE_SLOTS.length; i++) {
                if (slot == Gui.PRICE_SLOTS[i]) {
                    long change = Gui.PRICE_STEPS[i] * (click.isShiftClick() ? 100 : 1);
                    draft.price = Math.max(1, Math.min(1_000_000_000_000L, draft.price + change));
                }
            }
        }
        gui.draw(menu, player);
    }
}
