package io.github.mooy1.infinityexpansion.items.storage;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import io.github.mooy1.infinityexpansion.InfinityExpansion;
import io.github.mooy1.infinityexpansion.categories.Groups;
import io.github.mooy1.infinitylib.common.PersistentType;
import io.github.mooy1.infinitylib.machines.MenuBlock;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.core.attributes.DistinctiveItem;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockBreakHandler;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.libraries.dough.collections.Pair;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.CustomItemStack;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.ItemUtils;
import io.github.thebusybiscuit.slimefun4.utils.ChestMenuUtils;
import me.mrCookieSlime.Slimefun.Objects.handlers.BlockTicker;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenuPreset;
import me.mrCookieSlime.Slimefun.api.inventory.DirtyChestMenu;

import lombok.Getter;

/**
 * A block that stored large amounts of 1 item
 *
 * @author Mooy1
 *
 * Thanks to FluffyBear for stuff to learn from
 */
@ParametersAreNonnullByDefault
public final class StorageUnit extends MenuBlock implements DistinctiveItem {

    /* Namespaced keys */
    static final NamespacedKey EMPTY_KEY = InfinityExpansion.createKey("empty"); // key for empty item
    static final NamespacedKey DISPLAY_KEY = InfinityExpansion.createKey("display"); // key for display item
    @Getter
    private static final NamespacedKey ITEM_KEY = InfinityExpansion.createKey("item"); // item key for item pdc
    @Getter
    private static final NamespacedKey AMOUNT_KEY = InfinityExpansion.createKey("stored"); // amount key for item pdc

    /* Menu slots */
    static final int INPUT_SLOT = 10;
    static final int DISPLAY_SLOT = 13;
    static final int STATUS_SLOT = 4;
    static final int OUTPUT_SLOT = 16;
    static final int INTERACT_SLOT = 22;

    /* Menu items */
    private static final ItemStack INTERACTION_ITEM = new CustomItemStack(Material.LIME_STAINED_GLASS_PANE,
            "&a快捷操作",
            "&b左键：&7取出 1 个物品",
            "&b右键：&7取出 1 组物品",
            "&bShift+左键：&7全部放入",
            "&bShift+右键：&7全部取出"
    );
    private static final ItemStack LOADING_ITEM = new CustomItemStack(Material.CYAN_STAINED_GLASS_PANE,
            "&b状态",
            "&7加载中..."
    );

    /* Instance constants */
    final int max;

    public StorageUnit(SlimefunItemStack item, int max, ItemStack[] recipe) {
        super(Groups.STORAGE, item, StorageForge.TYPE, recipe);
        this.max = max;

        addItemHandler(new BlockTicker() {

            @Override
            public boolean isSynchronized() {
                return true;
            }

            @Override
            public void tick(Block b, SlimefunItem item, SlimefunBlockData data) {
                if (data.isPendingRemove() || data != StorageCacheUtils.getBlock(b.getLocation())) {
                    return;
                }
                StorageCache cache = ensureCache(data, data.getBlockMenu());
                if (cache != null) {
                    cache.tick(b);
                }
            }

        }, new BlockBreakHandler(false, false) {

            @Override
            public void onPlayerBreak(BlockBreakEvent e, ItemStack item, List<ItemStack> drops) {
                // Slimefun catches handler exceptions and removes the block unless the event is cancelled.
                if (e.isCancelled()) {
                    return;
                }
                e.setCancelled(true);
                SlimefunBlockData data = StorageCacheUtils.getBlock(e.getBlock().getLocation());
                BlockMenu menu = data == null ? null : data.getBlockMenu();
                // Slimefun already sets pendingRemove before invoking the break handler.
                StorageCache cache = ensureCache(data, menu);
                List<ItemStack> contents = cache == null ? null : cache.prepareDrops();
                if (contents == null) {
                    e.getPlayer().sendMessage(ChatColor.RED + "存储数据尚未就绪或不完整，已阻止拆除，请稍后重试或联系管理员。");
                    return;
                }
                boolean dropsEnabled = e.isDropItems() && (e.getPlayer().getGameMode() != GameMode.CREATIVE
                        || Slimefun.getCfg().getBoolean("options.drop-block-creative"));
                if (!dropsEnabled && (!cache.isEmpty() || contents.size() > 1)) {
                    e.getPlayer().sendMessage(ChatColor.RED + "当前拆除不会产生掉落物，已阻止拆除有物品的存储单元。");
                    return;
                }
                drops.addAll(contents);
                e.setCancelled(false);
                if (!cache.isEmpty()) {
                    e.getPlayer().sendMessage(ChatColor.GREEN + "物品仍保存在存储单元中");
                }
            }

        });
    }

