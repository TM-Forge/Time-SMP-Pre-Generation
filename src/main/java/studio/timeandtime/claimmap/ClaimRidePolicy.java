package studio.timeandtime.claimmap;

/**
 * Pure decision helpers for {@link ClaimRideGuard}, kept separate so they can be
 * unit tested without a running server.
 *
 * <p>The rule (per plan): a boat, minecart, or any mount that has an owner or a
 * saddle may not be taken into a claim the rider is not a member of. The claim
 * protection itself is unchanged — this only bounces the mount back out.
 */
public final class ClaimRidePolicy {
	private ClaimRidePolicy() {
	}

	/**
	 * True when the entity a player is riding must be watched: a vehicle
	 * (boat/minecart) or a mount with an owner or a saddle.
	 */
	public static boolean isGuarded(boolean isVehicle, boolean hasOwner, boolean hasSaddle) {
		return isVehicle || hasOwner || hasSaddle;
	}

	/** While riding: eject when inside a claim none of the passengers may use. */
	public static boolean shouldEjectRidden(boolean claimableWorld, boolean hasCell, boolean anyPassengerHasAccess) {
		return claimableWorld && hasCell && !anyPassengerHasAccess;
	}

	/**
	 * Sweep: eject a stranded entity only when its owner is known and lacks
	 * access. Unknown owners are left alone so a claim owner's own boat is not
	 * thrown out of their own claim.
	 */
	public static boolean shouldSweepEject(boolean claimableWorld, boolean hasCell, boolean ownerKnown,
			boolean ownerHasAccess) {
		return claimableWorld && hasCell && ownerKnown && !ownerHasAccess;
	}
}
