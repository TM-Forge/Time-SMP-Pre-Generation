package studio.timeandtime.claimmap;

/**
 * Pure rules for farm protection: can this entity trample crops/farmland here?
 *
 * <p>Vanilla turns farmland into dirt and breaks crops whenever any entity
 * falls on it (mobs and armour stands included). In a claim only the people
 * who actually have access to the cell may damage it — a wandering mob, a
 * villager or someone else's pet must not be able to flatten a field, which is
 * what the "blocks disappeared when the NPC walked past" reports described.</p>
 */
public final class FarmProtectionPolicy {

	private FarmProtectionPolicy() {
	}

	/**
	 * Whether the fall may be turned into damage at {@code pos}.
	 *
	 * @param claimableWorld the world has claims at all
	 * @param inClaim        the block sits inside a claimed cell
	 * @param isPlayer       the falling entity is a player (mobs never may)
	 * @param playerHasAccess that player owns the cell or is a member
	 */
	public static boolean mayTrample(boolean claimableWorld, boolean inClaim, boolean isPlayer,
			boolean playerHasAccess) {
		// Wilderness (or a non-claimable world): vanilla behaviour, unchanged.
		if (!claimableWorld || !inClaim) return true;
		// Inside a claim only an allowed player may damage the field. Mobs,
		// villagers, armour stands and other players' pets are all refused.
		return isPlayer && playerHasAccess;
	}
}
