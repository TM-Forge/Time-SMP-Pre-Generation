package studio.timeandtime.claimmap.status;

import com.sun.net.httpserver.HttpExchange;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.ClaimMapConfig;
import studio.timeandtime.claimmap.Threads;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Web access log for the status dashboard.
 *
 * <p>Every dashboard request is recorded with its remote IP, method, path and
 * response status, and the IP is geolocated (country / city / ISP) through a
 * public lookup so the "การเข้าถึง" page can show <em>where</em> visitors come
 * from — not just an opaque address.
 *
 * <p>Entries live in a bounded in-memory ring (newest first) and are appended to
 * {@code status/access-YYYY-MM-DD.jsonl} for a 30-day window. Geolocation runs
 * off the request threads and is cached per IP, so a burst of hits from one
 * address triggers a single lookup. Private/LAN addresses are labelled locally
 * and never queried.
 */
public final class AccessLog {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
	private static final int RETENTION_DAYS = 30;
	/** Public IP geolocation endpoints, tried in order; both are key-free. */
	private static final String[] GEO_ENDPOINTS = {
			"https://ipwho.is/",
			"http://ip-api.com/json/"
	};
	private static final String USER_AGENT = "TimeSMP-status/1.0 (+https://github.com/TimeAndTimeStudio/Mod)";

	/** Resolved location for an IP, shared by every entry with that address. */
	public static final class Geo {
		volatile String country = "";
		volatile String city = "";
		volatile String isp = "";
		volatile boolean resolved = false;
	}

	public static final class Entry {
		final long time;
		final String ip;
		final String method;
		final String path;
		final String query;
		final int status;
		final String ua;
		final String referer;
		final Geo geo;

		Entry(long time, String ip, String method, String path, String query, int status,
		      String ua, String referer, Geo geo) {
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
	private final boolean geoEnabled;
	private final int max;
	private final Path dir;
	private final Object lock = new Object();
	private final ArrayDeque<Entry> buffer = new ArrayDeque<>();
	private final Map<String, Geo> geos = new ConcurrentHashMap<>();
	private final java.util.Set<String> pending = ConcurrentHashMap.newKeySet();
	private final AtomicLong recorded = new AtomicLong();
	private final HttpClient http;
	private final ExecutorService geoExec;
	private final ExecutorService ioExec;
	private volatile LocalDate lastPrune = LocalDate.now();

	public AccessLog(ClaimMapConfig config, Path statusDir) {
		this(config != null && config.statusAccessLogEnabled,
				config != null && config.statusAccessGeoEnabled,
				config == null ? 500 : config.statusAccessLogMax,
				statusDir);
	}

	public AccessLog(boolean enabled, boolean geoEnabled, int max, Path statusDir) {
		this.enabled = enabled;
		this.geoEnabled = geoEnabled;
		this.max = Math.max(50, max);
		this.dir = statusDir;
		this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
		this.geoExec = Executors.newSingleThreadExecutor(Threads.named("timesmp-access-geo"));
		this.ioExec = Executors.newSingleThreadExecutor(Threads.named("timesmp-access-io"));
		if (this.enabled && dir != null) {
			loadRecent();
		}
	}

	public boolean enabled() {
		return enabled;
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

		Geo geo = geos.computeIfAbsent(ip, k -> new Geo());
		Entry entry = new Entry(System.currentTimeMillis(), ip, method, path, query, status, ua, referer, geo);
		synchronized (lock) {
			buffer.addFirst(entry);
			while (buffer.size() > max) buffer.removeLast();
		}
		recorded.incrementAndGet();
		resolveGeo(ip, geo);
		persist(entry);
	}

	public void shutdown() {
		geoExec.shutdownNow();
		ioExec.shutdownNow();
	}

	// ---- geolocation --------------------------------------------------------

	private void resolveGeo(String ip, Geo geo) {
		if (geo.resolved || ip == null || ip.isEmpty() || "unknown".equals(ip)) return;
		if (isLocal(ip)) {
			geo.country = "LAN/private";
			geo.resolved = true;
			return;
		}
		if (!geoEnabled) return;
		if (!pending.add(ip)) return; // already queued/resolving
		geoExec.execute(() -> {
			try {
				lookup(ip, geo);
			} finally {
				geo.resolved = true;
				pending.remove(ip);
			}
		});
	}

	private void lookup(String ip, Geo geo) {
		for (String base : GEO_ENDPOINTS) {
			try {
				HttpRequest req = HttpRequest.newBuilder(URI.create(base + ip))
						.timeout(Duration.ofSeconds(6))
						.header("User-Agent", USER_AGENT)
						.GET()
						.build();
				HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
				if (resp.statusCode() != 200 || resp.body() == null || resp.body().isBlank()) continue;
				JsonObject o = JsonParser.parseString(resp.body()).getAsJsonObject();
				boolean ok = (!o.has("success") || o.get("success").getAsBoolean())
						&& (!o.has("status") || "success".equalsIgnoreCase(str(o, "status")));
				if (!ok) continue;
				geo.country = str(o, "country");
				geo.city = str(o, "city");
				String isp = str(o, "isp");
				if (isp.isEmpty() && o.has("connection") && o.get("connection").isJsonObject()) {
					JsonObject c = o.getAsJsonObject("connection");
					isp = str(c, "isp");
					if (isp.isEmpty()) isp = str(c, "org");
				}
				if (geo.country.isEmpty() && geo.city.isEmpty() && isp.isEmpty()) continue;
				geo.isp = isp;
				return;
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			} catch (Exception e) {
				// try the next endpoint
			}
		}
	}

	// ---- persistence --------------------------------------------------------

	private void persist(Entry entry) {
		if (dir == null) return;
		LocalDate day = LocalDate.now();
		final boolean prune = !day.equals(lastPrune);
		lastPrune = day;
		Path file = dir.resolve("access-" + day.format(DATE) + ".jsonl");
		String line = toJsonLine(entry);
		ioExec.execute(() -> {
			try {
				Files.createDirectories(dir);
				Files.writeString(file, line + "\n", StandardCharsets.UTF_8,
						StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			} catch (Exception e) {
				ClaimMap.LOGGER.debug("[status] access log append failed: {}", e.getMessage());
			}
			if (prune) pruneOld();
		});
	}

	private void pruneOld() {
		LocalDate cutoff = LocalDate.now().minusDays(RETENTION_DAYS);
		try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "access-*.jsonl")) {
			for (Path file : files) {
				String name = file.getFileName().toString();
				String date = name.substring("access-".length(), name.length() - ".jsonl".length());
				try {
					if (LocalDate.parse(date, DATE).isBefore(cutoff)) Files.deleteIfExists(file);
				} catch (Exception ignored) {
				}
			}
		} catch (Exception e) {
			ClaimMap.LOGGER.debug("[status] access log prune failed: {}", e.getMessage());
		}
	}

