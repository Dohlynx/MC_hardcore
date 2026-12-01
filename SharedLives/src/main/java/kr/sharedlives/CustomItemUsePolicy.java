package kr.sharedlives;

import org.bukkit.event.Event;
import org.bukkit.event.block.Action;

/**
 * Determines whether a custom item interaction may be handled.
 */
final class CustomItemUsePolicy {
    private CustomItemUsePolicy() {
    }

    static boolean shouldHandle(Action action, Event.Result useItemInHand) {
        boolean rightClick = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        return rightClick && useItemInHand != Event.Result.DENY;
    }
}
