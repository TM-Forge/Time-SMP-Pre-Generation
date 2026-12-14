package studio.timeandtime.claimmap.status;

import com.sun.net.httpserver.HttpExchange;
import studio.timeandtime.claimmap.ClaimMapConfig;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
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
import java.util.concurrent.atomic.AtomicLong;

/**
 * Web access log for the status dashboard.
 *
 * <p>Every dashboard request is recorded with its remote IP, method, path and
 * response status, and the IP is geolocated (country / city / ISP) so the
 * "การเข้าถึง" page can show <em>where</em> visitors come from — not just an
 * opaque address.
 *
 * <p>Entries live in a bounded in-memory ring (newest first) and are mirrored to
 * {@code status/access-YYYY-MM-DD.jsonl} for a 30-day window by {@link JsonlRing}.
 * Geolocation runs off the request threads and is cached per IP by
 * {@link GeoResolver}, so a burst of hits from one address triggers a single
 * lookup. Private/LAN addresses are labelled locally and never queried.
 */
public final class AccessLog {
	private static final int RETENTION_DAYS = 30;

	/** One finished request. */
	public static final class Entry {
		final long time;
		final String ip;
		final String method;
		final String path;
		final String query;
		final int status;
		final String ua;
		final String referer;
		final GeoResolver.Geo geo;

		Entry(long time, String ip, String method, String path, String query, int status,
		      String ua, String referer, GeoResolver.Geo geo) {
			this.time = time;
			this.ip = ip;
			this.method = method;
			this.path = path;
			this.query = query;
			this.status = status;
			this.ua = ua;
			this.referer = referer;
			this.geo = geo;
		}
	}

	private final boolean enabled;
	private final int max;
	private final GeoResolver geo;
	private final JsonlRing<Entry> ring;
	private final AtomicLong recorded = new AtomicLong();

	public AccessLog(ClaimMapConfig config, Path statusDir) {
		this(config != null && config.statusAccessLogEnabled,
				config != null && config.statusAccessGeoEnabled,
				config == null ? 500 : config.statusAccessLogMax,
				statusDir);
	}

	public AccessLog(boolean enabled, boolean geoEnabled, int max, Path statusDir) {
		this.enabled = enabled;
		this.max = Math.max(50, max);
		this.geo = new GeoResolver(geoEnabled);
		this.ring = new JsonlRing<>(statusDir, "access", this.max, RETENTION_DAYS,
				AccessLog::toJsonLine, this::fromJsonLine);
		if (enabled && statusDir != null) {
			try {
				Files.createDirectories(statusDir);
			} catch (Exception ignored) {
			}
			ring.loadRecent();
		}
	}

	public boolean enabled() {
		return enabled;
	}

	public void shutdown() {
		geo.shutdown();
		ring.shutdown();
	}

	/** Records one finished request. Cheap: geolocation and file I/O are async. */
	public void record(HttpExchange exchange, int status) {
		if (!enabled || exchange == null) return;
		String path;
		try {
			path = exchange.getRequestURI().getPath();
		} catch (RuntimeException e) {
			path = "/";
		}
		if (path == null || path.isEmpty()) path = "/";
		if (skip(path)) return;

		String method = exchange.getRequestMethod() == null ? "GET" : exchange.getRequestMethod();
		String ip = remoteIp(exchange);
		String ua = header(exchange, "User-Agent");
		String referer = header(exchange, "Referer");
		String query = sanitizeQuery(exchange);

		Entry entry = new Entry(System.currentTimeMillis(), ip, method, path, query, status,
				ua, referer, geo.of(ip));
		ring.add(entry);
		recorded.incrementAndGet();
	}

	// ---- read API -----------------------------------------------------------

	public String json(Map<String, String> query) {
		int limit = clamp(parseInt(query == null ? null : query.get("limit"), 200), 1, max);
		String filterIp = query == null ? null : blankToNull(query.get("ip"));
		String filterPath = query == null ? null : blankToNull(query.get("path"));

		List<Entry> snap = ring.snapshot();

		LocalDate today = LocalDate.now();
		Map<String, Integer> byCountry = new HashMap<>();
		Map<String, int[]> byIp = new LinkedHashMap<>(); // ip -> {hits}
		Map<String, Long> byIpLast = new HashMap<>();
		Map<String, String> byIpPath = new HashMap<>();
		Set<String> uniqueIps = new HashSet<>();
		int hitsToday = 0;

		for (Entry e : snap) {
			uniqueIps.add(e.ip);
			LocalDate day = Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).toLocalDate();
			if (day.equals(today)) hitsToday++;
			String country = e.geo == null ? "ไม่ทราบ" : e.geo.label();
			byCountry.merge(country, 1, Integer::sum);
			byIp.computeIfAbsent(e.ip, k -> new int[1])[0]++;
			long prev = byIpLast.getOrDefault(e.ip, 0L);
			if (e.time > prev) {
				byIpLast.put(e.ip, e.time);
				byIpPath.put(e.ip, e.path);
			}
		}

		List<Map.Entry<String, Integer>> countries = new ArrayList<>(byCountry.entrySet());
		countries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

