package studio.timeandtime.claimmap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the lobby's fixed decoration as decoration.
 *
 * <p>Four rules, all limited to the lobby dimension:
 *
 * <ul>
 *   <li><b>Item frames put their item back.</b> The lobby map hangs framed items
 *   as decoration, one per build. {@link Protection} already refuses to let a
 *   player take one, but an arrow, an explosion or a broken frame can still empty
 *   it. The guard remembers what each frame held and refills any frame that lost
 *   its item, so a decoration can never be harvested.</li>
 *   <li><b>Projectiles leave no loot.</b> An arrow shot in the lobby lands on the
 *   floor as an {@link ItemEntity} anyone could pick up, so those drops are
 *   removed.</li>
 *   <li><b>A stolen decoration is taken back.</b> If a player is holding an item a
 *   lobby frame is decorated with, that stack is cleared from the inventory.</li>
 *   <li><b>Admins are untouched.</b> Creative players are the ones arranging the
 *   lobby, so every rule skips them.</li>
 * </ul>
 *
 * <p>Nothing here touches other worlds, containers, or the main world: the lobby
 * is a menu, not a place to own things.
 */
public final class LobbyDecorationGuard {
	/** How often the guard runs. A second refills a frame before a player can walk
	 * away with its item, and costs one pass over the lobby's entities. */
	private static final int SWEEP_INTERVAL_TICKS = 20;

	/**
	 * Retry cadence for the boot restore. The first sweeps can predate the
	 * lobby's entities (chunk entity data is loaded asynchronously), so the
	 * restore is repeated at this interval until every manifest frame is seen.
	 */
	private static final int PENDING_RETRY_TICKS = 5;

	/** A frame's decoration: the stack it must hold and how it was turned. */
	private record FrameDeco(ItemStack stack, int rotation) {
	}

	/** frame UUID -> what the frame is decorated with. */
	private final Map<UUID, FrameDeco> remembered = new HashMap<>();
	/** The map's own decoration, loaded from the bundled manifest. */
	private final List<LobbyFrameManifest.Entry> manifest;
	/** Chunks already pulled in for the manifest, so they are not reloaded every sweep. */
	private final java.util.Set<Long> ensuredChunks = new java.util.HashSet<>();
	private boolean loggedFirstSweep;
	private int counter;
	/** True until a sweep has seen every frame the manifest knows about. */
	private boolean pendingRestore = true;
	private int pendingCounter;

	public LobbyDecorationGuard() {
		this(LobbyFrameManifest.load());
	}

	public LobbyDecorationGuard(List<LobbyFrameManifest.Entry> manifest) {
		this.manifest = manifest == null ? List.of() : manifest;
	}

	public void tick(MinecraftServer server) {
		// The boot sweep runs before the lobby's chunks have their entities, so
		// it usually sees nothing. Nothing can be seen while the server is empty
		// either — it pauses and does not tick — so keep retrying on the first
		// tick that actually runs, which is when a player joins and the frames
		// become real entities. Cheap: entity iteration over one dimension.
		if (pendingRestore && ++pendingCounter < PENDING_RETRY_TICKS) return;
		if (!pendingRestore && ++counter < SWEEP_INTERVAL_TICKS) return;
		resetAndSweep(server);
	}

	/**
	 * Runs a sweep right now, ignoring the tick interval.
	 *
	 * <p>Ticks are not a reliable clock here: while nobody is online the server
	 * reports {@code Server empty for N seconds, pausing} and stops ticking
	 * entirely, so a frame emptied before an empty period would only be refilled
	 * when somebody happened to join — and the damage is already done by then.
	 * The server start and each join therefore trigger one sweep directly.
	 */
	public void sweepNow(MinecraftServer server) {
		resetAndSweep(server);
	}

