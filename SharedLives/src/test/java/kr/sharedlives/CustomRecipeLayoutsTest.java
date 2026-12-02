package kr.sharedlives;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomRecipeLayoutsTest {
    @Test
    void returnCompassUsesOneCompassAndTwoEnderPearlsInAnyArrangement() {
        List<Material> ingredients = CustomRecipeLayouts.RETURN_COMPASS_INGREDIENTS;

        assertEquals(3, ingredients.size());
        assertEquals(1L, ingredients.stream().filter(type -> type == Material.COMPASS).count());
        assertEquals(2L, ingredients.stream().filter(type -> type == Material.ENDER_PEARL).count());
        assertFalse(ingredients.contains(Material.AMETHYST_SHARD));
    }

    @Test
    void lifeCrystalUsesGoldenAppleIngredientAndProducesNetherStar() {
        List<String> pattern = CustomRecipeLayouts.LIFE_CRYSTAL_PATTERN;

        assertEquals(List.of("DDD", "DGD", "DDD"), pattern);
        assertEquals(8, count(pattern, 'D'));
        assertEquals(1, count(pattern, 'G'));
        assertEquals('G', pattern.get(1).charAt(1));
        assertEquals(Material.GOLDEN_APPLE, CustomRecipeLayouts.LIFE_CRYSTAL_CENTER_INGREDIENT);
        assertEquals(Material.NETHER_STAR, CustomRecipeLayouts.LIFE_CRYSTAL_RESULT_TYPE);
    }


}
