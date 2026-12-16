package studio.timeandtime.claimmap;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * File based configuration stored in {@code config/timesmp/timesmp.properties}.
 */
public final class ClaimMapConfig {
	public static final String FILE_NAME = "config/timesmp/timesmp.properties";

	private final Path file;
	private final Properties props = new Properties();

	public int cellSize = 500;
	public int freeCellsPerPlayer = 4;
	public int maxCellsPerPlayer = 0; // 0 = unlimited
	/** Validity of the 6 digit /link code. */
	public int linkCodeMinutes = 5;
	/** Validity of a session token. */
	public int sessionHours = 24;
	/** Display name of the currency. */
	public String currencyName = "เหรียญ";
	/** Money granted to a brand new player account, in whole eria (multiplied by 100 internally). */
	public long startingBalance = 0L;
	/** PBKDF2 work factor for in-game / web passwords. */
	public int pbkdf2Iterations = 210_000;
	/** Remote price API endpoint + access key (optional; empty by default to use local prices.json). */
	public String pricesUrl = "";
	public String pricesAccessKey = "";
	public int priceRefreshSeconds = 60;
	/** Shop percentages of the base price (integers, PHASES.md 4.2). */
	public int sellPercent = 70;
	public int buyPercent = 130;
	/** Enchantment bonus on sell / warehouse prices (rarity-weighted, style B). */
	public boolean enchantSellBonusEnabled = true;
	public int enchantSellBonusPercentPerLevel = 10;
	public int enchantSellBonusMaxPercent = 200;
	/** Items that can never be bought, sold or auctioned. */
	public String blockedItems = "bedrock,command_block,barrier,player_head";
	/** Maximum items per shop transaction (36 stacks x 64). */
	public int shopMaxQtyPerTx = 2304;
	/** Per-player, per-item daily buy quota. 0 = unlimited. */
	public int shopDailyBuyQty = 0;
	/** Warehouse shop price as a multiple of the server buy price (5 = 500%). */
	public int warehouseShopMultiplier = 5;
	/** Extra percent added to the warehouse price per unit bought (surge). */
	public int warehouseShopSurgePerUnitPercent = 2;
	/** Cap of the warehouse surge, in percent over the base price. */
	public int warehouseShopSurgeMaxPercent = 300;
	/** How often automatic price recovery/surge decay runs (minutes). */
	public int priceAdjustIntervalMinutes = 120;
	/** Maximum entries in one player's mailbox. */
	public int mailboxMaxEntries = 500;
	/** Auction house (PHASES.md 6.2). */
	public int auctionMaxActivePerPlayer = 5;
	public int auctionDefaultHours = 24;
	public int auctionMaxHours = 72;
	public int auctionFeePercent = 5;
	public int auctionMinIncrementPercent = 5;
	public int auctionAntiSnipeSeconds = 60;
	/** Days closed auction listings are kept as history before being pruned. */
	public int auctionHistoryDays = 30;
	/** Maximum simultaneous fixed-price listings per player in the player market. */
	public int marketMaxActivePerPlayer = 10;
	/** Commission taken from the seller when a player-market listing is bought (0 = no fee). */
	public int marketFeePercent = 5;
	/** Days closed player-market listings are kept as history before being pruned. */
	public int marketHistoryDays = 30;
	/** Folder (relative to the server root) containing independent world saves. */
	public String worldDirectory = "worlds";
	/**
	 * Let the server pick view/simulation distance from MSPT. When on, players
	 * get {@link #dynamicDistanceMaxView} chunks as soon as they join and the
	 * distance is stepped down only when the tick cannot keep up.
	 */
	public boolean dynamicDistanceEnabled = true;
	/** How often the distance is re-checked (seconds). */
	public int dynamicDistanceCheckSeconds = 10;
	/**
	 * View distance to open at and climb back to. It is a target, not a cap on
	 * {@code server.properties}: 12 by default, 4..32.
	 */
	public int dynamicDistanceMaxView = 12;
	/** How often the worlds folder is rescanned while the server runs. */
	public int worldScanSeconds = 30;
	/** Idle time before an empty loaded world is unloaded; 0 keeps it loaded. */
	public int worldIdleUnloadSeconds = 300;
	/** Expose one short command per discovered world, e.g. /adventure. */
	public boolean worldPlayerCommands = true;
	/** Drive the lobby clock from an external web time source instead of the host clock. */
	public boolean lobbyRealTime = true;
	/** Time zone used to map the lobby clock to real-world time. */
	public String lobbyTimeZone = "UTC+7";
	/** Primary JSON time API returning {@code unixtime} (seconds since the epoch). */
	public String lobbyTimeUrl = "https://timeapi.io/api/Time/current/zone?timeZone=Asia/Bangkok";
	/** Fallback URL read through its HTTP {@code Date} header when the time API fails. */
	public String lobbyTimeFallbackUrl = "https://www.google.com";
	/** How often the external time is re-read (seconds). */
	public int lobbyTimeSyncSeconds = 60;
	/** Make the lobby weather follow the real weather at the coordinates below. */
	public boolean lobbyWeather = true;
	public double lobbyWeatherLatitude = 15.656812;
	public double lobbyWeatherLongitude = 103.588737;
	/** Weather API base URL (Open-Meteo by default; no API key needed). */
	public String lobbyWeatherUrl = "https://api.open-meteo.com/v1/forecast";
	/** How often the real weather is polled (seconds). */
	public int lobbyWeatherSyncSeconds = 600;
	/**
	 * Block the player looks at when they enter the lobby. Default is the
	 * carpet/in-item-frame house east of the spawn. The player's yaw is derived
	 * from this point and the fixed lobby spawn (0,-62,0).
	 */
	public int lobbyFacingTargetX = 18;
	public int lobbyFacingTargetY = 66;
	public int lobbyFacingTargetZ = -30;
	/** Optional explicit facing override in degrees. Empty = derive from the target above. */
	public String lobbyFacingYaw = "";
	public String lobbyFacingPitch = "";
	/**
	 * {@code /sethome} pricing. The first {@link #homeFreeCount} homes are free;
	 * each home after that costs {@code min((owned-free+1)*step, max)}.
	 */
	public int homeFreeCount = 5;
	public long homePriceStep = 1000L;
	public long homePriceMax = 10000L;
	/** Announce zone (claim cell) enter/exit on the player's action bar. */
	public boolean zoneAnnouncements = true;
	/** Bounce boats/minecarts/ridden mounts back out of claims the rider cannot use. */
	public boolean claimRideGuard = true;
	/** Seconds between sweeps that rescue stranded vehicles/mounts from foreign claims. */
	public int claimRideSweepSeconds = 5;
	/** Warning shown (with the claim owner) when a mount is bounced back out. */
	public String claimRideGuardMessage = "§c[เขต] §f%s§c ห้ามนำเรือ/สัตว์ขี่เข้าเขต — วาปออกให้แล้ว";
	/** Periodically remove dropped items from every loaded world. */
	public boolean itemClearEnabled = true;
	public int itemClearSeconds = 600;
	public String itemClearWarnings = "60,30,10,5";
	public String itemClearMessage = "§e[ล้างไอเท็ม] อีก %s วินาที...";
	/**
	 * Play short vanilla note-block sounds for countdowns and notifications
	 * (teleport warmup, item clear, auto-restart, protection). Vanilla sounds
	 * only — no resource-pack edits required.
	 */
	public boolean notifySoundsEnabled = true;
	/** Play a rising note-block pling on each teleport-warmup second. */
	public boolean teleportCountdownSound = true;
	/** Play a ticking note-block sound on each combat-tag countdown second. */
	public boolean combatCountdownSound = true;
	/** Show the sell / warehouse price of the held item on the action bar. */
	public boolean handPriceActionbarEnabled = true;
	/** How often (seconds) the held-item price is refreshed on the action bar. */
	public int handPriceActionbarSeconds = 1;
	/** How long (seconds) the held-item price stays visible before it hides. */
	public int handPriceActionbarShowSeconds = 3;
	/** Server-side Anti-Xray (0 = off, 1 = hide buried ores and containers). */
	public boolean antiXrayEnabled = true;
	public int antiXrayMode = 1;
	public int antiXrayMaxY = 256;
	/**
	 * Kept for old configs. Breaks only reveal the block that was broken plus
	 * its six faces; a wider radius sent the ore around a mined block to the
	 * client before the player reached it, which is what made "mine one block,
	 * see everything" work.
	 */
	public int antiXrayUpdateRadius = 2;
	public boolean antiXrayHideChests = true;
	/**
	 * Count a neighbour chunk that the server has not generated yet as solid, so
	 * ores near the edge of the loaded area are hidden on the first chunk send
	 * instead of becoming visible until the player walks close enough to load the
	 * neighbour. Turning this off restores the old "walk closer" behaviour.
	 */
	public boolean antiXrayEdgeOpaque = true;
	/**
	 * Hide every ore and container, whether or not it is sealed on six sides.
	 * This is the mode a server wants when it cannot trust what the camera is
	 * doing: an ore shows only once the player has actually broken up to it
	 * ({@code AntiXrayUpdater} then re-sends it), so a freecam flying through
	 * rock, a spectator camera or a see-through client finds nothing. The cost
	 * is that ore sitting in a cave wall is invisible until it is mined.
	 */
	public boolean antiXrayStrict = true;
	/**
	 * Send enclosed air pockets under the surface as stone, so a camera flying
	 * through rock (freecam / wall-hack) sees solid ground instead of a map of
	 * every crack and gap.
	 *
	 * <p>Enclosure is decided by a flood fill from the section border, the same
	 * rule Orebfuscator uses: air that cannot be reached from outside the
	 * section cannot be walked into either, so drawing stone there costs nothing
	 * and no cave, corridor or player tunnel is ever closed.
	 */
	public boolean antiXrayFillTunnels = true;
	/**
	 * Flood-fill work budget per 16x16x16 section (256-16384 cells). A section
	 * that needs more visits is mostly open air and is skipped: it can only be a
	 * large cave or a dug-out room, where there is nothing worth masking. The
	 * budget is what keeps packet serialization cheap on a busy chunk.
	 */
	public int antiXrayFillTunnelsBudget = 4096;
	/**
	 * Put a logging-in player back in the dimension they logged out in (the
	 * Nether, the End or a managed world) at their last position, instead of
	 * always landing in the lobby. A dimension that no longer exists falls back
	 * to the lobby.
	 */
	public boolean returnToLastDimension = true;
	/** Server-side Anti-Cheat (monitor | enforce | off). */
	public boolean antiCheatEnabled = true;
	public String antiCheatMode = "enforce";
	public int antiCheatKickVl = 20;
	/**
	 * Freecam detection (server-side behaviour checks): a body hovering
	 * unsupported and motionless flags VL, and a long rotation-only session is
	 * logged. Detection is evidence-based, so a plain look-around never kicks.
	 */
	public boolean antiCheatFreecamEnabled = true;
	/** Seconds a body may hover unsupported & motionless before it flags. */
	public int antiCheatFreecamHoverSeconds = 6;
	/** Seconds of rotation-without-motion before an idle log (0 = off). */
	public int antiCheatFreecamIdleLogSeconds = 60;
	/**
	 * Seconds a body may stay pinned in one spot while its client keeps sending
	 * packets before the low-weight "FrozenLook" signal fires (0 = off).
	 *
	 * <p>This is the state a freecam that suppresses movement packets leaves
	 * behind: the camera flies, the body does not move at all. It is weighted
	 * lightly because an AFK player next to a farm looks similar, so it needs
	 * several minutes to add up.
	 */
	public int antiCheatFreecamFrozenLookSeconds = 120;
	/** Weight of the FrozenLook signal. */
	public int antiCheatFreecamFrozenLookVl = 3;
	/**
	 * The weight of the "body inside a collision block" check: a state vanilla
	 * physics pushes a player out of within a few ticks. Four, not eight, because
	 * this check ran against every player on the server: scaffolding, fences,
	 * stairs and trapdoors all produced "inside for 4 ticks" on honest clients.
	 */
	public int antiCheatFreecamInsideVl = 4;
	/** The weight of the "claims the ground with nothing under it" check. */
	public int antiCheatFreecamFalseGroundVl = 4;
	/**
	 * The weight of the "body parked in a chunk the server never sent" check:
	 * the case a freecam flying past the load distance produces.
	 */
	public int antiCheatFreecamUnloadedVl = 8;
	/**
	 * Camera-distance rule: an interaction (break, place/use, attack) made from
	 * further than the reach limit plus a full block. The body is what the
	 * server measures from, so this distance only appears when the camera was
	 * flown away from it — the freecam case no other check can see, because the
	 * body itself stays in a perfectly legal state.
	 */
	public boolean antiCheatFreecamReachEnabled = true;
	/** The weight of one FreecamReach flag. */
	public int antiCheatFreecamReachVl = 6;
	/**
	 * Ticks a crouching body must sit inside a collision box before it counts.
	 * Sneaking no longer exempts the check (that made it free to bypass); it
	 * only raises the bar, because a short box legitimately hugs ledges.
	 */
	public int antiCheatFreecamCrouchInsideTicks = 16;
	/**
	 * Tolerance for the fast-break check while airborne. Mining in the air is
	 * legal and its start/stop timestamps straddle a fall, so it is measured
	 * with a wider margin than a grounded swing.
	 */
	public double antiCheatFastBreakAirborneTolerance = 0.65;
	/**
	 * Vehicle movement: while riding, the client owns the mount's position and
	 * no other check sees it. Enforce off by default — the first release only
	 * records alerts so a river's current can be told apart from a speed hack.
	 */
	public boolean antiCheatVehicleEnabled = true;
	public boolean antiCheatVehicleEnforce = false;
	public double antiCheatVehicleMaxStep = 4.0;
	/** Placement rate / scaffold / tower (see PlacementPolicy). */
	public boolean antiCheatFastPlaceEnabled = true;
	/** Aim analysis: GCD and tracking on, snap off (touch controls turn fast). */
	public boolean antiCheatAimEnabled = true;
	public boolean antiCheatAimGcdEnabled = true;
	public boolean antiCheatAimSnapEnabled = false;
	/** Auto-totem / auto-armor: monitor only, never cancels a swap. */
	public boolean antiCheatSwapEnabled = true;
	/** Connection-level packet ceiling: a flood is kicked, never given VL. */
	public boolean antiCheatFloodEnabled = true;
	/** Restore VL across a reconnect from the violation log. */
	public boolean antiCheatVlPersistEnabled = true;
	/**
	 * Sign translation probe: after join the server offers a sign whose text is
	 * a translation key; a client running a freecam/ESP mod answers with the
	 * resolved text, which vanilla clients never do.
	 */
	public boolean antiCheatSignProbeEnabled = true;
	/** Seconds between probes of an online player (0 = join only). */
	public int antiCheatSignProbeSeconds = 300;
	/**
	 * Comma-separated keybind ids probed on the sign (keybind mode). Each id
	 * only ever matches clients that registered it, so a wrong key is simply
	 * never a hit.
	 */
	public String antiCheatSignProbeKeys = "key.gammautils.gammaToggle,key.gammautils.increaseGamma,"
			+ "key.gammautils.maxGamma,key.gammautils.nightVisionToggle,"
			+ "key.category.gammautils.gamma,key.category.gammautils.nightvision,"
			+ "key.fullbright.toggle,key.category.fullbright.general,"
			+ "key.nightvision.toggle,key.night-vision.toggle,key.biggs-nightvision.toggle,"
			+ "key.easy-freecam.toggle_freecam,"
			+ "key.category.easy-freecam.controls,key.categories.easy-freecam.controls,"
			+ "key.freecam.toggle,key.freecam.config.open,"
			+ "key.freecam.controlPlayer.toggle,key.freecam.tripodReset,"
			+ "key.zergatul.freecam.toggle,key.category.fcam.freecam,"
			+ "key.meteor-client.open-gui,key.meteor-client.open-commands,"
			+ "key.freecam.activate,key.freecam.disable,key.freecam.switch,"
			+ "key.freecam.reset,key.freecam.zoom,key.freecam.speed,"
			+ "key.freecam.noclip,key.freecam.perspective,key.freecam.freeze,"
			+ "key.esp.toggle,key.esp.players,key.esp.chests,"
			+ "key.wurst.freecam,key.wurst.noclip,key.wurst.xray,"
			+ "key.impact.freecam,key.bleachhack.freecam,key.freecamd";
	/** Combat tagging: leaving a fight (disconnect or any dimension change) kills the player. */
	public boolean combatTagEnabled = true;
	public int combatTagSeconds = 30;
	/** Duel arena ({@code /duel}): challenge, random find arena, 60s winner loot window. */
	public boolean duelEnabled = true;
	public int duelReturnCountdownSeconds = 60;
	public int duelChallengeTimeoutSeconds = 120;
	/** A creeper targeting a claim owner may break blocks inside that owner's claim. */
	public boolean creeperBreaksOwnClaim = true;
	/** Send resource pack push packet to connecting players automatically. */
	public boolean resourcePackAutoPush = true;
	public String resourcePackUrl = "https://github.com/TimeAndTimeStudio/Mod/releases/download/latest/resourcepack.zip";
	public String resourcePackHash = "";
	public String resourcePackPrompt = "Time SMP Resource Pack";