	private void resetAndSweep(MinecraftServer server) {
		counter = 0;
		pendingCounter = 0;
		if (server == null) return;
		ServerLevel lobby = lobbyOf(server);
		if (lobby == null) {
			if (!loggedFirstSweep) {
				loggedFirstSweep = true;
				ClaimMap mod = ClaimMap.instance();
				ServerLevel raw = mod == null || mod.worldManager() == null
						? null : mod.worldManager().getLobbyLevel();
				ClaimMap.LOGGER.info("[lobby] Decoration sweep skipped: level={} dim={}",
						raw == null ? "none" : "loaded",
						raw == null ? "-" : raw.dimension().identifier());
			}
			return;
		}
		keepManifestChunksLoaded(lobby);
		List<ItemFrame> frames = liveFrames(lobby);
		if (!loggedFirstSweep) {
			loggedFirstSweep = true;
			ClaimMap.LOGGER.info("[lobby] Decoration sweep sees {} frame(s) for {} manifest entr(ies)",
					frames.size(), manifest.size());
		}
		if (pendingRestore && coversManifest(frames)) {
			pendingRestore = false;
			ClaimMap.LOGGER.info("[lobby] Decoration restore complete: all {} frame(s) of the map are loaded",
					manifest.size());
		}
		restoreFrames(lobby, frames);
		clearArrowDrops(lobby);
		takeBackStolen(lobby, frames);
		prune(frames);
	}

	/** The lobby level of this server, or {@code null} while it is unloaded. */
	private static ServerLevel lobbyOf(MinecraftServer server) {
		ClaimMap mod = ClaimMap.instance();
		if (mod == null || mod.worldManager() == null) return null;
		ServerLevel lobby = mod.worldManager().getLobbyLevel();
		return lobby != null && studio.timeandtime.claimmap.world.WorldManager.isLobby(lobby) ? lobby : null;
	}

