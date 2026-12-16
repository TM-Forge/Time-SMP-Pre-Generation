package studio.timeandtime.claimmap;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import studio.timeandtime.claimmap.world.PortalReturn;
import studio.timeandtime.claimmap.world.PortalRouting;
import studio.timeandtime.claimmap.world.WorldConfig;
import studio.timeandtime.claimmap.world.WorldDefinition;
import studio.timeandtime.claimmap.world.WorldManager;
import studio.timeandtime.claimmap.duel.DuelManager;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enforces Nether/The End access per world.
 * <p>The main overworld uses the vanilla shared {@code minecraft:the_nether}
 * / {@code minecraft:the_end}, switched by {@code world/world.json}
 * ({@code "nether": true} / {@code "end": true}, see {@link WorldConfig}).
 * A managed world can own a separate pair of dimensions
 * ({@code timesmp:<name>_nether} / {@code timesmp:<name>_end}) switched by its
 * own {@code world.json}. Default is <b>closed</b> everywhere.
 * <p>If Nether is closed in a world:
 * <ul>
 *   <li>Cannot ignite obsidian with flint and steel / fire charge</li>
 *   <li>Nether portals do not transport players (entering)</li>
 * </ul>
 * <p>If The End is closed in a world:
 * <ul>
 *   <li>Cannot insert eye of ender into end portal frame</li>
 *   <li>End portals do not transport players (entering)</li>
 * </ul>
 * <p>Leaving the Nether/End through their exit portal is always allowed.
 * <p>The portal itself is stopped at {@code Entity#setAsInsidePortal} through
 * {@link studio.timeandtime.claimmap.mixin.PortalGateMixin}, so a closed
 * dimension never even starts the transition. The
 * {@link ServerEntityLevelChangeEvents} listener below remains as a safety net
 * for dimension changes that bypass the portal block.
 */
public final class PortalGate {
	private final WorldManager worldManager;

	/** The gate currently registered on this server; consulted by the mixin. */
	private static volatile PortalGate active;

	/**
	 * Players whose blocked transition is being undone right now.
	 *
	 * <p>The bounce back used to run inline inside
	 * {@code AFTER_PLAYER_CHANGE_LEVEL}, i.e. while the original dimension
	 * change was still unwinding. Its own {@code teleportTo} fired the event
	 * again, which bounced again, which stacked {@code teleportSpectators} frames
	 * until the server thread died with a {@code StackOverflowError} (crash
	 * 2026-12-15 21:34:14). Bouncing is therefore deferred by one server task and
	 * guarded per player, so the undo can only ever start from a settled tick.
	 */
	private static final Map<UUID, Long> BOUNCING = new ConcurrentHashMap<>();

	/** How long one bounce is allowed to take before the guard is dropped. */
	private static final long BOUNCE_TTL_MS = PortalBouncePolicy.BOUNCE_TTL_MS;

	public PortalGate(WorldManager worldManager) {
		this.worldManager = worldManager;
	}

	public void register() {
		active = this;

		// 1. Block igniting obsidian or placing fire adjacent to obsidian if Nether is disabled
		UseBlockCallback.EVENT.register(this::onUseBlock);

		// 2. Safety net for dimension changes that bypass the portal block.
		//    Each world decides for itself: the main world uses world/world.json,
		//    a managed world uses its own world.json (and its own dimension).
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) -> {
			// Arriving through a Nether/End portal: remember the portal the player
			// actually landed on. Only that portal may return them to the one they
			// left from — any other portal is a new trip and must behave normally.
			if (PortalRouting.isNetherDimension(destination.dimension())
					|| PortalRouting.isEndDimension(destination.dimension())) {
				PortalReturn.recordArrival(player, player.blockPosition());
			}
			var destDim = destination.dimension();
			// A blocked dimension is never entered, so nothing needs undoing from
			// inside this callback. The scheduled bounce runs after the current
			// move has fully finished.
			if (PortalRouting.isNetherDimension(destDim) && netherBlocked(origin)) {
				player.sendSystemMessage(Component.literal("§c[!] มิติเนเธอร์ (The Nether) ยังไม่เปิดให้บริการในโลกนี้"));
				scheduleReturn(player, origin, destination);
			} else if (PortalRouting.isEndDimension(destDim) && endBlocked(origin)) {
				player.sendSystemMessage(Component.literal("§c[!] มิติแดนเดอะเอนด์ (The End) ยังไม่เปิดให้บริการในโลกนี้"));
				scheduleReturn(player, origin, destination);
			}
		});
	}

	/**
	 * Queues the return for the next server task instead of teleporting from
	 * inside the level-change callback.
	 *
	 * <p>Teleporting inline re-entered {@code ServerPlayer#teleport} while the
	 * outer call was still rolling back {@code teleportSpectators}, which
	 * recursed until the stack overflowed. Deferring by one task and refusing to
	 * queue more than one bounce per player makes that impossible.</p>
	 */
	private static void scheduleReturn(ServerPlayer player, ServerLevel origin, ServerLevel destination) {
		long now = System.currentTimeMillis();
		Long previous = BOUNCING.get(player.getUUID());
		if (!PortalBouncePolicy.mayStartBounce(now, previous, BOUNCE_TTL_MS)) {
			// Already being undone; a second teleport now would only re-enter the
			// path we are escaping.
			return;
		}
		BOUNCING.put(player.getUUID(), now);
		var server = destination.getServer();
		if (server == null) {
			BOUNCING.remove(player.getUUID());
			return;
		}
		server.execute(() -> {
			try {
				returnPlayer(player, origin, destination);
			} finally {
				BOUNCING.remove(player.getUUID());
			}
		});
	}

	/**
	 * Sends a player back to where they came from after a blocked transition.
	 *
	 * <p>Runs on the server thread, one full tick after the blocked move, so the
	 * original dimension change has settled. The camera is cleared first so a
	 * spectator camera that still points at the player cannot pull the bounce
	 * back through {@code Entity#teleportSpectators}.</p>
	 */
	private static void returnPlayer(ServerPlayer player, ServerLevel origin, ServerLevel destination) {
		if (player.isRemoved() || !player.isAlive()) return;
		// Leaving a camera attached would make teleportSpectators move it too,
		// and with it any observer that is watching through it.
		if (player.getCamera() != player) {
			player.setCamera(null);
		}
		boolean useOrigin = PortalBouncePolicy.useOrigin(origin != null, origin != destination);
		ServerLevel back = useOrigin ? origin : destination.getServer().overworld();
		if (back == null) return;
		if (!PortalBouncePolicy.needsMoving(player.level() == back)) return;
		// PLACE_PORTAL_TICKET arms the portal cooldown, so standing in (or next
		// to) a portal block right after the bounce does not immediately start
		// another transition — the loop that produced the stack overflow.
		player.teleportTo(back, player.getX(), Math.max(back.getMinY() + 10, player.getY()), player.getZ(),
				Set.of(), player.getYRot(), player.getXRot(), true);
	}

	/**
	 * Called from {@code Entity#setAsInsidePortal} (see {@code PortalGateMixin}).
	 * Returns {@code true} when the portal must not be entered because its
	 * destination dimension is closed for the entity's current world.
	 */
	public static boolean shouldBlockPortal(Entity entity, Portal portal) {
		PortalGate gate = active;
		if (gate == null || entity == null || portal == null) return false;
		Level level = entity.level();
		if (level == null || level.isClientSide()) return false;
		// A duelling player may not leave the arena through any portal.
		if (entity instanceof ServerPlayer sp) {
			DuelManager duels = ClaimMap.instance() == null ? null : ClaimMap.instance().duels();
			if (duels != null && duels.isReturnLocked(sp.getUUID())) {
				sp.sendSystemMessage(Component.literal(
						"§c[ท้าประลอง] กำลังดวลอยู่ — ใช้พอร์ทัลไม่ได้ (รอครบเวลาหรือใช้ /pl)"));
				return true;
			}
		}
		if (portal instanceof NetherPortalBlock) {
			return gate.netherBlocked(level);
		}
		if (portal instanceof EndPortalBlock) {
			return gate.endBlocked(level);
		}
		return false;
	}

	/**
	 * Whether a Nether portal in {@code level} must be blocked.
	 * <ul>
	 *   <li>Inside the Nether (vanilla or a world's own): never blocked — this
	 *       is the exit portal, players must always be able to leave.</li>
	 *   <li>Main overworld: follows {@code world/world.json}.</li>
	 *   <li>A managed world: follows its own {@code world.json} and needs its
	 *       own {@code timesmp:<name>_nether} dimension.</li>
	 *   <li>Unknown dimension: closed.</li>
	 * </ul>
	 */
	private boolean netherBlocked(Level level) {
		if (level.dimension() == Level.NETHER || PortalRouting.isCustomNether(level.dimension())) return false;
		if (level.dimension() == Level.OVERWORLD) {
			WorldConfig cfg = masterConfig();
			return cfg != null && !cfg.netherEnabled();
		}
		WorldDefinition def = worldManager == null ? null : worldManager.definitionOf(level);
		if (def == null) return true;
		WorldConfig cfg = def.config();
		if (cfg == null || !cfg.netherEnabled()) return true;
		return !worldManager.ensureNether(def);
	}

	/**
	 * Whether an End portal in {@code level} must be blocked. Same rules as
	 * {@link #netherBlocked(Level)}; the End exit portal is never blocked.
	 */
	private boolean endBlocked(Level level) {
		if (level.dimension() == Level.END || PortalRouting.isCustomEnd(level.dimension())) return false;
		if (level.dimension() == Level.OVERWORLD) {
			WorldConfig cfg = masterConfig();
			return cfg != null && !cfg.endEnabled();
		}
		WorldDefinition def = worldManager == null ? null : worldManager.definitionOf(level);
		if (def == null) return true;
		WorldConfig cfg = def.config();
		if (cfg == null || !cfg.endEnabled()) return true;
		return !worldManager.ensureEnd(def);
	}

	/** Master switch for the main world lives in {@code world/world.json}. */
	private WorldConfig masterConfig() {
		return worldManager == null ? null : worldManager.mainWorldConfig();
	}

	private InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (level.isClientSide()) return InteractionResult.PASS;
		ItemStack stack = player.getItemInHand(hand);
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);

		// Check End Portal Frame
		if (endBlocked(level)) {
			if (state.is(Blocks.END_PORTAL_FRAME) && stack.is(Items.ENDER_EYE)) {
				if (!state.getValue(EndPortalFrameBlock.HAS_EYE)) {
					player.sendSystemMessage(Component.literal("§c[!] มิติแดนเดอะเอนด์ (The End) ยังไม่เปิดให้บริการในขณะนี้"));
					return InteractionResult.FAIL;
				}
			}
		}

		// Check Nether Portal Ignition (Flint & Steel or Fire Charge on Obsidian or adjacent)
		if (netherBlocked(level)) {
			boolean isIgniter = stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE);
			if (isIgniter) {
				if (state.is(Blocks.OBSIDIAN)) {
					player.sendSystemMessage(Component.literal("§c[!] มิติเนเธอร์ (The Nether) ยังไม่เปิดให้บริการในขณะนี้"));
					return InteractionResult.FAIL;
				}
				BlockPos target = pos.relative(hit.getDirection());
				if (isNearObsidian(level, target)) {
					player.sendSystemMessage(Component.literal("§c[!] มิติเนเธอร์ (The Nether) ยังไม่เปิดให้บริการในขณะนี้"));
					return InteractionResult.FAIL;
				}
			}
		}

		return InteractionResult.PASS;
	}

	private boolean isNearObsidian(Level level, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			if (level.getBlockState(pos.relative(dir)).is(Blocks.OBSIDIAN)) {
				return true;
			}
		}
		return false;
	}
}
