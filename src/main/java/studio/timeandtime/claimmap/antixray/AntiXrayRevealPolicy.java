package studio.timeandtime.claimmap.antixray;

/**
 * Pure rules behind what the anti-xray engine hides and for how long.
 *
 * <p>Kept separate from {@link AntiXrayEngine} so the choices can be unit-tested
 * without a world: the engine only calls these and does the copying.
 */
public final class AntiXrayRevealPolicy {

	/** How long a mined block stays revealed before hiding resumes. */
	public static final long REVEAL_TTL_MS = 90_000L;

	private AntiXrayRevealPolicy() {
	}

	/**
	 * Whether a block must be sent to the client as stone.
	 *
	 * @param strict       {@code antiXrayStrict}: hide every ore, sealed or not
	 * @param isOre        the block is one of the hidden ores
	 * @param isContainer  the block is a hidden container (chest, barrel, ...)
	 * @param allSixOpaque all six neighbours are opaque (the "sealed" rule)
	 * @param hideChests   {@code antiXrayHideChests}
	 * @param revealsContainer whether the container is currently revealed by its
	 *                     owner (a chest the player can see must not be stone)
	 */
	public static boolean shouldHide(boolean strict, boolean isOre, boolean isContainer,
			boolean allSixOpaque, boolean hideChests, boolean revealsContainer) {
		if (isContainer) {
			// A container the player is looking at, with open space in front of
			// it, must never be replaced by stone: that is exactly the "a box in
			// front of me turned into stone" report. Only containers that are
			// sealed inside rock are worth hiding (that is what a wall-hack
			// would find), so the sealed rule always applies to them and strict
			// mode does not override it.
			if (!hideChests) return false;
			if (revealsContainer) return false;
			return allSixOpaque;
		}
		if (!isOre) return false;
		// Ores follow the configured rule: strict hides even an exposed vein;
		// otherwise only fully sealed veins are hidden and a cave wall stays
		// visible.
		return strict || allSixOpaque;
	}

	/**
	 * Whether a mined block is still inside its reveal window.
	 *
	 * <p>Without this the chunk that is resent after a block change (or after
	 * the player walks away and back) hid the ore again, so a vein the player
	 * had already dug out appeared as stone — "ขุดแล้วกลายเป็นหิน".
	 */
	public static boolean stillRevealed(long nowMs, long revealedAtMs, long ttlMs) {
		if (revealedAtMs <= 0L) return false;
		long age = nowMs - revealedAtMs;
		// A clock that jumped backwards keeps the reveal rather than hiding a
		// block the player is standing in.
		return age < 0L || age < Math.max(1L, ttlMs);
	}

	/**
	 * Whether the reveal of a broken block should be sent to every nearby
	 * player.
	 *
	 * <p>It must not: {@code ServerChunkCache#blockChanged} and a broadcast
	 * block update both carry the <em>real</em> state, which hands the ore
	 * around a mined block to anyone nearby without them doing any work — a
	 * free x-ray for every player on the server. Only the player who actually
	 * broke the block gets the update.
	 */
	public static boolean broadcastRevealToOthers() {
		return false;
	}

	/** Radius (in blocks) of the reveal around a mined block: the block and its six faces. */
	public static int revealRadius() {
		return 1;
	}
}