	/**
	 * Entity chunks are only in memory while their chunk is loaded. The lobby map
	 * keeps its frames next to spawn, but the server can load the world without
	 * those chunks being ticked, and then {@link #liveFrames} sees nothing and a
	 * bare frame is never refilled. The manifest says exactly which chunks matter,
	 * so request only those instead of the whole lobby — and only mark a chunk as
	 * done once the request actually left it loaded.
	 */
	private void keepManifestChunksLoaded(ServerLevel lobby) {
		for (LobbyFrameManifest.Entry e : manifest) {
			BlockPos pos = BlockPos.containing(e.x(), e.y(), e.z());
			long key = chunkKey(pos.getX() >> 4, pos.getZ() >> 4);
			if (ensuredChunks.contains(key)) continue;
			if (!lobby.isLoaded(pos)) {
				lobby.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4,
						ChunkStatus.FULL, true);
			}
			// Only remember a chunk that is genuinely loaded now; otherwise the
			// next sweep has to try again instead of quietly skipping it.
			if (lobby.isLoaded(pos)) ensuredChunks.add(key);
		}
	}

	private static long chunkKey(int cx, int cz) {
		return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
	}

	/**
	 * True when every manifest frame is present as a live entity. Until then the
	 * map's entities are still arriving and a "no frames" sweep means "not
	 * loaded yet", not "no decoration".
	 */
	private boolean coversManifest(List<ItemFrame> frames) {
		if (manifest.isEmpty()) return true;
		for (LobbyFrameManifest.Entry e : manifest) {
			boolean found = false;
			for (ItemFrame frame : frames) {
				if (e.matches(frame.getX(), frame.getY(), frame.getZ())) {
					found = true;
					break;
				}
			}
			if (!found) return false;
		}
		return true;
	}

	private static List<ItemFrame> liveFrames(ServerLevel lobby) {
		List<ItemFrame> frames = new ArrayList<>();
		for (Entity entity : lobby.getAllEntities()) {
			if (entity instanceof ItemFrame frame && frame.isAlive() && !frame.isRemoved()) {
				frames.add(frame);
			}
		}
		return frames;
	}

	/** Refill every frame that no longer holds the item it was placed with. */
	private void restoreFrames(ServerLevel lobby, List<ItemFrame> frames) {
		var access = lobby.registryAccess();
		for (ItemFrame frame : frames) {
			ItemStack held = frame.getItem();
			UUID id = frame.getUUID();
			// The map's manifest is authoritative: it survives a restart, while
			// the in-memory map only knows frames that were intact this session.
			// A frame emptied before the last restart used to stay empty forever.
			LobbyFrameManifest.Entry entry = LobbyFrameManifest.find(manifest,
					frame.getX(), frame.getY(), frame.getZ());
			if (!held.isEmpty()) {
				remembered.computeIfAbsent(id, k -> new FrameDeco(held.copy(), frame.getRotation()));
				continue;
			}
			if (entry != null) {
				var restored = ItemCodecs.decode(entry.item().toString(), access);
				if (restored.isPresent()) {
					frame.setItem(restored.get());
					frame.setRotation(entry.rotation());
					remembered.put(id, new FrameDeco(restored.get().copy(), entry.rotation()));
					ClaimMap.LOGGER.info("[lobby] Restored the item frame at {} to {}",
							describe(frame.blockPosition()), ItemCodecs.idOf(restored.get()));
					continue;
				}
				ClaimMap.LOGGER.warn("[lobby] Manifest item {} at {} did not decode",
						entry.item().get("id"), describe(frame.blockPosition()));
			}
			FrameDeco deco = remembered.get(id);
			if (deco == null || deco.stack().isEmpty()) continue;
			frame.setItem(deco.stack().copy());
			frame.setRotation(deco.rotation());
			ClaimMap.LOGGER.info("[lobby] Refilled the item frame at {} with {}",
					describe(frame.blockPosition()), deco.stack().getItem());
		}
	}

	/**
	 * An arrow (or the tipped and spectral variants) lying in the lobby was shot
	 * there: the map ships no loose arrows, and a player cannot drop one because
	 * the lobby inventory is not theirs to fill.
	 */
	private static void clearArrowDrops(ServerLevel lobby) {
		List<ItemEntity> drops = new ArrayList<>();
		for (Entity entity : lobby.getAllEntities()) {
			if (entity instanceof ItemEntity item && item.isAlive() && !item.isRemoved()
					&& LobbyDecorPolicy.isArrowDrop(item.getItem())) {
				drops.add(item);
			}
		}
		for (ItemEntity item : drops) {
			item.discard();
		}
		if (!drops.isEmpty()) {
			ClaimMap.LOGGER.info("[lobby] Removed {} arrow drop(s)", drops.size());
		}
	}

	/**
	 * A player holding a lobby decoration took it before the frame could be
	 * refilled. Only the decorated stacks are cleared, so nothing else a player
	 * happens to carry in the lobby is touched.
	 */
	private void takeBackStolen(ServerLevel lobby, List<ItemFrame> frames) {
		if (remembered.isEmpty()) return;
		List<ItemStack> decorations = new ArrayList<>(remembered.size());
		for (FrameDeco deco : remembered.values()) decorations.add(deco.stack());
		for (ServerPlayer player : java.util.List.copyOf(lobby.getServer().getPlayerList().getPlayers())) {
			if (player.level() != lobby || player.isCreative()) continue;
			var inventory = player.getInventory();
			boolean cleared = false;
			for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
				ItemStack stack = inventory.getItem(slot);
				if (!LobbyDecorPolicy.isLobbyDecoration(stack, decorations)) continue;
				inventory.setItem(slot, ItemStack.EMPTY);
				cleared = true;
			}
			if (cleared) {
				player.inventoryMenu.sendAllDataToRemote();
				ActionBar.send(player, "§c[ล็อบบี้] ของตกแต่งล็อบบี้ถูกเก็บคืนแล้ว");
				ClaimMap.LOGGER.info("[lobby] Took a decoration back from {}",
						player.getScoreboardName());
			}
		}
	}

	/** Forget frames that no longer exist, so the map cannot grow forever. */
	private void prune(List<ItemFrame> frames) {
		if (remembered.size() <= frames.size()) return;
		List<UUID> live = new ArrayList<>(frames.size());
		for (ItemFrame frame : frames) live.add(frame.getUUID());
		remembered.keySet().removeIf(id -> !live.contains(id));
	}

	private static String describe(BlockPos pos) {
		return pos.getX() + "," + pos.getY() + "," + pos.getZ();
	}
}
