package io.github.mooy1.infinityexpansion.items.mobdata;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.ParametersAreNonnullByDefault;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

import io.github.mooy1.infinityexpansion.categories.Groups;
import io.github.mooy1.infinitylib.machines.MachineLore;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.core.attributes.NotPlaceable;
import io.github.thebusybiscuit.slimefun4.core.attributes.RecipeDisplayItem;
import io.github.thebusybiscuit.slimefun4.libraries.dough.collections.RandomizedSet;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.CustomItemStack;

import net.guizhanss.guizhanlib.common.utils.StringUtil;
import net.guizhanss.minecraft.guizhanlib.gugu.minecraft.helpers.entity.EntityTypeHelper;

/**
 * A mob data card which will be able to be used in the {@link MobSimulationChamber}
 */
@ParametersAreNonnullByDefault
public final class MobDataCard extends SlimefunItem implements RecipeDisplayItem, NotPlaceable {

    static final Map<String, MobDataCard> CARDS = new HashMap<>();

    private static final String WIKI_PAGE = "mob-simulation";

    public static SlimefunItemStack create(String id, MobDataTier tier) {
        // 血压起来了
        String rawId = StringUtil.dehumanize(id);
        if (id.equalsIgnoreCase("Endermen")) {
            id = "Enderman";
        }

        String name = EntityTypeHelper.getName(StringUtil.dehumanize(id));

        return new SlimefunItemStack(
                rawId + "_DATA_CARD",
                tier.material,
                "&e" + name + "&b生物芯片",
                "&7插入生物模拟室中使用",
                "",
                MachineLore.energyPerSecond(tier.energy)
        );
    }

    public MobDataCard(String id, MobDataTier tier, ItemStack[] recipe) {
        super(Groups.MOB_SIMULATION, create(id, tier), MobDataInfuser.TYPE, recipe);
        this.tier = tier;
        this.intervalMultiplier = getIntervalMultiplier(id);
        CARDS.put(getId(), this);
    }

    public MobDataCard(SlimefunItemStack item, MobDataTier tier, ItemStack[] recipe) {
        super(Groups.MOB_SIMULATION, item, MobDataInfuser.TYPE, recipe);
        this.tier = tier;
        this.intervalMultiplier = getIntervalMultiplier(item.getItemId());
        CARDS.put(getId(), this);
    }

    final RandomizedSet<ItemStack> drops = new RandomizedSet<>();
    final MobDataTier tier;
    final int intervalMultiplier;

    public MobDataCard addDrop(ItemStack drop, float chance) {
        this.drops.add(drop, 1 / chance);
        return this;
    }

    public MobDataCard addDrop(ItemStack drop, int amount, float chance) {
        return addDrop(new CustomItemStack(drop, amount), chance);
    }

    public MobDataCard addDrop(Material drop, float chance) {
        return addDrop(new ItemStack(drop), chance);
    }

    public MobDataCard addDrop(Material drop, int amount, float chance) {
        return addDrop(new ItemStack(drop, amount), chance);
    }

    @Nonnull
    @Override
    public List<ItemStack> getDisplayRecipes() {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : this.drops) {
            items.add(null);
            items.add(item);
        }
        return items;
    }

    @Override
    public void postRegister() {
        addWikiPage(WIKI_PAGE);
    }

    private static int getIntervalMultiplier(String id) {
        String type = StringUtil.dehumanize(id).toUpperCase(java.util.Locale.ROOT);
        if (type.endsWith("_DATA_CARD")) {
            type = type.substring(0, type.length() - "_DATA_CARD".length());
        }
        if ("ENDERMEN".equals(type)) {
            type = "ENDERMAN";
        }

        try {
            EntityType entityType = EntityType.valueOf(type);
            if (!entityType.hasDefaultAttributes()) {
                return 1;
            }
            org.bukkit.attribute.AttributeInstance health =
                    entityType.getDefaultAttributes().getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            if (health == null) {
                return 1;
            }
            return Math.max(1, (int) Math.ceil(health.getDefaultValue() / 20D));
        } catch (IllegalArgumentException x) {
            return 1;
        }
    }
}
