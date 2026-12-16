package studio.timeandtime.claimmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * FIFO login queue for a full server.
 *
 * <p>Vanilla turns the 26th player away the moment {@code max-players} is
 * reached. That is a closed door, not a queue: the player has to spam the
 * refresh button and hope. This class keeps the connection alive instead and
 * hands out slots in the order players arrived.
 *
 * <p>Capacity is counted as {@code cap - online - inFlight}: a player who was
 * just let through has not spawned yet, so the slot is reserved until
 * {@link #joined(UUID)} (or a disconnect) returns it. Without that, a burst of
 * joiners would all be admitted at once.
 *
 * <p>The class is pure (no Minecraft types, no clock of its own except
 * {@code nowMs} passed in) so the ordering rules are unit tested.
 */
public final class LoginQueue {

	/** What to tell one joining player. */
	public enum Decision {
		/** Not queued: the queue is off. */
		DISABLED,
		/** Let straight in; a slot was reserved for them. */
		ADMIT,
		/** Wait in line at {@link Result#position()} (1 = next). */
		QUEUED
	}

	public record Result(Decision decision, int position, int waiting, long waitMs) {
	}

	private static final class Waiter {
		final UUID uuid;
		final String name;
		final long sinceMs;

		Waiter(UUID uuid, String name, long sinceMs) {
			this.uuid = uuid;
			this.name = name;
			this.sinceMs = sinceMs;
		}
	}

	private final Deque<Waiter> waiting = new ArrayDeque<>();
	/** Players who were let through but have not spawned yet. */
	private final Set<UUID> inFlight = new HashSet<>();

	/**
	 * A player asks for a slot.
	 *
	 * @param enabled  the queue feature switch
	 * @param online   players currently in the world
	 * @param cap      hard limit (players allowed in the world)
	 * @param admitted already reserved (a second call for the same player)
	 */
	public Result request(UUID uuid, String name, boolean enabled, int online, int cap, long nowMs) {
		if (!enabled) return new Result(Decision.DISABLED, 0, 0, 0L);
		if (uuid == null) return new Result(Decision.QUEUED, waiting.size() + 1, waiting.size(), 0L);
		if (inFlight.contains(uuid)) return new Result(Decision.ADMIT, 0, waiting.size(), 0L);

		// Someone already waiting never jumps the line, even if a slot is free.
		// Slots already promised to an admitted-but-not-spawned player are
		// subtracted, so a burst of joins cannot overfill the server.
		if (waiting.isEmpty() && freeSlots(online, cap) - inFlight.size() > 0) {
			inFlight.add(uuid);
			return new Result(Decision.ADMIT, 0, 0, 0L);
		}

		for (Waiter w : waiting) {
			if (w.uuid.equals(uuid)) {
				return new Result(Decision.QUEUED, positionInLine(uuid), waiting.size(), nowMs - w.sinceMs);
			}
		}
		waiting.addLast(new Waiter(uuid, name, nowMs));
		return new Result(Decision.QUEUED, waiting.size(), waiting.size(), 0L);
	}

	/**
	 * Hands out the slots that became free, in arrival order.
	 *
	 * @return uuids that may now enter, head of the line first
	 */
	public List<UUID> drain(int online, int cap) {
		int free = freeSlots(online, cap) - inFlight.size();
		if (free <= 0 || waiting.isEmpty()) return List.of();
		List<UUID> promoted = new ArrayList<>(Math.min(free, waiting.size()));
		while (free > 0 && !waiting.isEmpty()) {
			Waiter w = waiting.pollFirst();
			inFlight.add(w.uuid);
			promoted.add(w.uuid);
			free--;
		}
		return promoted;
	}

	/** The reserved player actually spawned; the slot is now counted in online. */
	public void joined(UUID uuid) {
		if (uuid != null) inFlight.remove(uuid);
	}

	/** A player left the server or gave up: drop them from both lists. */
	public void remove(UUID uuid) {
		if (uuid == null) return;
		inFlight.remove(uuid);
		waiting.removeIf(w -> w.uuid.equals(uuid));
	}

	/** True when this player already holds a reserved slot. */
	public boolean isAdmitted(UUID uuid) {
		return uuid != null && inFlight.contains(uuid);
	}

	public boolean isWaiting(UUID uuid) {
		if (uuid == null) return false;
		for (Waiter w : waiting) {
			if (w.uuid.equals(uuid)) return true;
		}
		return false;
	}

	public int positionInLine(UUID uuid) {
		if (uuid == null) return 0;
		int position = 1;
		for (Waiter w : waiting) {
			if (w.uuid.equals(uuid)) return position;
			position++;
		}
		return 0;
	}

	public int size() {
		return waiting.size();
	}

	public int inFlight() {
		return inFlight.size();
	}

	/** How long the head of the line has been waiting (0 when empty). */
	public long headWaitMs(long nowMs) {
		Waiter head = waiting.peekFirst();
		return head == null ? 0L : Math.max(0L, nowMs - head.sinceMs);
	}

	/** Everyone still waiting, oldest first. */
	public List<UUID> waitingOrder() {
		List<UUID> ids = new ArrayList<>(waiting.size());
		for (Waiter w : waiting) ids.add(w.uuid);
		return ids;
	}

	public Map<UUID, Long> waitingSince() {
		Map<UUID, Long> out = new HashMap<>(waiting.size());
		for (Waiter w : waiting) out.put(w.uuid, w.sinceMs);
		return out;
	}

	public void clear() {
		waiting.clear();
		inFlight.clear();
	}

	public static int freeSlots(int online, int cap) {
		return Math.max(0, cap - Math.max(0, online));
	}

	/**
	 * The cap actually enforced: {@code configured} when positive (an owner can
	 * run a smaller world than server.properties allows), otherwise the vanilla
	 * maximum.
	 */
	public static int effectiveCap(int configured, int serverMax) {
		if (configured > 0) return configured;
		return Math.max(1, serverMax);
	}

	/** {@code "ตำแหน่งที่ 3 จาก 7"}, the line a queued player reads. */
	public static String positionText(int position, int waiting) {
		if (position <= 0) return "-";
		return "ตำแหน่งที่ " + position + " จาก " + Math.max(position, waiting);
	}

	/** Rough wait in whole minutes, using the observed join rate if there is one. */
	public static int estimateMinutes(int position, long avgWaitMs) {
		if (position <= 0 || avgWaitMs <= 0L) return 0;
		long ms = avgWaitMs * position;
		return (int) Math.max(1L, (ms + 59_999L) / 60_000L);
	}
}
