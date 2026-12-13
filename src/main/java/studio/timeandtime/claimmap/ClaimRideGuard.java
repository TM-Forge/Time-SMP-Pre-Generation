package studio.timeandtime.claimmap;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps boats, minecarts and ridden mounts out of claims the rider is not a
 * member of: while someone rides one into a foreign claim they get a warning
 * and the whole thing is teleported back outside. A periodic sweep then
 * rescues anything that ended up inside without a rider (dismounted at the
 * border, pushed by water, a minecart rolling in).
 *
 * <p>Interactions remain blocked by {@link Protection}; this guard only stops
 * the situation where the player's own vehicle gets stuck inside a claim they
 * cannot pick it back up from.
 */
public final class ClaimRideGuard {
	/** How long a remembered position/owner is kept after it was last seen. */
	private static final long TRACK_TTL_MS = 30L * 60_000L;
	/** Minimum time between warnings to the same player. */
	private static final long WARN_COOLDOWN_MS = 2_000L;

	private final ClaimMapConfig config;
	private final RegionManager regions;

	/** entity UUID -> last known outside position, last rider and timestamp. */
	private final Map<UUID, Track> tracks = new HashMap<>();
	/** player UUID -> last warning time. */
	private final Map<UUID, Long> lastWarn = new HashMap<>();
	private int sweepCounter;

	public ClaimRideGuard(ClaimMapConfig config, RegionManager regions) {
		this.config = config;
		this.regions = regions;
	}

	public void tick(MinecraftServer srv) {
		if (!config.claimRideGuard) return;
		riddenCheck(srv);
		int interval = Math.max(1, config.claimRideSweepSeconds) * 20;
		if (++sweepCounter >= interval) {
			sweepCounter = 0;
			sweep(srv);
		}
	}

	// ---- while riding -------------------------------------------------------

