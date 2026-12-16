package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "Totem หายตอนวาป" — the logout/duel-forfeit penalty.
 *
 * <p>The old penalty was {@code setHealth(0) + die()}, the death transition
 * itself, which never calls {@code LivingEntity#hurtServer} and therefore never
 * calls {@code checkTotemDeathProtection}. A totem in hand was still consumed
 * (the death loot pass saw it) but the player died anyway. The penalty now goes
 * through a normal damage hit first, and only falls back to the direct death
 * state where damage would be vetoed.
 */
class CombatKillPolicyTest {

	@Test
	void aLivingPlayerTakesANormalHitSoATotemCanWork() {
		assertEquals(CombatKillPolicy.Step.HURT, CombatKillPolicy.step(true, false));
	}

	@Test
	void aVetoedHitBecomesADirectDeath() {
		// Mid dimension change / client not loaded: ServerPlayer#isInvulnerableTo
		// refuses every hit, so hurtServer would silently do nothing.
		assertEquals(CombatKillPolicy.Step.DIE, CombatKillPolicy.step(true, true));
	}

	@Test
	void aRemovedPlayerIsLeftAlone() {
		assertEquals(CombatKillPolicy.Step.SKIP, CombatKillPolicy.step(false, false));
		assertEquals(CombatKillPolicy.Step.SKIP, CombatKillPolicy.step(false, true));
	}

	@Test
	void aTotemThatSavedThemEndsThePenalty() {
		assertTrue(CombatKillPolicy.totemSavedThem(true),
				"the totem was consumed, so killing them again would waste it");
		assertFalse(CombatKillPolicy.totemSavedThem(false), "no totem: the penalty still applies");
	}

	@Test
	void escapingCombatThroughAWorldChangeCannotBeTotemed() {
		// The whole point of killIfTaggedEscape: leaving the fight alive is the
		// exploit, so the hit must never be absorbable no matter the state.
		assertEquals(CombatKillPolicy.Step.DIE, CombatKillPolicy.step(true, false, false),
				"a world change while tagged is an escape, not a survivable hit");
		assertEquals(CombatKillPolicy.Step.DIE, CombatKillPolicy.step(true, true, false));
		assertEquals(CombatKillPolicy.Step.SKIP, CombatKillPolicy.step(false, false, false),
				"an entity that is already gone must not be touched");
	}

	@Test
	void aNormalLogoutStillLetsTheTotemWork() {
		assertEquals(CombatKillPolicy.Step.HURT, CombatKillPolicy.step(true, false, true));
	}

	@Test
	void theHitIsLethalEvenForAFullProtectionSet() {
		assertTrue(CombatKillPolicy.lethalDamage() > 40.0f,
				"twenty hearts plus armour must not leave a survivor without a totem");
	}
}