	/** Read-only status dashboard served by the mod's own Java HttpServer. */
	public boolean statusWebEnabled = true;
	public String statusWebBind = "0.0.0.0";
	public int statusWebPort = 8010;
	public String statusWebToken = "";
	/**
	 * Comma-separated CIDRs allowed to reach the dashboard (empty = any). Lets the
	 * web UI stay LAN-only even when a router forwards the port from the internet.
	 */
	public String statusWebAllowCidrs = "";
	/** Max write requests per second per IP (reads keep the separate 20/s cap). */
	public int statusWebWriteRatePerSec = 3;
	public int statusRefreshMs = 2000;
	public int statusSnapshotMs = 1000;
	public int statusActivityAfkSeconds = 120;
	public int statusEntitySampleSeconds = 5;
	public boolean statusHostProcesses = true;
	public boolean statusHistoryEnabled = true;
	public int statusHistorySeconds = 60;
	public int statusHistoryDays = 30;
	/** Maximum sales.jsonl lines scanned per read-only sales API request. */
	public int statusSalesMaxScan = 200_000;
	/** Maximum purchases.jsonl lines scanned per read-only purchases API request. */
	public int statusPurchasesMaxScan = 200_000;
	/** Days of daily price-history files kept for the price/volume charts. */
	public int statusMarketHistoryDays = 30;
	/** Check installed mods against Modrinth from the server (the browser never calls out). */
	public boolean statusModrinthEnabled = true;
	/** Auto-refresh the Modrinth check after this many hours (the manual button always works). */
	public int statusModrinthCheckHours = 6;
	/** Also refresh lazily when the page asks after the interval has passed. */
	public boolean statusModrinthAutoCheck = true;
	/** Minecraft version filter used when asking Modrinth for the latest build. */
	public String statusModrinthGameVersion = "26.3";
	/** Mod loader filter (fabric/forge/quilt/neoforge). */
	public String statusModrinthLoader = "fabric";
	/** Per-request timeout for Modrinth calls. */
	public int statusModrinthTimeoutSeconds = 20;

	/**
	 * Dashboard "update mod" button. The server downloads
	 * {@link #statusModUpdateUrl} (an {@code https://} URL or a
	 * {@code file:/absolute/path}), verifies that it is a Time SMP Fabric jar,
	 * backs up the old jar and replaces {@code mods/timesmp.jar}. The server is
	 * not stopped; the owner restarts it when convenient to load the new build.
	 */
	public boolean statusModUpdateEnabled = true;
	public String statusModUpdateUrl = "https://github.com/TimeAndTimeStudio/Mod/releases/download/latest/timesmp.jar";
	/** Download timeout for the update source. */
	public int statusModUpdateTimeoutSeconds = 60;

	/**
	 * Periodic automatic restart. The server broadcasts a countdown and then runs
	 * {@code stop}; the generated {@code run.sh} supervisor loop starts it again,
	 * so this becomes a restart. Set {@link #autoRestartHours} to 0 to disable.
	 */
	public boolean autoRestartEnabled = true;
	public int autoRestartHours = 6;
	/** Start the chat countdown this many seconds before restart; 0 = silent. */
	public int autoRestartWarnSeconds = 60;

	/** Discord bridge (off by default: token + guild + channel must be set). */
	public boolean discordEnabled = false;
	public String discordBotToken = "";
	public String discordGuildId = "";
	public String discordChatChannelId = "";
	public String discordImageChannelId = "";
	/** Dedicated channel for the order-board embed cards; empty disables the board posts. */
	public String discordOrderChannelId = "";
	/** Dedicated channel for auction embed cards (the auction board); empty disables the posts. */
	public String discordAuctionChannelId = "1581310784162496564";
	/** Dedicated channel for anti-cheat alerts; empty = fall back to {@link #discordChatChannelId}. */
	public String discordAnticheatChannelId = "";
	/** Comma separated channel ids allowed to run slash commands (empty = every channel in the guild). */
	public String discordCommandChannelIds = "";
	public boolean discordBridgeGameToDiscord = true;
	public boolean discordBridgeDiscordToGame = true;
	public int discordMessageMaxLength = 256;
	public int discordQueueCapacity = 200;
	public boolean discordStatusOnWeb = true;
	public boolean discordSkinEnabled = true;
	/** {@code discordId=playerName, discordId=playerName} — the only source of skin permissions. */
	public String discordPlayerLinks = "";
	public String discordSkinRoleIds = "";
	public int discordSkinCooldownSeconds = 30;
	public int discordSkinMaxBytes = 23_552;
	public String discordSkinAllowedHosts = "";
	/** When true, game chat is mirrored through per-player webhooks so each
	 * message shows the player's name and skin instead of the bot. */
	public boolean discordWebhookChat = true;
	/** Prefix used to name the per-player webhooks in the channel. */
	public String discordWebhookNamePrefix = "TimeSMP";
	/** When true, a linked player's Discord message is deleted and reposted
	 * through their per-player webhook so it appears under their MC name and
	 * skin. Needs the bot's Manage Messages permission; unlinked users and
	 * channels without the permission are left untouched. */
	public boolean discordRepostAsPlayer = true;
	/** When true, the chat channel is emptied and the chat/order/auction channels
	 * are hidden from {@link #discordOfflineHideRole} while the server is offline,
	 * then restored on the next start. Needs the bot's Manage Messages + Manage
	 * Channels permissions. */
	public boolean discordChatPrivateWhenOffline = true;
	/** Time budget (seconds) for the offline chat wipe. The wipe empties the
	 * channel regardless of message age and stops as soon as it is empty, so
	 * this is only an upper bound; the JVM waits up to this long at shutdown.
	 * Raise it if a very busy channel still has leftovers in the log. */
	public int discordChatCleanupSeconds = 300;
	/** Role (name or id) whose view is revoked while the server is offline.
	 * The channel's {@code @everyone} overwrite is left untouched; empty targets
	 * {@code @everyone} itself. */
	public String discordOfflineHideRole = "Time SMP";

