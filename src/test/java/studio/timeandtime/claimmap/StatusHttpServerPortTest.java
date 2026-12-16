package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import studio.timeandtime.claimmap.status.StatusHttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dashboard port lives in the config file, but the socket is only created
 * once at server start. Changing {@code statusWebPort} and running
 * {@code /timesmp reload} used to leave the old port serving traffic forever,
 * so these tests pin the move to the new port.
 */
class StatusHttpServerPortTest {

	@TempDir
	java.nio.file.Path tmp;

	private static int freePort() throws IOException {
		try (ServerSocket s = new ServerSocket(0)) {
			s.setReuseAddress(true);
			return s.getLocalPort();
		}
	}

	private static boolean listening(int port) {
		try (Socket s = new Socket()) {
			s.connect(new InetSocketAddress("127.0.0.1", port), 400);
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	private static ClaimMapConfig config(java.nio.file.Path dir, int port) {
		ClaimMapConfig cfg = new ClaimMapConfig(dir.resolve("timesmp.properties"));
		cfg.statusWebEnabled = true;
		cfg.statusWebBind = "127.0.0.1";
		cfg.statusWebPort = port;
		return cfg;
	}

	@Test
	void reloadMovesTheDashboardToTheNewPort() throws Exception {
		int first = freePort();
		int second = freePort();
		if (second == first) return; // the OS handed back the same port; nothing to move

		ClaimMapConfig cfg = config(tmp, first);
		StatusHttpServer server = new StatusHttpServer(cfg, null, null, null, null);
		try {
			server.start();
			assertTrue(listening(first), "dashboard should listen on the configured port");

			cfg.statusWebPort = second;
			server.restartIfChanged();

			assertTrue(listening(second), "reload should move the dashboard to the new port");
			assertFalse(listening(first), "the old port must be released");
		} finally {
			server.stop();
		}
	}

	@Test
	void reloadWithTheSamePortKeepsTheSameSocket() throws Exception {
		int port = freePort();
		ClaimMapConfig cfg = config(tmp, port);
		StatusHttpServer server = new StatusHttpServer(cfg, null, null, null, null);
		try {
			server.start();
			server.restartIfChanged();
			assertTrue(listening(port), "an unchanged port must keep serving");
		} finally {
			server.stop();
		}
	}

	@Test
	void disablingInConfigStopsTheDashboardOnReload() throws Exception {
		int port = freePort();
		ClaimMapConfig cfg = config(tmp, port);
		StatusHttpServer server = new StatusHttpServer(cfg, null, null, null, null);
		try {
			server.start();
			cfg.statusWebEnabled = false;
			server.restartIfChanged();
			assertFalse(listening(port), "statusWebEnabled=false must close the socket");
		} finally {
			server.stop();
		}
	}
}
