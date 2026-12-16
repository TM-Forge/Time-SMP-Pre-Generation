package studio.timeandtime.claimmap;

/**
 * How a combat-logout / duel-forfeit kill is applied.
 *
 * <p>The penalty used to be {@code setHealth(0) + die()}, which is the state
 * transition itself and never goes through {@code LivingEntity#hurtServer}. Two
 * consequences: a Totem of Undying in either hand was ignored (its
 * {@code checkTotemDeathProtection} only runs inside {@code hurtServer}), so the
 * totem was destroyed for nothing, and no death message/damage attribution was
 * recorded.
 *
 * <p>Now a normal damage hit is used whenever one is possible, so a totem
 * behaves exactly as it does everywhere else. A direct {@code die()} is kept
 * for two cases:
 *
 * <ul>
 *   <li>damage cannot land at all — mid-dimension-change and before the client
 *       confirmed the new dimension, where {@code ServerPlayer#isInvulnerableTo}
 *       vetoes every hit;</li>
 *   <li>the penalty must not be survivable — a combat-tagged player who changes
 *       world is escaping, so {@code killIfTaggedEscape} forbids the totem
 *       ({@link #step(boolean, boolean, boolean)} with
 *       {@code totemMaySave = false}). A totem is the escape tool of choice in
 *       combat: leave one in the offhand, change world, and the penalty hit is
 *       eaten for free. That loophole is closed here.</li>
 * </ul>
 */
public final class CombatKillPolicy {

	public enum Step {
		/** Apply a normal damage hit; a totem may absorb it. */
		HURT,
		/** Force the death state directly; damage would be vetoed. */
		DIE,
		/** The player is gone already; nothing left to do. */
		SKIP
	}

	private CombatKillPolicy() {
	}

	/**
	 * @param alive              the player entity still exists and is alive
	 * @param damageWouldBeVetoed true when {@code isInvulnerableTo} would refuse
	 *                             a normal hit (dimension change / client not loaded)
	 */
	public static Step step(boolean alive, boolean damageWouldBeVetoed) {
		return step(alive, damageWouldBeVetoed, true);
	}

	/**
	 * @param alive              the player entity still exists and is alive
	 * @param damageWouldBeVetoed true when {@code isInvulnerableTo} would refuse
	 *                             a normal hit (dimension change / client not loaded)
	 * @param totemMaySave       {@code true} for a normal hit where a totem is a
	 *                           legitimate save; {@code false} when the penalty is
	 *                           deliberately unsurvivable (world change while
	 *                           combat-tagged), which forces the direct death state
	 */
	public static Step step(boolean alive, boolean damageWouldBeVetoed, boolean totemMaySave) {
		if (!alive) return Step.SKIP;
		return damageWouldBeVetoed || !totemMaySave ? Step.DIE : Step.HURT;
	}

	/**
	 * What to do after a {@link Step#HURT} hit.
	 *
	 * @param stillAlive the player survived the hit
	 * @return {@code true} when a totem consumed the hit and the player must be
	 *         left alive. The totem did its job — the death penalty is spent, and
	 *         killing them a second time would destroy the totem for nothing.
	 */
	public static boolean totemSavedThem(boolean stillAlive) {
		return stillAlive;
	}

	/**
	 * Damage amount used for the hit. Large enough that armour, protection and
	 * absorption cannot turn a twenty-heart player into a survivor, but finite so
	 * every vanilla damage calculation still runs.
	 */
	public static float lethalDamage() {
		return 1_000.0f;
	}
}
