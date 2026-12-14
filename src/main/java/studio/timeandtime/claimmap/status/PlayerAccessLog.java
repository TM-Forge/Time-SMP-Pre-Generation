package studio.timeandtime.claimmap.status;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import studio.timeandtime.claimmap.ClaimMapConfig;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Player access log: records every join and leave with the player's name, UUID
 * and remote IP, plus the same geolocation the web log uses, so staff can see
 * <em>who</em> connected from <em>where</em> and for <em>how long</em>.
 *
 * <p>Entries live in a bounded in-memory ring (newest first) and are mirrored to
 * {@code status/players-YYYY-MM-DD.jsonl} for a 30-day window by {@link JsonlRing}.
 * The newest file is reloaded on startup so the view survives a restart.
 *
 * <p>Like the web log this reads the socket address directly — it does not trust
 * any forwarding header — so behind a masquerading router the IP reflects the
 * relay, not the client. Fix that at the network edge.
 */
public final class PlayerAccessLog {
	private static final int RETENTION_DAYS = 30;

	/** One join or leave. */
	public static final class Entry {
		final long time;
		final String action; // "join" | "leave"
		final String name;
		final String uuid;
		final String ip;
		final long onlineSeconds;
		final GeoResolver.Geo geo;

		Entry(long time, String action, String name, String uuid, String ip,
		      long onlineSeconds, GeoResolver.Geo geo) {
			this.time = time;
			this.action = action;
			this.name = name;
			this.uuid = uuid;
			this.ip = ip;
			this.onlineSeconds = onlineSeconds;
			this.geo = geo;
		}
	}

	private final boolean enabled;
	private final int max;
	private final GeoResolver geo;
	private final JsonlRing<Entry> ring;
	private final Map<UUID, Long> joinedAt = new ConcurrentHashMap<>();
	private final AtomicLong recorded = new AtomicLong();

	public PlayerAccessLog(ClaimMapConfig config, Path statusDir) {
		this(config != null && config.statusPlayerLogEnabled,
				config != null && config.statusAccessGeoEnabled,
				config == null ? 500 : config.statusAccessLogMax,
				statusDir);
	}

	public PlayerAccessLog(boolean enabled, boolean geoEnabled, int max, Path statusDir) {
		this.enabled = enabled;
		this.max = Math.max(50, max);
		this.geo = new GeoResolver(geoEnabled);
		this.ring = new JsonlRing<>(statusDir, "players", this.max, RETENTION_DAYS,
				PlayerAccessLog::toJsonLine, this::fromJsonLine);
		if (enabled && statusDir != null) {
			try {
				Files.createDirectories(statusDir);
			} catch (Exception ignored) {
			}
			ring.loadRecent();
		}
	}

