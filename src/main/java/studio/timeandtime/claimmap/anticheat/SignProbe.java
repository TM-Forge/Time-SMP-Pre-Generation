package studio.timeandtime.claimmap.anticheat;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Sign translation probe (MC-265322): asks the client what it knows.
 *
 * <p>The server fabricates a sign whose lines are <em>keybind</em> components,
 * force-opens and force-closes the sign editor in the same tick, and reads the
 * text the client hands back. Opening the editor copies each component's
 * resolved form into the edit boxes, so a vanilla client echoes the raw key id
 * ({@code key.freecam.toggle}) while a client that actually registered that
 * keybind answers with the bound key's name ("Right Shift"). A reply that is
 * not the raw id proves the mod is installed. The fourth line carries a nonce
 * so a reply is only ever read against its own probe, and the whole sequence
 * never touches the server's world — the fake block is reverted in the same
 * packet burst.
 *
 * <p>This exploits a known client-side vulnerability; it reports what a client
 * has <em>installed</em>, which is why the result feeds the normal VL system
 * instead of kicking on sight.
 */
public final class SignProbe {
	/** Key lines per sign; the fourth line carries the nonce. */
	public static final int KEY_LINES = 3;
	/** Reply window before a probe counts as unanswered (ms). */
	public static final long REPLY_TIMEOUT_MS = 5_000L;
	/** First probe this long after join, while terrain is still loading (ms). */
	public static final long JOIN_DELAY_MS = 3_000L;
	/** Re-probe delay after a hit, so a second confirming hit can kick (ms). */
	public static final long RETRY_AFTER_HIT_MS = 5_000L;

	/** Outcome of reading one probe reply. */
	public enum Reply {
		/** A probed key resolved — the mod is installed. */
		HIT,
		/** Every key echoed its raw id (or was left blank) — vanilla client. */
		CLEAN,
		/** Not an answer to our probe (foreign or malformed). */
		UNMATCHED
	}

	/** A probe in flight, awaiting the client's sign reply. */
	public record Pending(BlockPos pos, String nonce, List<String> rawKeys, long sentAtMs) {
	}

	private SignProbe() {
	}

	/**
	 * Pure keybind-mode evaluation (unit-tested): vanilla echoes the raw key id
	 * (and exploit-blocking clients blank or pad it), anything else is the
	 * bound key name of a registered mod keybind.
	 */
	public static Reply evaluateLine(String rawKey, String reply) {
		if (reply == null || reply.isBlank()) return Reply.CLEAN;
		// The raw id, or the raw id with padding a patched client appends.
		if (reply.contains(rawKey)) return Reply.CLEAN;
		return Reply.HIT;
	}

	/**
	 * Pure reply matching (unit-tested): the nonce ties a reply to its probe;
	 * any resolved key line makes the whole sign a hit.
	 */
	public static Reply match(Pending pending, List<String> lines) {
		if (pending == null || lines == null || lines.size() < 4) return Reply.UNMATCHED;
		if (!pending.nonce().equals(lines.get(3).trim())) return Reply.UNMATCHED;
		boolean hit = false;
		List<String> keys = pending.rawKeys();
		for (int i = 0; i < keys.size() && i < 3; i++) {
			if (evaluateLine(keys.get(i), lines.get(i)) == Reply.HIT) hit = true;
		}
		return hit ? Reply.HIT : Reply.CLEAN;
	}

	/** Parse the configured comma-separated key list (unit-tested). */
	public static List<String> parseKeys(String raw) {
		if (raw == null || raw.isBlank()) return List.of();
		List<String> keys = new ArrayList<>();
		for (String part : raw.split(",")) {
			String key = part.trim();
			if (!key.isEmpty() && !keys.contains(key)) keys.add(key);
		}
		return List.copyOf(keys);
	}

	/**
	 * Split keys into probe batches of at most {@code size} (unit-tested):
	 * one sign carries {@link #KEY_LINES} key lines, so a cycle sends one sign
	 * per batch and every configured key is asked on the first probe instead
	 * of rotating through a third of them per cycle.
	 */
	public static List<List<String>> batches(List<String> keys, int size) {
		List<List<String>> out = new ArrayList<>();
		for (int i = 0; i < keys.size(); i += size) {
			out.add(List.copyOf(keys.subList(i, Math.min(i + size, keys.size()))));
		}
		return out;
	}

	/**
	 * An air block outside the normal view: above the head first (never under
	 * the crosshair), under the feet as a fallback. {@code null} when the area
	 * is solid or not loaded, in which case no probe is sent. {@code used}
	 * keeps concurrent signs of one cycle on distinct blocks.
	 */
	private static BlockPos probePos(ServerPlayer p, java.util.Set<BlockPos> used) {
		BlockPos base = p.blockPosition();
		var level = p.level();
		for (BlockPos candidate : List.of(base.above(3), base.below(2), base.above(5),
				base.below(4), base.above(7), base.below(6))) {
			if (!used.contains(candidate) && level.hasChunkAt(candidate)
					&& level.getBlockState(candidate).isAir()) {
				return candidate;
			}
		}
		return null;
	}

	/**
	 * Sends one probe sign for {@code rawKeys} (up to {@link #KEY_LINES}) and
	 * returns what was asked, or {@code null} when no free air block was
	 * available. The packet order is what makes the trick work: place the
	 * sign, set its keybind lines, open the editor (which resolves them into
	 * the edit boxes), close it (which sends the resolved text back), then
	 * restore the block — all inside one tick, so the player never sees a
	 * screen.
	 */
	public static Pending send(ServerPlayer p, List<String> rawKeys, java.util.Set<BlockPos> used) {
		if (rawKeys == null || rawKeys.isEmpty()) return null;
		BlockPos pos = probePos(p, used);
		if (pos == null) return null;

		String nonce = UUID.randomUUID().toString().substring(0, 8);
		List<Component> messages = new ArrayList<>(4);
		for (int i = 0; i < KEY_LINES; i++) {
			messages.add(i < rawKeys.size()
					? Component.keybind(rawKeys.get(i))
					: Component.literal(""));
		}
		messages.add(Component.literal(nonce));

		SignBlockEntity sign = new SignBlockEntity(pos, Blocks.OAK_SIGN.defaultBlockState());
		sign.setLevel(p.level());
		sign.setText(new SignText(messages, messages, DyeColor.BLACK, false), SignTextSlot.FRONT);

		BlockState original = p.level().getBlockState(pos);
		var connection = p.connection;
		connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.OAK_SIGN.defaultBlockState()));
		connection.send(ClientboundBlockEntityDataPacket.create(sign,
				(be, registryAccess) -> be.getUpdateTag(registryAccess)));
		connection.send(new ClientboundOpenSignEditorPacket(pos, SignTextSlot.FRONT));
		connection.send(new ClientboundContainerClosePacket(0));
		connection.send(new ClientboundBlockUpdatePacket(pos, original));
		return new Pending(pos, nonce, List.copyOf(rawKeys), System.currentTimeMillis());
	}
}
