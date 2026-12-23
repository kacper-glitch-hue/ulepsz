package pl.ulepsz;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class UlepszPlugin extends JavaPlugin implements Listener {

    private static final LegacyComponentSerializer TEXT = LegacyComponentSerializer.builder()
            .character('&').hexColors().build();
    private static final int[] GREEN = {0, 1, 7, 8, 9, 17, 36, 44, 45, 46, 52, 53};
    private static final int[] WHITE = {2, 3, 5, 6, 18, 26, 27, 35, 47, 48, 50, 51};

    private Economy economy;
    private File file;
    private YamlConfiguration data;
    private NamespacedKey categoryKey;
    private NamespacedKey levelKey;

    /** Oznacza nasze GUI. category == null to menu glowne. */
    private static final class Menu implements InventoryHolder {
        final String category;
        final int page;
        Inventory inventory;

        Menu(String category, int page) {
            this.category = category;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        categoryKey = new NamespacedKey(this, "category");
        levelKey = new NamespacedKey(this, "level");
        file = new File(getDataFolder(), "categories.yml");
        if (!file.exists()) saveResource("categories.yml", false);
        if (!load()) getLogger().severe("Popraw categories.yml i wpisz /aulepsz reload");
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
        }
    }

    private boolean load() {
        YamlConfiguration fresh = new YamlConfiguration();
        try {
            fresh.load(file);
        } catch (Exception e) {
            getLogger().severe("Blad w categories.yml: " + e.getMessage());
            if (data == null) data = new YamlConfiguration();
            return false;
        }
        data = fresh;
        return true;
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            getLogger().severe("Nie moge zapisac categories.yml: " + e.getMessage());
        }
    }

    private Economy economy() {
        if (economy == null && getServer().getPluginManager().getPlugin("Vault") != null) {
            RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp != null) economy = rsp.getProvider();
        }
        return economy;
    }

    // ---------------- komendy ----------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("ulepsz")) {
            if (sender instanceof Player p) openMain(p);
            else msg(sender, "&cTylko dla graczy.");
            return true;
        }

        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        String id = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";

        switch (sub) {
            case "reload" -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
                }
                reloadConfig();
                msg(sender, load() ? "&aPrzeladowano." : "&cBlad w categories.yml, sprawdz konsole.");
            }
            case "addcategory" -> addCategory(sender, args, id);
            case "removecategory" -> {
                if (category(id) == null) {
                    msg(sender, "&cNie ma takiej kategorii.");
                    return true;
                }
                data.set("categories." + id, null);
                save();
                msg(sender, "&aUsunieto kategorie " + id);
            }
            case "add" -> addUpgrade(sender, args, id);
            case "removeupgrade" -> {
                Integer level = args.length > 2 ? parseInt(args[2]) : null;
                if (category(id) == null || level == null || !category(id).isConfigurationSection("levels." + level)) {
                    msg(sender, "&cUzycie: /aulepsz removeupgrade <kategoria> <poziom> (istniejacy)");
                    return true;
                }
                data.set("categories." + id + ".levels." + level, null);
                save();
                msg(sender, "&aUsunieto poziom " + level + " z " + id);
            }
            default -> {
                msg(sender, "&e/aulepsz addcategory <nazwa> <slot> &7(ikona = item w rece)");
                msg(sender, "&e/aulepsz removecategory <nazwa>");
                msg(sender, "&e/aulepsz add <kategoria> <poziom> <cena> &7(item w rece)");
                msg(sender, "&e/aulepsz removeupgrade <kategoria> <poziom>");
                msg(sender, "&e/aulepsz reload");
            }
        }
        return true;
    }

    private void addCategory(CommandSender sender, String[] args, String id) {
        Integer slot = args.length > 2 ? parseInt(args[2]) : null;
        if (!id.matches("[a-z0-9_-]+") || slot == null || slot < 0 || slot > 53 || slot == 4 || slot == 49) {
            msg(sender, "&cUzycie: /aulepsz addcategory <nazwa> <slot 0-53, bez 4 i 49>");
            return;
        }
        if (category(id) != null) {
            msg(sender, "&cTaka kategoria juz istnieje.");
            return;
        }
        for (String other : ids()) {
            if (category(other).getInt("slot") == slot) {
                msg(sender, "&cSlot zajety przez " + other);
                return;
            }
        }
        ConfigurationSection c = data.createSection("categories." + id);
        ItemStack hand = sender instanceof Player p ? p.getInventory().getItemInMainHand() : null;
        if (hand != null && !hand.getType().isAir()) {
            ItemStack icon = hand.clone();
            icon.setAmount(1);
            c.set("material", icon.getType().name());
            c.set("icon", icon);
        } else {
            c.set("material", "CHEST");
        }
        c.set("display-name", "&eUlepszanie: " + id);
        c.set("slot", slot);
        for (String type : new String[]{"upgrade", "max-level", "preview"}) {
            c.set(type + ".lore", getConfig().getStringList("default-lore." + type));
        }
        save();
        msg(sender, "&aDodano kategorie " + id + " na slocie " + slot);
    }

    private void addUpgrade(CommandSender sender, String[] args, String id) {
        if (!(sender instanceof Player p)) {
            msg(sender, "&cTylko dla graczy.");
            return;
        }
        Integer level = args.length > 2 ? parseInt(args[2]) : null;
        Double price = args.length > 3 ? parsePrice(args[3]) : null;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (category(id) == null || level == null || level < 1 || price == null || hand.getType().isAir()) {
            msg(p, "&cTrzymaj item i wpisz: /aulepsz add <istniejaca kategoria> <poziom od 1> <cena>");
            return;
        }
        // Zapisujemy CALY item, wiec lore, nazwa i enchanty zostaja dokladnie takie jak masz.
        ItemStack template = hand.clone();
        template.setAmount(1);
        ItemMeta meta = template.getItemMeta();
        meta.getPersistentDataContainer().set(categoryKey, PersistentDataType.STRING, id);
        meta.getPersistentDataContainer().set(levelKey, PersistentDataType.INTEGER, level);
        template.setItemMeta(meta);

        String path = "categories." + id + ".levels." + level;
        data.set(path + ".price", price);
        data.set(path + ".item", template);
        save();
        msg(p, "&aZapisano poziom " + level + " w " + id + " za " + format(price));
    }

    // ---------------- GUI ----------------

    private void openMain(Player p) {
        Menu menu = new Menu(null, 0);
        Inventory inv = Bukkit.createInventory(menu, 54, color(getConfig().getString("gui.title", "Ulepszenia przedmiotów")));
        menu.inventory = inv;

        for (int slot : GREEN) inv.setItem(slot, button(Material.LIME_STAINED_GLASS_PANE, " "));
        for (int slot : WHITE) inv.setItem(slot, button(Material.WHITE_STAINED_GLASS_PANE, " "));
        ItemStack book = button(Material.BOOK, getConfig().getString("gui.info-name", "&aInformacje"));
        ItemMeta bookMeta = book.getItemMeta();
        bookMeta.lore(getConfig().getStringList("gui.info-lore").stream().map(this::color).toList());
        book.setItemMeta(bookMeta);
        inv.setItem(4, book);
        inv.setItem(49, button(Material.BARRIER, "&cZamknij"));

        for (String id : ids()) {
            int slot = category(id).getInt("slot", -1);
            if (slot >= 0 && slot < 54 && slot != 4 && slot != 49) inv.setItem(slot, icon(p, id));
        }
        p.openInventory(inv);
    }

    private ItemStack icon(Player p, String id) {
        ConfigurationSection c = category(id);
        ItemStack stored = c.getItemStack("icon");
        Material material = Material.matchMaterial(c.getString("material", "CHEST"));
        ItemStack icon = stored != null ? stored.clone()
                : new ItemStack(material != null && material.isItem() ? material : Material.CHEST);

        int current = currentLevel(p.getInventory(), id);
        Integer next = nextLevel(id, current);
        String type = next == null && current > 0 ? "max-level" : "upgrade";

        ItemMeta meta = icon.getItemMeta();
        meta.displayName(color(c.getString("display-name", id)));
        if (next == null && current == 0) {
            meta.lore(List.of(color("&cBrak ulepszeń w tej kategorii.")));
        } else {
            meta.lore(lore(c.getStringList(type + ".lore"), id, current, next));
        }
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        icon.setItemMeta(meta);
        return icon;
    }

    private List<Component> lore(List<String> lines, String id, int current, Integer next) {
        String cost = next == null ? "-" : format(price(id, next));
        String actual = current == 0 ? "Brak" : name(id, current);
        String upgrade = next == null ? "MAX" : name(id, next);
        ItemStack shown = template(id, next != null ? next : current);

        List<Component> out = new ArrayList<>();
        for (String line : lines) {
            if (line.contains("{enchants}")) {
                if (shown != null) out.addAll(enchants(shown));
                continue;
            }
            out.add(color(line.replace("%upgrade-cost%", cost)
                    .replace("%actual-upgrade%", actual)
                    .replace("%upgrade-next%", upgrade)));
        }
        return out;
    }

    private List<Component> enchants(ItemStack item) {
        List<Component> out = new ArrayList<>();
        String format = getConfig().getString("enchant-format", " &8• &7");
        for (Map.Entry<Enchantment, Integer> e : item.getEnchantments().entrySet()) {
            NamespacedKey key = e.getKey().getKey();
            out.add(color(format)
                    .append(Component.translatable("enchantment." + key.getNamespace() + "." + key.getKey()))
                    .append(Component.text(" " + e.getValue())));
        }
        return out;
    }

    private void openPreview(Player p, String id, int page) {
        List<Integer> levels = levels(id);
        Menu menu = new Menu(id, page);
        Inventory inv = Bukkit.createInventory(menu, 54, color("Podgląd: " + id));
        menu.inventory = inv;

        for (int i = 0; i < 45 && page * 45 + i < levels.size(); i++) {
            int level = levels.get(page * 45 + i);
            ItemStack item = template(id, level);
            if (item == null) continue;
            // Kopia tylko do podgladu: Twoja lorka, a pod nia informacje o cenie.
            ItemMeta meta = item.getItemMeta();
            List<Component> lines = new ArrayList<>();
            if (meta.lore() != null) lines.addAll(meta.lore());
            String cost = format(price(id, level));
            for (String line : category(id).getStringList("preview.lore")) {
                if (line.contains("{enchants}")) lines.addAll(enchants(item));
                else lines.add(color(line.replace("%upgrade-cost%", cost)));
            }
            meta.lore(lines);
            item.setItemMeta(meta);
            inv.setItem(i, item);
        }
        if (page > 0) inv.setItem(45, button(Material.ARROW, "&ePoprzednia strona"));
        if ((page + 1) * 45 < levels.size()) inv.setItem(53, button(Material.ARROW, "&eNastępna strona"));
        inv.setItem(49, button(Material.BARRIER, "&cPowrót"));
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p)) return;
        ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) return;

        // Otwieranie i zamykanie GUI dopiero w nastepnym ticku.
        Bukkit.getScheduler().runTask(this, () -> {
            if (!p.isOnline() || p.getOpenInventory().getTopInventory().getHolder() != menu) return;
            if (menu.category != null) {
                if (category(menu.category) == null || slot == 49) openMain(p);
                else if (slot == 45 && menu.page > 0) openPreview(p, menu.category, menu.page - 1);
                else if (slot == 53 && (menu.page + 1) * 45 < levels(menu.category).size())
                    openPreview(p, menu.category, menu.page + 1);
                return;
            }
            if (slot == 49) {
                p.closeInventory();
                return;
            }
            for (String id : ids()) {
                if (category(id).getInt("slot", -1) != slot) continue;
                if (click == ClickType.RIGHT) {
                    openPreview(p, id, 0);
                } else {
                    buy(p, id);
                    openMain(p);
                }
                return;
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }

    // ---------------- kupowanie ----------------

    private void buy(Player p, String id) {
        PlayerInventory inv = p.getInventory();
        int slot = findItem(inv, id);
        int current = slot < 0 ? 0 : tagLevel(inv.getItem(slot), id);
        Integer next = nextLevel(id, current);
        if (next == null) {
            msg(p, message("max", "&cMasz już maksymalny poziom."));
            return;
        }
        ItemStack result = template(id, next);
        if (result == null) return;

        // Bez itemu z tej kategorii gracz dostaje nowy, wiec musi miec miejsce.
        int target = slot >= 0 ? slot : inv.firstEmpty();
        if (target < 0) {
            msg(p, message("full", "&cZrób miejsce w ekwipunku."));
            return;
        }
        Economy eco = economy();
        if (eco == null) {
            msg(p, "&cBrak ekonomii (zainstaluj Vault i np. EssentialsX).");
            return;
        }
        double price = price(id, next);
        if (!eco.has(p, price) || !eco.withdrawPlayer(p, price).transactionSuccess()) {
            msg(p, message("no-money", "&cNie masz tyle pieniędzy. Koszt: %cost%").replace("%cost%", format(price)));
            return;
        }
        inv.setItem(target, result);
        msg(p, message("success", "&aUlepszono za %cost%!").replace("%cost%", format(price)));
    }

    /** Najpierw reka, potem najwyzszy poziom w ekwipunku. */
    private int findItem(PlayerInventory inv, String id) {
        if (tagLevel(inv.getItemInMainHand(), id) > 0) return inv.getHeldItemSlot();
        int best = -1;
        int bestLevel = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            int level = tagLevel(inv.getItem(i), id);
            if (level > bestLevel) {
                best = i;
                bestLevel = level;
            }
        }
        return best;
    }

    private int currentLevel(PlayerInventory inv, String id) {
        int slot = findItem(inv, id);
        return slot < 0 ? 0 : tagLevel(inv.getItem(slot), id);
    }

    private int tagLevel(ItemStack item, String id) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return 0;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        if (!id.equals(pdc.get(categoryKey, PersistentDataType.STRING))) return 0;
        return pdc.getOrDefault(levelKey, PersistentDataType.INTEGER, 0);
    }

    // ---------------- pomocnicze ----------------

    private Set<String> ids() {
        ConfigurationSection s = data.getConfigurationSection("categories");
        if (s == null) return Set.of();
        Set<String> out = new LinkedHashSet<>(s.getKeys(false));
        out.removeIf(id -> !s.isConfigurationSection(id));
        return out;
    }

    private ConfigurationSection category(String id) {
        return id.isEmpty() ? null : data.getConfigurationSection("categories." + id);
    }

    private List<Integer> levels(String id) {
        ConfigurationSection c = category(id);
        ConfigurationSection s = c == null ? null : c.getConfigurationSection("levels");
        if (s == null) return List.of();
        return s.getKeys(false).stream().map(this::parseInt).filter(Objects::nonNull).sorted().toList();
    }

    private Integer nextLevel(String id, int current) {
        return levels(id).stream().filter(l -> l > current).findFirst().orElse(null);
    }

    private ItemStack template(String id, int level) {
        ItemStack item = category(id).getItemStack("levels." + level + ".item");
        return item == null ? null : item.clone();
    }

    private double price(String id, int level) {
        return category(id).getDouble("levels." + level + ".price");
    }

    private String name(String id, int level) {
        ItemStack item = template(id, level);
        if (item != null && item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return TEXT.serialize(item.getItemMeta().displayName());
        }
        return "Poziom " + level;
    }

    private Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double parsePrice(String s) {
        try {
            double d = Double.parseDouble(s.replace(',', '.'));
            return Double.isFinite(d) && d >= 0 ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String format(double price) {
        Economy eco = economy();
        return eco != null ? eco.format(price) : String.valueOf(price);
    }

    private Component color(String text) {
        return TEXT.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private ItemStack button(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(color(name));
        item.setItemMeta(meta);
        return item;
    }

    private String message(String key, String fallback) {
        return getConfig().getString("messages." + key, fallback);
    }

    private void msg(CommandSender sender, String text) {
        sender.sendMessage(color(text));
    }
}
