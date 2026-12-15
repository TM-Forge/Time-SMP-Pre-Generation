package studio.timeandtime.claimmap.world;

/**
 * Decides whether a player who just logged in should be returned to the
 * dimension they were in when they left.
 *
 * <p>The server always puts a joining player into the lobby
 * ({@code PlayerListLobbyMixin}), so someone who logged out inside the Nether
 * came back to the lobby and had to walk the whole way again — the reported
 * "ออกเกมใน นรก แล้วเข้าใหม่ก็เข้าไปในนรกจุดล่าสุด". The saved position is only
 * usable when it still refers to a level that exists on this server; a world
 * that was unloaded or deleted must not swallow the player, so the caller falls
 * back to the lobby in that case.
 */
public final class LastDimensionPolicy {

	private LastDimensionPolicy() {
	}

	/**
	 * Whether a restore should be attempted right after login.
	 *
	 * @param enabled        the {@code returnToLastDimension} config switch
	 * @param hasRecord      a saved last position exists for this player
	 * @param dimensionUsable the saved dimension is still loadable on this server
	 */
	public static boolean shouldRestore(boolean enabled, boolean hasRecord, boolean dimensionUsable) {
		return enabled && hasRecord && dimensionUsable;
	}

	/**
	 * Whether a dimension may be restored at all.
	 *
	 * <p>The lobby is never restored: it is the default landing place and the
	 * player is already there. Restoring a player *into* a duel arena or a
	 * temporary world would also be wrong, so only the overworld, the vanilla
	 * Nether/End and a managed world's own dimensions qualify.
	 */
	public static boolean restorableDimension(boolean isLobby, boolean isKnownWorld) {
		return !isLobby && isKnownWorld;
	}

	/**
	 * How long after login the restore may run.
	 *
	 * <p>Vanilla adds the player to the level on the login packet, and moving the
	 * level in the same tick creates a duplicate entity and desyncs VMP's
	 * player-section map. A couple of ticks is enough for the join to settle.
	 */
	public static long restoreDelayTicks() {
		return 20L;
	}
}
