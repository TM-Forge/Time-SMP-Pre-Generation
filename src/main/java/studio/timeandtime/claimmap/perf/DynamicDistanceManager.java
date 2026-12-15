package studio.timeandtime.claimmap.perf;

import net.minecraft.server.MinecraftServer;

/**
 * Adaptive view/simulation distance driven by rolling MSPT.
 *
 * <p>The owner's {@code server.properties} is the ceiling: {@code view-distance}
 * is the most this manager will ever ask for, and the simulation distance never
 * goes above it either. A server with {@code view-distance=7} therefore stays at
 * (at most) 7 even while it is idle and fast; the manager only ever lowers from
 * there under load and climbs back up to the ceiling afterwards.
 *
 * <p>The old version had no ceiling at all: it walked the distance up to 12 in
 * ten-second steps the moment MSPT dropped under 22 ms, which on this host meant
 * a spike from 7 to 12 while the server was still streaming chunks. That is what
 * turned a short catch-up into the 46-second tick behind which tripped the
 * watchdog. Two guards keep the climb calm now:
 *
 * <ul>
 *   <li>a ceiling read from {@code server.properties} (never exceeded), and</li>
 *   <li>a cool-down after a drop, so the manager cannot ping-pong a distance
 *       every check interval.</li>
 * </ul>
 *
 * <p>A panic brake covers the case where MSPT blew far past the budget: the
 * distance drops straight to the minimum and the ceiling lowers with it, because
 * raising it again would risk the same spike that caused the overload.
 */
public final class DynamicDistanceManager {
	public static final int MIN_VIEW = 4;
	public static final int MIN_SIM = 3;
	/** MSPT above this is treated as overloaded and the distance goes down. */
	public static final double DROP_MSPT = 42.0;
	/** MSPT below this (and cool-down elapsed) lets the distance climb again. */
	public static final double RAISE_MSPT = 18.0;
	/** MSPT above this is a runaway tick: drop the ceiling to the minimum. */
	public static final double PANIC_MSPT = 250.0;
	/** Ticks to wait after a drop before trying to climb again (60 s). */
	public static final int COOLDOWN_TICKS = 1_200;

	/** What one check decided: the distances to apply and why. */
	public record Step(int view, int sim, boolean dropped, boolean panicked) {
		boolean changed(int currentView, int currentSim) {
			return view != currentView || sim != currentSim;
		}
	}

	private int lastAdjustTick;
	private int lastDropTick;
	private int ceiling = -1;

	/** Test seam and world reload: forget the ceiling and cool-down. */
	public void reset() {
		lastAdjustTick = 0;
		lastDropTick = 0;
		ceiling = -1;
	}

	/** Ceiling this manager settled on; -1 until the first check. */
	public int ceiling() {
		return ceiling;
	}

	/**
	 * The ceiling is the live view distance on the first check (still exactly
	 * what {@code server.properties} asked for), optionally capped from config.
	 * It only ever moves down afterwards.
	 */
	public int ceilingFor(int liveViewDistance, int maxView) {
		if (ceiling < 0) {
			int cap = Math.max(MIN_VIEW, liveViewDistance);
			if (maxView > 0) cap = Math.min(cap, Math.max(MIN_VIEW, maxView));
			ceiling = cap;
		}
		return ceiling;
	}

	/**
	 * The decision for one check, with no Minecraft types so it can be tested:
	 * {@code liveView} is what the server would use without this manager, and
	 * {@code tick} is the server tick count that drives the intervals.
	 */
	public Step step(int tick, double mspt, int liveView, int currentView, int currentSim, int maxView) {
		int cap = Math.max(MIN_VIEW, Math.min(ceilingFor(liveView, maxView), liveView));

		// A ceiling lowered under the live value (config change, or a panic brake
		// on an earlier tick) is applied at once, ahead of the cool-down: the
		// server must not keep streaming what it already decided it cannot.
		if (currentView > cap) return new Step(cap, Math.min(currentSim, cap), false, false);

		if (mspt >= PANIC_MSPT) {
			// A tick this far behind the budget is not a blip: stop streaming at
			// the maximum and remember that this server cannot sustain it.
			ceiling = MIN_VIEW;
			lastDropTick = tick;
			return new Step(MIN_VIEW, MIN_SIM, true, true);
		}

		if (mspt > DROP_MSPT) {
			lastDropTick = tick;
			if (currentSim > MIN_SIM) return new Step(currentView, currentSim - 1, true, false);
			if (currentView > MIN_VIEW) return new Step(currentView - 1, currentSim, true, false);
			return new Step(currentView, currentSim, true, false);
		}

		if (tick - lastDropTick < COOLDOWN_TICKS) return new Step(currentView, currentSim, false, false);
		if (mspt >= RAISE_MSPT) return new Step(currentView, currentSim, false, false);

		// Climb view distance back to the ceiling first, then give simulation
		// distance whatever headroom is left under it.
		if (currentView < cap) return new Step(Math.min(cap, currentView + 1), currentSim, false, false);
		if (currentSim < cap) return new Step(currentView, currentSim + 1, false, false);
		return new Step(currentView, currentSim, false, false);
	}

	/**
	 * @param checkTicks how often to re-check, in server ticks
	 * @param maxView    configured hard cap; 0 keeps the properties value
	 */
	public void tick(MinecraftServer server, int checkTicks, int maxView) {
		int tick = server.getTickCount();
		if (tick - lastAdjustTick < Math.max(1, checkTicks)) return;
		lastAdjustTick = tick;

		if (server.getPlayerList().getPlayerCount() == 0) return;

		var list = server.getPlayerList();
		int liveView = list.getViewDistance();
		int curView = liveView;
		int curSim = list.getSimulationDistance();
		double mspt = server.getAverageTickTimeNanos() / 1_000_000.0;

		Step step = step(tick, mspt, liveView, curView, curSim, maxView);
		if (step.view() != curView) list.setViewDistance(step.view());
		if (step.sim() != curSim) list.setSimulationDistance(step.sim());
	}
}
