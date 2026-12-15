package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for the Fly check: when is "not standing on a solid block" genuine
 * hovering, and when is it only a support the block probe cannot see?
 *
 * <p>The check used to look at block collisions alone, so any player held up by
 * something else was treated as airborne: swimming at the surface (buoyancy
 * lifts the feet ~0.04/tick while {@code isInWater()} is already false because
 * the fluid height sits below the jump threshold), a bubble column, powder snow,
 * or a boat/entity underfoot. A trident riptide launch in rain adds the same
 * picture: the player rises with a small positive delta, the block probe finds
 * nothing, and 27+ air ticks later it looked like flight.</p>
 *
 * <p>So the verdict now needs positive evidence: either the streak actually
 * gained altitude, or the player stayed airborne for far longer than any
 * launch-shaped mechanic explains.</p>
 */
public final class AirSupportPolicy {
	private AirSupportPolicy() {
	}

	/** Horizontal sample radius (blocks) used when probing fluid under the feet. */
	public static final double FEET_RADIUS = 0.28;
	/** How far below the feet a fluid surface still counts as support. */
	public static final double FLUID_DEPTH = 0.7;
	/** A fluid surface this far above the feet still counts (standing in water). */
	public static final double FLUID_ABOVE = 0.1;
	/** Net rise over the whole air streak that only a flying player keeps up. */
	public static final double MIN_FLY_RISE = 2.0;
	/**
	 * Air ticks after which a streak with no net rise still counts. A launch,
	 * bounce or riptide glide always comes back down long before this.
	 */
	public static final int LONG_HOVER_TICKS = 60;

	/**
	 * True when a fluid surface lies within {@link #FLUID_DEPTH} below (or just
	 * above) the feet. {@code surfaceY} is the absolute top of the fluid column at
	 * each sampled column, or {@code Double.NEGATIVE_INFINITY} for a dry column.
	 */
	public static boolean fluidUnderFeet(double feetY, double... surfaceY) {
		for (double surface : surfaceY) {
			if (surface == Double.NEGATIVE_INFINITY) continue;
			if (surface >= feetY - FLUID_DEPTH && surface <= feetY + FLUID_ABOVE) return true;
		}
		return false;
	}

	/** Net vertical gain over the air streak. */
	public static boolean hasRisen(double startY, double currentY) {
		if (Double.isNaN(startY) || Double.isNaN(currentY)) return false;
		return currentY - startY >= MIN_FLY_RISE;
	}

	/**
	 * Final Fly verdict for a tick where the block probe found no ground.
	 *
	 * @param streakReady      hover streak reached its threshold (long enough in
	 *                         the air and not losing height)
	 * @param nonBlockSupport  fluid, powder snow or an entity is holding the player
	 * @param hasAirStartY     the streak has a recorded starting height
	 * @param airStartY        feet Y when the streak began
	 * @param currentY         feet Y now
	 * @param airTicks         length of the current air streak
	 */
	public static boolean isFlying(boolean streakReady, boolean nonBlockSupport,
			boolean hasAirStartY, double airStartY, double currentY, int airTicks) {
		if (!streakReady || nonBlockSupport) return false;
		if (hasAirStartY && hasRisen(airStartY, currentY)) return true;
		return airTicks >= LONG_HOVER_TICKS;
	}
}
