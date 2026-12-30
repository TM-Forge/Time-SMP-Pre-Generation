package studio.timeandtime.pregen;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * Fast direct checker for existing chunks in Minecraft .mca region files.
 * Reads the 4KB header sector without loading the chunk into memory or triggering worldgen.
 *
 * <p>It can also read the chunk's generation {@code Status} straight from the
 * region file so a pregen run can spot chunks that were saved mid-generation
 * (a force-close / crash during worldgen leaves {@code Status != minecraft:full}).
 * Those chunks are air/void in the world until a player walks near them; the
 * pregen must treat them as "needs work" and load them again so the game
 * finishes their generation pipeline.
 */
public final class RegionChunkChecker {
	private static final Map<String, Boolean> REGION_FILE_EXIST_CACHE = new ConcurrentHashMap<>();

	/** Chunk NBT root entries that hold the generation status. */
	private static final byte[] STATUS_NEEDLE = {
			0x08, 0x00, 0x06, 'S', 't', 'a', 't', 'u', 's'
	};
	private static final Set<String> KNOWN_STATUSES = Set.of(
			"minecraft:empty",
			"minecraft:structure_starts",
			"minecraft:structure_references",
			"minecraft:biomes",
			"minecraft:terrain",
			"minecraft:noise",
			"minecraft:surface",
			"minecraft:carvers",
			"minecraft:features",
			"minecraft:initialize_light",
			"minecraft:light",
			"minecraft:spawn",
			"minecraft:heightmaps",
			"minecraft:full");

	private RegionChunkChecker() {}