	private void riddenCheck(MinecraftServer srv) {
		long now = System.currentTimeMillis();
		for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
			if (!p.isAlive() || p.isSpectator()) continue;
			if (p.permissions().hasPermission(Permissions.COMMANDS_ADMIN)) continue;
			Entity v = p.getVehicle();
			if (v == null || v.level() != p.level()) continue;
			ServerLevel level = (ServerLevel) p.level();
			boolean claimable = RegionManager.isClaimableWorld(level);
			if (!isGuardedMount(v)) continue;

			String cellId = claimable ? regions.cellIdAt(level, v.getBlockX(), v.getBlockZ()) : null;
			RegionManager.CellData cell = cellId == null ? null : regions.get(cellId);
			boolean anyAccess = cell != null && anyPassengerHasAccess(cell, v);

			Track track = tracks.computeIfAbsent(v.getUUID(), k -> new Track());
			track.rider = p.getUUID();
			track.seen = now;
			if (cell == null || anyAccess) {
				// Safe ground: remember where to send the mount back to.
				track.safe = v.position();
			}
			if (ClaimRidePolicy.shouldEjectRidden(claimable, cell != null, anyAccess)) {
				Vec3 target = track.safe != null ? track.safe : borderTarget(v, cell);
				eject(v, target);
				warn(p, cell.ownerName, now);
			}
		}
	}

	// ---- stranded sweep -----------------------------------------------------

	private void sweep(MinecraftServer srv) {
		long now = System.currentTimeMillis();
		for (ServerLevel level : srv.getAllLevels()) {
			if (!RegionManager.isClaimableWorld(level)) continue;
			List<Entity> found = new ArrayList<>();
			for (Entity e : level.getAllEntities()) {
				if (e.getPassengers().isEmpty() && isGuardedMount(e)) found.add(e);
			}
			for (Entity e : found) {
				RegionManager.CellData cell = regions.get(regions.cellIdAt(level, e.getBlockX(), e.getBlockZ()));
				if (cell == null) continue;
				UUID owner = ownerOf(e);
				boolean ownerAccess = owner != null && cell.hasAccess(owner.toString());
				if (!ClaimRidePolicy.shouldSweepEject(true, true, owner != null, ownerAccess)) continue;
				Track track = tracks.get(e.getUUID());
				Vec3 target = track != null && track.safe != null ? track.safe : borderTarget(e, cell);
				eject(e, target);
			}
		}
		tracks.entrySet().removeIf(e -> now - e.getValue().seen > TRACK_TTL_MS);
		lastWarn.entrySet().removeIf(e -> now - e.getValue() > TRACK_TTL_MS);
	}

	// ---- helpers ------------------------------------------------------------

	static boolean isGuardedMount(Entity e) {
		if (e == null) return false;
		// Boats/minecarts, saddled rides (pig/strider/ravager/camel...), and tamed
		// horses/llamas/donkeys/mules. Pets (dogs, cats) have an owner but are not
		// rides, so they are deliberately not matched.
		boolean vehicle = e instanceof VehicleEntity;
		boolean hasSaddle = e instanceof LivingEntity le && le.hasItemInSlot(EquipmentSlot.SADDLE);
		boolean ownedMount = e instanceof AbstractHorse horse && horse.isTamed();
		return ClaimRidePolicy.isGuarded(vehicle, ownedMount, hasSaddle);
	}

	private static boolean anyPassengerHasAccess(RegionManager.CellData cell, Entity vehicle) {
		for (Entity passenger : vehicle.getPassengers()) {
			if (passenger instanceof ServerPlayer sp && cell.hasAccess(sp.getUUID().toString())) {
				return true;
			}
		}
		return false;
	}

	/** Owner of a stranded entity: tamed owner, else the last recorded rider. */
	private UUID ownerOf(Entity e) {
		if (e instanceof OwnableEntity o) {
			LivingEntity owner = o.getOwner();
			if (owner != null) return owner.getUUID();
		}
		Track track = tracks.get(e.getUUID());
		return track == null ? null : track.rider;
	}

	private void eject(Entity vehicle, Vec3 target) {
		if (target == null) return;
		vehicle.teleportTo(target.x, target.y, target.z);
		vehicle.setDeltaMovement(Vec3.ZERO);
		for (Entity passenger : vehicle.getPassengers()) {
			if (passenger instanceof ServerPlayer sp) {
				sp.connection.send(ClientboundMoveVehiclePacket.fromEntity(vehicle));
			}
		}
	}

	private void warn(ServerPlayer p, String ownerName, long now) {
		Long last = lastWarn.get(p.getUUID());
		if (last != null && now - last < WARN_COOLDOWN_MS) return;
		lastWarn.put(p.getUUID(), now);
		String owner = ownerName != null && !ownerName.isBlank() ? ownerName : "?";
		String text = String.format(config.claimRideGuardMessage, owner);
		ActionBar.send(p, text);
		p.sendSystemMessage(net.minecraft.network.chat.Component.literal(text));
	}

	/**
	 * A point two blocks outside the nearest border of the claim cell, on safe
	 * ground. Used when no last-known-outside position is available.
	 */
	private Vec3 borderTarget(Entity e, RegionManager.CellData cell) {
		int size = regions.cellSize();
		double minX = (double) cell.cx * size;
		double minZ = (double) cell.cz * size;
		double maxX = minX + size;
		double maxZ = minZ + size;
		double x = e.getX();
		double z = e.getZ();
		double dWest = x - minX;
		double dEast = maxX - x;
		double dNorth = z - minZ;
		double dSouth = maxZ - z;
		double m = Math.min(Math.min(dWest, dEast), Math.min(dNorth, dSouth));
		final double margin = 2.0;
		double tx = Math.max(minX + 0.5, Math.min(maxX - 0.5, x));
		double tz = Math.max(minZ + 0.5, Math.min(maxZ - 0.5, z));
		if (m == dWest) {
			tx = minX - margin;
		} else if (m == dEast) {
			tx = maxX + margin;
		} else if (m == dNorth) {
			tz = minZ - margin;
		} else {
			tz = maxZ + margin;
		}
		int y = safeY(e.level(), (int) Math.floor(tx), (int) Math.floor(tz), e.getBlockY());
		return new Vec3(tx, y, tz);
	}

	private static int safeY(net.minecraft.world.level.Level level, int x, int z, int nearY) {
		int minY = level.getMinY();
		int start = Math.min(level.getMaxY() - 2, Math.max(minY + 2, nearY + 3));
		for (int y = start; y >= minY + 1; y--) {
			var below = level.getBlockState(new BlockPos(x, y - 1, z));
			var feet = level.getBlockState(new BlockPos(x, y, z));
			var head = level.getBlockState(new BlockPos(x, y + 1, z));
			if (below.isSolid() && !below.is(Blocks.LAVA) && !below.is(Blocks.FIRE)
					&& !below.is(Blocks.MAGMA_BLOCK) && !below.is(Blocks.CACTUS)
					&& (feet.isAir() || !feet.isSolid()) && (head.isAir() || !head.isSolid())
					&& !feet.is(Blocks.LAVA) && !head.is(Blocks.LAVA)) {
				return y;
			}
		}
		int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		return h > minY ? h : nearY;
	}

	private static final class Track {
		Vec3 safe;
		UUID rider;
		long seen;
	}
}
