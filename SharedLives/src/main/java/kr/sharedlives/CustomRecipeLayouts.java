package kr.sharedlives;

import java.util.List;

import org.bukkit.Material;

/**
 * Ingredient definitions for SharedLives custom recipes.
 */
public final class CustomRecipeLayouts {
    public static final List<Material> RETURN_COMPASS_INGREDIENTS = List.of(
            Material.COMPASS,
            Material.ENDER_PEARL,
            Material.ENDER_PEARL
    );

    public static final Material LIFE_CRYSTAL_CENTER_INGREDIENT = Material.GOLDEN_CARROT;
    public static final Material LIFE_CRYSTAL_LEGACY_ITEM_TYPE = Material.GOLDEN_APPLE;
    public static final Material LIFE_CRYSTAL_RESULT_TYPE = Material.NETHER_STAR;

    public static final List<String> LIFE_CRYSTAL_PATTERN = List.of(
            " D ",
            "DGD",
            " D "
    );

    private CustomRecipeLayouts() {
    }
}
