package studio.timeandtime.claimmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import studio.timeandtime.claimmap.status.BoardFeed;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Renders the auction board as colored Discord embed cards in a dedicated
 * channel ({@link ClaimMapConfig#discordAuctionChannelId}). A new auction posts
 * a blue "new" card; a new bid, settle, or cancel edits that same message into
 * the matching color so the current high bid updates in real time. In-game
 * notices are still handled by {@link MarketNotifier}; nothing is announced in
 * the main Discord channel.
 *
 * <p>Every Discord call is asynchronous (see {@link DiscordRest}); the message
 * id returned by the first post is persisted on the auction so later edits —
 * and a server restart — keep editing the same card. Mentions are always
 * disabled. Mirrors {@link OrderBoardDiscord}.
 */
public final class AuctionBoardDiscord implements AuctionManager.Board {
	private static final int COLOR_NEW = 0x5865F2;
	private static final int COLOR_SOLD = 0x57F287;
	private static final int COLOR_CANCELLED = 0xED4245;
	private static final int COLOR_EXPIRED = 0x99AAB5;

	private static final String FOOTER = "Time SMP • Auction Board";
	/** Thai wall-clock formatting for the card timestamps. */
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
			.withZone(ZoneId.of("Asia/Bangkok"));

	private final ClaimMapConfig config;
	private final AuctionManager auctions;
	private final DiscordRest rest;
	/** Optional dashboard feed; the same card is mirrored there for the web UI. */
	private final BoardFeed feed;

	public AuctionBoardDiscord(ClaimMapConfig config, AuctionManager auctions) {
		this(config, auctions, null);
	}

	public AuctionBoardDiscord(ClaimMapConfig config, AuctionManager auctions, BoardFeed feed) {
		this.config = config;
		this.auctions = auctions;
		this.feed = feed;
		this.rest = new DiscordRest(config.discordBotToken);
	}

	@Override
	public void onPosted(AuctionManager.Auction a) {
		if (feed != null && a != null) feed.record("auction", a.id, embed(a));
		String channel = channelId();
		if (channel == null || a == null) return;
		rest.postMessage(channel, card(a)).thenAccept(response -> {
			if (response != null && response.has("id")) {
				auctions.setDiscordMessageId(a.id, response.get("id").getAsString());
			} else {
				ClaimMap.LOGGER.warn("[timesmp] Auction board post failed for {}", a.id);
			}
		});
	}

	@Override
	public void onUpdated(AuctionManager.Auction a) {
		if (feed != null && a != null) feed.record("auction", a.id, embed(a));
		String channel = channelId();
		if (channel == null || a == null) return;
		String messageId = a.discordMessageId;
		if (messageId == null || messageId.isBlank()) {
			// Nothing posted yet (board wired late, or the first post failed).
			onPosted(a);
			return;
		}
		rest.editMessage(channel, messageId, card(a)).thenAccept(response -> {
			if (response == null) {
				// Message deleted, wrong id or missing permission: post a fresh card.
				ClaimMap.LOGGER.warn("[timesmp] Auction board edit failed for {}; posting a fresh card", a.id);
				onPosted(a);
			}
		});
	}

	/** Channel to post in, or {@code null} when the board is disabled. */
	private String channelId() {
		if (!config.discordEnabled || !rest.configured()) return null;
		String channel = config.discordAuctionChannelId;
		if (channel == null || channel.isBlank()) return null;
		return channel;
	}

	/** Builds the full message payload for one auction card. */
	private JsonObject card(AuctionManager.Auction a) {
		JsonObject embed = embed(a);

		JsonArray embeds = new JsonArray();
		embeds.add(embed);
		JsonObject payload = new JsonObject();
		payload.add("embeds", embeds);
		JsonObject mentions = new JsonObject();
		mentions.add("parse", new JsonArray());
		payload.add("allowed_mentions", mentions);
		return payload;
	}

	/**
	 * The embed shown on the card. Shared with the dashboard feed so the web
	 * page and Discord render the same notification.
	 */
	public static JsonObject embed(AuctionManager.Auction a) {
		JsonObject embed = new JsonObject();
		embed.addProperty("title", title(a));
		embed.addProperty("color", color(a));

		JsonArray fields = new JsonArray();
		fields.add(field("ผู้ขาย", safe(a.sellerName)));
		if (a.isCellAuction()) {
			fields.add(field("ที่ดิน", safe(a.label) + " §7(" + safe(a.cellId) + ")"));
		} else {
			fields.add(field("ไอเท็ม", safe(a.label) + " x" + a.count));
		}
		fields.add(field("ราคาเริ่ม", Money.format(Math.max(0L, a.startPrice))));
		fields.add(field("ราคาสูงสุด", a.highBid > 0
				? Money.format(a.highBid) + (a.highBidderName == null ? "" : " • " + a.highBidderName)
				: "ยังไม่มีผู้บิด"));
		boolean closed = AuctionManager.SOLD.equals(a.status) || AuctionManager.CANCELLED.equals(a.status)
				|| AuctionManager.EXPIRED.equals(a.status);
		long shownAt = closed && a.closedAt != null ? a.closedAt : a.endsAt;
		fields.add(field(closed ? "ปิดเมื่อ" : "หมดเวลา", TIME.format(Instant.ofEpochMilli(shownAt))));
		fields.add(field("รหัส", a.id));
		embed.add("fields", fields);

		JsonObject footer = new JsonObject();
		footer.addProperty("text", FOOTER);
		embed.add("footer", footer);
		return embed;
	}

	private static String title(AuctionManager.Auction a) {
		String suffix = " • " + a.id;
		if (AuctionManager.SOLD.equals(a.status)) {
			return "🏆 ประมูลปิด (ขายแล้ว)" + suffix;
		}
		if (AuctionManager.CANCELLED.equals(a.status)) return "❌ ยกเลิกการประมูล" + suffix;
		if (AuctionManager.EXPIRED.equals(a.status)) return "⌛ ประมูลจบ (ไม่มีผู้บิด)" + suffix;
		return "🔨 ประมูลใหม่" + suffix;
	}

	private static int color(AuctionManager.Auction a) {
		if (AuctionManager.SOLD.equals(a.status)) return COLOR_SOLD;
		if (AuctionManager.CANCELLED.equals(a.status)) return COLOR_CANCELLED;
		if (AuctionManager.EXPIRED.equals(a.status)) return COLOR_EXPIRED;
		return COLOR_NEW;
	}

	private static JsonObject field(String name, String value) {
		JsonObject f = new JsonObject();
		f.addProperty("name", name);
		f.addProperty("value", value == null || value.isBlank() ? "-" : value);
		f.addProperty("inline", true);
		return f;
	}

	private static String safe(String s) {
		return s == null || s.isBlank() ? "ผู้เล่น" : s;
	}
}
