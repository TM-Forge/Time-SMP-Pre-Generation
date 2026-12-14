package studio.timeandtime.claimmap.status;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import studio.timeandtime.claimmap.Threads;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Resolves an IP address to an approximate location (country / city / ISP) using
 * key-free public lookups so log pages can show <em>where</em> a visitor or player
 * came from, not just an opaque address.
 *
 * <p>The result is cached per address, so a burst of hits from one IP triggers a
 * single query. Lookups run off the caller's thread. Private/LAN addresses are
 * labelled locally and never sent out; when lookups are disabled the cache simply
 * never leaves the "unresolved" state.
 */
public final class GeoResolver {
	/** Public, key-free geolocation endpoints, tried in order. */
	private static final String[] ENDPOINTS = {
			"https://ipwho.is/",
			"http://ip-api.com/json/"
	};
	private static final String USER_AGENT = "TimeSMP-status/1.0 (+https://github.com/TimeAndTimeStudio/Mod)";

	/** Resolved location for one IP, shared by every entry that uses it. */
	public static final class Geo {
		public volatile String country = "";
		public volatile String city = "";
		public volatile String isp = "";
		public volatile boolean resolved = false;
		public volatile boolean local = false;

		/** Country for display: the resolved name, or a neutral placeholder. */
		public String label() {
			return country.isEmpty() ? "ไม่ทราบ" : country;
		}
	}

	private final boolean enabled;
	private final Map<String, Geo> cache = new ConcurrentHashMap<>();
	private final Set<String> pending = ConcurrentHashMap.newKeySet();
	private final HttpClient http;
	private final ExecutorService exec;

	public GeoResolver(boolean enabled) {
		this.enabled = enabled;
		this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
		this.exec = Executors.newSingleThreadExecutor(Threads.named("timesmp-geo"));
	}

	/** The (shared, possibly still resolving) location for {@code ip}. */
	public Geo of(String ip) {
		String key = (ip == null || ip.isEmpty()) ? "unknown" : ip;
		Geo geo = cache.computeIfAbsent(key, k -> new Geo());
		resolve(key, geo);
		return geo;
	}

	/** The already-known location for {@code ip}, or {@code null}. */
	public Geo cached(String ip) {
		return ip == null ? null : cache.get(ip);
	}

	public void shutdown() {
		exec.shutdownNow();
	}

	private void resolve(String ip, Geo geo) {
		if (geo.resolved || "unknown".equals(ip)) return;
		if (isLocal(ip)) {
			geo.country = "LAN/private";
			geo.local = true;
			geo.resolved = true;
			return;
		}
		if (!enabled) return;
		if (!pending.add(ip)) return; // already queued/resolving
		exec.execute(() -> {
			try {
				lookup(ip, geo);
			} finally {
				geo.resolved = true;
				pending.remove(ip);
			}
		});
	}

	private void lookup(String ip, Geo geo) {
		for (String base : ENDPOINTS) {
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

	/** True for loopback, site-local, link-local, any-local or multicast addresses. */
	public static boolean isLocal(String ip) {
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
}
