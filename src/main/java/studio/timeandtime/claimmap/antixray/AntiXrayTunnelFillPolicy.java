package studio.timeandtime.claimmap.antixray;

/**
 * Pure rules for "filling" small underground air pockets with fake stone.
 *
 * <p>A freecam or a wall-hack does not only look for ores: the empty space
 * around a mined shaft (a hole under the feet, a crack, a one-block gap in the
 * rock) tells the cheater exactly where a real cave — and therefore the ores —
 * is, without digging anything. Sending those small pockets as stone hides that
 * map while leaving every real cave, mine and corridor untouched.
 *
 * <p>The test is deliberately the cheapest possible: an air block is filled
 * only when rock is found within {@code depth} blocks in <em>all six</em>
 * directions. That makes the pocket small in every axis, which is what a
 * sealed cavity is. A corridor or a cave runs far in at least one direction, so
 * one of the six rays stays in air and the block is left alone. A player's own
 * tunnel is long, so it is never filled either — and a chunk that currently
 * has a player inside it is skipped entirely, so nobody ever stands in fake
 * stone.
 */
public final class AntiXrayTunnelFillPolicy {

	private AntiXrayTunnelFillPolicy() {
	}

	/**
	 * Whether this air block is a small sealed pocket that may be sent as stone.
	 *
	 * @param enabled      {@code antiXrayFillTunnels}
	 * @param isPlainAir   the block is air (never a fluid, never a block entity)
	 * @param belowSurface the block sits under the column's surface height
	 * @param belowMaxY    the block is at or under {@code antiXrayMaxY}
	 * @param revealed     the player already saw this block for real
	 * @param sealedDepth  deepest distance to opaque rock in the six directions,
	 *                     or {@code -1} when a ray ran out of the allowed depth
	 * @param configuredDepth {@code antiXrayFillTunnelsDepth}
	 */
	public static boolean shouldFill(boolean enabled, boolean isPlainAir, boolean belowSurface,
			boolean belowMaxY, boolean revealed, int sealedDepth, int configuredDepth) {
		if (!enabled || !isPlainAir || !belowSurface || !belowMaxY || revealed) return false;
		if (configuredDepth < 1) return false;
		if (sealedDepth < 1) return false;
		return sealedDepth <= configuredDepth;
	}

	/**
	 * Whether a fill may be applied to the chunk at all.
	 *
	 * <p>A chunk with a player in it is never filled: their body is really
	 * there, so stone around it would enclose them. Freecam flies the camera
	 * away from the body, which is exactly the case that still gets filled.
	 */
	public static boolean mayFillChunk(boolean enabled, boolean hasPlayerInChunk) {
		return enabled && !hasPlayerInChunk;
	}

	/**
	 * Distance from air to opaque rock along one axis, capped.
	 *
	 * @param configuredDepth maximum distance that still counts as "sealed"
	 * @param foundAt         distance of the first opaque block, or
	 *                        {@link Integer#MAX_VALUE} / a value beyond the cap
	 *                        when the ray never hit rock
	 * @return the distance when it is within the cap, otherwise {@code -1}
	 *         (meaning "this direction is open, do not fill")
	 */
	public static int depthOfAxis(int configuredDepth, int foundAt) {
		if (configuredDepth < 1) return -1;
		if (foundAt < 1 || foundAt > configuredDepth) return -1;
		return foundAt;
	}
}
