package studio.timeandtime.claimmap.status;

import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.Threads;

import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * A bounded, newest-first ring of entries mirrored to
 * {@code <prefix>-YYYY-MM-DD.jsonl}, pruned to a fixed day window and reloaded on
 * startup.
 *
 * <p>The shared plumbing behind the web access log and the player access log:
 * appends happen off the caller's thread, the on-disk file survives a restart,
 * and old days are deleted lazily when the date rolls over.
 *
 * @param <T> the entry type; {@code encode}/{@code decode} convert to and from a
 *            single JSON line
 */
final class JsonlRing<T> {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

	private final int max;
	private final Path dir;
	private final String prefix;
	private final int retentionDays;
	private final Function<T, String> encode;
	private final Function<String, T> decode;
	private final Object lock = new Object();
	private final ArrayDeque<T> buffer = new ArrayDeque<>();
	private final ExecutorService io;
	private volatile LocalDate lastPrune = LocalDate.now();

	JsonlRing(Path dir, String prefix, int max, int retentionDays,
	          Function<T, String> encode, Function<String, T> decode) {
		this.dir = dir;
		this.prefix = prefix;
		this.max = Math.max(1, max);
		this.retentionDays = Math.max(1, retentionDays);
		this.encode = encode;
		this.decode = decode;
		this.io = Executors.newSingleThreadExecutor(Threads.named("timesmp-" + prefix + "-io"));
	}

	/** Records an entry (newest first) and appends it to today's file. */
	void add(T entry) {
		synchronized (lock) {
			buffer.addFirst(entry);
			while (buffer.size() > max) buffer.removeLast();
		}
		persist(entry);
	}

	/** A newest-first copy of the current ring. */
	List<T> snapshot() {
		synchronized (lock) {
			return new ArrayList<>(buffer);
		}
	}

	int size() {
		synchronized (lock) {
			return buffer.size();
		}
	}

	/** Loads the newest file (up to {@link #max} lines) into the ring. */
	void loadRecent() {
		if (dir == null) return;
		List<String> lines = readNewest(dir);
		if (lines == null) return;
		int from = Math.max(0, lines.size() - max);
		// The file is oldest-first; walk it backwards so the ring stays newest-first.
		for (int i = lines.size() - 1; i >= from; i--) {
			T entry = decode.apply(lines.get(i));
			if (entry == null) continue;
			synchronized (lock) {
				buffer.addLast(entry);
			}
		}
	}

	private List<String> readNewest(Path directory) {
		Path newest = null;
		try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, prefix + "-*.jsonl")) {
			for (Path file : files) {
				String name = file.getFileName().toString();
				if (newest == null || name.compareTo(newest.getFileName().toString()) > 0) newest = file;
			}
		} catch (Exception e) {
			return null;
		}
		if (newest == null) return null;
		try {
			return Files.readAllLines(newest, StandardCharsets.UTF_8);
		} catch (Exception e) {
			return null;
		}
	}

	private void persist(T entry) {
		if (dir == null) return;
		LocalDate day = LocalDate.now();
		final boolean prune = !day.equals(lastPrune);
		lastPrune = day;
		Path file = dir.resolve(prefix + "-" + day.format(DATE) + ".jsonl");
		String line = encode.apply(entry);
		if (line == null) return;
		io.execute(() -> {
			try {
				Files.createDirectories(dir);
				Files.writeString(file, line + "\n", StandardCharsets.UTF_8,
						StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			} catch (Exception e) {
				ClaimMap.LOGGER.debug("[status] {} log append failed: {}", prefix, e.getMessage());
			}
			if (prune) pruneOld();
		});
	}

	private void pruneOld() {
		LocalDate cutoff = LocalDate.now().minusDays(retentionDays);
		try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, prefix + "-*.jsonl")) {
			for (Path file : files) {
				String name = file.getFileName().toString();
				String date = name.substring(prefix.length() + 1, name.length() - ".jsonl".length());
				try {
					if (LocalDate.parse(date, DATE).isBefore(cutoff)) Files.deleteIfExists(file);
				} catch (Exception ignored) {
				}
			}
		} catch (Exception e) {
			ClaimMap.LOGGER.debug("[status] {} log prune failed: {}", prefix, e.getMessage());
		}
	}

	void shutdown() {
		io.shutdownNow();
	}

	/** Wraps a value in double quotes for CSV, doubling any embedded quotes. */
	static String csv(String value) {
		if (value == null) return "";
		return "\"" + value.replace("\"", "\"\"") + "\"";
	}
}