	private void loadRecent() {
		try {
			Files.createDirectories(dir);
		} catch (Exception ignored) {
		}
		Path newest = null;
		try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "access-*.jsonl")) {
			for (Path file : files) {
				if (newest == null || file.getFileName().toString().compareTo(newest.getFileName().toString()) > 0) {
					newest = file;
				}
			}
		} catch (Exception e) {
			return;
		}
		if (newest == null) return;
		List<String> lines;
		try {
			lines = Files.readAllLines(newest, StandardCharsets.UTF_8);
		} catch (Exception e) {
			return;
		}
		int from = Math.max(0, lines.size() - max);
		for (int i = from; i < lines.size(); i++) {
			Entry entry = fromJsonLine(lines.get(i));
			if (entry == null) continue;
			synchronized (lock) {
				buffer.addLast(entry);
				while (buffer.size() > max) buffer.removeFirst();
			}
			Geo geo = geos.computeIfAbsent(entry.ip, k -> new Geo());
			resolveGeo(entry.ip, geo);
		}
	}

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
			JsonObject o = JsonParser.parseString(line).getAsJsonObject();
			String ip = o.has("ip") ? o.get("ip").getAsString() : "unknown";
			Geo geo = geos.computeIfAbsent(ip, k -> new Geo());
			return new Entry(
					o.has("t") ? o.get("t").getAsLong() : 0L,
					ip,
					o.has("m") ? o.get("m").getAsString() : "GET",
					o.has("p") ? o.get("p").getAsString() : "/",
					o.has("q") ? o.get("q").getAsString() : "",
					o.has("s") ? o.get("s").getAsInt() : 0,
					o.has("ua") ? o.get("ua").getAsString() : "",
					o.has("ref") ? o.get("ref").getAsString() : "",
					geo);
		} catch (Exception e) {
			return null;
		}
	}

	// ---- read API -----------------------------------------------------------

	public String json(Map<String, String> query) {
		int limit = clamp(parseInt(query == null ? null : query.get("limit"), 200), 1, max);
		String filterIp = query == null ? null : blankToNull(query.get("ip"));
		String filterPath = query == null ? null : blankToNull(query.get("path"));

		List<Entry> snap;
		long total;
		synchronized (lock) {
			snap = new ArrayList<>(buffer);
			total = recorded.get();
		}

		LocalDate today = LocalDate.now();
		Map<String, Integer> byCountry = new HashMap<>();
		Map<String, int[]> byIp = new LinkedHashMap<>(); // ip -> {hits}
		Map<String, Long> byIpLast = new HashMap<>();
		Map<String, String> byIpPath = new HashMap<>();
		Map<String, String> byIpLastSeen = new HashMap<>();
		int hitsToday = 0;
		java.util.Set<String> uniqueIps = new java.util.HashSet<>();

		for (Entry e : snap) {
			uniqueIps.add(e.ip);
			LocalDate day = Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).toLocalDate();
			if (day.equals(today)) hitsToday++;
			String country = e.geo == null || e.geo.country.isEmpty() ? "ไม่ทราบ" : e.geo.country;
			byCountry.merge(country, 1, Integer::sum);
			byIp.computeIfAbsent(e.ip, k -> new int[1])[0]++;
			long prev = byIpLast.getOrDefault(e.ip, 0L);
			if (e.time > prev) {
				byIpLast.put(e.ip, e.time);
				byIpPath.put(e.ip, e.path);
				byIpLastSeen.put(e.ip, country);
			}
		}

		List<Map.Entry<String, Integer>> countries = new ArrayList<>(byCountry.entrySet());
		countries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

		List<Map.Entry<String, int[]>> ips = new ArrayList<>(byIp.entrySet());
		ips.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));

		JsonObject out = new JsonObject();
		out.addProperty("enabled", enabled);
		out.addProperty("geoEnabled", geoEnabled);
		out.addProperty("live", true);
		out.addProperty("windowMax", max);
		out.addProperty("buffered", snap.size());
		out.addProperty("totalSinceStart", total);
		out.addProperty("uniqueIps", uniqueIps.size());
		out.addProperty("hitsToday", hitsToday);
		out.addProperty("serverTime", System.currentTimeMillis());

		var countriesArr = new com.google.gson.JsonArray();
		for (Map.Entry<String, Integer> c : countries) {
			if (countriesArr.size() >= 12) break;
			JsonObject o = new JsonObject();
			o.addProperty("name", c.getKey());
			o.addProperty("hits", c.getValue());
			countriesArr.add(o);
		}
		out.add("topCountries", countriesArr);

		var ipsArr = new com.google.gson.JsonArray();
		for (Map.Entry<String, int[]> ip : ips) {
			if (ipsArr.size() >= 12) break;
			Geo g = geos.get(ip.getKey());
			JsonObject o = new JsonObject();
			o.addProperty("ip", ip.getKey());
			o.addProperty("hits", ip.getValue()[0]);
			o.addProperty("country", g == null || g.country.isEmpty() ? "ไม่ทราบ" : g.country);
			o.addProperty("city", g == null ? "" : g.city);
			o.addProperty("isp", g == null ? "" : g.isp);
			o.addProperty("last", byIpLast.getOrDefault(ip.getKey(), 0L));
			o.addProperty("lastPath", byIpPath.getOrDefault(ip.getKey(), ""));
			ipsArr.add(o);
		}
		out.add("topIps", ipsArr);

		var entriesArr = new com.google.gson.JsonArray();
		int shown = 0;
		for (Entry e : snap) {
			if (filterIp != null && !filterIp.equals(e.ip)) continue;
			if (filterPath != null && !e.path.startsWith(filterPath)) continue;
			if (shown >= limit) break;
			shown++;
			JsonObject o = new JsonObject();
			o.addProperty("time", e.time);
			o.addProperty("ip", e.ip);
			o.addProperty("country", e.geo == null || e.geo.country.isEmpty() ? "" : e.geo.country);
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
		List<Entry> snap;
		synchronized (lock) {
			snap = new ArrayList<>(buffer);
		}
		StringBuilder sb = new StringBuilder();
		sb.append("time,ip,country,city,isp,method,path,query,status,user_agent,referer\n");
		for (Entry e : snap) {
			Geo g = e.geo;
			sb.append(e.time).append(',')
					.append(csv(e.ip)).append(',')
					.append(csv(g == null ? "" : g.country)).append(',')
					.append(csv(g == null ? "" : g.city)).append(',')
					.append(csv(g == null ? "" : g.isp)).append(',')
					.append(csv(e.method)).append(',')
					.append(csv(e.path)).append(',')
					.append(csv(e.query)).append(',')
					.append(e.status).append(',')
					.append(csv(e.ua)).append(',')
					.append(csv(e.referer)).append('\n');
		}
		return sb.toString();
	}

	// ---- helpers ------------------------------------------------------------

	/** Static assets and the access API itself never pollute the log. */
	private static boolean skip(String path) {
		return "/app.css".equals(path) || "/app.js".equals(path)
				|| "/favicon.ico".equals(path)
				|| path.startsWith("/api/access");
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

	private static boolean isLocal(String ip) {
		try {
			InetAddress a = InetAddress.getByName(ip);
			return a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isSiteLocalAddress()
					|| a.isLinkLocalAddress() || a.isMulticastAddress();
		} catch (Exception e) {
			return false;
		}
	}

	private static String str(JsonObject o, String key) {
		try {
			if (o.has(key) && !o.get(key).isJsonNull()) return o.get(key).getAsString();
		} catch (RuntimeException ignored) {
		}
		return "";
	}

	private static String csv(String value) {
		if (value == null) return "";
		return "\"" + value.replace("\"", "\"\"") + "\"";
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