	/** Aggregate plain (no-NBT) warehouse items per itemId (option A). */
	public boolean warehouseAggregatePlain = true;
	/** Events per warehouse shard before opening the next file (no total cap). */
	public int warehouseShardMaxEntries = 100_000;
	/** Chat alerts when someone buys your listing or bids on your auction. */
	public boolean chatNotifyMarket = true;
	/** Chat alert when you are outbid on an auction. */
	public boolean chatNotifyOutbid = true;
	/** Show server-owned listing sales in the web activity feed. */
	public boolean webNotifyServerSales = true;
	/** Minimum seconds between two chat alerts for the same listing. */
	public int chatNotifyThrottleSeconds = 5;
	/** Days delivered market notices are kept (undelivered are never dropped). */
	public int marketNoticeKeepDays = 30;
	/** Estimated power draw model (there is no readable wall meter on this host). */
	public boolean statusPowerEnabled = true;
	public double statusPowerCpuTdpW = 77.0;
	public double statusPowerCpuIdleW = 12.0;
	public double statusPowerPlatformW = 22.0;
	public double statusPowerPsuEfficiency = 0.85;
	public double statusPowerPricePerKwh = 4.0;
	public String statusPowerCurrency = "THB";

	/**
	 * Parses {@code discordPlayerLinks} into {@code discordId -> playerName}.
	 * Duplicate ids or names are skipped with a warning (one id per player).
	 */
	public Map<String, String> discordLinksById() {
		Map<String, String> byId = new LinkedHashMap<>();
		Map<String, String> byName = new HashMap<>();
		if (discordPlayerLinks == null || discordPlayerLinks.isBlank()) return byId;
		for (String part : discordPlayerLinks.split(",")) {
			String entry = part.trim();
			if (entry.isEmpty()) continue;
			int eq = entry.indexOf('=');
			if (eq <= 0 || eq >= entry.length() - 1) {
				ClaimMap.LOGGER.warn("[timesmp] discordPlayerLinks: ignoring '{}' (expected discordId=playerName)", entry);
				continue;
			}
			String id = entry.substring(0, eq).trim();
			String name = entry.substring(eq + 1).trim();
			if (!id.matches("\\d{5,25}")) {
				ClaimMap.LOGGER.warn("[timesmp] discordPlayerLinks: ignoring '{}' (invalid Discord id)", entry);
				continue;
			}
			if (byId.containsKey(id)) {
				ClaimMap.LOGGER.warn("[timesmp] discordPlayerLinks: duplicate Discord id {} ignored", id);
				continue;
			}
			if (byName.containsKey(name.toLowerCase(Locale.ROOT))) {
				ClaimMap.LOGGER.warn("[timesmp] discordPlayerLinks: player {} is linked twice; keeping the first", name);
				continue;
			}
			byId.put(id, name);
			byName.put(name.toLowerCase(Locale.ROOT), id);
		}
		return byId;
	}

	/**
	 * Adds or replaces a single {@code discordId -> playerName} link and persists
	 * the config. An admin links players by hand from the web dashboard — there is
	 * no 6-digit code and no in-game UI. The same player name is never linked to
	 * two ids: an existing other-id link for this name is dropped. Synchronized on
	 * the config monitor, the same one {@link #save()} uses, so a concurrent save
	 * cannot clobber the change.
	 */
	public synchronized void addDiscordLink(String discordId, String playerName) {
		Map<String, String> byId = new LinkedHashMap<>(discordLinksById());
		byId.entrySet().removeIf(e -> !e.getKey().equals(discordId)
				&& e.getValue().equalsIgnoreCase(playerName));
		byId.put(discordId, playerName);
		discordPlayerLinks = joinLinks(byId);
		save();
	}

	/** Removes one {@code discordId -> playerName} link and persists the config. */
	public synchronized boolean removeDiscordLink(String discordId) {
		Map<String, String> byId = new LinkedHashMap<>(discordLinksById());
		if (byId.remove(discordId) == null) return false;
		discordPlayerLinks = joinLinks(byId);
		save();
		return true;
	}

