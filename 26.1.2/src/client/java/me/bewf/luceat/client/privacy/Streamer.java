package me.bewf.luceat.client.privacy;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import me.bewf.luceat.client.config.LuceatConfig;

public final class Streamer {
	public enum Mode {
		AUTOMATIC,
		ON,
		OFF
	}

	public static final String HIDDEN_TEXT = "Location hidden because streamer mode is active.";

	private static final long SCAN_MILLIS = 10_000L;
	private static final Set<String> PROGRAMS = Set.of("obs", "obs64", "obs32", "obs-studio", "streamlabs", "streamlabs desktop", "streamlabs obs",
			"xsplit.core", "xsplit", "twitchstudio", "twitch studio", "prismlive", "prism live studio", "vmix", "vmix64", "lightstream");
	private static final AtomicBoolean SCANNING = new AtomicBoolean();
	private static volatile boolean found;
	private static volatile long scannedAt;

	private Streamer() {
	}

	public static boolean active() {
		return switch (LuceatConfig.get().streamerMode) {
			case ON -> true;
			case OFF -> false;
			case AUTOMATIC -> programRunning();
		};
	}

	public static void disable() {
		LuceatConfig.get().streamerMode = Mode.OFF;
		LuceatConfig.save();
	}

	private static boolean programRunning() {
		long now = System.currentTimeMillis();
		if (now - scannedAt > SCAN_MILLIS && SCANNING.compareAndSet(false, true)) {
			scannedAt = now;
			Thread worker = new Thread(() -> {
				try {
					found = ProcessHandle.allProcesses().anyMatch(process -> process.info().command().map(Streamer::known).orElse(false));
				} catch (RuntimeException ignored) {
				} finally {
					SCANNING.set(false);
				}
			}, "Luceat streamer check");
			worker.setDaemon(true);
			worker.start();
		}
		return found;
	}

	static boolean known(String command) {
		String name = command.substring(Math.max(command.lastIndexOf('/'), command.lastIndexOf('\\')) + 1).toLowerCase(Locale.ROOT);
		if (name.endsWith(".exe")) {
			name = name.substring(0, name.length() - 4);
		}
		return PROGRAMS.contains(name);
	}
}