    @Override
    protected void onNewInstance(@Nonnull BlockMenu menu, @Nonnull Block b) {
        ensureCache(StorageCacheUtils.getBlock(b.getLocation()), menu);
    }

    // A location task can be skipped on chunk unload. The menu, not the location, owns the cache:
    // a late callback cannot reset a running unit or bind an old menu to a replacement block.
    @Nullable
    private StorageCache ensureCache(@Nullable SlimefunBlockData data, @Nullable BlockMenu menu) {
        if (data == null || !data.isDataLoaded() || !getId().equals(data.getSfId())
                || menu == null || menu.locked() || data.getBlockMenu() != menu) {
            return null;
        }
        StorageCache cache = StorageCache.attachedTo(menu);
        return cache != null ? cache : StorageCache.create(this, data, menu);
    }

    @Nullable
    StorageCache activeCache(BlockMenu menu) {
        StorageCache cache = StorageCache.attachedTo(menu);
        Location location = cache == null ? menu.getLocation() : cache.currentLocation();
        if (location == null || !location.isWorldLoaded() || !Bukkit.isOwnedByCurrentRegion(location)) {
            return null;
        }
        SlimefunBlockData data = StorageCacheUtils.getBlock(location);
        return data == null || data.isPendingRemove() ? null : ensureCache(data, menu);
    }

    @Nonnull
    @Override
    public Collection<ItemStack> getDrops() {
        return Collections.emptyList();
    }

    @Override
    protected void onPlace(@Nonnull BlockPlaceEvent e, @Nonnull Block b) {
        // Slimefun has created the block and its menu. Restore on the block's region before
        // the first tick, rather than following the player into another region on the next tick.
        e.setCancelled(true);
        Location location = b.getLocation();
        SlimefunBlockData data = StorageCacheUtils.getBlock(location);
        if (data == null || !getId().equals(data.getSfId()) || !data.isDataLoaded() || data.isPendingRemove()
                || data.getData(StorageCache.STORED_AMOUNT) != null) {
            e.getPlayer().sendMessage(ChatColor.RED + "存储数据尚未就绪，已取消放置。");
            return;
        }
        try {
            BlockMenu menu = data.getBlockMenu();
            if (menu == null || menu.locked()) {
                return;
            }
            ItemStack stack = e.getItemInHand();
            PersistentDataContainer tags = stack.getItemMeta().getPersistentDataContainer();
            ItemStack display = null;
            int amount = 0;
            if (tags.has(AMOUNT_KEY) || tags.has(ITEM_KEY)) {
                Pair<ItemStack, Integer> content = loadFromStack(stack);
                if (content == null) {
                    return;
                }
                display = content.getFirstValue();
                amount = content.getSecondValue();
            }
            if (StorageCache.place(this, data, menu, display, amount)) {
                e.setCancelled(false);
            }
        } finally {
            if (e.isCancelled()) {
                // Roll back only the record Slimefun created for this placement.
                if (data == StorageCacheUtils.getBlock(location)) {
                    Slimefun.getDatabaseManager().getBlockDataController().removeBlock(location);
                }
                e.getPlayer().sendMessage(ChatColor.RED + "存储数据无法还原，已取消放置，请联系管理员。");
            }
        }
    }

    @Override
    protected void setup(@Nonnull BlockMenuPreset blockMenuPreset) {
        blockMenuPreset.drawBackground(INPUT_BORDER, new int[] {
                0, 1, 2, 9, 11, 18, 19, 20
        });
        blockMenuPreset.drawBackground(BACKGROUND_ITEM, new int[] {
                3, 5, 12, 14, 21, 23
        });
        blockMenuPreset.drawBackground(OUTPUT_BORDER, new int[] {
                6, 7, 8, 15, 17, 24, 25, 26
        });
        blockMenuPreset.addMenuClickHandler(DISPLAY_SLOT, ChestMenuUtils.getEmptyClickHandler());
        blockMenuPreset.addItem(INTERACT_SLOT, INTERACTION_ITEM);
        blockMenuPreset.addItem(STATUS_SLOT, LOADING_ITEM);
    }

