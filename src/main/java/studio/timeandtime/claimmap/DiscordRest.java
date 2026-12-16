package studio.timeandtime.claimmap;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

/**
 * Minimal Discord REST client built on the JDK {@link HttpClient}. Only the
 * endpoints the bridge needs are implemented: send message, register guild
 * commands, acknowledge an interaction and edit the deferred reply.
 */
public final class DiscordRest {
	private static final String API = "https://discord.com/api/v10";
	private static final Gson GSON = new Gson();
	/** Total attempts when Discord answers 429 (initial try + retries). */
	private static final int MAX_ATTEMPTS = 5;
	/** Never wait longer than this between retries, so a cleanup stays bounded. */
	private static final long MAX_RETRY_WAIT_MS = 6_000L;

	private final HttpClient http;
	private final ExecutorService executor;
	private final String token;

	public DiscordRest(String token) {
		this.token = token == null ? "" : token.trim();
		// All Discord REST work (and its logs) runs on these named daemon threads so a
		// log line says "timesmp-discord-rest-N" instead of the JDK's anonymous
		// "ForkJoinPool.commonPool-worker-N" / "HttpClient-N-Worker-M".
		this.executor = Threads.pool("timesmp-discord-rest");
		this.http = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(10))
				.followRedirects(HttpClient.Redirect.NEVER)
				.executor(executor)
				.build();
	}

	public boolean configured() {
		return !token.isBlank();
	}

	/** Sends a plain channel message; mentions are always disabled. */
	public CompletableFuture<JsonObject> sendMessage(String channelId, String content) {
		if (channelId == null || channelId.isBlank() || content == null || content.isBlank()) {
			return CompletableFuture.completedFuture(null);
		}
		JsonObject body = new JsonObject();
		body.addProperty("content", content);
		JsonObject mentions = new JsonObject();
		mentions.add("parse", new JsonArray());
		body.add("allowed_mentions", mentions);
		return request("POST", "/channels/" + channelId + "/messages", body);
	}

	/** Posts a raw message payload (typically an embed card) to a channel. */
	public CompletableFuture<JsonObject> postMessage(String channelId, JsonObject body) {
		if (channelId == null || channelId.isBlank() || body == null) {
			return CompletableFuture.completedFuture(null);
		}
		return request("POST", "/channels/" + channelId + "/messages", body);
	}

	/** Edits a previously posted channel message; returns {@code null} when it no longer exists. */
	public CompletableFuture<JsonObject> editMessage(String channelId, String messageId, JsonObject body) {
		if (channelId == null || channelId.isBlank() || messageId == null || messageId.isBlank() || body == null) {
			return CompletableFuture.completedFuture(null);
		}
		return request("PATCH", "/channels/" + channelId + "/messages/" + messageId, body);
	}

	/**
	 * Sends a private direct message to one user, opening the DM channel first.
	 * Used for moderation notices that must be visible only to the sender (a
	 * normal channel message would be seen by everyone). Returns {@code null}
	 * when the DM cannot be opened or sent (e.g. the user blocks DMs).
	 */
	public CompletableFuture<JsonObject> sendDirectMessage(String userId, String content) {
		if (userId == null || userId.isBlank() || content == null || content.isBlank()) {
			return CompletableFuture.completedFuture(null);
		}
		JsonObject open = new JsonObject();
		open.addProperty("recipient_id", userId);
		return request("POST", "/users/@me/channels", open).thenCompose(dm -> {
			if (dm == null || !dm.has("id") || dm.get("id").isJsonNull()) {
				return CompletableFuture.completedFuture(null);
			}
			String dmChannel = dm.get("id").getAsString();
			if (dmChannel.isBlank()) return CompletableFuture.completedFuture(null);
			return sendMessage(dmChannel, content);
		});
	}

	/** Deletes a channel message; needs Manage Messages (returns {@code null} when denied). */
	public CompletableFuture<JsonObject> deleteMessage(String channelId, String messageId) {
		if (channelId == null || channelId.isBlank() || messageId == null || messageId.isBlank()) {
			return CompletableFuture.completedFuture(null);
		}
		return request("DELETE", "/channels/" + channelId + "/messages/" + messageId, null);
	}

	/** Fetches up to {@code limit} (1..100) recent messages in a channel (newest first). */
	public CompletableFuture<JsonArray> getChannelMessages(String channelId, int limit) {
		if (channelId == null || channelId.isBlank()) return CompletableFuture.completedFuture(null);
		int clamped = Math.max(1, Math.min(100, limit));
		return request("GET", "/channels/" + channelId + "/messages?limit=" + clamped, null).thenApply(result -> {
			if (result == null) return null;
			if (result.has("raw")) {
				try {
					return JsonParser.parseString(result.get("raw").getAsString()).getAsJsonArray();
				} catch (RuntimeException e) {
					return null;
				}
			}
			return null;
		});
	}

	/** Fetches a channel object (including {@code permission_overwrites}); {@code null} on failure. */
	public CompletableFuture<JsonObject> getChannel(String channelId) {
		if (channelId == null || channelId.isBlank()) return CompletableFuture.completedFuture(null);
		return request("GET", "/channels/" + channelId, null);
	}

	/** Edits a channel (name, topic, {@code permission_overwrites}); {@code null} on failure. */
	public CompletableFuture<JsonObject> modifyChannel(String channelId, JsonObject body) {
		if (channelId == null || channelId.isBlank() || body == null) {
			return CompletableFuture.completedFuture(null);
		}
		return request("PATCH", "/channels/" + channelId, body);
	}

	/**
	 * Bulk-deletes up to 100 recent (younger than 14 days) messages; {@code null}
	 * on failure. Older messages must be deleted one by one.
	 */
	public CompletableFuture<JsonObject> bulkDeleteMessages(String channelId, JsonArray messageIds) {
		if (channelId == null || channelId.isBlank() || messageIds == null || messageIds.isEmpty()) {
			return CompletableFuture.completedFuture(null);
		}
		JsonObject body = new JsonObject();
		body.add("messages", messageIds);
		return request("POST", "/channels/" + channelId + "/messages/bulk-delete", body);
	}

	/** Lists a guild's roles (id/name/...); {@code null} when the call fails. */
	public CompletableFuture<JsonArray> getGuildRoles(String guildId) {
		if (guildId == null || guildId.isBlank()) return CompletableFuture.completedFuture(null);
		return request("GET", "/guilds/" + guildId + "/roles", null).thenApply(result -> {
			if (result == null) return null;
			if (result.has("raw")) {
				try {
					return JsonParser.parseString(result.get("raw").getAsString()).getAsJsonArray();
				} catch (RuntimeException e) {
					return null;
				}
			}
			return null;
		});
	}

	/** Guild-scoped command registration is immediate (no 1-hour global cache). */
	public CompletableFuture<JsonObject> registerGuildCommands(String guildId, JsonArray commands) {
		return request("PUT", "/applications/{app}/guilds/" + guildId + "/commands", commands);
	}

	public CompletableFuture<JsonObject> interactionCallback(String interactionId, String interactionToken,
			JsonObject payload) {
		return request("POST", "/interactions/" + interactionId + "/" + interactionToken + "/callback", payload);
	}

	public CompletableFuture<JsonObject> editOriginal(String applicationId, String interactionToken,
			JsonObject payload) {
		return request("PATCH", "/webhooks/" + applicationId + "/" + interactionToken + "/messages/@original",
				payload);
	}

	/** Lists the webhooks of a channel; {@code null} when the call fails. */
	public CompletableFuture<JsonArray> listChannelWebhooks(String channelId) {
		return request("GET", "/channels/" + channelId + "/webhooks", null).thenApply(result -> {
			if (result == null) return null;
			if (result.has("raw")) {
				try {
					return JsonParser.parseString(result.get("raw").getAsString()).getAsJsonArray();
				} catch (RuntimeException e) {
					return null;
				}
			}
			return null;
		});
	}

	/** Creates a channel webhook owned by the bot. */
	public CompletableFuture<JsonObject> createChannelWebhook(String channelId, String name) {
		JsonObject body = new JsonObject();
		body.addProperty("name", name);
		return request("POST", "/channels/" + channelId + "/webhooks", body);
	}

	/** Sets a webhook's default avatar from a {@code data:image/png;base64,...} URI. */
	public CompletableFuture<JsonObject> modifyWebhookAvatar(String webhookId, String dataUri) {
		JsonObject body = new JsonObject();
		body.addProperty("avatar", dataUri);
		return request("PATCH", "/webhooks/" + webhookId, body);
	}

	/** Executes a webhook; the token in the path is the only credential needed. */
	public CompletableFuture<JsonObject> executeWebhook(String webhookId, String webhookToken, JsonObject payload) {
		return request("POST", "/webhooks/" + webhookId + "/" + webhookToken, payload, false);
	}

	private CompletableFuture<JsonObject> request(String method, String path, Object body) {
		return request(method, path, body, true);
	}

	private CompletableFuture<JsonObject> request(String method, String path, Object body, boolean auth) {
		if (!configured()) return CompletableFuture.completedFuture(null);
		String resolved = path;
		if (path.startsWith("/applications/{app}/")) {
			resolved = path.replace("{app}", applicationId());
		}
		final String target = resolved;
		final String json = body == null ? "" : GSON.toJson(body);
		// Run the whole exchange on a named daemon thread. That keeps every log
		// line from this class reading "timesmp-discord-rest-N" — HttpClient's
		// sendAsync always resumes dependents on the JDK's shared
		// ForkJoinPool.commonPool, which is anonymous in the logs.
		return CompletableFuture.supplyAsync(() -> exchange(method, target, body, json, auth), executor);
	}

	/** One blocking exchange with 429 retries; never throws, returns {@code null} on failure. */
	private JsonObject exchange(String method, String target, Object body, String json, boolean auth) {
		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
			HttpRequest.Builder builder = HttpRequest.newBuilder()
					.uri(URI.create(API + target))
					.timeout(Duration.ofSeconds(20))
					.header("User-Agent", "TimeSMP-Server/1.0")
					.header("Content-Type", "application/json");
			if (auth) builder.header("Authorization", "Bot " + token);
			builder.method(method, body == null
					? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
			try {
				HttpResponse<String> response = http.send(builder.build(),
						HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
				int status = response.statusCode();
				String text = response.body();
				// A rate limit is not a failure: wait the amount Discord asks for
				// and try again. Without this the bulk delete used to fall back to
				// per-message deletes, which hit the same limit and left most of
				// the channel behind.
				long retryAfterMs = retryAfterMillis(status,
						response.headers().firstValue("Retry-After").orElse(null), text);
				if (retryAfterMs >= 0 && attempt < MAX_ATTEMPTS) {
					ClaimMap.LOGGER.info(
							"[timesmp] Discord REST {} {} rate limited; retry in {} ms (attempt {}/{})",
							method, target, retryAfterMs, attempt, MAX_ATTEMPTS);
					Thread.sleep(retryAfterMs);
					continue;
				}
				if (status >= 200 && status < 300) {
					if (text == null || text.isBlank()) return new JsonObject();
					try {
						return JsonParser.parseString(text).getAsJsonObject();
					} catch (RuntimeException e) {
						JsonObject wrapped = new JsonObject();
						wrapped.addProperty("raw", text);
						return wrapped;
					}
				}
				ClaimMap.LOGGER.warn("[timesmp] Discord REST {} {} -> HTTP {}: {}",
						method, target, status, abbreviate(text));
				return null;
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return null;
			} catch (Exception e) {
				ClaimMap.LOGGER.warn("[timesmp] Discord REST {} {} failed: {}", method, target, e.getMessage());
				return null;
			}
		}
		return null;
	}

	/**
	 * Milliseconds to wait before retrying a rate-limited call, or {@code -1}
	 * when the response is not a 429. Discord puts the delay in the JSON body
	 * ({@code retry_after}, seconds), with a {@code Retry-After} header as a
	 * fallback. The value is capped so a long limit cannot stall shutdown.
	 */
	static long retryAfterMillis(int status, String retryAfterHeader, String bodyText) {
		if (status != 429) return -1L;
		double seconds = -1.0;
		if (bodyText != null && !bodyText.isBlank()) {
			try {
				JsonObject root = JsonParser.parseString(bodyText).getAsJsonObject();
				if (root.has("retry_after") && root.get("retry_after").isJsonPrimitive()) {
					seconds = root.get("retry_after").getAsDouble();
				}
			} catch (RuntimeException ignored) {
			}
		}
		if (seconds < 0 && retryAfterHeader != null && !retryAfterHeader.isBlank()) {
			try {
				seconds = Double.parseDouble(retryAfterHeader.trim());
			} catch (NumberFormatException ignored) {
			}
		}
		if (seconds < 0) seconds = 1.0;
		double capped = Math.min(seconds, MAX_RETRY_WAIT_MS / 1000.0);
		return (long) Math.ceil(Math.max(0.05, capped) * 1000.0) + 75L;
	}

	private String applicationId = "";

	/** Set from the Gateway READY payload before commands are registered. */
	public void setApplicationId(String id) {
		if (id != null && !id.isBlank()) this.applicationId = id;
	}

	public String applicationId() {
		return applicationId;
	}

	/** Discord permission bits for "view channel". */
	public static final long PERM_VIEW_CHANNEL = 1L << 10;
	/** Discord permission bits for "send messages". */
	public static final long PERM_SEND_MESSAGES = 1L << 11;

	/** Parses a decimal permission bitfield string; {@code 0} when absent/invalid. */
	static long permBits(String raw) {
		if (raw == null || raw.isBlank()) return 0L;
		try {
			return Long.parseUnsignedLong(raw.trim());
		} catch (NumberFormatException e) {
			return 0L;
		}
	}

	/**
	 * Returns a copy of {@code current} with the overwrite for {@code targetId}
	 * changed to hide the channel (deny view + send). {@code targetId} is the
	 * guild id to target {@code @everyone}, or a role id to target one role (the
	 * other overwrites are left exactly as they are). Used to hide a channel
	 * while the server is offline; the original array is saved first so it can be
	 * restored on startup.
	 */
	static JsonArray privateOverwrites(JsonArray current, String targetId) {
		JsonArray out = new JsonArray();
		boolean found = false;
		if (current != null) {
			for (JsonElement element : current) {
				if (!element.isJsonObject()) continue;
				JsonObject overwrite = element.getAsJsonObject().deepCopy();
				String id = overwrite.has("id") && !overwrite.get("id").isJsonNull()
						? overwrite.get("id").getAsString() : "";
				int type = overwrite.has("type") && !overwrite.get("type").isJsonNull()
						? overwrite.get("type").getAsInt() : 0;
				if (type == 0 && targetId != null && !targetId.isBlank() && targetId.equals(id)) {
					found = true;
					long allow = permBits(overwrite.has("allow") ? overwrite.get("allow").getAsString() : "0")
							& ~PERM_VIEW_CHANNEL;
					long deny = permBits(overwrite.has("deny") ? overwrite.get("deny").getAsString() : "0")
							| PERM_VIEW_CHANNEL | PERM_SEND_MESSAGES;
					overwrite.addProperty("allow", Long.toUnsignedString(allow));
					overwrite.addProperty("deny", Long.toUnsignedString(deny));
				}
				out.add(overwrite);
			}
		}
		if (!found) {
			JsonObject overwrite = new JsonObject();
			overwrite.addProperty("id", targetId == null ? "" : targetId);
			overwrite.addProperty("type", 0);
			overwrite.addProperty("allow", "0");
			overwrite.addProperty("deny",
					Long.toUnsignedString(PERM_VIEW_CHANNEL | PERM_SEND_MESSAGES));
			out.add(overwrite);
		}
		return out;
	}

	private static String abbreviate(String text) {
		if (text == null) return "";
		return text.length() <= 300 ? text : text.substring(0, 300) + "...";
	}
}