	/** Wires the Fabric join/leave hooks. Call once, at mod init. */
	public void register() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (player != null) recordJoin(player);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (player != null) recordLeave(player);
		});
	}

	public boolean enabled() {
		return enabled;
	}

	public void shutdown() {
		geo.shutdown();
		ring.shutdown();
	}

	/** Records a join. Cheap: geolocation and file I/O are async. */
	public void recordJoin(ServerPlayer player) {
		if (!enabled || player == null) return;
		long now = System.currentTimeMillis();
		joinedAt.put(player.getUUID(), now);
		add(now, "join", player, 0);
	}

	/** Records a leave, computing how long the player was online. */
	public void recordLeave(ServerPlayer player) {
		if (!enabled || player == null) return;
		long now = System.currentTimeMillis();
		Long joined = joinedAt.remove(player.getUUID());
		long online = joined == null ? 0 : Math.max(0, (now - joined) / 1000L);
		add(now, "leave", player, online);
	}

	private void add(long now, String action, ServerPlayer player, long onlineSeconds) {
		String name = player.getScoreboardName() == null ? "?" : player.getScoreboardName();
		String uuid = player.getUUID().toString();
		String ip = ipOf(player);
		Entry entry = new Entry(now, action, name, uuid, ip, onlineSeconds, geo.of(ip));
		ring.add(entry);
		recorded.incrementAndGet();
	}

	// ---- read API -----------------------------------------------------------

	public String json(Map<String, String> query) {
		int limit = clamp(parseInt(query == null ? null : query.get("limit"), 200), 1, max);
		String filterName = query == null ? null : blankToNull(query.get("player"));
		String filterIp = query == null ? null : blankToNull(query.get("ip"));

		List<Entry> snap = ring.snapshot();

		LocalDate today = LocalDate.now();
		Map<String, int[]> byIp = new LinkedHashMap<>();
		Map<String, Long> byIpLast = new HashMap<>();
		Map<String, int[]> byPlayer = new LinkedHashMap<>();
		Map<String, Long> byPlayerLast = new HashMap<>();
		Map<String, String> byPlayerUuid = new HashMap<>();
		Set<String> uniquePlayers = new HashSet<>();
		int joinsToday = 0;

		for (Entry e : snap) {
			uniquePlayers.add(e.uuid);
			if ("join".equals(e.action)) {
				LocalDate day = Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).toLocalDate();
				if (day.equals(today)) joinsToday++;
			}
			byIp.computeIfAbsent(e.ip, k -> new int[1])[0]++;
			long ipPrev = byIpLast.getOrDefault(e.ip, 0L);
			if (e.time > ipPrev) byIpLast.put(e.ip, e.time);
			if ("join".equals(e.action)) {
				byPlayer.computeIfAbsent(e.name, k -> new int[1])[0]++;
				long pPrev = byPlayerLast.getOrDefault(e.name, 0L);
				if (e.time > pPrev) byPlayerLast.put(e.name, e.time);
				byPlayerUuid.put(e.name, e.uuid);
			}
		}

		List<Map.Entry<String, int[]>> ips = new ArrayList<>(byIp.entrySet());
		ips.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));

		List<Map.Entry<String, int[]>> players = new ArrayList<>(byPlayer.entrySet());
		players.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));

		JsonObject out = new JsonObject();
		out.addProperty("enabled", enabled);
		out.addProperty("windowMax", max);
		out.addProperty("buffered", snap.size());
		out.addProperty("totalSinceStart", recorded.get());
		out.addProperty("uniquePlayers", uniquePlayers.size());
		out.addProperty("uniqueIps", byIp.size());
		out.addProperty("joinsToday", joinsToday);
		out.addProperty("serverTime", System.currentTimeMillis());

		JsonArray playersArr = new JsonArray();
		for (Map.Entry<String, int[]> p : players) {
			if (playersArr.size() >= 12) break;
			JsonObject o = new JsonObject();
			o.addProperty("name", p.getKey());
			o.addProperty("uuid", byPlayerUuid.getOrDefault(p.getKey(), ""));
			o.addProperty("joins", p.getValue()[0]);
			o.addProperty("last", byPlayerLast.getOrDefault(p.getKey(), 0L));
			playersArr.add(o);
		}
		out.add("topPlayers", playersArr);

		JsonArray ipsArr = new JsonArray();
		for (Map.Entry<String, int[]> ip : ips) {
			if (ipsArr.size() >= 12) break;
			GeoResolver.Geo g = geo.cached(ip.getKey());
			JsonObject o = new JsonObject();
			o.addProperty("ip", ip.getKey());
			o.addProperty("hits", ip.getValue()[0]);
			o.addProperty("country", g == null ? "ไม่ทราบ" : g.label());
			o.addProperty("city", g == null ? "" : g.city);
			o.addProperty("isp", g == null ? "" : g.isp);
			o.addProperty("last", byIpLast.getOrDefault(ip.getKey(), 0L));
			ipsArr.add(o);
		}
		out.add("topIps", ipsArr);

		JsonArray entriesArr = new JsonArray();
		int shown = 0;
		for (Entry e : snap) {
			if (filterName != null && !filterName.equalsIgnoreCase(e.name)) continue;
			if (filterIp != null && !filterIp.equals(e.ip)) continue;
			if (shown >= limit) break;
			shown++;
			JsonObject o = new JsonObject();
			o.addProperty("time", e.time);
			o.addProperty("action", e.action);
			o.addProperty("name", e.name);
			o.addProperty("uuid", e.uuid);
			o.addProperty("ip", e.ip);
			o.addProperty("country", e.geo == null ? "" : e.geo.country);
			o.addProperty("city", e.geo == null ? "" : e.geo.city);
			o.addProperty("isp", e.geo == null ? "" : e.geo.isp);
			o.addProperty("onlineSeconds", e.onlineSeconds);
			entriesArr.add(o);
		}
		out.add("entries", entriesArr);
		return out.toString();
	}

	public String csv(Map<String, String> query) {
		StringBuilder sb = new StringBuilder();
		sb.append("time,name,uuid,action,ip,country,city,isp,online_seconds\n");
		for (Entry e : ring.snapshot()) {
			GeoResolver.Geo g = e.geo;
			sb.append(e.time).append(',')
					.append(JsonlRing.csv(e.name)).append(',')
					.append(JsonlRing.csv(e.uuid)).append(',')
					.append(JsonlRing.csv(e.action)).append(',')
					.append(JsonlRing.csv(e.ip)).append(',')
					.append(JsonlRing.csv(g == null ? "" : g.country)).append(',')
					.append(JsonlRing.csv(g == null ? "" : g.city)).append(',')
					.append(JsonlRing.csv(g == null ? "" : g.isp)).append(',')
					.append(e.onlineSeconds).append('\n');
		}
		return sb.toString();
	}

	// ---- (de)serialisation --------------------------------------------------

	private static String toJsonLine(Entry e) {
		JsonObject o = new JsonObject();
		o.addProperty("t", e.time);
		o.addProperty("a", e.action);
		o.addProperty("n", e.name);
		o.addProperty("u", e.uuid);
		o.addProperty("ip", e.ip);
		if (e.onlineSeconds > 0) o.addProperty("o", e.onlineSeconds);
		return o.toString();
	}

	private Entry fromJsonLine(String line) {
		try {
			JsonObject o = JsonParser.parseString(line).getAsJsonObject();
			String ip = o.has("ip") ? o.get("ip").getAsString() : "unknown";
			return new Entry(
					o.has("t") ? o.get("t").getAsLong() : 0L,
					o.has("a") ? o.get("a").getAsString() : "join",
					o.has("n") ? o.get("n").getAsString() : "?",
					o.has("u") ? o.get("u").getAsString() : "",
					ip,
					o.has("o") ? o.get("o").getAsLong() : 0L,
					geo.of(ip));
		} catch (Exception e) {
			return null;
		}
	}

	// ---- helpers ------------------------------------------------------------

	/** The player's socket IP (never the port), normalised off any IPv6 mapping. */
	public static String ipOf(ServerPlayer player) {
		try {
			SocketAddress addr = player.connection == null ? null : player.connection.getRemoteAddress();
			if (addr instanceof InetSocketAddress inet && inet.getAddress() != null) {
				String ip = inet.getAddress().getHostAddress();
				if (ip.startsWith("::ffff:")) ip = ip.substring("::ffff:".length());
				int pct = ip.indexOf('%'); // scoped IPv6
				if (pct > 0) ip = ip.substring(0, pct);
				return ip;
			}
			if (addr != null) return addr.toString();
		} catch (RuntimeException ignored) {
		}
		return "unknown";
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}

	private static int parseInt(String raw, int def) {
		if (raw == null || raw.isBlank()) return def;
		try {
			return Integer.parseInt(raw.trim());
		} catch (NumberFormatException e) {
			return def;
		}
	}

	private static int clamp(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}
}
