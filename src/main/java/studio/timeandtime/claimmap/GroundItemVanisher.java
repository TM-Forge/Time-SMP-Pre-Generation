package studio.timeandtime.claimmap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * Deletes a dropped item the moment its chunk is loaded again.
 *
 * <p>{@link GroundItemCleaner} only sweeps chunks that are loaded right now, so
 * an item dropped where nobody goes is never reached: it sits in an unloaded
 * chunk, costs nothing, but keeps existing forever. This class closes that gap
 * without force-loading anything:</p>
 *
 * <ol>
 *   <li>a dropped item leaves memory with its chunk — it gets {@link #TAG},</li>
 *   <li>the item is loaded again later — the load is refused, so it is gone
 *       before any player can pick it up.</li>
 * </ol>
 *
 * <p>The tag persists because vanilla saves {@code Tags} with the entity, and
 * the unload callback runs before the chunk is serialised. Items in chunks that
 * are never loaded keep the tag on disk and vanish the first time somebody
 * walks past — which is exactly when they would otherwise have reappeared. No
 * chunk is loaded on their behalf.</p>
 *
 * <p>Only {@link ItemEntity} is touched: players, animals, vehicles and
 * containers are never marked and never refused.</p>
 */
public final class GroundItemVanisher {
	/** Written onto dropped items whose chunk is unloaded; swept on the next load. */
	public static final String TAG = "timesmp_stale_drop";

	private final ClaimMapConfig cfg;

	public GroundItemVanisher(ClaimMapConfig cfg) {
		this.cfg = cfg;
	}

	public void register() {
		ServerEntityEvents.ENTITY_UNLOAD.register(this::onUnload);
		ServerEntityEvents.ALLOW_LOAD.register(this::onAllowLoad);
	}

	private void onUnload(Entity entity, ServerLevel level) {
		if (!cfg.itemVanishOnReturn) return;
		mark(entity);
	}

	/**
	 * Returning {@code false} makes the entity manager skip this entity, so the
	 * item never enters the world and never reaches a player.
	 */
	private boolean onAllowLoad(Entity entity, ServerLevel level,
			net.minecraft.world.entity.EntitySpawnReason reason, boolean loadedFromDisk) {
		if (!cfg.itemVanishOnReturn) return true;
		if (!loadedFromDisk) return true;
		return !isStale(entity);
	}

	/** Pure predicate, kept separate so the rule is testable without a server. */
	static boolean isStale(Entity entity) {
		return entity instanceof ItemEntity && entity.entityTags().contains(TAG);
	}

	/** Best effort: a chunk that cannot be marked simply behaves as it does today. */
	static void mark(Entity entity) {
		if (!(entity instanceof ItemEntity)) return;
		if (entity.entityTags().contains(TAG)) return;
		try {
			entity.addTag(TAG);
		} catch (UnsupportedOperationException ignored) {
			// Read-only tag set; nothing to do.
		}
	}
}
