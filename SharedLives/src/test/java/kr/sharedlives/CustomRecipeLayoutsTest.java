package kr.sharedlives;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomRecipeLayoutsTest {
    @Test
    void returnCompassHasFourHorizontalAndVerticalArrangements() {
        assertEquals(4, CustomRecipeLayouts.RETURN_COMPASS_PATTERNS.size());

        for (List<String> pattern : CustomRecipeLayouts.RETURN_COMPASS_PATTERNS) {
            assertEquals(3, pattern.size());
            assertTrue(pattern.stream().allMatch(row -> row.length() == 3));
            assertEquals('C', pattern.get(1).charAt(1));
            assertEquals(3, count(pattern, 'P'));
            assertEquals(3, count(pattern, 'A'));
            assertEquals(1, count(pattern, 'C'));
            assertTrue(isStraightLine(pattern, 'P'));
            assertTrue(isStraightLine(pattern, 'A'));
        }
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

    private static long count(List<String> pattern, char symbol) {
        return pattern.stream()
                .flatMapToInt(String::chars)
                .filter(value -> value == symbol)
                .count();
    }

    private static boolean isStraightLine(List<String> pattern, char symbol) {
        List<int[]> positions = new ArrayList<>();
        for (int row = 0; row < pattern.size(); row++) {
            for (int column = 0; column < pattern.get(row).length(); column++) {
                if (pattern.get(row).charAt(column) == symbol) {
                    positions.add(new int[]{row, column});
                }
            }
        }
        if (positions.size() != 3) return false;

        int firstRow = positions.getFirst()[0];
        int firstColumn = positions.getFirst()[1];
        boolean sameRow = positions.stream().allMatch(position -> position[0] == firstRow);
        boolean sameColumn = positions.stream().allMatch(position -> position[1] == firstColumn);
        return sameRow || sameColumn;
    }
}