		List<Map.Entry<String, int[]>> ips = new ArrayList<>(byIp.entrySet());
		ips.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));

		JsonObject out = new JsonObject();
		out.addProperty("enabled", enabled);
		out.addProperty("live", true);
		out.addProperty("windowMax", max);
		out.addProperty("buffered", snap.size());
		out.addProperty("totalSinceStart", recorded.get());
		out.addProperty("uniqueIps", uniqueIps.size());
		out.addProperty("hitsToday", hitsToday);
		out.addProperty("serverTime", System.currentTimeMillis());

		JsonArray countriesArr = new JsonArray();
		for (Map.Entry<String, Integer> c : countries) {
			if (countriesArr.size() >= 12) break;
			JsonObject o = new JsonObject();
			o.addProperty("name", c.getKey());
			o.addProperty("hits", c.getValue());
			countriesArr.add(o);
		}
		out.add("topCountries", countriesArr);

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
			o.addProperty("lastPath", byIpPath.getOrDefault(ip.getKey(), ""));
			ipsArr.add(o);
		}
		out.add("topIps", ipsArr);

		JsonArray entriesArr = new JsonArray();
		int shown = 0;
		for (Entry e : snap) {
			if (filterIp != null && !filterIp.equals(e.ip)) continue;
			if (filterPath != null && !e.path.startsWith(filterPath)) continue;
			if (shown >= limit) break;
			shown++;
			JsonObject o = new JsonObject();
			o.addProperty("time", e.time);
			o.addProperty("ip", e.ip);
			o.addProperty("country", e.geo == null ? "" : e.geo.country);
			o.addProperty("city", e.geo == null ? "" : e.geo.city);
			o.addProperty("isp", e.geo == null ? "" : e.geo.isp);
			o.addProperty("method", e.method);
			o.addProperty("path", e.path);
			o.addProperty("query", e.query == null ? "" : e.query);
			o.addProperty("status", e.status);
			o.addProperty("ua", e.ua == null ? "" : e.ua);
			o.addProperty("referer", e.referer == null ? "" : e.referer);
			entriesArr.add(o);
		}
		out.add("entries", entriesArr);
		return out.toString();
	}

	public String csv(Map<String, String> query) {
		StringBuilder sb = new StringBuilder();
		sb.append("time,ip,country,city,isp,method,path,query,status,user_agent,referer\n");
		for (Entry e : ring.snapshot()) {
			GeoResolver.Geo g = e.geo;
			sb.append(e.time).append(',')
					.append(JsonlRing.csv(e.ip)).append(',')
					.append(JsonlRing.csv(g == null ? "" : g.country)).append(',')
					.append(JsonlRing.csv(g == null ? "" : g.city)).append(',')
					.append(JsonlRing.csv(g == null ? "" : g.isp)).append(',')
					.append(JsonlRing.csv(e.method)).append(',')
					.append(JsonlRing.csv(e.path)).append(',')
					.append(JsonlRing.csv(e.query)).append(',')
					.append(e.status).append(',')
					.append(JsonlRing.csv(e.ua)).append(',')
					.append(JsonlRing.csv(e.referer)).append('\n');
		}
		return sb.toString();
	}

	// ---- (de)serialisation --------------------------------------------------

	private static String toJsonLine(Entry e) {
		JsonObject o = new JsonObject();
		o.addProperty("t", e.time);
		o.addProperty("ip", e.ip);
		o.addProperty("m", e.method);
		o.addProperty("p", e.path);
		if (e.query != null && !e.query.isEmpty()) o.addProperty("q", e.query);
		o.addProperty("s", e.status);
		if (e.ua != null && !e.ua.isEmpty()) o.addProperty("ua", e.ua);
		if (e.referer != null && !e.referer.isEmpty()) o.addProperty("ref", e.referer);
		return o.toString();
	}

	private Entry fromJsonLine(String line) {
		try {
			JsonObject o = com.google.gson.JsonParser.parseString(line).getAsJsonObject();
			String ip = o.has("ip") ? o.get("ip").getAsString() : "unknown";
			return new Entry(
					o.has("t") ? o.get("t").getAsLong() : 0L,
					ip,
					o.has("m") ? o.get("m").getAsString() : "GET",
					o.has("p") ? o.get("p").getAsString() : "/",
					o.has("q") ? o.get("q").getAsString() : "",
					o.has("s") ? o.get("s").getAsInt() : 0,
					o.has("ua") ? o.get("ua").getAsString() : "",
					o.has("ref") ? o.get("ref").getAsString() : "",
					geo.of(ip));
		} catch (Exception e) {
			return null;
		}
	}

	// ---- helpers ------------------------------------------------------------

	/** Static assets and the access API itself never pollute the log. */
	private static boolean skip(String path) {
		return "/app.css".equals(path) || "/app.js".equals(path)
				|| "/favicon.ico".equals(path)
				|| path.startsWith("/api/access")
				|| path.startsWith("/api/players/log");
	}

	private static String remoteIp(HttpExchange exchange) {
		try {
			var addr = exchange.getRemoteAddress();
			if (addr != null && addr.getAddress() != null) {
				String ip = addr.getAddress().getHostAddress();
				if (ip.startsWith("::ffff:")) ip = ip.substring("::ffff:".length());
				int pct = ip.indexOf('%'); // scoped IPv6
				if (pct > 0) ip = ip.substring(0, pct);
				return ip;
			}
		} catch (RuntimeException ignored) {
		}
		return "unknown";
	}

	private static String header(HttpExchange exchange, String name) {
		try {
			return exchange.getRequestHeaders().getFirst(name);
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** The raw query with any token parameter removed, so secrets never persist. */
	private static String sanitizeQuery(HttpExchange exchange) {
		String raw = exchange.getRequestURI().getQuery();
		if (raw == null || raw.isEmpty()) return "";
		StringBuilder sb = new StringBuilder();
		for (String part : raw.split("&")) {
			int eq = part.indexOf('=');
			String key = eq <= 0 ? part : part.substring(0, eq);
			if ("token".equalsIgnoreCase(java.net.URLDecoder.decode(key, StandardCharsets.UTF_8))) continue;
			if (sb.length() > 0) sb.append('&');
			sb.append(part);
			if (sb.length() > 300) break;
		}
		return sb.toString();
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
