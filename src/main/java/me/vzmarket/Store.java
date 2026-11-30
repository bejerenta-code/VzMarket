package me.vzmarket;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Items, horario y seleccion de la apertura actual. Se guarda en data.yml. */
final class Store {
    static final int MAX_SHOWN = 28;

    private final JavaPlugin plugin;
    private final File file;
    private final Random random = new Random();

    final Map<String, Offer> offers = new LinkedHashMap<>();
    final List<String> rotation = new ArrayList<>();
    long anchor = System.currentTimeMillis();
    long opening = -1;

    Store(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            save();
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        anchor = yaml.getLong("anchor", anchor);
        opening = yaml.getLong("opening", -1);
        rotation.addAll(yaml.getStringList("rotation"));
        ConfigurationSection items = yaml.getConfigurationSection("items");
        if (items == null) return;
        for (String id : items.getKeys(false)) {
            Offer o = new Offer();
            o.id = id;
            o.item = items.getItemStack(id + ".item");
            if (o.item == null) {
                throw new InvalidConfigurationException("No se pudo leer el item " + id);
            }
            o.price = items.getLong(id + ".price", 100);
            o.rarity = Rarity.valueOf(items.getString(id + ".rarity", "COMUN"));
            o.expiresAt = items.getLong(id + ".expires", 0);
            offers.put(id, o);
        }
    }

    void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("anchor", anchor);
        yaml.set("opening", opening);
        yaml.set("rotation", rotation);
        for (Offer o : offers.values()) {
            String path = "items." + o.id + ".";
            yaml.set(path + "item", o.item);
            yaml.set(path + "price", o.price);
            yaml.set(path + "rarity", o.rarity.name());
            yaml.set(path + "expires", o.expiresAt);
        }
        try {
            plugin.getDataFolder().mkdirs();
            File temp = new File(plugin.getDataFolder(), "data.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "No se pudo guardar data.yml", e);
        }
    }

    // ---------------- Horario ----------------

    private long openMillis() {
        return Math.max(1, plugin.getConfig().getLong("abierto-minutos", 30)) * 60_000L;
    }

    private long cycleMillis() {
        return openMillis() + Math.max(1, plugin.getConfig().getLong("cerrado-minutos", 240)) * 60_000L;
    }

    private long position() {
        return Math.floorMod(System.currentTimeMillis() - anchor, cycleMillis());
    }

    boolean isOpen() {
        return position() < openMillis();
    }

    /** Milisegundos hasta que cierre (si esta abierto) o hasta que abra. */
    long untilChange() {
        long pos = position();
        return pos < openMillis() ? openMillis() - pos : cycleMillis() - pos;
    }

    private long currentOpening() {
        return System.currentTimeMillis() - position();
    }

    void forceOpen() {
        anchor = System.currentTimeMillis();
        save();
    }

    void forceClose() {
        anchor = System.currentTimeMillis() - openMillis();
        save();
    }

    // ---------------- Items ----------------

    /** Elimina vencidos y elige items nuevos si empezo otra apertura. */
    void update() {
        long now = System.currentTimeMillis();
        boolean changed = offers.values().removeIf(o -> o.expired(now));
        changed |= rotation.removeIf(id -> !offers.containsKey(id));
        // Margen de 1 s: el calculo de la hora de inicio puede variar unos milisegundos.
        if (isOpen() && Math.abs(currentOpening() - opening) > 1000) {
            opening = currentOpening();
            roll();
            changed = true;
        }
        if (changed) save();
    }

    private void roll() {
        int amount = Math.min(MAX_SHOWN, Math.max(1, plugin.getConfig().getInt("items-por-apertura", 7)));
        List<Offer> pool = new ArrayList<>(offers.values());
        rotation.clear();
        while (rotation.size() < amount && !pool.isEmpty()) {
            int total = 0;
            for (Offer o : pool) total += o.rarity.weight;
            int pick = random.nextInt(total);
            for (int i = 0; i < pool.size(); i++) {
                pick -= pool.get(i).rarity.weight;
                if (pick < 0) {
                    rotation.add(pool.remove(i).id);
                    break;
                }
            }
        }
    }

    void put(Offer offer) {
        boolean isNew = offer.id == null;
        if (isNew) {
            offer.id = Long.toString(System.currentTimeMillis(), 36) + random.nextInt(1000);
        }
        offers.put(offer.id, offer);
        // Un item recien creado aparece de una vez si la tienda esta abierta.
        if (isNew && isOpen() && rotation.size() < MAX_SHOWN) rotation.add(offer.id);
        save();
    }

    void remove(String id) {
        offers.remove(id);
        rotation.remove(id);
        save();
    }
}