	/**
	 * Checks if a chunk at (cx, cz) has already been generated and saved to disk.
	 */
	public static boolean doesChunkExist(File dimensionDir, int cx, int cz) {
		int rx = cx >> 5;
		int rz = cz >> 5;
		File regionDir = new File(dimensionDir, "region");
		File regionFile = new File(regionDir, "r." + rx + "." + rz + ".mca");

		if (!regionFile.exists() || regionFile.length() < 4096) {
			return false;
		}

		int localX = cx & 31;
		int localZ = cz & 31;
		long headerOffset = 4L * ((localX & 31) + (localZ & 31) * 32);

		try (RandomAccessFile raf = new RandomAccessFile(regionFile, "r")) {
			raf.seek(headerOffset);
			int b0 = raf.read();
			int b1 = raf.read();
			int b2 = raf.read();
			int sectorCount = raf.read();
			if (b0 < 0 || b1 < 0 || b2 < 0 || sectorCount < 0) {
				return false;
			}
			int offset = (b0 << 16) | (b1 << 8) | b2;
			return offset != 0 && sectorCount != 0;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * Returns the packed chunk positions (see {@link #packChunkPos(int, int)})
	 * inside the inclusive chunk square that are saved on disk with a status
	 * other than {@code minecraft:full} — i.e. chunks that were cut off in the
	 * middle of worldgen. An empty set means nothing needs repair.
	 *
	 * <p>Each region file in range is read once and its existing chunks are
	 * inflated just far enough to read the {@code Status} field, so the scan is
	 * bounded by the disk I/O of the covered region files only.
	 */
	public static Set<Long> findIncompleteChunks(File dimensionDir, int minCx, int maxCx, int minCz, int maxCz) {
		Set<Long> out = new HashSet<>();
		if (dimensionDir == null) return out;
		File regionDir = new File(dimensionDir, "region");
		if (!regionDir.isDirectory()) return out;

		int rxMin = minCx >> 5;
		int rxMax = maxCx >> 5;
		int rzMin = minCz >> 5;
		int rzMax = maxCz >> 5;

		List<File> regions = new ArrayList<>();
		for (int rx = rxMin; rx <= rxMax; rx++) {
			for (int rz = rzMin; rz <= rzMax; rz++) {
				File f = new File(regionDir, "r." + rx + "." + rz + ".mca");
				if (f.isFile() && f.length() >= 8192) regions.add(f);
			}
		}
		if (regions.isEmpty()) return out;

		// Scan region files in parallel: each one is independent and the bulk of
		// the cost is zlib inflation on the shared ForkJoin pool.
		List<Set<Long>> parts = regions.parallelStream()
				.map(f -> scanRegionFile(f, minCx, maxCx, minCz, maxCz))
				.collect(Collectors.toList());
		for (Set<Long> p : parts) out.addAll(p);
		return out;
	}

	/** Packs a chunk coordinate pair into a long key (no dependencies on MC classes). */
	public static long packChunkPos(int cx, int cz) {
		return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
	}

	private static Set<Long> scanRegionFile(File regionFile, int minCx, int maxCx, int minCz, int maxCz) {
		Set<Long> incomplete = new HashSet<>();
		byte[] data;
		try {
			data = java.nio.file.Files.readAllBytes(regionFile.toPath());
		} catch (Exception e) {
			return incomplete;
		}
		if (data.length < 8192) return incomplete;

		String name = regionFile.getName();
		String[] bits = name.split("\\.");
		int rx;
		int rz;
		try {
			rx = Integer.parseInt(bits[1]);
			rz = Integer.parseInt(bits[2]);
		} catch (Exception e) {
			return incomplete;
		}

		for (int i = 0; i < 1024; i++) {
			int p = i * 4;
			int off = ((data[p] & 0xFF) << 16) | ((data[p + 1] & 0xFF) << 8) | (data[p + 2] & 0xFF);
			if (off == 0) continue;
			int cx = (rx << 5) + (i & 31);
			int cz = (rz << 5) + (i >> 5);
			if (cx < minCx || cx > maxCx || cz < minCz || cz > maxCz) continue;

			int pos = off * 4096;
			if (pos + 5 > data.length) continue;
			long len = ((long) (data[pos] & 0xFF) << 24) | ((data[pos + 1] & 0xFF) << 16)
					| ((data[pos + 2] & 0xFF) << 8) | (data[pos + 3] & 0xFF);
			if (len < 2 || len > 64L * 1024L * 1024L) continue;
			if (pos + 4 + len > data.length) continue;
			int comp = data[pos + 4] & 0xFF;
			int payloadLen = (int) (len - 1);

			String status = readStatus(data, pos + 5, payloadLen, comp);
			if (status != null && !"minecraft:full".equals(status)) {
				incomplete.add(packChunkPos(cx, cz));
			}
		}
		return incomplete;
	}

	/** Inflates the chunk payload and returns its Status string, or null on any failure. */
	private static String readStatus(byte[] data, int off, int len, int comp) {
		byte[] raw;
		try {
			if (comp == 3) {
				raw = new byte[len];
				System.arraycopy(data, off, raw, 0, len);
			} else if (comp == 2) {
				raw = inflate(data, off, len, false);
			} else if (comp == 1) {
				raw = inflate(data, off, len, true);
			} else {
				return null;
			}
		} catch (Exception e) {
			return null;
		}
		return findStatus(raw);
	}

	private static byte[] inflate(byte[] data, int off, int len, boolean gzip) throws Exception {
		if (gzip) {
			try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data, off, len))) {
				ByteArrayOutputStream out = new ByteArrayOutputStream(len * 4);
				byte[] buf = new byte[8192];
				int n;
				while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
				return out.toByteArray();
			}
		}
		Inflater inf = new Inflater();
		try {
			inf.setInput(data, off, len);
			ByteArrayOutputStream out = new ByteArrayOutputStream(len * 4);
			byte[] buf = new byte[8192];
			while (!inf.finished()) {
				int n = inf.inflate(buf);
				if (n == 0) {
					if (inf.needsInput() || inf.needsDictionary()) break;
				} else {
					out.write(buf, 0, n);
				}
			}
			return out.toByteArray();
		} finally {
			inf.end();
		}
	}

	/**
	 * Finds the {@code Status} TAG_String value in a chunk's NBT byte array.
	 * Matches the root-compound pattern {@code TAG_String "Status"} and only
	 * accepts values that look like a known Minecraft chunk status.
	 */
	private static String findStatus(byte[] buf) {
		int limit = buf.length - STATUS_NEEDLE.length - 3;
		for (int i = 0; i <= limit; i++) {
			if (buf[i] != STATUS_NEEDLE[0]) continue;
			boolean match = true;
			for (int k = 1; k < STATUS_NEEDLE.length; k++) {
				if (buf[i + k] != STATUS_NEEDLE[k]) { match = false; break; }
			}
			if (!match) continue;
			int vlen = ((buf[i + 9] & 0xFF) << 8) | (buf[i + 10] & 0xFF);
			if (vlen <= 0 || vlen > 48 || i + 11 + vlen > buf.length) continue;
			String val = new String(buf, i + 11, vlen, StandardCharsets.US_ASCII);
			if (KNOWN_STATUSES.contains(val)) return val;
		}
		return null;
	}
}
