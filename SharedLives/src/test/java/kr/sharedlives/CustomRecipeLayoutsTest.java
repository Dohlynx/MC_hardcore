package kr.sharedlives;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class CustomRecipeLayoutsTest {
    @Test
    void returnCompassUsesOneCompassAndTwoEnderPearlsInAnyArrangement() {
        List<Material> ingredients = CustomRecipeLayouts.RETURN_COMPASS_INGREDIENTS;

        assertEquals(3, ingredients.size());
        assertEquals(1L, ingredients.stream().filter(type -> type == Material.COMPASS).count());
        assertEquals(2L, ingredients.stream().filter(type -> type == Material.ENDER_PEARL).count());
        assertFalse(ingredients.contains(Material.AMETHYST_SHARD));
    }

    private static long count(List<String> pattern, char symbol) {
        return pattern.stream()
                .flatMapToInt(String::chars)
                .filter(value -> value == symbol)
                .count();
    }

    @Test
    void lifeCrystalUsesGoldenCarrotAndFourDiamondsInCrossAndProducesNetherStar() {
        List<String> pattern = CustomRecipeLayouts.LIFE_CRYSTAL_PATTERN;

        assertEquals(List.of(" D ", "DGD", " D "), pattern);
        assertEquals(4, count(pattern, 'D'));
        assertEquals(1, count(pattern, 'G'));
        assertEquals('G', pattern.get(1).charAt(1));
        assertEquals('D', pattern.get(0).charAt(1));
        assertEquals('D', pattern.get(1).charAt(0));
        assertEquals('D', pattern.get(1).charAt(2));
        assertEquals('D', pattern.get(2).charAt(1));
        assertEquals(Material.GOLDEN_CARROT, CustomRecipeLayouts.LIFE_CRYSTAL_CENTER_INGREDIENT);
        assertEquals(Material.GOLDEN_APPLE, CustomRecipeLayouts.LIFE_CRYSTAL_LEGACY_ITEM_TYPE);
        assertEquals(Material.NETHER_STAR, CustomRecipeLayouts.LIFE_CRYSTAL_RESULT_TYPE);
    }
}
