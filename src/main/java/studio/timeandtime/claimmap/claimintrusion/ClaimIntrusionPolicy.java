package studio.timeandtime.claimmap.claimintrusion;

/**
 * Who keeps the spawn protection of a fresh join.
 *
 * <p>The 30-second join protection cancels <em>every</em> damage event, which is
 * right in the wild but wrong inside somebody else's claim: a player who walks
 * into a claimed cell they have no access to was untouchable, so a spider
 * guarding that claim could not defend it ("ในเขตคนอื่นแมงมุมตีคนที่มาไม่เข้า").
 *
 * <p>The owner and their members keep full protection — their own claim is the
 * one place they must never be punished for loading in. Everyone else loses it
 * the moment they stand inside a claim that is not theirs, so the claim's
 * monsters (and its PvP flag) work as intended.
 */
public final class ClaimIntrusionPolicy {

	private ClaimIntrusionPolicy() {
	}

	/**
	 * Whether the spawn protection still applies to damage taken now.
	 *
	 * @param inClaimableWorld the world has claims at all
	 * @param inClaim          the victim stands inside a claimed cell
	 * @param hasAccess        the victim owns that cell or is a member of it
	 * @param isHostileAttacker the damage comes from a hostile mob
	 * @param isPlayerAttacker the damage comes from another player
	 */
	public static boolean protectionStillApplies(boolean inClaimableWorld, boolean inClaim,
			boolean hasAccess, boolean isHostileAttacker, boolean isPlayerAttacker) {
		// Wilderness or a world without claims: the join protection is untouched.
		if (!inClaimableWorld || !inClaim) return true;
		// Their own claim: they are safe there, mob or player.
		if (hasAccess) return true;
		// Somebody else's claim: nothing protects an intruder from that claim's
		// monsters or from other players (the claim's own PvP flag still decides
		// the latter, further down the event chain).
		if (isHostileAttacker || isPlayerAttacker) return false;
		// Fall damage, fire, drowning and the like are not the claim's doing.
		return true;
	}
}
