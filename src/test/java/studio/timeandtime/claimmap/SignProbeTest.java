package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;
import studio.timeandtime.claimmap.anticheat.SignProbe;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SignProbeTest {

	private static SignProbe.Pending pending(String... keys) {
		return new SignProbe.Pending(new net.minecraft.core.BlockPos(1, 2, 3),
				"ab12cd34", List.of(keys), 0L);
	}

	@Test
	void vanillaEchoOfTheRawKeyIsClean() {
		// A client without the mod cannot resolve the keybind and sends it back
		// exactly as it was asked.
		assertEquals(SignProbe.Reply.CLEAN,
				SignProbe.evaluateLine("key.freecam.toggle", "key.freecam.toggle"));
		// Some patched clients pad the echo by one character — still clean.
		assertEquals(SignProbe.Reply.CLEAN,
				SignProbe.evaluateLine("key.freecam.toggle", "key.freecam.toggleX"));
		// A blanked-out reply proves nothing, so it is never a hit.
		assertEquals(SignProbe.Reply.CLEAN, SignProbe.evaluateLine("key.freecam.toggle", ""));
		assertEquals(SignProbe.Reply.CLEAN, SignProbe.evaluateLine("key.freecam.toggle", "   "));
		assertEquals(SignProbe.Reply.CLEAN, SignProbe.evaluateLine("key.freecam.toggle", null));
	}

	@Test
	void aResolvedKeybindNameIsAHit() {
		// The mod registered the keybind, so the client answers with the bound
		// key instead of the raw id.
		assertEquals(SignProbe.Reply.HIT,
				SignProbe.evaluateLine("key.freecam.toggle", "Right Shift"));
		assertEquals(SignProbe.Reply.HIT,
				SignProbe.evaluateLine("key.meteor-client.open-gui", "พิมพ์ใหญ่ R"));
	}

	@Test
	void replyMustCarryTheNonceOfItsOwnProbe() {
		SignProbe.Pending probe = pending("key.freecam.toggle");
		// Correct nonce, resolved key: hit.
		assertEquals(SignProbe.Reply.HIT, SignProbe.match(probe,
				List.of("Right Shift", "", "", "ab12cd34")));
		// Correct nonce, raw key echo on every line: clean.
		assertEquals(SignProbe.Reply.CLEAN, SignProbe.match(probe,
				List.of("key.freecam.toggle", "", "", "ab12cd34")));
		// A reply to a different probe (stale or foreign) is never read.
		assertEquals(SignProbe.Reply.UNMATCHED, SignProbe.match(probe,
				List.of("Right Shift", "", "", "ffffffff")));
		// Too few lines is malformed, not evidence.
		assertEquals(SignProbe.Reply.UNMATCHED, SignProbe.match(probe,
				List.of("Right Shift", "", "")));
		assertEquals(SignProbe.Reply.UNMATCHED, SignProbe.match(null,
				List.of("Right Shift", "", "", "ab12cd34")));
	}

	@Test
	void oneResolvedLineOutOfThreeIsEnough() {
		SignProbe.Pending probe = pending("key.freecam.toggle", "key.freecam.config.open",
				"key.meteor-client.open-gui");
		assertEquals(SignProbe.Reply.HIT, SignProbe.match(probe,
				List.of("key.freecam.toggle", "key.freecam.config.open", "F6", "ab12cd34")));
	}

	@Test
	void parseKeysSplitsTrimsAndDeduplicates() {
		assertEquals(List.of(), SignProbe.parseKeys(null));
		assertEquals(List.of(), SignProbe.parseKeys("  "));
		assertEquals(List.of("key.a"), SignProbe.parseKeys("key.a"));
		assertEquals(List.of("key.a", "key.b"),
				SignProbe.parseKeys(" key.a , key.b ,,key.a,"));
	}

	@Test
	void batchesCoverEveryConfiguredKeyOnTheFirstProbe() {
		// Eight keys (the shipped default) split into three signs: the first
		// probe asks all of them instead of rotating a third per cycle.
		List<String> keys = List.of("a", "b", "c", "d", "e", "f", "g", "h");
		List<List<String>> batches = SignProbe.batches(keys, SignProbe.KEY_LINES);
		assertEquals(3, batches.size());
		assertEquals(List.of("a", "b", "c"), batches.get(0));
		assertEquals(List.of("d", "e", "f"), batches.get(1));
		assertEquals(List.of("g", "h"), batches.get(2));
		// Flattening the batches reproduces the key list exactly: no key is
		// dropped, duplicated or reordered.
		assertEquals(keys, batches.stream().flatMap(List::stream).toList());
		// A partial final batch and degenerate inputs.
		assertEquals(List.of(List.of("a", "b")), SignProbe.batches(List.of("a", "b"), 3));
		assertEquals(List.of(), SignProbe.batches(List.of(), 3));
	}
}
