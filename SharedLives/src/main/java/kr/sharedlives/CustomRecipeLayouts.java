package kr.sharedlives;

import java.util.List;

import org.bukkit.Material;

/**
 * Crafting-grid layouts for SharedLives custom items.
 *
 * <p>Return compass patterns keep the compass in the exact center. The three
 * pearls and three amethyst shards occupy opposite straight lines, either
 * horizontally or vertically.</p>
 */
public final class CustomRecipeLayouts {
    public static final List<List<String>> RETURN_COMPASS_PATTERNS = List.of(
            List.of("PPP", " C ", "AAA"),
            List.of("AAA", " C ", "PPP"),
            List.of("P A", "PCA", "P A"),
            List.of("A P", "ACP", "A P")
    );

    public static final Material LIFE_CRYSTAL_CENTER_INGREDIENT = Material.GOLDEN_APPLE;
    public static final Material LIFE_CRYSTAL_RESULT_TYPE = Material.NETHER_STAR;

    public static final List<String> LIFE_CRYSTAL_PATTERN = List.of(
            "DDD",
            "DGD",
            "DDD"
    );

    private CustomRecipeLayouts() {
    }
}
