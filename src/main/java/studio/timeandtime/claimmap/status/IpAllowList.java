package studio.timeandtime.claimmap.status;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * A simple source-IP allow list built from comma-separated CIDRs, so the web
 * dashboard can stay reachable on the LAN even when a home router forwards its
 * port from the internet.
 *
 * <p>An empty spec means "allow everything" (the historical behaviour); any
 * non-empty spec denies every address that does not match one of its entries.
 * Addresses are matched on the raw bytes, so it never triggers DNS.
 */
final class IpAllowList {
	private static final class Cidr {
		final byte[] net;
		final int bits;

		Cidr(byte[] net, int bits) {
			this.net = net;
			this.bits = bits;
		}

		boolean matches(byte[] ip) {
			if (ip.length != net.length) return false;
			int full = bits / 8;
			int rem = bits % 8;
			for (int i = 0; i < full && i < ip.length; i++) {
				if (ip[i] != net[i]) return false;
			}
			if (rem > 0 && full < ip.length) {
				int mask = (0xFF << (8 - rem)) & 0xFF;
				if ((ip[full] & mask) != (net[full] & mask)) return false;
			}
			return true;
		}
	}

	private final List<Cidr> cidrs;
	private final boolean allowAll;

	private IpAllowList(List<Cidr> cidrs, boolean allowAll) {
		this.cidrs = cidrs;
		this.allowAll = allowAll;
	}

	/** Parses {@code "10.0.0.0/8, 192.168.1.5, ::1/128"}; blank means allow-all. */
	static IpAllowList parse(String spec) {
		List<Cidr> list = new ArrayList<>();
		if (spec != null) {
			for (String token : spec.split(",")) {
				String t = token.trim();
				if (t.isEmpty()) continue;
				Cidr cidr = parseOne(t);
				if (cidr != null) list.add(cidr);
			}
		}
		return new IpAllowList(list, list.isEmpty());
	}

	private static Cidr parseOne(String token) {
		try {
			String host = token;
			int bits = -1;
			int slash = token.indexOf('/');
			if (slash >= 0) {
				host = token.substring(0, slash).trim();
				try {
					bits = Integer.parseInt(token.substring(slash + 1).trim());
				} catch (NumberFormatException e) {
					return null;
				}
			}
			byte[] net = InetAddress.getByName(host).getAddress();
			if (bits < 0) bits = net.length * 8;
			if (bits < 0 || bits > net.length * 8) return null;
			return new Cidr(net, bits);
		} catch (Exception e) {
			return null;
		}
	}

	/** True when {@code spec} is empty (no restriction configured). */
	boolean allowAll() {
		return allowAll;
	}

	/** True when {@code ip} is permitted. */
	boolean allows(String ip) {
		if (allowAll) return true;
		if (ip == null || ip.isEmpty() || "unknown".equals(ip)) return false;
		byte[] addr;
		try {
			addr = InetAddress.getByName(ip).getAddress();
		} catch (Exception e) {
			return false;
		}
		for (Cidr cidr : cidrs) {
			if (cidr.matches(addr)) return true;
		}
		return false;
	}
}