	private static String joinLinks(Map<String, String> byId) {
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, String> e : byId.entrySet()) {
			if (sb.length() > 0) sb.append(',');
			sb.append(e.getKey()).append('=').append(e.getValue());
		}
		return sb.toString();
	}

	public ClaimMapConfig() {
		this(resolveConfigPath());
	}

	private static Path resolveConfigPath() {
		Path configDir = FabricLoader.getInstance().getConfigDir();
		Path newPath = configDir.resolve("timesmp/timesmp.properties");
		Path legacyPath = configDir.resolve("claimmap/claimmap.properties");
		if (!Files.exists(newPath) && Files.exists(legacyPath)) {
			try {
				Path legacyDir = configDir.resolve("claimmap");
				Path newDir = configDir.resolve("timesmp");
				if (!Files.exists(newDir)) {
					Files.createDirectories(newDir);
					try (var stream = Files.list(legacyDir)) {
						for (Path f : stream.toList()) {
							if (Files.isRegularFile(f)) {
								Path dest = f.getFileName().toString().equals("claimmap.properties")
										? newDir.resolve("timesmp.properties")
										: newDir.resolve(f.getFileName());
								Files.copy(f, dest, StandardCopyOption.REPLACE_EXISTING);
							}
						}
					}
				}
				return newPath;
			} catch (Exception ignored) {
				return legacyPath;
			}
		}
		return newPath;
	}

	/** Test/seeded constructor: does not touch FabricLoader. */
	ClaimMapConfig(Path file) {
		this.file = file;
	}

	public void load() {
		// Back up existing data before the first write of an upgraded install.
		DataMigration.backupBeforeUpgrade(file.getParent());
		if (Files.exists(file)) {
			try (InputStream in = Files.newInputStream(file)) {
				props.load(in);
			} catch (IOException e) {
				ClaimMap.LOGGER.error("[timesmp] Could not read config", e);
			}
		}
		// Drop the deprecated common-area key (the feature was removed).
		props.remove("spawnProtectedCells");
		// Drop the removed auction listing-fee key (the feature was removed).
		props.remove("auctionListFeePercent");
		// Drop the removed player allowlist key; server access is gated by the
		// vanilla whitelist (white-list + enforce-whitelist + twhite.txt) only.
		props.remove("players");
		// Drop the admin allowlist key too; admin rights come from OP only.
		props.remove("admins");
		// Drop the fake-ore density key (Mode 2 was removed; the engine only hides ores).
		props.remove("antiXrayFakeDensity");
		cellSize = getInt("cellSize", cellSize, 16, 10000);
		freeCellsPerPlayer = getInt("freeCellsPerPlayer", freeCellsPerPlayer, 0, 100000);
		maxCellsPerPlayer = getInt("maxCellsPerPlayer", maxCellsPerPlayer, 0, 100000);
		linkCodeMinutes = getInt("linkCodeMinutes", linkCodeMinutes, 1, 1440);
		sessionHours = getInt("sessionHours", sessionHours, 1, 8760);
		currencyName = props.getProperty("currencyName", currencyName).trim();
		if (currencyName.isEmpty()) currencyName = "เหรียญ";
		startingBalance = getLong("startingBalance", startingBalance, 0L, 1_000_000_000_000_000L);
		pbkdf2Iterations = getInt("pbkdf2Iterations", pbkdf2Iterations, 10_000, 2_000_000);
		pricesUrl = props.getProperty("pricesUrl", pricesUrl).trim();
		pricesAccessKey = props.getProperty("pricesAccessKey", pricesAccessKey).trim();
		priceRefreshSeconds = getInt("priceRefreshSeconds", priceRefreshSeconds, 5, 86_400);
		blockedItems = props.getProperty("blockedItems", blockedItems).trim();
		shopMaxQtyPerTx = getInt("shopMaxQtyPerTx", shopMaxQtyPerTx, 1, 1_000_000);
		shopDailyBuyQty = getInt("shopDailyBuyQty", shopDailyBuyQty, 0, 1_000_000);
		warehouseShopMultiplier = getInt("warehouseShopMultiplier", warehouseShopMultiplier, 2, 20);
		warehouseShopSurgePerUnitPercent = getInt("warehouseShopSurgePerUnitPercent",
				warehouseShopSurgePerUnitPercent, 0, 50);
		warehouseShopSurgeMaxPercent = getInt("warehouseShopSurgeMaxPercent", warehouseShopSurgeMaxPercent, 0, 2_000);
		priceAdjustIntervalMinutes = getInt("priceAdjustIntervalMinutes", priceAdjustIntervalMinutes, 1, 10_080);
		mailboxMaxEntries = getInt("mailboxMaxEntries", mailboxMaxEntries, 1, 100_000);
		auctionMaxActivePerPlayer = getInt("auctionMaxActivePerPlayer", auctionMaxActivePerPlayer, 1, 1000);
		auctionDefaultHours = getInt("auctionDefaultHours", auctionDefaultHours, 1, 720);
		auctionMaxHours = getInt("auctionMaxHours", auctionMaxHours, 1, 720);
		if (auctionDefaultHours > auctionMaxHours) auctionDefaultHours = auctionMaxHours;
		auctionFeePercent = getInt("auctionFeePercent", auctionFeePercent, 0, 100);
		auctionMinIncrementPercent = getInt("auctionMinIncrementPercent", auctionMinIncrementPercent, 1, 1000);
		auctionAntiSnipeSeconds = getInt("auctionAntiSnipeSeconds", auctionAntiSnipeSeconds, 0, 3600);
		auctionHistoryDays = getInt("auctionHistoryDays", auctionHistoryDays, 1, 365);
		marketMaxActivePerPlayer = getInt("marketMaxActivePerPlayer", marketMaxActivePerPlayer, 1, 1000);
		marketFeePercent = getInt("marketFeePercent", marketFeePercent, 0, 100);
		marketHistoryDays = getInt("marketHistoryDays", marketHistoryDays, 1, 365);
		worldDirectory = props.getProperty("worldDirectory", worldDirectory).trim();
		if (worldDirectory.isEmpty()) worldDirectory = "worlds";
		dynamicDistanceEnabled = getBool("dynamicDistanceEnabled", dynamicDistanceEnabled);
		dynamicDistanceCheckSeconds = getInt("dynamicDistanceCheckSeconds", dynamicDistanceCheckSeconds, 5, 600);
		dynamicDistanceMaxView = getInt("dynamicDistanceMaxView", dynamicDistanceMaxView, 4, 32);
		worldScanSeconds = getInt("worldScanSeconds", worldScanSeconds, 5, 86_400);
		worldIdleUnloadSeconds = getInt("worldIdleUnloadSeconds", worldIdleUnloadSeconds, 0, 86_400);
		worldPlayerCommands = getBool("worldPlayerCommands", worldPlayerCommands);
		lobbyRealTime = getBool("lobbyRealTime", lobbyRealTime);
		lobbyTimeZone = props.getProperty("lobbyTimeZone", lobbyTimeZone).trim();
		if (lobbyTimeZone.isEmpty()) lobbyTimeZone = "UTC+7";
		lobbyTimeUrl = props.getProperty("lobbyTimeUrl", lobbyTimeUrl).trim();
		lobbyTimeFallbackUrl = props.getProperty("lobbyTimeFallbackUrl", lobbyTimeFallbackUrl).trim();
		lobbyTimeSyncSeconds = getInt("lobbyTimeSyncSeconds", lobbyTimeSyncSeconds, 30, 86_400);
		lobbyWeather = getBool("lobbyWeather", lobbyWeather);
		lobbyWeatherLatitude = getDouble("lobbyWeatherLatitude", lobbyWeatherLatitude, -90.0, 90.0);
		lobbyWeatherLongitude = getDouble("lobbyWeatherLongitude", lobbyWeatherLongitude, -180.0, 180.0);
		lobbyWeatherUrl = props.getProperty("lobbyWeatherUrl", lobbyWeatherUrl).trim();
		if (lobbyWeatherUrl.isEmpty()) lobbyWeatherUrl = "https://api.open-meteo.com/v1/forecast";
		lobbyWeatherSyncSeconds = getInt("lobbyWeatherSyncSeconds", lobbyWeatherSyncSeconds, 60, 86_400);
		lobbyFacingTargetX = getInt("lobbyFacingTargetX", lobbyFacingTargetX, -30_000_000, 30_000_000);
		lobbyFacingTargetY = getInt("lobbyFacingTargetY", lobbyFacingTargetY, -2048, 2048);
		lobbyFacingTargetZ = getInt("lobbyFacingTargetZ", lobbyFacingTargetZ, -30_000_000, 30_000_000);
		lobbyFacingYaw = props.getProperty("lobbyFacingYaw", lobbyFacingYaw).trim();
		lobbyFacingPitch = props.getProperty("lobbyFacingPitch", lobbyFacingPitch).trim();
		homeFreeCount = getInt("homeFreeCount", homeFreeCount, 0, 1000);
		homePriceStep = getLong("homePriceStep", homePriceStep, 0L, 1_000_000_000_000L);
		homePriceMax = getLong("homePriceMax", homePriceMax, 0L, 1_000_000_000_000L);
		zoneAnnouncements = getBool("zoneAnnouncements", zoneAnnouncements);
		claimRideGuard = getBool("claimRideGuard", claimRideGuard);
		claimRideSweepSeconds = getInt("claimRideSweepSeconds", claimRideSweepSeconds, 1, 3600);
		claimRideGuardMessage = props.getProperty("claimRideGuardMessage", claimRideGuardMessage);
		itemClearEnabled = getBool("itemClearEnabled", itemClearEnabled);
		itemClearSeconds = getInt("itemClearSeconds", itemClearSeconds, 10, 86_400);
		handPriceActionbarEnabled = getBool("handPriceActionbarEnabled", handPriceActionbarEnabled);
		handPriceActionbarSeconds = getInt("handPriceActionbarSeconds", handPriceActionbarSeconds, 1, 60);
		handPriceActionbarShowSeconds = getInt("handPriceActionbarShowSeconds", handPriceActionbarShowSeconds, 1, 60);
		antiXrayEnabled = getBool("antiXrayEnabled", antiXrayEnabled);
		antiXrayMode = getInt("antiXrayMode", antiXrayMode, 0, 1);
		antiXrayMaxY = getInt("antiXrayMaxY", antiXrayMaxY, -64, 320);
		antiXrayUpdateRadius = getInt("antiXrayUpdateRadius", antiXrayUpdateRadius, 1, 3);
		antiXrayHideChests = getBool("antiXrayHideChests", antiXrayHideChests);
		antiXrayEdgeOpaque = getBool("antiXrayEdgeOpaque", antiXrayEdgeOpaque);
		antiXrayStrict = getBool("antiXrayStrict", antiXrayStrict);
		antiXrayFillTunnels = getBool("antiXrayFillTunnels", antiXrayFillTunnels);
		antiXrayFillTunnelsBudget = getInt("antiXrayFillTunnelsBudget", antiXrayFillTunnelsBudget, 256, 16384);
		returnToLastDimension = getBool("returnToLastDimension", returnToLastDimension);
		antiCheatEnabled = getBool("antiCheatEnabled", antiCheatEnabled);
		antiCheatMode = props.getProperty("antiCheatMode", antiCheatMode).trim();
		antiCheatKickVl = getInt("antiCheatKickVl", antiCheatKickVl, 5, 200);
		antiCheatFreecamEnabled = getBool("antiCheatFreecamEnabled", antiCheatFreecamEnabled);
		antiCheatFreecamHoverSeconds = getInt("antiCheatFreecamHoverSeconds", antiCheatFreecamHoverSeconds, 3, 300);
		antiCheatFreecamIdleLogSeconds = getInt("antiCheatFreecamIdleLogSeconds", antiCheatFreecamIdleLogSeconds, 0, 3600);
		antiCheatFreecamFrozenLookSeconds = getInt("antiCheatFreecamFrozenLookSeconds",
				antiCheatFreecamFrozenLookSeconds, 0, 3600);
		antiCheatFreecamFrozenLookVl = getInt("antiCheatFreecamFrozenLookVl",
				antiCheatFreecamFrozenLookVl, 1, 20);
		antiCheatFreecamInsideVl = getInt("antiCheatFreecamInsideVl", antiCheatFreecamInsideVl, 0, 20);
		antiCheatFreecamFalseGroundVl = getInt("antiCheatFreecamFalseGroundVl", antiCheatFreecamFalseGroundVl, 0, 20);
		antiCheatFreecamUnloadedVl = getInt("antiCheatFreecamUnloadedVl", antiCheatFreecamUnloadedVl, 0, 20);
		antiCheatFreecamReachEnabled = getBool("antiCheatFreecamReachEnabled", antiCheatFreecamReachEnabled);
		antiCheatFreecamReachVl = getInt("antiCheatFreecamReachVl", antiCheatFreecamReachVl, 0, 20);
		antiCheatFreecamCrouchInsideTicks = getInt("antiCheatFreecamCrouchInsideTicks",
				antiCheatFreecamCrouchInsideTicks, 12, 60);
		antiCheatFastBreakAirborneTolerance = getDouble("antiCheatFastBreakAirborneTolerance",
				antiCheatFastBreakAirborneTolerance, 0.30, 1.0);
		antiCheatVehicleEnabled = getBool("antiCheatVehicleEnabled", antiCheatVehicleEnabled);
		antiCheatVehicleEnforce = getBool("antiCheatVehicleEnforce", antiCheatVehicleEnforce);
		antiCheatVehicleMaxStep = getDouble("antiCheatVehicleMaxStep", antiCheatVehicleMaxStep, 2.0, 16.0);
		antiCheatFastPlaceEnabled = getBool("antiCheatFastPlaceEnabled", antiCheatFastPlaceEnabled);
		antiCheatAimEnabled = getBool("antiCheatAimEnabled", antiCheatAimEnabled);
		antiCheatAimGcdEnabled = getBool("antiCheatAimGcdEnabled", antiCheatAimGcdEnabled);
		antiCheatAimSnapEnabled = getBool("antiCheatAimSnapEnabled", antiCheatAimSnapEnabled);
		antiCheatSwapEnabled = getBool("antiCheatSwapEnabled", antiCheatSwapEnabled);
		antiCheatFloodEnabled = getBool("antiCheatFloodEnabled", antiCheatFloodEnabled);
		antiCheatVlPersistEnabled = getBool("antiCheatVlPersistEnabled", antiCheatVlPersistEnabled);
		antiCheatSignProbeEnabled = getBool("antiCheatSignProbeEnabled", antiCheatSignProbeEnabled);
		antiCheatSignProbeSeconds = getInt("antiCheatSignProbeSeconds", antiCheatSignProbeSeconds, 0, 3600);
		antiCheatSignProbeKeys = props.getProperty("antiCheatSignProbeKeys", antiCheatSignProbeKeys).trim();
		combatTagEnabled = getBool("combatTagEnabled", combatTagEnabled);
		combatTagSeconds = getInt("combatTagSeconds", combatTagSeconds, 1, 600);
		duelEnabled = getBool("duelEnabled", duelEnabled);
		duelReturnCountdownSeconds = getInt("duelReturnCountdownSeconds", duelReturnCountdownSeconds, 5, 600);
		duelChallengeTimeoutSeconds = getInt("duelChallengeTimeoutSeconds", duelChallengeTimeoutSeconds, 10, 3600);
		itemClearWarnings = props.getProperty("itemClearWarnings", itemClearWarnings).trim();
		itemClearMessage = props.getProperty("itemClearMessage", itemClearMessage);
		if (itemClearMessage == null || itemClearMessage.isBlank()) {
			itemClearMessage = "§e[ล้างไอเท็ม] อีก %s วินาที...";
		}
		notifySoundsEnabled = getBool("notifySoundsEnabled", notifySoundsEnabled);
		teleportCountdownSound = getBool("teleportCountdownSound", teleportCountdownSound);
		combatCountdownSound = getBool("combatCountdownSound", combatCountdownSound);
		creeperBreaksOwnClaim = getBool("creeperBreaksOwnClaim", creeperBreaksOwnClaim);
		resourcePackAutoPush = getBool("resourcePackAutoPush", resourcePackAutoPush);
		resourcePackUrl = props.getProperty("resourcePackUrl", resourcePackUrl).trim();
		resourcePackHash = props.getProperty("resourcePackHash", resourcePackHash).trim();
		resourcePackPrompt = props.getProperty("resourcePackPrompt", resourcePackPrompt).trim();
		if (resourcePackPrompt.equals("Time SMP Thai Font Fix & Custom UI")) {
			resourcePackPrompt = "Time SMP Resource Pack";
		}

		statusWebEnabled = getBool("statusWebEnabled", statusWebEnabled);
		statusWebBind = props.getProperty("statusWebBind", statusWebBind).trim();
		if (statusWebBind.isEmpty()) statusWebBind = "0.0.0.0";
		statusWebPort = getInt("statusWebPort", statusWebPort, 1, 65_535);
		statusWebToken = props.getProperty("statusWebToken", statusWebToken).trim();
		statusWebAllowCidrs = props.getProperty("statusWebAllowCidrs", statusWebAllowCidrs).trim();
		statusWebWriteRatePerSec = getInt("statusWebWriteRatePerSec", statusWebWriteRatePerSec, 1, 100);
		statusRefreshMs = getInt("statusRefreshMs", statusRefreshMs, 500, 60_000);
		statusSnapshotMs = getInt("statusSnapshotMs", statusSnapshotMs, 250, 60_000);
		statusActivityAfkSeconds = getInt("statusActivityAfkSeconds", statusActivityAfkSeconds, 10, 86_400);
		statusEntitySampleSeconds = getInt("statusEntitySampleSeconds", statusEntitySampleSeconds, 1, 3_600);
		statusHostProcesses = getBool("statusHostProcesses", statusHostProcesses);
		statusHistoryEnabled = getBool("statusHistoryEnabled", statusHistoryEnabled);
		statusHistorySeconds = getInt("statusHistorySeconds", statusHistorySeconds, 10, 3_600);
		statusHistoryDays = getInt("statusHistoryDays", statusHistoryDays, 1, 365);
		statusSalesMaxScan = getInt("statusSalesMaxScan", statusSalesMaxScan, 100, 1_000_000);
		statusPurchasesMaxScan = getInt("statusPurchasesMaxScan", statusPurchasesMaxScan, 100, 1_000_000);
		statusMarketHistoryDays = getInt("statusMarketHistoryDays", statusMarketHistoryDays, 1, 365);
		statusModrinthEnabled = getBool("statusModrinthEnabled", statusModrinthEnabled);
		statusModrinthCheckHours = getInt("statusModrinthCheckHours", statusModrinthCheckHours, 1, 168);
		statusModrinthAutoCheck = getBool("statusModrinthAutoCheck", statusModrinthAutoCheck);
		statusModrinthGameVersion = props.getProperty("statusModrinthGameVersion", statusModrinthGameVersion).trim();
		if (statusModrinthGameVersion.isEmpty()) statusModrinthGameVersion = "26.3";
		statusModrinthLoader = props.getProperty("statusModrinthLoader", statusModrinthLoader).trim();
		if (statusModrinthLoader.isEmpty()) statusModrinthLoader = "fabric";
		statusModrinthTimeoutSeconds = getInt("statusModrinthTimeoutSeconds", statusModrinthTimeoutSeconds, 3, 120);
		statusModUpdateEnabled = getBool("statusModUpdateEnabled", statusModUpdateEnabled);
		statusModUpdateUrl = props.getProperty("statusModUpdateUrl", statusModUpdateUrl).trim();
		statusModUpdateTimeoutSeconds = getInt("statusModUpdateTimeoutSeconds", statusModUpdateTimeoutSeconds, 10, 600);
		autoRestartEnabled = getBool("autoRestartEnabled", autoRestartEnabled);
		autoRestartHours = getInt("autoRestartHours", autoRestartHours, 0, 168);
		autoRestartWarnSeconds = getInt("autoRestartWarnSeconds", autoRestartWarnSeconds, 0, 600);
		discordEnabled = getBool("discordEnabled", discordEnabled);
		discordBotToken = props.getProperty("discordBotToken", discordBotToken).trim();
		discordGuildId = props.getProperty("discordGuildId", discordGuildId).trim();
		discordChatChannelId = props.getProperty("discordChatChannelId", discordChatChannelId).trim();
		discordImageChannelId = props.getProperty("discordImageChannelId", discordImageChannelId).trim();
		discordOrderChannelId = props.getProperty("discordOrderChannelId", discordOrderChannelId).trim();
		discordAuctionChannelId = props.getProperty("discordAuctionChannelId", discordAuctionChannelId).trim();
		discordAnticheatChannelId = props.getProperty("discordAnticheatChannelId", discordAnticheatChannelId).trim();
		discordCommandChannelIds = props.getProperty("discordCommandChannelIds", discordCommandChannelIds).trim();
		discordBridgeGameToDiscord = getBool("discordBridgeGameToDiscord", discordBridgeGameToDiscord);
		discordBridgeDiscordToGame = getBool("discordBridgeDiscordToGame", discordBridgeDiscordToGame);
		discordMessageMaxLength = getInt("discordMessageMaxLength", discordMessageMaxLength, 1, 1_800);
		discordQueueCapacity = getInt("discordQueueCapacity", discordQueueCapacity, 1, 10_000);
		discordStatusOnWeb = getBool("discordStatusOnWeb", discordStatusOnWeb);
		discordSkinEnabled = getBool("discordSkinEnabled", discordSkinEnabled);
		discordPlayerLinks = props.getProperty("discordPlayerLinks", discordPlayerLinks).trim();
		discordSkinRoleIds = props.getProperty("discordSkinRoleIds", discordSkinRoleIds).trim();
		discordSkinCooldownSeconds = getInt("discordSkinCooldownSeconds", discordSkinCooldownSeconds, 0, 86_400);
		discordSkinMaxBytes = getInt("discordSkinMaxBytes", discordSkinMaxBytes, 1_024, 1_048_576);
		discordSkinAllowedHosts = props.getProperty("discordSkinAllowedHosts", discordSkinAllowedHosts).trim();
		discordWebhookChat = getBool("discordWebhookChat", discordWebhookChat);
		discordWebhookNamePrefix = props.getProperty("discordWebhookNamePrefix", discordWebhookNamePrefix).trim();
		discordRepostAsPlayer = getBool("discordRepostAsPlayer", discordRepostAsPlayer);
		discordChatPrivateWhenOffline = getBool("discordChatPrivateWhenOffline", discordChatPrivateWhenOffline);
		discordChatCleanupSeconds = getInt("discordChatCleanupSeconds", discordChatCleanupSeconds, 5, 1800);
		discordOfflineHideRole = props.getProperty("discordOfflineHideRole", discordOfflineHideRole).trim();
		warehouseAggregatePlain = getBool("warehouseAggregatePlain", warehouseAggregatePlain);
		warehouseShardMaxEntries = getInt("warehouseShardMaxEntries", warehouseShardMaxEntries, 1_000, 10_000_000);
		chatNotifyMarket = getBool("chatNotifyMarket", chatNotifyMarket);
		chatNotifyOutbid = getBool("chatNotifyOutbid", chatNotifyOutbid);
		webNotifyServerSales = getBool("webNotifyServerSales", webNotifyServerSales);
		chatNotifyThrottleSeconds = getInt("chatNotifyThrottleSeconds", chatNotifyThrottleSeconds, 0, 3_600);
		marketNoticeKeepDays = getInt("marketNoticeKeepDays", marketNoticeKeepDays, 1, 365);
		statusPowerEnabled = getBool("statusPowerEnabled", statusPowerEnabled);
		statusPowerCpuTdpW = getDouble("statusPowerCpuTdpW", statusPowerCpuTdpW, 1.0, 2_000.0);
		statusPowerCpuIdleW = getDouble("statusPowerCpuIdleW", statusPowerCpuIdleW, 0.0, 1_000.0);
		statusPowerPlatformW = getDouble("statusPowerPlatformW", statusPowerPlatformW, 0.0, 2_000.0);
		statusPowerPsuEfficiency = getDouble("statusPowerPsuEfficiency", statusPowerPsuEfficiency, 0.3, 1.0);
		if (statusPowerCpuIdleW > statusPowerCpuTdpW) statusPowerCpuIdleW = statusPowerCpuTdpW;
		statusPowerPricePerKwh = getDouble("statusPowerPricePerKwh", statusPowerPricePerKwh, 0.0, 1_000.0);
		statusPowerCurrency = props.getProperty("statusPowerCurrency", statusPowerCurrency).trim();
		if (statusPowerCurrency.isEmpty()) statusPowerCurrency = "THB";

		int sell = getInt("sellPercent", sellPercent, 1, 100);
		int buy = getInt("buyPercent", buyPercent, 100, 100_000);
		if (!PriceMath.validPercents(sell, buy)) {
			ClaimMap.LOGGER.warn("[timesmp] sellPercent={} buyPercent={} is invalid (need 1<=sell<=100, buy>=100, sell<buy); "
					+ "falling back to 70/130", sell, buy);
			sell = 70;
			buy = 130;
		}
		sellPercent = sell;
		buyPercent = buy;
		enchantSellBonusEnabled = getBool("enchantSellBonusEnabled", enchantSellBonusEnabled);
		enchantSellBonusPercentPerLevel = getInt("enchantSellBonusPercentPerLevel",
				enchantSellBonusPercentPerLevel, 0, 1_000);
		enchantSellBonusMaxPercent = getInt("enchantSellBonusMaxPercent",
				enchantSellBonusMaxPercent, 0, 1_000_000);

		boolean changed = false;
		// Keys retired with the anti-freecam guard rework: drop them from old
		// files so nothing keeps reading values that no longer mean anything.
		for (String dead : new String[]{"antiFreecamEnabled", "antiFreecamRadius",
				"antiFreecamResendDistance", "antiFreecamHideBuilds",
				"antiFreecamHideFluids", "antiFreecamFillAir"}) {
			if (props.remove(dead) != null) changed = true;
		}
		// Surface the new keys in the owner's file so they can edit them.
		for (String key : new String[]{"currencyName", "startingBalance",
				"pbkdf2Iterations", "pricesUrl", "pricesAccessKey", "priceRefreshSeconds", "sellPercent",
				"buyPercent", "enchantSellBonusEnabled", "enchantSellBonusPercentPerLevel",
				"enchantSellBonusMaxPercent", "blockedItems", "shopMaxQtyPerTx", "shopDailyBuyQty", "mailboxMaxEntries",
				"warehouseShopMultiplier", "warehouseShopSurgePerUnitPercent", "warehouseShopSurgeMaxPercent",
				"priceAdjustIntervalMinutes",
				"auctionMaxActivePerPlayer", "auctionDefaultHours", "auctionMaxHours", "auctionFeePercent",
				"auctionMinIncrementPercent", "auctionAntiSnipeSeconds", "auctionHistoryDays",
				"marketMaxActivePerPlayer", "marketFeePercent", "marketHistoryDays", "worldDirectory", "worldScanSeconds", "worldIdleUnloadSeconds",
				"dynamicDistanceEnabled", "dynamicDistanceCheckSeconds", "dynamicDistanceMaxView",
				"worldPlayerCommands", "lobbyRealTime", "lobbyTimeZone", "lobbyTimeUrl", "lobbyTimeFallbackUrl",
				"lobbyTimeSyncSeconds", "lobbyWeather", "lobbyWeatherLatitude", "lobbyWeatherLongitude",
				"lobbyWeatherUrl", "lobbyWeatherSyncSeconds",
				"lobbyFacingTargetX", "lobbyFacingTargetY", "lobbyFacingTargetZ", "lobbyFacingYaw", "lobbyFacingPitch",
				"homeFreeCount", "homePriceStep", "homePriceMax",
				"zoneAnnouncements", "claimRideGuard", "claimRideSweepSeconds", "claimRideGuardMessage",
				"resourcePackAutoPush",
				"resourcePackUrl", "resourcePackHash", "resourcePackPrompt",
				"itemClearEnabled", "itemClearSeconds", "itemClearWarnings", "itemClearMessage",
				"notifySoundsEnabled", "teleportCountdownSound", "combatCountdownSound",
				"handPriceActionbarEnabled", "handPriceActionbarSeconds", "handPriceActionbarShowSeconds",
				"antiXrayEnabled", "antiXrayMode", "antiXrayMaxY", "antiXrayUpdateRadius",
				"antiXrayHideChests", "antiXrayEdgeOpaque", "antiXrayStrict",
				"antiXrayFillTunnels", "antiXrayFillTunnelsBudget",
				"returnToLastDimension",
				"antiCheatEnabled", "antiCheatMode", "antiCheatKickVl",
				"antiCheatFreecamEnabled", "antiCheatFreecamHoverSeconds",
				"antiCheatFreecamIdleLogSeconds",
				"antiCheatFreecamFrozenLookSeconds", "antiCheatFreecamFrozenLookVl",
				"antiCheatFreecamInsideVl", "antiCheatFreecamFalseGroundVl",
				"antiCheatFreecamUnloadedVl",
				"antiCheatFreecamReachEnabled", "antiCheatFreecamReachVl",
				"antiCheatFreecamCrouchInsideTicks", "antiCheatFastBreakAirborneTolerance",
				"antiCheatVehicleEnabled", "antiCheatVehicleEnforce", "antiCheatVehicleMaxStep",
				"antiCheatFastPlaceEnabled",
				"antiCheatAimEnabled", "antiCheatAimGcdEnabled", "antiCheatAimSnapEnabled",
				"antiCheatSwapEnabled", "antiCheatFloodEnabled", "antiCheatVlPersistEnabled",
				"antiCheatSignProbeEnabled", "antiCheatSignProbeSeconds",
				"antiCheatSignProbeKeys",
				"combatTagEnabled", "combatTagSeconds",
				"duelEnabled", "duelReturnCountdownSeconds", "duelChallengeTimeoutSeconds",
				"creeperBreaksOwnClaim",
				"statusWebEnabled", "statusWebBind", "statusWebPort", "statusWebToken",
				"statusWebWriteRatePerSec",
				"statusWebAllowCidrs",
				"statusRefreshMs", "statusSnapshotMs", "statusActivityAfkSeconds",
				"statusEntitySampleSeconds", "statusHostProcesses",
				"statusHistoryEnabled", "statusHistorySeconds", "statusHistoryDays",
				"statusSalesMaxScan",
				"statusPurchasesMaxScan",
				"statusMarketHistoryDays",
				"statusModrinthEnabled", "statusModrinthCheckHours", "statusModrinthAutoCheck",
				"statusModrinthGameVersion", "statusModrinthLoader", "statusModrinthTimeoutSeconds",
				"statusModUpdateEnabled", "statusModUpdateUrl",
				"statusModUpdateTimeoutSeconds",
				"autoRestartEnabled", "autoRestartHours", "autoRestartWarnSeconds",
				"discordOrderChannelId",
				"discordAuctionChannelId",
				"discordChatPrivateWhenOffline", "discordChatCleanupSeconds",
				"discordOfflineHideRole",
				"warehouseAggregatePlain", "warehouseShardMaxEntries",
				"chatNotifyMarket", "chatNotifyOutbid", "webNotifyServerSales",
				"chatNotifyThrottleSeconds", "marketNoticeKeepDays",
				"statusPowerEnabled", "statusPowerCpuTdpW", "statusPowerCpuIdleW",
				"statusPowerPlatformW", "statusPowerPsuEfficiency",
				"statusPowerPricePerKwh", "statusPowerCurrency"}) {
			if (!props.containsKey(key)) {
				props.setProperty(key, switch (key) {
					case "currencyName" -> currencyName;
					case "startingBalance" -> Long.toString(startingBalance);
					case "pbkdf2Iterations" -> Integer.toString(pbkdf2Iterations);
					case "pricesUrl" -> pricesUrl;
					case "pricesAccessKey" -> pricesAccessKey;
					case "priceRefreshSeconds" -> Integer.toString(priceRefreshSeconds);
					case "sellPercent" -> Integer.toString(sellPercent);
					case "buyPercent" -> Integer.toString(buyPercent);
					case "enchantSellBonusEnabled" -> Boolean.toString(enchantSellBonusEnabled);
					case "enchantSellBonusPercentPerLevel" -> Integer.toString(enchantSellBonusPercentPerLevel);
					case "enchantSellBonusMaxPercent" -> Integer.toString(enchantSellBonusMaxPercent);
					case "blockedItems" -> blockedItems;
					case "shopMaxQtyPerTx" -> Integer.toString(shopMaxQtyPerTx);
					case "shopDailyBuyQty" -> Integer.toString(shopDailyBuyQty);
					case "warehouseShopMultiplier" -> Integer.toString(warehouseShopMultiplier);
					case "warehouseShopSurgePerUnitPercent" -> Integer.toString(warehouseShopSurgePerUnitPercent);
					case "warehouseShopSurgeMaxPercent" -> Integer.toString(warehouseShopSurgeMaxPercent);
					case "priceAdjustIntervalMinutes" -> Integer.toString(priceAdjustIntervalMinutes);
					case "mailboxMaxEntries" -> Integer.toString(mailboxMaxEntries);
					case "auctionMaxActivePerPlayer" -> Integer.toString(auctionMaxActivePerPlayer);
					case "auctionDefaultHours" -> Integer.toString(auctionDefaultHours);
					case "auctionMaxHours" -> Integer.toString(auctionMaxHours);
					case "auctionFeePercent" -> Integer.toString(auctionFeePercent);
					case "auctionMinIncrementPercent" -> Integer.toString(auctionMinIncrementPercent);
					case "auctionAntiSnipeSeconds" -> Integer.toString(auctionAntiSnipeSeconds);
					case "auctionHistoryDays" -> Integer.toString(auctionHistoryDays);
					case "marketMaxActivePerPlayer" -> Integer.toString(marketMaxActivePerPlayer);
					case "marketFeePercent" -> Integer.toString(marketFeePercent);
					case "marketHistoryDays" -> Integer.toString(marketHistoryDays);
					case "worldDirectory" -> worldDirectory;
					case "worldScanSeconds" -> Integer.toString(worldScanSeconds);
					case "worldIdleUnloadSeconds" -> Integer.toString(worldIdleUnloadSeconds);
					case "dynamicDistanceEnabled" -> Boolean.toString(dynamicDistanceEnabled);
					case "dynamicDistanceCheckSeconds" -> Integer.toString(dynamicDistanceCheckSeconds);
					case "dynamicDistanceMaxView" -> Integer.toString(dynamicDistanceMaxView);
					case "worldPlayerCommands" -> Boolean.toString(worldPlayerCommands);
					case "lobbyRealTime" -> Boolean.toString(lobbyRealTime);
					case "lobbyTimeZone" -> lobbyTimeZone;
					case "lobbyTimeUrl" -> lobbyTimeUrl;
					case "lobbyTimeFallbackUrl" -> lobbyTimeFallbackUrl;
					case "lobbyTimeSyncSeconds" -> Integer.toString(lobbyTimeSyncSeconds);
					case "lobbyWeather" -> Boolean.toString(lobbyWeather);
					case "lobbyWeatherLatitude" -> Double.toString(lobbyWeatherLatitude);
					case "lobbyWeatherLongitude" -> Double.toString(lobbyWeatherLongitude);
					case "lobbyWeatherUrl" -> lobbyWeatherUrl;
					case "lobbyWeatherSyncSeconds" -> Integer.toString(lobbyWeatherSyncSeconds);
					case "lobbyFacingTargetX" -> Integer.toString(lobbyFacingTargetX);
					case "lobbyFacingTargetY" -> Integer.toString(lobbyFacingTargetY);
					case "lobbyFacingTargetZ" -> Integer.toString(lobbyFacingTargetZ);
					case "lobbyFacingYaw" -> lobbyFacingYaw;
					case "lobbyFacingPitch" -> lobbyFacingPitch;
					case "homeFreeCount" -> Integer.toString(homeFreeCount);
					case "homePriceStep" -> Long.toString(homePriceStep);
					case "homePriceMax" -> Long.toString(homePriceMax);
					case "zoneAnnouncements" -> Boolean.toString(zoneAnnouncements);
					case "claimRideGuard" -> Boolean.toString(claimRideGuard);
					case "claimRideSweepSeconds" -> Integer.toString(claimRideSweepSeconds);
					case "claimRideGuardMessage" -> claimRideGuardMessage;
					case "itemClearEnabled" -> Boolean.toString(itemClearEnabled);
					case "itemClearSeconds" -> Integer.toString(itemClearSeconds);
					case "itemClearWarnings" -> itemClearWarnings;
					case "itemClearMessage" -> itemClearMessage;
					case "notifySoundsEnabled" -> Boolean.toString(notifySoundsEnabled);
					case "teleportCountdownSound" -> Boolean.toString(teleportCountdownSound);
					case "combatCountdownSound" -> Boolean.toString(combatCountdownSound);
					case "handPriceActionbarEnabled" -> Boolean.toString(handPriceActionbarEnabled);
					case "handPriceActionbarSeconds" -> Integer.toString(handPriceActionbarSeconds);
					case "handPriceActionbarShowSeconds" -> Integer.toString(handPriceActionbarShowSeconds);
					case "antiXrayEnabled" -> Boolean.toString(antiXrayEnabled);
					case "antiXrayMode" -> Integer.toString(antiXrayMode);
					case "antiXrayMaxY" -> Integer.toString(antiXrayMaxY);
					case "antiXrayUpdateRadius" -> Integer.toString(antiXrayUpdateRadius);
					case "antiXrayHideChests" -> Boolean.toString(antiXrayHideChests);
					case "antiXrayEdgeOpaque" -> Boolean.toString(antiXrayEdgeOpaque);
					case "antiXrayStrict" -> Boolean.toString(antiXrayStrict);
					case "antiXrayFillTunnels" -> Boolean.toString(antiXrayFillTunnels);
					case "antiXrayFillTunnelsBudget" -> Integer.toString(antiXrayFillTunnelsBudget);
					case "returnToLastDimension" -> Boolean.toString(returnToLastDimension);
					case "antiCheatEnabled" -> Boolean.toString(antiCheatEnabled);
					case "antiCheatMode" -> antiCheatMode;
					case "antiCheatKickVl" -> Integer.toString(antiCheatKickVl);
					case "antiCheatFreecamEnabled" -> Boolean.toString(antiCheatFreecamEnabled);
					case "antiCheatFreecamHoverSeconds" -> Integer.toString(antiCheatFreecamHoverSeconds);
					case "antiCheatFreecamIdleLogSeconds" -> Integer.toString(antiCheatFreecamIdleLogSeconds);
					case "antiCheatFreecamFrozenLookSeconds" -> Integer.toString(antiCheatFreecamFrozenLookSeconds);
					case "antiCheatFreecamFrozenLookVl" -> Integer.toString(antiCheatFreecamFrozenLookVl);
					case "antiCheatFreecamInsideVl" -> Integer.toString(antiCheatFreecamInsideVl);
					case "antiCheatFreecamFalseGroundVl" -> Integer.toString(antiCheatFreecamFalseGroundVl);
					case "antiCheatFreecamUnloadedVl" -> Integer.toString(antiCheatFreecamUnloadedVl);
					case "antiCheatFreecamReachEnabled" -> Boolean.toString(antiCheatFreecamReachEnabled);
					case "antiCheatFreecamReachVl" -> Integer.toString(antiCheatFreecamReachVl);
					case "antiCheatFreecamCrouchInsideTicks" -> Integer.toString(antiCheatFreecamCrouchInsideTicks);
					case "antiCheatFastBreakAirborneTolerance" -> Double.toString(antiCheatFastBreakAirborneTolerance);
					case "antiCheatVehicleEnabled" -> Boolean.toString(antiCheatVehicleEnabled);
					case "antiCheatVehicleEnforce" -> Boolean.toString(antiCheatVehicleEnforce);
					case "antiCheatVehicleMaxStep" -> Double.toString(antiCheatVehicleMaxStep);
					case "antiCheatFastPlaceEnabled" -> Boolean.toString(antiCheatFastPlaceEnabled);
					case "antiCheatAimEnabled" -> Boolean.toString(antiCheatAimEnabled);
					case "antiCheatAimGcdEnabled" -> Boolean.toString(antiCheatAimGcdEnabled);
					case "antiCheatAimSnapEnabled" -> Boolean.toString(antiCheatAimSnapEnabled);
					case "antiCheatSwapEnabled" -> Boolean.toString(antiCheatSwapEnabled);
					case "antiCheatFloodEnabled" -> Boolean.toString(antiCheatFloodEnabled);
					case "antiCheatVlPersistEnabled" -> Boolean.toString(antiCheatVlPersistEnabled);
					case "antiCheatSignProbeEnabled" -> Boolean.toString(antiCheatSignProbeEnabled);
					case "antiCheatSignProbeSeconds" -> Integer.toString(antiCheatSignProbeSeconds);
					case "antiCheatSignProbeKeys" -> antiCheatSignProbeKeys;
					case "combatTagEnabled" -> Boolean.toString(combatTagEnabled);
					case "combatTagSeconds" -> Integer.toString(combatTagSeconds);
					case "duelEnabled" -> Boolean.toString(duelEnabled);
					case "duelReturnCountdownSeconds" -> Integer.toString(duelReturnCountdownSeconds);
					case "duelChallengeTimeoutSeconds" -> Integer.toString(duelChallengeTimeoutSeconds);
					case "creeperBreaksOwnClaim" -> Boolean.toString(creeperBreaksOwnClaim);
					case "resourcePackAutoPush" -> Boolean.toString(resourcePackAutoPush);
					case "resourcePackUrl" -> resourcePackUrl;
					case "resourcePackHash" -> resourcePackHash;
					case "resourcePackPrompt" -> resourcePackPrompt;
					case "statusWebEnabled" -> Boolean.toString(statusWebEnabled);
					case "statusWebBind" -> statusWebBind;
					case "statusWebPort" -> Integer.toString(statusWebPort);
					case "statusWebToken" -> statusWebToken;
					case "statusWebAllowCidrs" -> statusWebAllowCidrs;
					case "statusWebWriteRatePerSec" -> Integer.toString(statusWebWriteRatePerSec);
					case "statusRefreshMs" -> Integer.toString(statusRefreshMs);
					case "statusSnapshotMs" -> Integer.toString(statusSnapshotMs);
					case "statusActivityAfkSeconds" -> Integer.toString(statusActivityAfkSeconds);
					case "statusEntitySampleSeconds" -> Integer.toString(statusEntitySampleSeconds);
					case "statusHostProcesses" -> Boolean.toString(statusHostProcesses);
					case "statusHistoryEnabled" -> Boolean.toString(statusHistoryEnabled);
					case "statusHistorySeconds" -> Integer.toString(statusHistorySeconds);
					case "statusHistoryDays" -> Integer.toString(statusHistoryDays);
					case "statusSalesMaxScan" -> Integer.toString(statusSalesMaxScan);
					case "statusPurchasesMaxScan" -> Integer.toString(statusPurchasesMaxScan);
					case "statusMarketHistoryDays" -> Integer.toString(statusMarketHistoryDays);
					case "statusModrinthEnabled" -> Boolean.toString(statusModrinthEnabled);
					case "statusModrinthCheckHours" -> Integer.toString(statusModrinthCheckHours);
					case "statusModrinthAutoCheck" -> Boolean.toString(statusModrinthAutoCheck);
					case "statusModrinthGameVersion" -> statusModrinthGameVersion;
					case "statusModrinthLoader" -> statusModrinthLoader;
					case "statusModrinthTimeoutSeconds" -> Integer.toString(statusModrinthTimeoutSeconds);
					case "statusModUpdateEnabled" -> Boolean.toString(statusModUpdateEnabled);
					case "statusModUpdateUrl" -> statusModUpdateUrl;
					case "statusModUpdateTimeoutSeconds" -> Integer.toString(statusModUpdateTimeoutSeconds);
					case "autoRestartEnabled" -> Boolean.toString(autoRestartEnabled);
					case "autoRestartHours" -> Integer.toString(autoRestartHours);
					case "autoRestartWarnSeconds" -> Integer.toString(autoRestartWarnSeconds);
					case "discordOrderChannelId" -> discordOrderChannelId;
					case "discordAuctionChannelId" -> discordAuctionChannelId;
					case "discordChatPrivateWhenOffline" -> Boolean.toString(discordChatPrivateWhenOffline);
					case "discordChatCleanupSeconds" -> Integer.toString(discordChatCleanupSeconds);
					case "discordOfflineHideRole" -> discordOfflineHideRole;
					case "warehouseAggregatePlain" -> Boolean.toString(warehouseAggregatePlain);
					case "warehouseShardMaxEntries" -> Integer.toString(warehouseShardMaxEntries);
					case "chatNotifyMarket" -> Boolean.toString(chatNotifyMarket);
					case "chatNotifyOutbid" -> Boolean.toString(chatNotifyOutbid);
					case "webNotifyServerSales" -> Boolean.toString(webNotifyServerSales);
					case "chatNotifyThrottleSeconds" -> Integer.toString(chatNotifyThrottleSeconds);
					case "marketNoticeKeepDays" -> Integer.toString(marketNoticeKeepDays);
					case "statusPowerEnabled" -> Boolean.toString(statusPowerEnabled);
					case "statusPowerCpuTdpW" -> Double.toString(statusPowerCpuTdpW);
					case "statusPowerCpuIdleW" -> Double.toString(statusPowerCpuIdleW);
					case "statusPowerPlatformW" -> Double.toString(statusPowerPlatformW);
					case "statusPowerPsuEfficiency" -> Double.toString(statusPowerPsuEfficiency);
					case "statusPowerPricePerKwh" -> Double.toString(statusPowerPricePerKwh);
					case "statusPowerCurrency" -> statusPowerCurrency;
					default -> throw new IllegalStateException("unhandled config key " + key);
				});
				changed = true;
			}
		}
		if (changed) save();
	}

	/**
	 * Reloads the editable values from disk. Always returns true: configuration
	 * no longer contains values that are fixed until a restart.
	 */
	public boolean reload() {
		load();
		save();
		return true;
	}

	/**
	 * Set one property by its config key and re-parse so the field and the
	 * property file agree immediately. Returns {@code false} for an unknown key:
	 * the caller is a command that must tell an operator which names exist
	 * instead of silently doing nothing.
	 */
	public synchronized boolean setByKey(String key, String value) {
		if (!props.containsKey(key)) return false;
		props.setProperty(key, value);
		load();
		return true;
	}

	public synchronized void save() {
		props.setProperty("cellSize", Integer.toString(cellSize));
		props.setProperty("freeCellsPerPlayer", Integer.toString(freeCellsPerPlayer));
		props.setProperty("maxCellsPerPlayer", Integer.toString(maxCellsPerPlayer));
		props.setProperty("linkCodeMinutes", Integer.toString(linkCodeMinutes));
		props.setProperty("sessionHours", Integer.toString(sessionHours));
		props.setProperty("currencyName", currencyName);
		props.setProperty("startingBalance", Long.toString(startingBalance));
		props.setProperty("pbkdf2Iterations", Integer.toString(pbkdf2Iterations));
		props.setProperty("pricesUrl", pricesUrl);
		props.setProperty("pricesAccessKey", pricesAccessKey);
		props.setProperty("priceRefreshSeconds", Integer.toString(priceRefreshSeconds));
		props.setProperty("sellPercent", Integer.toString(sellPercent));
		props.setProperty("buyPercent", Integer.toString(buyPercent));
		props.setProperty("enchantSellBonusEnabled", Boolean.toString(enchantSellBonusEnabled));
		props.setProperty("enchantSellBonusPercentPerLevel", Integer.toString(enchantSellBonusPercentPerLevel));
		props.setProperty("enchantSellBonusMaxPercent", Integer.toString(enchantSellBonusMaxPercent));
		props.setProperty("blockedItems", blockedItems);
		props.setProperty("shopMaxQtyPerTx", Integer.toString(shopMaxQtyPerTx));
		props.setProperty("shopDailyBuyQty", Integer.toString(shopDailyBuyQty));
		props.setProperty("warehouseShopMultiplier", Integer.toString(warehouseShopMultiplier));
		props.setProperty("warehouseShopSurgePerUnitPercent", Integer.toString(warehouseShopSurgePerUnitPercent));
		props.setProperty("warehouseShopSurgeMaxPercent", Integer.toString(warehouseShopSurgeMaxPercent));
		props.setProperty("priceAdjustIntervalMinutes", Integer.toString(priceAdjustIntervalMinutes));
		props.setProperty("mailboxMaxEntries", Integer.toString(mailboxMaxEntries));
		props.setProperty("auctionMaxActivePerPlayer", Integer.toString(auctionMaxActivePerPlayer));
		props.setProperty("auctionDefaultHours", Integer.toString(auctionDefaultHours));
		props.setProperty("auctionMaxHours", Integer.toString(auctionMaxHours));
		props.setProperty("auctionFeePercent", Integer.toString(auctionFeePercent));
		props.setProperty("auctionMinIncrementPercent", Integer.toString(auctionMinIncrementPercent));
		props.setProperty("auctionAntiSnipeSeconds", Integer.toString(auctionAntiSnipeSeconds));
		props.setProperty("auctionHistoryDays", Integer.toString(auctionHistoryDays));
		props.setProperty("marketMaxActivePerPlayer", Integer.toString(marketMaxActivePerPlayer));
		props.setProperty("marketFeePercent", Integer.toString(marketFeePercent));
		props.setProperty("marketHistoryDays", Integer.toString(marketHistoryDays));
		props.setProperty("worldDirectory", worldDirectory);
		props.setProperty("worldScanSeconds", Integer.toString(worldScanSeconds));
		props.setProperty("worldIdleUnloadSeconds", Integer.toString(worldIdleUnloadSeconds));
		props.setProperty("dynamicDistanceEnabled", Boolean.toString(dynamicDistanceEnabled));
		props.setProperty("dynamicDistanceCheckSeconds", Integer.toString(dynamicDistanceCheckSeconds));
		props.setProperty("dynamicDistanceMaxView", Integer.toString(dynamicDistanceMaxView));
		props.setProperty("worldPlayerCommands", Boolean.toString(worldPlayerCommands));
		props.setProperty("lobbyRealTime", Boolean.toString(lobbyRealTime));
		props.setProperty("lobbyTimeZone", lobbyTimeZone);
		props.setProperty("lobbyTimeUrl", lobbyTimeUrl);
		props.setProperty("lobbyTimeFallbackUrl", lobbyTimeFallbackUrl);
		props.setProperty("lobbyTimeSyncSeconds", Integer.toString(lobbyTimeSyncSeconds));
		props.setProperty("lobbyWeather", Boolean.toString(lobbyWeather));
		props.setProperty("lobbyWeatherLatitude", Double.toString(lobbyWeatherLatitude));
		props.setProperty("lobbyWeatherLongitude", Double.toString(lobbyWeatherLongitude));
		props.setProperty("lobbyWeatherUrl", lobbyWeatherUrl);
		props.setProperty("lobbyWeatherSyncSeconds", Integer.toString(lobbyWeatherSyncSeconds));
		props.setProperty("lobbyFacingTargetX", Integer.toString(lobbyFacingTargetX));
		props.setProperty("lobbyFacingTargetY", Integer.toString(lobbyFacingTargetY));
		props.setProperty("lobbyFacingTargetZ", Integer.toString(lobbyFacingTargetZ));
		props.setProperty("lobbyFacingYaw", lobbyFacingYaw);
		props.setProperty("lobbyFacingPitch", lobbyFacingPitch);
		props.setProperty("homeFreeCount", Integer.toString(homeFreeCount));
		props.setProperty("homePriceStep", Long.toString(homePriceStep));
		props.setProperty("homePriceMax", Long.toString(homePriceMax));
		props.setProperty("zoneAnnouncements", Boolean.toString(zoneAnnouncements));
		props.setProperty("claimRideGuard", Boolean.toString(claimRideGuard));
		props.setProperty("claimRideSweepSeconds", Integer.toString(claimRideSweepSeconds));
		props.setProperty("claimRideGuardMessage", claimRideGuardMessage);
		props.setProperty("itemClearEnabled", Boolean.toString(itemClearEnabled));
		props.setProperty("itemClearSeconds", Integer.toString(itemClearSeconds));
		props.setProperty("itemClearWarnings", itemClearWarnings);
		props.setProperty("itemClearMessage", itemClearMessage);
		props.setProperty("notifySoundsEnabled", Boolean.toString(notifySoundsEnabled));
		props.setProperty("teleportCountdownSound", Boolean.toString(teleportCountdownSound));
		props.setProperty("combatCountdownSound", Boolean.toString(combatCountdownSound));
		props.setProperty("handPriceActionbarEnabled", Boolean.toString(handPriceActionbarEnabled));
		props.setProperty("handPriceActionbarSeconds", Integer.toString(handPriceActionbarSeconds));
		props.setProperty("handPriceActionbarShowSeconds", Integer.toString(handPriceActionbarShowSeconds));
		props.setProperty("antiXrayEnabled", Boolean.toString(antiXrayEnabled));
		props.setProperty("antiXrayMode", Integer.toString(antiXrayMode));
		props.setProperty("antiXrayMaxY", Integer.toString(antiXrayMaxY));
		props.setProperty("antiXrayUpdateRadius", Integer.toString(antiXrayUpdateRadius));
		props.setProperty("antiXrayHideChests", Boolean.toString(antiXrayHideChests));
		props.setProperty("antiXrayEdgeOpaque", Boolean.toString(antiXrayEdgeOpaque));
		props.setProperty("antiXrayStrict", Boolean.toString(antiXrayStrict));
		props.setProperty("antiXrayFillTunnels", Boolean.toString(antiXrayFillTunnels));
		props.setProperty("antiXrayFillTunnelsBudget", Integer.toString(antiXrayFillTunnelsBudget));
		props.setProperty("returnToLastDimension", Boolean.toString(returnToLastDimension));
		props.setProperty("antiCheatEnabled", Boolean.toString(antiCheatEnabled));
		props.setProperty("antiCheatMode", antiCheatMode);
		props.setProperty("antiCheatKickVl", Integer.toString(antiCheatKickVl));
		props.setProperty("antiCheatFreecamEnabled", Boolean.toString(antiCheatFreecamEnabled));
		props.setProperty("antiCheatFreecamHoverSeconds", Integer.toString(antiCheatFreecamHoverSeconds));
		props.setProperty("antiCheatFreecamIdleLogSeconds", Integer.toString(antiCheatFreecamIdleLogSeconds));
		props.setProperty("antiCheatFreecamFrozenLookSeconds", Integer.toString(antiCheatFreecamFrozenLookSeconds));
		props.setProperty("antiCheatFreecamFrozenLookVl", Integer.toString(antiCheatFreecamFrozenLookVl));
		props.setProperty("antiCheatFreecamInsideVl", Integer.toString(antiCheatFreecamInsideVl));
		props.setProperty("antiCheatFreecamFalseGroundVl", Integer.toString(antiCheatFreecamFalseGroundVl));
		props.setProperty("antiCheatFreecamUnloadedVl", Integer.toString(antiCheatFreecamUnloadedVl));
		props.setProperty("antiCheatFreecamReachEnabled", Boolean.toString(antiCheatFreecamReachEnabled));
		props.setProperty("antiCheatFreecamReachVl", Integer.toString(antiCheatFreecamReachVl));
		props.setProperty("antiCheatFreecamCrouchInsideTicks", Integer.toString(antiCheatFreecamCrouchInsideTicks));
		props.setProperty("antiCheatFastBreakAirborneTolerance", Double.toString(antiCheatFastBreakAirborneTolerance));
		props.setProperty("antiCheatVehicleEnabled", Boolean.toString(antiCheatVehicleEnabled));
		props.setProperty("antiCheatVehicleEnforce", Boolean.toString(antiCheatVehicleEnforce));
		props.setProperty("antiCheatVehicleMaxStep", Double.toString(antiCheatVehicleMaxStep));
		props.setProperty("antiCheatFastPlaceEnabled", Boolean.toString(antiCheatFastPlaceEnabled));
		props.setProperty("antiCheatAimEnabled", Boolean.toString(antiCheatAimEnabled));
		props.setProperty("antiCheatAimGcdEnabled", Boolean.toString(antiCheatAimGcdEnabled));
		props.setProperty("antiCheatAimSnapEnabled", Boolean.toString(antiCheatAimSnapEnabled));
		props.setProperty("antiCheatSwapEnabled", Boolean.toString(antiCheatSwapEnabled));
		props.setProperty("antiCheatFloodEnabled", Boolean.toString(antiCheatFloodEnabled));
		props.setProperty("antiCheatVlPersistEnabled", Boolean.toString(antiCheatVlPersistEnabled));
		props.setProperty("antiCheatSignProbeEnabled", Boolean.toString(antiCheatSignProbeEnabled));
		props.setProperty("antiCheatSignProbeSeconds", Integer.toString(antiCheatSignProbeSeconds));
		props.setProperty("antiCheatSignProbeKeys", antiCheatSignProbeKeys);
		props.setProperty("combatTagEnabled", Boolean.toString(combatTagEnabled));
		props.setProperty("combatTagSeconds", Integer.toString(combatTagSeconds));
		props.setProperty("duelEnabled", Boolean.toString(duelEnabled));
		props.setProperty("duelReturnCountdownSeconds", Integer.toString(duelReturnCountdownSeconds));
		props.setProperty("duelChallengeTimeoutSeconds", Integer.toString(duelChallengeTimeoutSeconds));
		props.setProperty("creeperBreaksOwnClaim", Boolean.toString(creeperBreaksOwnClaim));
		props.setProperty("statusWebEnabled", Boolean.toString(statusWebEnabled));
		props.setProperty("statusWebBind", statusWebBind);
		props.setProperty("statusWebPort", Integer.toString(statusWebPort));
		props.setProperty("statusWebToken", statusWebToken);
		props.setProperty("statusWebAllowCidrs", statusWebAllowCidrs);
		props.setProperty("statusWebWriteRatePerSec", Integer.toString(statusWebWriteRatePerSec));
		props.setProperty("statusRefreshMs", Integer.toString(statusRefreshMs));
		props.setProperty("statusSnapshotMs", Integer.toString(statusSnapshotMs));
		props.setProperty("statusActivityAfkSeconds", Integer.toString(statusActivityAfkSeconds));
		props.setProperty("statusEntitySampleSeconds", Integer.toString(statusEntitySampleSeconds));
		props.setProperty("statusHostProcesses", Boolean.toString(statusHostProcesses));
		props.setProperty("statusHistoryEnabled", Boolean.toString(statusHistoryEnabled));
		props.setProperty("statusHistorySeconds", Integer.toString(statusHistorySeconds));
		props.setProperty("statusHistoryDays", Integer.toString(statusHistoryDays));
		props.setProperty("statusSalesMaxScan", Integer.toString(statusSalesMaxScan));
		props.setProperty("statusPurchasesMaxScan", Integer.toString(statusPurchasesMaxScan));
		props.setProperty("statusMarketHistoryDays", Integer.toString(statusMarketHistoryDays));
		props.setProperty("statusModrinthEnabled", Boolean.toString(statusModrinthEnabled));
		props.setProperty("statusModrinthCheckHours", Integer.toString(statusModrinthCheckHours));
		props.setProperty("statusModrinthAutoCheck", Boolean.toString(statusModrinthAutoCheck));
		props.setProperty("statusModrinthGameVersion", statusModrinthGameVersion);
		props.setProperty("statusModrinthLoader", statusModrinthLoader);
		props.setProperty("statusModrinthTimeoutSeconds", Integer.toString(statusModrinthTimeoutSeconds));
		props.setProperty("statusModUpdateEnabled", Boolean.toString(statusModUpdateEnabled));
		props.setProperty("statusModUpdateUrl", statusModUpdateUrl);
		props.setProperty("statusModUpdateTimeoutSeconds", Integer.toString(statusModUpdateTimeoutSeconds));
		props.setProperty("autoRestartEnabled", Boolean.toString(autoRestartEnabled));
		props.setProperty("autoRestartHours", Integer.toString(autoRestartHours));
		props.setProperty("autoRestartWarnSeconds", Integer.toString(autoRestartWarnSeconds));
		props.setProperty("discordEnabled", Boolean.toString(discordEnabled));
		props.setProperty("discordBotToken", discordBotToken);
		props.setProperty("discordGuildId", discordGuildId);
		props.setProperty("discordChatChannelId", discordChatChannelId);
		props.setProperty("discordImageChannelId", discordImageChannelId);
		props.setProperty("discordOrderChannelId", discordOrderChannelId);
		props.setProperty("discordAuctionChannelId", discordAuctionChannelId);
		props.setProperty("discordAnticheatChannelId", discordAnticheatChannelId);
		props.setProperty("discordCommandChannelIds", discordCommandChannelIds);
		props.setProperty("discordBridgeGameToDiscord", Boolean.toString(discordBridgeGameToDiscord));
		props.setProperty("discordBridgeDiscordToGame", Boolean.toString(discordBridgeDiscordToGame));
		props.setProperty("discordMessageMaxLength", Integer.toString(discordMessageMaxLength));
		props.setProperty("discordQueueCapacity", Integer.toString(discordQueueCapacity));
		props.setProperty("discordStatusOnWeb", Boolean.toString(discordStatusOnWeb));
		props.setProperty("discordSkinEnabled", Boolean.toString(discordSkinEnabled));
		props.setProperty("discordPlayerLinks", discordPlayerLinks);
		props.setProperty("discordSkinRoleIds", discordSkinRoleIds);
		props.setProperty("discordSkinCooldownSeconds", Integer.toString(discordSkinCooldownSeconds));
		props.setProperty("discordSkinMaxBytes", Integer.toString(discordSkinMaxBytes));
		props.setProperty("discordSkinAllowedHosts", discordSkinAllowedHosts);
		props.setProperty("discordWebhookChat", Boolean.toString(discordWebhookChat));
		props.setProperty("discordWebhookNamePrefix", discordWebhookNamePrefix);
		props.setProperty("discordRepostAsPlayer", Boolean.toString(discordRepostAsPlayer));
		props.setProperty("discordChatPrivateWhenOffline", Boolean.toString(discordChatPrivateWhenOffline));
		props.setProperty("discordChatCleanupSeconds", Integer.toString(discordChatCleanupSeconds));
		props.setProperty("discordOfflineHideRole", discordOfflineHideRole);
		props.setProperty("warehouseAggregatePlain", Boolean.toString(warehouseAggregatePlain));
		props.setProperty("warehouseShardMaxEntries", Integer.toString(warehouseShardMaxEntries));
		props.setProperty("chatNotifyMarket", Boolean.toString(chatNotifyMarket));
		props.setProperty("chatNotifyOutbid", Boolean.toString(chatNotifyOutbid));
		props.setProperty("webNotifyServerSales", Boolean.toString(webNotifyServerSales));
		props.setProperty("chatNotifyThrottleSeconds", Integer.toString(chatNotifyThrottleSeconds));
		props.setProperty("marketNoticeKeepDays", Integer.toString(marketNoticeKeepDays));
		props.setProperty("statusPowerEnabled", Boolean.toString(statusPowerEnabled));
		props.setProperty("statusPowerCpuTdpW", Double.toString(statusPowerCpuTdpW));
		props.setProperty("statusPowerCpuIdleW", Double.toString(statusPowerCpuIdleW));
		props.setProperty("statusPowerPlatformW", Double.toString(statusPowerPlatformW));
		props.setProperty("statusPowerPsuEfficiency", Double.toString(statusPowerPsuEfficiency));
		props.setProperty("statusPowerPricePerKwh", Double.toString(statusPowerPricePerKwh));
		props.setProperty("statusPowerCurrency", statusPowerCurrency);
		try {
			Path parent = file.getParent();
			if (parent != null) Files.createDirectories(parent);
			try (OutputStream out = Files.newOutputStream(file)) {
				props.store(out, "Time SMP configuration. Restart the server after editing.");
			}
		} catch (IOException e) {
			ClaimMap.LOGGER.error("[timesmp] Could not write config", e);
		}
	}

	static List<String> parseNames(String csv) {
		List<String> out = new ArrayList<>();
		if (csv == null) return out;
		for (String part : csv.split(",")) {
			String n = part.trim();
			if (!n.isEmpty()) out.add(n.toLowerCase(Locale.ROOT));
		}
		return out;
	}

	public Path regionsFile() {
		return dir().resolve("regions.json");
	}

	public Path sessionsFile() {
		return dir().resolve("sessions.json");
	}

	public Path accountsFile() {
		return dir().resolve("accounts.json");
	}

	/** Directory that holds every data file ({@code config/timesmp}). */
	public Path dataDir() {
		return dir();
	}

	public Path mailboxFile() {
		return dir().resolve("mailbox.json");
	}

	public Path shopUsageFile() {
		return dir().resolve("shop-usage.json");
	}

	/** Directory holding one item-cache JSON file per player UUID. */
	public Path playerItemsDir() {
		return dir().resolve("player-items");
	}

	private Path dir() {
		return file.getParent();
	}

	private int getInt(String key, int def, int min, int max) {
		int v = def;
		try {
			v = Integer.parseInt(props.getProperty(key, Integer.toString(def)).trim());
		} catch (NumberFormatException ignored) {
		}
		return Math.max(min, Math.min(max, v));
	}

	private boolean getBool(String key, boolean def) {
		String raw = props.getProperty(key);
		if (raw == null) return def;
		raw = raw.trim();
		if (raw.equalsIgnoreCase("true") || raw.equalsIgnoreCase("yes") || raw.equals("1")) return true;
		if (raw.equalsIgnoreCase("false") || raw.equalsIgnoreCase("no") || raw.equals("0")) return false;
		return def;
	}

	private long getLong(String key, long def, long min, long max) {
		long v = def;
		try {
			v = Long.parseLong(props.getProperty(key, Long.toString(def)).trim());
		} catch (NumberFormatException ignored) {
		}
		return Math.max(min, Math.min(max, v));
	}

	private double getDouble(String key, double def, double min, double max) {
		double v = def;
		try {
			v = Double.parseDouble(props.getProperty(key, Double.toString(def)).trim());
		} catch (NumberFormatException ignored) {
		}
		return Math.max(min, Math.min(max, v));
	}

	public static String randomHex(int bytes) {
		byte[] b = new byte[bytes];
		SecureRandom rnd = new SecureRandom();
		rnd.nextBytes(b);
		StringBuilder sb = new StringBuilder();
		for (byte x : b) {
			sb.append(String.format("%02x", x));
		}
		return sb.toString();
	}
}
