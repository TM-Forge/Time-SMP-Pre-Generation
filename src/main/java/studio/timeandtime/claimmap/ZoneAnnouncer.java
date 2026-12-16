package studio.timeandtime.claimmap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;

/**
 * Announces claim cells on the player's action bar with the colour of their
 * relationship to that claim: green inside your own cell, blue inside a cell
 * you are a member of, red inside someone else's, plain when leaving to
 * unclaimed land.
 *
 * <p>Claims only exist in the main overworld, so other dimensions are ignored.
 * Positions are re-checked every 20 ticks (1 second).</p>
 */
public final class ZoneAnnouncer {
	private static final int TICK_INTERVAL = 20;

	/** What the player is to the cell they stand in. */
	public enum Standing {
		UNCLAIMED,
		OWNER,
		MEMBER,
		OTHER
	}

	private final ClaimMapConfig config;
	private final RegionManager regions;
	/** uuid string -> last cell id, or "" when standing in unclaimed land. */
	private final Map<String, String> lastCell = new HashMap<>();

	public ZoneAnnouncer(ClaimMapConfig config, RegionManager regions) {
		this.config = config;
		this.regions = regions;
	}

	/** The relationship of {@code uuid} to {@code cell} (pure, unit-tested). */
	public static Standing standing(RegionManager.CellData cell, String uuid) {
		if (cell == null || uuid == null) return Standing.UNCLAIMED;
		if (cell.ownerUuid == null) return Standing.UNCLAIMED;
		if (cell.isOwner(uuid)) return Standing.OWNER;
		if (cell.isMember(uuid)) return Standing.MEMBER;
		return Standing.OTHER;
	}

	/**
	 * The action bar line for entering {@code standing}, or null for no line.
	 *
	 * <p>Never names the owner: a player crossing a border should know the land
	 * is taken and whether they may use it, not who owns it. Owner names are
	 * only shown to the owner and members in the claim GUI.</p>
	 */
	public static String line(Standing standing) {
		return switch (standing) {
			case OWNER -> "§a[เขต] เข้าเขตของคุณ";
			case MEMBER -> "§b[เขต] เข้าเขตที่คุณเป็นสมาชิก";
			case OTHER -> "§c[เขต] เข้าเขตของผู้เล่นอื่น";
			case UNCLAIMED -> null;
		};
	}

	public void tick(MinecraftServer srv) {
		if (!config.zoneAnnouncements) return;
		if (srv.getTickCount() % TICK_INTERVAL != 0) return;
		for (ServerPlayer p : java.util.List.copyOf(srv.getPlayerList().getPlayers())) {
			if (!p.isAlive()) continue;
			if (!RegionManager.isClaimableWorld(p.level())) continue;
			String id = regions.cellIdAt(p.level(), p.getBlockX(), p.getBlockZ());
			RegionManager.CellData cell = regions.get(id);
			String key = p.getUUID().toString();
			String now = cell != null ? id : "";
			String prev = lastCell.get(key);
			if (prev == null || prev.equals(now)) {
				lastCell.put(key, now);
				continue;
			}
			if (now.isEmpty()) {
				ActionBar.send(p, "§7[เขต] ออกจากเขต");
			} else {
				Standing standing = standing(cell, key);
				String text = line(standing);
				if (text != null) ActionBar.send(p, text);
			}
			lastCell.put(key, now);
		}
	}
}
