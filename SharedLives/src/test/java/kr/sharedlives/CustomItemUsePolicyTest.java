package kr.sharedlives;

import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomItemUsePolicyTest {
    @Test
    void handlesRightClickAirWhenVanillaHasNoItemAction() {
        // RIGHT_CLICK_AIR may be cancelled because there is no block interaction.
        // The item-use result remains DEFAULT, so plugin-defined use should still run.
        assertTrue(CustomItemUsePolicy.shouldHandle(Action.RIGHT_CLICK_AIR, Event.Result.DEFAULT));
    }

    @Test
    void handlesRightClickBlockWhenItemUseIsAllowed() {
        assertTrue(CustomItemUsePolicy.shouldHandle(Action.RIGHT_CLICK_BLOCK, Event.Result.ALLOW));
        assertTrue(CustomItemUsePolicy.shouldHandle(Action.RIGHT_CLICK_BLOCK, Event.Result.DEFAULT));
    }

    @Test
    void respectsExplicitItemUseDenial() {
        assertFalse(CustomItemUsePolicy.shouldHandle(Action.RIGHT_CLICK_AIR, Event.Result.DENY));
        assertFalse(CustomItemUsePolicy.shouldHandle(Action.RIGHT_CLICK_BLOCK, Event.Result.DENY));
    }

    @Test
    void ignoresNonRightClickActions() {
        assertFalse(CustomItemUsePolicy.shouldHandle(Action.LEFT_CLICK_AIR, Event.Result.DEFAULT));
        assertFalse(CustomItemUsePolicy.shouldHandle(Action.LEFT_CLICK_BLOCK, Event.Result.ALLOW));
        assertFalse(CustomItemUsePolicy.shouldHandle(Action.PHYSICAL, Event.Result.DEFAULT));
    }
}
