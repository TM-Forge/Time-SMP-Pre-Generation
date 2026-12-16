package studio.timeandtime.claimmap.perf;

import net.minecraft.server.MinecraftServer;

/**
 * Adaptive view/simulation distance driven by rolling MSPT.
 *
 * <p>Policy: <b>open high, step down</b>. {@code dynamicDistanceMaxView}
 * (default 12) is the distance the server runs at as soon as players are
 * online; when the tick cannot keep up the manager lowers the distance one step
 * at a time (heavier overload two steps), and climbs it back slowly once the
 * server is calm again.
 *
 * <p>Simulation distance is deliberately not raised to the view target: it keeps
 * whatever {@code simulation-distance} in {@code server.properties} asked for
 * (4 here), because simulating entities in a 12-chunk radius is what turns a
 * busy world into a lag spike. The manager only ever lowers it under load.
 *
 * <p>Guards against the oscillation the old version had:
 *
 * <ul>
 *   <li>a 30 s cool-down after any drop, so it cannot ping-pong every check,</li>
 *   <li>a panic brake (MSPT past {@link #PANIC_MSPT}) that goes straight to the
 *       minimum instead of walking down while the server is already drowning.</li>
 * </ul>
 */
public final class DynamicDistanceManager {
	public static final int MIN_VIEW = 4;
	public static final int MIN_SIM = 3;
	/** Default for {@code dynamicDistanceMaxView}: open at 12 and step down. */
	public static final int DEFAULT_MAX_VIEW = 12;
	/** MSPT above this is overloaded: lower distances. */
	public static final double DROP_MSPT = 42.0;
	/** MSPT above this is badly overloaded: lower two view steps at once. */
	public static final double HEAVY_MSPT = 80.0;
	/** MSPT below this (and cool-down elapsed) lets the distance climb again. */
	public static final double RAISE_MSPT = 18.0;
	/** MSPT above this is a runaway tick: jump to the minimum. */
	public static final double PANIC_MSPT = 250.0;
	/** Ticks to wait after a drop before climbing again (30 s at 20 TPS). */
	public static final int COOLDOWN_TICKS = 600;

	/**
	 * View-distance ceiling by player count. The tick cost of a chunk is paid
	 * per player who is near it, so a full server gets a tighter radius than a
	 * quiet one: 12 chunks up to 5 players, then 10 / 8 / 6. Raising the number
	 * only re-opens distance the MSPT check already allows.
	 */
	public static int capForPlayers(int players) {
		if (players <= 5) return 12;
		if (players <= 12) return 10;
		if (players <= 24) return 8;
		return 6;
	}

	/** What one check decided: the distances to apply and why. */
	public record Step(int view, int sim, boolean dropped, boolean panicked) {
	}

	private int lastAdjustTick;
	private int lastDropTick;
	private boolean opened;
	private int simCeiling = -1;

	/** Test seam and world reload: restart from the "open at the target" state. */
	public void reset() {
		lastAdjustTick = 0;
		lastDropTick = 0;
		opened = false;
		simCeiling = -1;
	}

	/** Simulation-distance ceiling learnt on the first check; -1 until then. */
	public int simCeiling() {
		return simCeiling;
	}

	/**
	 * The simulation distance the server runs at before this manager starts
	 * lowering it. Fixed from the first check, so it can never be raised past
	 * what {@code server.properties} asked for.
	 */
	public int simCeilingFor(int liveSimDistance) {
		if (simCeiling < 0) simCeiling = Math.max(MIN_SIM, liveSimDistance);
		return simCeiling;
	}

	/**
	 * The decision for one check. Pure logic (no Minecraft types) so it can be
	 * unit tested: {@code targetView} is the distance to open at,
	 * {@code liveSim} is what {@code server.properties} asked for,
	 * {@code currentView}/{@code currentSim} are what the server uses now.
	 */
	public Step step(int tick, double mspt, int liveSim, int currentView, int currentSim, int targetView) {
		int target = Math.max(MIN_VIEW, targetView);
		int simTarget = Math.max(MIN_SIM, Math.min(simCeilingFor(liveSim), target));

		// First check with players: open at the target distance. Opening at 12
		// and stepping down is the wanted shape; walking up to it was the bug.
		if (!opened) {
			opened = true;
			return new Step(target, Math.min(currentSim, simTarget), false, false);
		}

		if (mspt >= PANIC_MSPT) {
			lastDropTick = tick;
			return new Step(MIN_VIEW, MIN_SIM, true, true);
		}

		if (mspt > DROP_MSPT) {
			lastDropTick = tick;
			int step = mspt >= HEAVY_MSPT ? 2 : 1;
			if (currentView > MIN_VIEW) {
				return new Step(Math.max(MIN_VIEW, currentView - step), currentSim, true, false);
			}
			if (currentSim > MIN_SIM) return new Step(currentView, currentSim - 1, true, false);
			return new Step(currentView, currentSim, true, false);
		}

		if (tick - lastDropTick < COOLDOWN_TICKS) return new Step(currentView, currentSim, false, false);
		if (mspt >= RAISE_MSPT) return new Step(currentView, currentSim, false, false);

		// Calm again: climb back one step per check, simulation distance last.
		if (currentView < target) return new Step(Math.min(target, currentView + 1), currentSim, false, false);
		if (currentSim < simTarget) return new Step(currentView, currentSim + 1, false, false);
		return new Step(currentView, currentSim, false, false);
	}

	/**
	 * @param checkTicks how often to re-check, in server ticks
	 * @param targetView distance to open at and climb back to (0 = default 12)
	 */
	public void tick(MinecraftServer server, int checkTicks, int targetView) {
		int tick = server.getTickCount();
		if (tick - lastAdjustTick < Math.max(1, checkTicks)) return;
		lastAdjustTick = tick;

		if (server.getPlayerList().getPlayerCount() == 0) return;

		var list = server.getPlayerList();
		int curView = list.getViewDistance();
		int curSim = list.getSimulationDistance();
		int liveSim = simCeiling < 0 ? curSim : simCeiling;
		double mspt = server.getAverageTickTimeNanos() / 1_000_000.0;

		int target = targetView > 0 ? targetView : DEFAULT_MAX_VIEW;
		// Never crowd a full server: the cap only lowers the target, MSPT still
		// has the final say in step().
		target = Math.max(MIN_VIEW, Math.min(target, capForPlayers(list.getPlayerCount())));
		Step step = step(tick, mspt, liveSim, curView, curSim, target);
		if (step.view() != curView) list.setViewDistance(step.view());
		if (step.sim() != curSim) list.setSimulationDistance(step.sim());
	}
}