    @Nonnull
    @Override
    protected int[] getInputSlots(DirtyChestMenu dirtyChestMenu, ItemStack itemStack) {
        StorageCache cache = dirtyChestMenu instanceof BlockMenu menu ? activeCache(menu) : null;
        if (cache != null && (cache.isEmpty() || cache.matches(itemStack))) {
            cache.acceptPendingInput();
            return new int[] { INPUT_SLOT };
        }
        return new int[0];
    }

    @Override
    protected int[] getInputSlots() {
        return new int[] { INPUT_SLOT };
    }

    @Override
    protected int[] getOutputSlots() {
        return new int[] { OUTPUT_SLOT };
    }

    public void reloadCache(Block b) {
        SlimefunBlockData data = StorageCacheUtils.getBlock(b.getLocation());
        BlockMenu menu = data == null ? null : data.getBlockMenu();
        if (menu != null && !menu.locked() && getId().equals(data.getSfId()) && !data.isPendingRemove()
                && data.isDataLoaded() && Bukkit.isOwnedByCurrentRegion(b)) {
            // A failed admin reload must not let the stale cache overwrite the edited record.
            menu.addMenuClickHandler(STATUS_SLOT, ChestMenuUtils.getEmptyClickHandler());
            menu.addMenuClickHandler(INTERACT_SLOT, ChestMenuUtils.getEmptyClickHandler());
            menu.replaceExistingItem(STATUS_SLOT, LOADING_ITEM, false);
            ensureCache(data, menu);
        }
    }

    @Nullable
    public StorageCache getCache(Location location) {
        SlimefunBlockData data = StorageCacheUtils.getBlock(location);
        if (data == null || !getId().equals(data.getSfId()) || data.getBlockMenu() == null) {
            return null;
        }
        return StorageCache.attachedTo(data.getBlockMenu());
    }

    static void transferToStack(@Nonnull ItemStack source, @Nonnull ItemStack target) {
        Pair<ItemStack, Integer> data = loadFromStack(source);
        if (data != null) {
            target.setItemMeta(saveToStack(target.getItemMeta(), data.getFirstValue(),
                    ItemUtils.getItemName(data.getFirstValue()), data.getSecondValue()));
        }
    }

    static boolean pack(ItemStack drop, ItemStack display, String displayName, int amount) {
        if (!drop.setItemMeta(saveToStack(drop.getItemMeta(), display, displayName, amount))) {
            return false;
        }
        Pair<ItemStack, Integer> check = loadFromStack(drop);
        return check != null && check.getSecondValue() == amount && display.equals(check.getFirstValue());
    }

    public static ItemMeta saveToStack(ItemMeta meta, ItemStack displayItem, String displayName, int amount) {
        if (meta.hasLore()) {
            List<String> lore = meta.getLore();
            lore.add(ChatColor.GOLD + "已储存：" + displayName + ChatColor.YELLOW + " x " + amount);
            meta.setLore(lore);
        }
        meta.getPersistentDataContainer().set(ITEM_KEY, PersistentType.ITEM_STACK_OLD, displayItem);
        meta.getPersistentDataContainer().set(AMOUNT_KEY, PersistentDataType.INTEGER, amount);
        return meta;
    }

    @Nullable
    private static Pair<ItemStack, Integer> loadFromStack(ItemStack source) {
        if (source.hasItemMeta()) {
            PersistentDataContainer con = source.getItemMeta().getPersistentDataContainer();
            Integer amount = con.get(AMOUNT_KEY, PersistentDataType.INTEGER);
            if (amount != null) {
                ItemStack item = con.get(ITEM_KEY, PersistentType.ITEM_STACK_OLD);
                if (item != null) {
                    return new Pair<>(item, amount);
                }
            }
        }
        return null;
    }

    @Override
    public boolean canStack(@Nonnull ItemMeta sfItemMeta, @Nonnull ItemMeta itemMeta) {
        return sfItemMeta.getPersistentDataContainer().equals(itemMeta.getPersistentDataContainer());
    }
}
