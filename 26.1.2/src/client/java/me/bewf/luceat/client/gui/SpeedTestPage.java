package me.bewf.luceat.client.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import me.bewf.luceat.client.compat.RenderBackend;
import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.gui.glass.Glass;
import me.bewf.luceat.client.gui.glass.Icons;
import me.bewf.luceat.client.gui.glass.Paint;
import me.bewf.luceat.client.gui.glass.Pane;
import me.bewf.luceat.client.gui.glass.Surface;
import me.bewf.luceat.client.gui.glass.Texts;
import me.bewf.luceat.client.gui.setting.Cost;
import me.bewf.luceat.client.gui.setting.LuceatSettings;
import me.bewf.luceat.client.gui.setting.Setting;
import me.bewf.luceat.client.light.Stats;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class SpeedTestPage {
	private record Row(String label, String section, float millis, float percent, boolean rebuilds, String shares, float cpu, boolean unsure, boolean above) {
		String detail() {
			List<String> parts = new ArrayList<>();
			if (unsure) {
				parts.add("within noise");
			}
			if (above) {
				parts.add("bigger than the whole mod");
			}
			if (cpu >= 0.05F) {
				parts.add(String.format(Locale.ROOT, "CPU %.2f ms", cpu));
			}
			if (rebuilds && percent >= 2.5F) {
				parts.add("rebuilds shadows");
			}
			if (shares != null) {
				parts.add(shares);
			}
			return String.join(", ", parts);
		}
	}

	private static final Surface.Role BODY = Surface.Role.BODY;
	private static final Surface.Role TITLE = Surface.Role.TITLE;
	private static final Surface.Role HEADING = Surface.Role.HEADING;
	private static final int ROW = 32;

	private static List<Row> last = List.of();
	private static Row lastMod;
	private static String stoppedNote = "";
	private static float[] lastStages;
	private static double lastNoise;
	private static double lastDrift;
	private static boolean lastChecked;

	private final PerfTest perf = new PerfTest();
	private final List<String> skipped = new ArrayList<>();
	private final Pane pane = new Pane();
	private final List<Setting> queue = new ArrayList<>();
	private final List<Setting> all = new ArrayList<>();
	private boolean running;
	private int total;
	private String note = "";
	private float scroll;
	private float scrollGoal;
	private int contentHeight;
	private int viewHeight;
	private int listTop;
	private int listBottom;
	private int barX;
	private boolean barDrag;
	private int barGrab;
	private int barThumbTop;
	private int barThumbHeight;
	private double fps;
	private long lastFrame;
	private int seenFrames;
	private long clockSeen;
	private int signature;
	private int[] startBox = new int[4];
	private int[] copyBox = new int[4];
	private int[] skippedBox = new int[4];
	private long copiedUntil;

	public void tick() {
		if (!running || perf.running()) {
			return;
		}
		next();
	}

	public void close() {
		if (running) {
			stoppedNote = "The test stopped because you left this page. Your settings are back to normal.";
		}
		stop();
		pane.release();
	}

	private void begin() {
		if (running) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			note = "Open a world first, then run the test.";
			return;
		}
		if (minecraft.options.enableVsync().get()) {
			note = "Turn VSync off in the video settings first. With it on, small changes don't show.";
			return;
		}
		all.clear();
		queue.clear();
		for (Setting setting : LuceatSettings.create()) {
			if (setting.testable()) {
				all.add(setting);
				queue.add(setting);
			}
		}
		queue.sort(Comparator.comparing((Setting setting) -> !setting.id().equals("Luceat")));
		all.stream().filter(setting -> setting.id().equals("Luceat")).findFirst().ifPresent(setting -> {
			if (queue.size() > 1) {
				queue.add(setting);
			}
		});
		perf.forget();
		skipped.clear();
		total = queue.size();
		note = "";
		stoppedNote = "";
		running = total > 0;
		scroll = 0.0F;
		scrollGoal = 0.0F;
		if (!running) {
			note = "Nothing to test.";
		}
	}

	private void next() {
		if (queue.isEmpty()) {
			finish();
			return;
		}
		while (!queue.isEmpty()) {
			Setting setting = queue.remove(0);
			perf.checking(queue.isEmpty() && total > 1 && setting.id().equals("Luceat"));
			perf.start(setting);
			if (perf.running()) {
				return;
			}
			if (!perf.skippable()) {
				String reason = perf.note();
				note = reason.isEmpty() ? "The test could not start." : reason;
				stop();
				return;
			}
			skipped.add(setting.label());
			total--;
		}
		finish();
	}

	private void stop() {
		try {
			perf.cancel();
		} finally {
			queue.clear();
			running = false;
		}
	}

	private void finish() {
		running = false;
		last = settingRows();
		lastMod = modRow();
		lastStages = perf.stages();
		lastNoise = perf.noiseFloor();
		lastChecked = perf.baselineChecked();
		lastDrift = perf.baselineDrift();
		note = skipped.isEmpty() ? "" : "Skipped: " + String.join(", ", skipped);
	}

	private Row modRow() {
		for (Setting setting : all) {
			PerfTest.Result result = perf.result(setting);
			if (result != null && setting.id().equals("Luceat")) {
				return new Row("Luceat", setting.section(), result.millis(), result.percent(), false, null, result.cpu(), false, false);
			}
		}
		return null;
	}

	private List<Row> settingRows() {
		List<Row> rows = new ArrayList<>();
		Row whole = modRow();
		float wholeMillis = whole == null ? Float.MAX_VALUE : whole.millis() * 1.05F;
		for (Setting setting : all) {
			PerfTest.Result result = perf.result(setting);
			if (result != null && !setting.id().equals("Luceat")) {
				boolean above = result.millis() > wholeMillis && result.percent() >= 2.5F;
				rows.add(new Row(setting.label(), setting.section(), result.millis(), result.percent(), setting.rebuildsShadows(), null, result.cpu(), result.unsure(), above));
			}
		}
		rows.sort(Comparator.comparingDouble((Row row) -> row.percent()).reversed());
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			if (row.percent() < 2.5F) {
				continue;
			}
			Row closest = null;
			for (Row other : rows) {
				if (other != row && other.millis() < row.millis() && other.millis() >= row.millis() * 0.6F) {
					closest = other;
					break;
				}
			}
			if (closest != null) {
				rows.set(i, new Row(row.label(), row.section(), row.millis(), row.percent(), row.rebuilds(), "Shares its cost with " + closest.label(), row.cpu(), row.unsure(), row.above()));
			}
		}
		return rows;
	}

	private List<Row> rows() {
		return running ? settingRows() : last;
	}

	private Row mod() {
		return running ? modRow() : lastMod;
	}

	public boolean click(double mx, double my, int button) {
		if (button != 0) {
			return false;
		}
		if (inside(mx, my, startBox)) {
			if (running) {
				stop();
			} else {
				begin();
			}
			return true;
		}
		if (!running && !last.isEmpty() && inside(mx, my, copyBox)) {
			Minecraft.getInstance().keyboardHandler.setClipboard(plainReport());
			copiedUntil = System.currentTimeMillis() + 2200L;
			return true;
		}
		int max = Math.max(0, contentHeight - viewHeight);
		if (max > 0 && mx >= barX - 4 && mx <= barX + 10 && my >= listTop && my <= listBottom) {
			if (my >= barThumbTop && my <= barThumbTop + barThumbHeight) {
				barGrab = (int) (my - barThumbTop);
			} else {
				barGrab = barThumbHeight / 2;
				dragBar(my);
			}
			barDrag = true;
			return true;
		}
		return false;
	}

	public boolean drag(double my) {
		if (!barDrag) {
			return false;
		}
		dragBar(my);
		return true;
	}

	public boolean release() {
		boolean was = barDrag;
		barDrag = false;
		return was;
	}

	private void dragBar(double my) {
		int max = Math.max(0, contentHeight - viewHeight);
		int span = Math.max(1, listBottom - listTop - barThumbHeight);
		float fraction = (float) ((my - barGrab - listTop) / span);
		scrollGoal = Math.max(0.0F, Math.min(1.0F, fraction)) * max;
		scroll = scrollGoal;
	}

	private static boolean inside(double mx, double my, int[] box) {
		return mx >= box[0] && mx < box[2] && my >= box[1] && my < box[3];
	}

	public boolean scroll(double mx, double my, double amount) {
		int max = Math.max(0, contentHeight - viewHeight);
		scrollGoal = Math.max(0.0F, Math.min(max, scrollGoal - (float) amount * 34.0F));
		return true;
	}

	public void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {
		if (running) {
			perf.frame();
		}
		long now = System.nanoTime();
		int clock = me.bewf.luceat.client.light.FrameClock.count();
		if (clock != seenFrames) {
			seenFrames = clock;
			clockSeen = now;
			double instant = 1000.0 / Math.max(0.01, me.bewf.luceat.client.light.FrameClock.millis());
			fps = fps == 0.0 ? instant : fps + (instant - fps) * 0.25;
		} else if (now - clockSeen > 500_000_000L && lastFrame != 0L) {
			double instant = 1.0E9 / Math.max(1L, now - lastFrame);
			fps = fps == 0.0 ? instant : fps + (instant - fps) * 0.1;
		}
		lastFrame = now;

		float gap = scrollGoal - scroll;
		boolean easing = Math.abs(gap) >= 0.4F;
		scroll = easing ? scroll + gap * (1.0F - (float) Math.pow(0.5, 0.016 / 0.045)) : scrollGoal;

		List<Row> rows = rows();
		Row mod = mod();
		boolean copied = System.currentTimeMillis() < copiedUntil;
		int gs = GuiFit.raster();
		int sig = Objects.hash(x, y, w, h, gs, running, perf.progress(), queue.size(), rows.size(), mod == null ? 0 : mod.millis(), rows.isEmpty() ? 0 : rows.get(0).millis(), Math.round(scroll), (int) (fps / 4), note, copied,
			inside(mouseX, mouseY, startBox), inside(mouseX, mouseY, copyBox), inside(mouseX, mouseY, skippedBox), barDrag, perf.target() == null ? "" : perf.target().id());
		if (sig != signature || !pane.matches(x, y, w, h, gs)) {
			signature = sig;
			pane.begin(x, y, w, h, gs);
			paint(pane, x, y, w, h, mouseX, mouseY, rows, mod, copied);
			pane.finish();
		}
		pane.draw(g);
	}

	private void paint(Surface s, int x, int y, int w, int h, int mouseX, int mouseY, List<Row> rows, Row mod, boolean copied) {
		int x0 = x + 4;
		int x1 = x + w - 16;
		int y0 = y + 2;
		s.text(HEADING, "Speed test", x0, y0 + 8, Glass.TEXT);

		String startLabel = running ? "Stop" : "Start";
		int startW = Texts.width(BODY, startLabel) + 44;
		startBox = new int[] {x1 - startW, y0, x1, y0 + 26};
		boolean startOver = inside(mouseX, mouseY, startBox);
		Glass.button(s, startBox[0], startBox[1], startBox[2], startBox[3], !running, startOver ? 1.0F : 0.0F, 0.0F);
		Icons.draw(s, startBox[0] + 13, startBox[1] + 8, running ? Icons.CLOSE : Icons.BOLT, running ? Glass.TEXT : Glass.INK);
		s.text(BODY, startLabel, startBox[0] + 30, startBox[1] + 9, running ? Glass.TEXT : Glass.INK);

		boolean canCopy = !running && !last.isEmpty();
		String copyLabel = copied ? "Copied" : "Copy results";
		int copyW = Texts.width(BODY, "Copy results") + 44;
		copyBox = canCopy ? new int[] {startBox[0] - 8 - copyW, y0, startBox[0] - 8, y0 + 26} : new int[4];
		if (canCopy) {
			boolean over = inside(mouseX, mouseY, copyBox);
			Glass.button(s, copyBox[0], copyBox[1], copyBox[2], copyBox[3], false, over ? 1.0F : 0.0F, 0.0F);
			Icons.draw(s, copyBox[0] + 13, copyBox[1] + 8, copied ? Icons.CHECK : Icons.COPY, copied ? Glass.GOOD : Glass.SOFT);
			s.text(BODY, copyLabel, copyBox[0] + 30, copyBox[1] + 9, copied ? Glass.GOOD : Glass.TEXT);
		}

		skippedBox = new int[4];
		int ty = y0 + 36;
		String hardware = RenderBackend.kind().label() + ", " + Runtime.getRuntime().availableProcessors() + " threads, " + String.format(Locale.ROOT, "%.0f fps", fps);
		s.text(BODY, hardware, x0, ty, Glass.MUTED);
		ty += 16;
		for (String line : Glass.wrap(s, BODY, "Toggles settings to find which costs the most frame time. Stand where you're lagging and click start. Your settings will return after the speed test.", x1 - x0, 3)) {
			s.text(BODY, line, x0, ty, Glass.SOFT);
			ty += 11;
		}
		ty += 6;

		if (running) {
			int done = total - queue.size() - (perf.running() ? 1 : 0);
			float inside = perf.progress() / 100.0F;
			float share = (Math.max(0, done) + (perf.running() ? inside : 0.0F)) / Math.max(1, total);
			Glass.slider(s, x0 + 4, ty + 5, x1 - 4, Math.min(1.0F, share), 0.0F, 0.0F);
			String name = perf.target() == null ? "" : perf.target().label();
			s.text(BODY, "Testing " + name, x0, ty + 16, Glass.MUTED);
			ty += 34;
		} else if (!note.isEmpty()) {
			String shownNote = Glass.fit(s, BODY, note, x1 - x0);
			s.text(BODY, shownNote, x0, ty, Glass.WARN);
			skippedBox = note.startsWith("Skipped:") ? new int[] {x0, ty - 2, x0 + Texts.width(BODY, shownNote), ty + 12} : new int[4];
			ty += 18;
		} else if (!stoppedNote.isEmpty()) {
			s.text(BODY, Glass.fit(s, BODY, stoppedNote, x1 - x0), x0, ty, Glass.WARN);
			ty += 18;
		}

		if (mod != null) {
			s.text(TITLE, "Whole mod", x0, ty, Glass.TEXT);
			Cost cost = Cost.fromShare(mod.percent());
			String value = String.format(Locale.ROOT, "%.2f ms per frame, %.1f%% of a frame", mod.millis(), mod.percent());
			Glass.right(s, BODY, value, x1, ty + 2, Glass.TEXT);
			int bx0 = x0 + 56;
			int bx1 = x1;
			int by = ty + 22;
			Paint.round(s, bx0, by, bx1, by + 6, 3, Paint.argb(255, 30, 24, 52));
			int fx = bx0 + Math.round((bx1 - bx0) * Math.max(0.0F, Math.min(1.0F, mod.percent() / 30.0F)));
			if (fx > bx0 + 6) {
				Paint.round(s, bx0, by, fx, by + 6, 3, cost.colour());
			}
			Glass.right(s, BODY, cost.label(), bx0 - 10, by - 3, cost.colour());
			ty += 44;
			String cpuText = stageLine(running ? perf.stages() : lastStages, 3);
			if (cpuText != null) {
				s.text(BODY, Glass.fit(s, BODY, cpuText, x1 - x0), x0, ty - 6, Glass.MUTED);
				ty += 14;
			}
			if (!running) {
				boolean moved = lastChecked && Math.abs(lastDrift) > 0.15;
				s.text(BODY, Glass.fit(s, BODY, trustLine(), x1 - x0), x0, ty - 6, moved ? Glass.WARN : Glass.MUTED);
				ty += 14;
			}
			ty += 4;
		}

		if (!running && !rows.isEmpty() && rows.get(0).percent() >= 2.5F) {
			for (String line : Glass.wrap(s, BODY, "List is sorted from highest cost. Disable or lower the settings near the top for better performance.", x1 - x0, 2)) {
				s.text(BODY, line, x0, ty, Glass.GOOD);
				ty += 12;
			}
			ty += 6;
		}

		listTop = ty;
		listBottom = y + h;
		viewHeight = Math.max(0, listBottom - listTop);
		if (rows.isEmpty()) {
			s.text(BODY, running ? "Measuring..." : "No results yet. Press Start.", x0, ty + 4, Glass.MUTED);
			contentHeight = 0;
			barX = x1 + 2;
			return;
		}
		float top = Math.max(0.01F, rows.get(0).percent());
		contentHeight = rows.size() * ROW;
		int max = Math.max(0, contentHeight - viewHeight);
		scrollGoal = Math.min(scrollGoal, max);
		scroll = Math.min(scroll, max);
		s.clip(x, listTop, x + w, listBottom);
		int valueWidth = Texts.width(BODY, "00.00 ms  00.0%") + 4;
		int labelWidth = Math.min(150, (x1 - x0) / 3);
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			int ry = listTop + i * ROW - Math.round(scroll);
			if (ry + ROW < listTop || ry > listBottom) {
				continue;
			}
			boolean hot = i < 3 && row.percent() >= 2.5F;
			Paint.vertical(s, x0, ry + ROW - 3, x1, ry + ROW - 2, 0, Paint.argb(26, 205, 187, 255), Paint.argb(26, 205, 187, 255));
			int cy = ry + 12;
			String label = row.label();
			s.text(BODY, Glass.fit(s, BODY, label, labelWidth), x0 + 4, cy - 4, hot ? Glass.TEXT : Glass.SOFT);
			String detail = row.detail();
			if (!detail.isEmpty()) {
				s.text(Surface.Role.SMALL, Glass.fit(s, Surface.Role.SMALL, detail, labelWidth + 40), x0 + 4, ry + 19, row.unsure() || row.above() ? Glass.WARN : Glass.MUTED);
			}
			int bx0 = x0 + 4 + labelWidth + 10;
			int bx1 = x1 - valueWidth - 12;
			if (bx1 > bx0 + 10) {
				Paint.round(s, bx0, cy - 3, bx1, cy + 3, 3, Paint.argb(255, 30, 24, 52));
				int fx = bx0 + Math.round((bx1 - bx0) * Math.max(0.0F, Math.min(1.0F, row.percent() / top)));
				if (fx > bx0 + 6) {
					Paint.round(s, bx0, cy - 3, fx, cy + 3, 3, Cost.fromShare(row.percent()).colour());
				}
			}
			String value = String.format(Locale.ROOT, "%.2f ms  %.1f%%", row.millis(), row.percent());
			Glass.right(s, BODY, value, x1 - 4, cy - 4, Glass.TEXT);
		}
		s.unclip();
		barX = x1 + 4;
		if (max > 0) {
			int track = listBottom - listTop;
			int thumb = Math.max(26, Math.round(track * (float) viewHeight / contentHeight));
			barThumbHeight = thumb;
			barThumbTop = listTop + Math.round((track - thumb) * (scroll / max));
			int half = barDrag ? 3 : 2;
			Paint.round(s, barX + 3 - half, barThumbTop, barX + 3 + half, barThumbTop + thumb, half, Paint.argb(barDrag ? 180 : 90, 205, 187, 255));
		}
		drawSkippedTip(s, x0, x1, mouseX, mouseY);
	}

	private void drawSkippedTip(Surface s, int x0, int x1, int mouseX, int mouseY) {
		if (!inside(mouseX, mouseY, skippedBox)) {
			return;
		}
		List<String> lines = Glass.wrap(s, BODY, "Left out of the test because the setting was off or this GPU does not support it.", Math.min(260, x1 - x0 - 24), 3);
		int w = 0;
		for (String line : lines) {
			w = Math.max(w, Texts.width(BODY, line));
		}
		int h = lines.size() * 12 + 16;
		int bx0 = Math.min(x1 - w - 24, Math.max(x0, skippedBox[0]));
		int by0 = skippedBox[3] + 6;
		s.veil(bx0 - 4, by0 - 4, bx0 + w + 28, by0 + h + 4);
		Paint.round(s, bx0, by0, bx0 + w + 24, by0 + h, 10, Paint.argb(250, 30, 21, 66));
		Paint.outline(s, bx0, by0, bx0 + w + 24, by0 + h, 10, Paint.argb(120, 226, 212, 255));
		int ty = by0 + 8;
		for (String line : lines) {
			s.text(BODY, line, bx0 + 12, ty, Glass.TEXT);
			ty += 12;
		}
	}

	private static String modLine() {
		return lastMod == null ? null : String.format(Locale.ROOT, "Whole mod: %.2f ms per frame, %.1f%% of a frame", lastMod.millis(), lastMod.percent());
	}

	private static String stageLine(float[] stages, int limit) {
		if (stages == null) {
			return null;
		}
		float sum = 0.0F;
		Integer[] order = new Integer[stages.length];
		for (int i = 0; i < stages.length; i++) {
			sum += stages[i];
			order[i] = i;
		}
		Arrays.sort(order, (a, b) -> Float.compare(stages[b], stages[a]));
		StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "CPU work %.2f ms per frame", sum));
		String joiner = ": ";
		for (int i = 0; i < Math.min(limit, order.length); i++) {
			if (stages[order[i]] < 0.01F) {
				break;
			}
			line.append(joiner).append(Stats.NAMES[order[i]]).append(String.format(Locale.ROOT, " %.2f", stages[order[i]]));
			joiner = ", ";
		}
		return line.toString();
	}

	private static String trustLine() {
		if (lastChecked && Math.abs(lastDrift) > 0.15) {
			return String.format(Locale.ROOT, "Frame time moved %.0f%% during the test, so small rows are unreliable. Run it again.", Math.abs(lastDrift) * 100.0);
		}
		return String.format(Locale.ROOT, "Noise about %.2f ms. Rows marked within noise are not reliable.", lastNoise);
	}

	private static String versionOf(String id) {
		return FabricLoader.getInstance().getModContainer(id).map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("not installed");
	}

	private static List<String> environmentLines() {
		Minecraft minecraft = Minecraft.getInstance();
		Options options = minecraft.options;
		LuceatConfig config = LuceatConfig.get();
		List<String> lines = new ArrayList<>();
		lines.add(String.format(Locale.ROOT, "Minecraft %s: render distance %d, simulation distance %d, max fps %d, vsync %s, GUI scale %d", versionOf("minecraft"), options.renderDistance().get(), options.simulationDistance().get(), options.framerateLimit().get(), options.enableVsync().get() ? "on" : "off", Math.round(minecraft.getWindow().getGuiScale())));
		lines.add(String.format(Locale.ROOT, "Luceat %s: preset %s, anti-aliasing %s, shadows %s, light spreading %s", versionOf("luceat"), config.preset.isEmpty() ? "custom" : config.preset, config.antiAliasing, config.shadows ? "on" : "off", config.lightSpread ? "on" : "off"));
		lines.add(String.format(Locale.ROOT, "Sodium %s, Iris %s", versionOf("sodium"), versionOf("iris")));
		List<String> mods = new ArrayList<>();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			String id = mod.getMetadata().getId();
			if (mod.getContainingMod().isPresent() || id.equals("minecraft") || id.equals("java") || id.equals("fabricloader") || id.startsWith("fabric-")) {
				continue;
			}
			mods.add(id + " " + mod.getMetadata().getVersion().getFriendlyString());
		}
		mods.sort(String.CASE_INSENSITIVE_ORDER);
		lines.add("Mods (" + mods.size() + "): " + String.join(", ", mods));
		return lines;
	}

	private static List<String> extraLines() {
		List<String> lines = new ArrayList<>();
		Minecraft minecraft = Minecraft.getInstance();
		lines.add(String.format(Locale.ROOT, "Scene: %d lights, %dx%d", Stats.lights(), minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight()));
		String cpuText = stageLine(lastStages, Stats.NAMES.length);
		if (cpuText != null) {
			lines.add(cpuText);
		}
		lines.add(trustLine());
		int above = 0;
		for (Row row : last) {
			if (row.above()) {
				above++;
			}
		}
		if (above > 0) {
			lines.add(above + (above == 1 ? " row is" : " rows are") + " bigger than the whole mod. They overlap with other rows or sit inside the noise.");
		}
		return lines;
	}

	private static String rowLine(int number, Row row) {
		String detail = row.detail();
		return String.format(Locale.ROOT, "%d. %s (%s): %.2f ms, %.1f%%", number, row.label(), row.section(), row.millis(), row.percent()) + (detail.isEmpty() ? "" : " [" + detail + "]");
	}

	public static List<String> chatReport() {
		List<String> lines = new ArrayList<>();
		if (last.isEmpty()) {
			lines.add("Run the speed test in the Luceat screen first.");
			return lines;
		}
		lines.add("Try this while you're lagging");
		lines.add("Luceat speed test");
		lines.add(RenderBackend.kind().label() + ", " + Runtime.getRuntime().availableProcessors() + " threads");
		if (modLine() != null) {
			lines.add(modLine());
		}
		lines.addAll(extraLines());
		int count = Math.min(8, last.size());
		for (int i = 0; i < count; i++) {
			lines.add(rowLine(i + 1, last.get(i)));
		}
		return lines;
	}

	private String plainReport() {
		StringBuilder text = new StringBuilder("Try this while you're lagging\nLuceat speed test\n");
		text.append(RenderBackend.kind().label()).append(", ").append(Runtime.getRuntime().availableProcessors()).append(" threads\n");
		if (modLine() != null) {
			text.append(modLine()).append('\n');
		}
		for (String line : environmentLines()) {
			text.append(line).append('\n');
		}
		for (String line : extraLines()) {
			text.append(line).append('\n');
		}
		for (int i = 0; i < last.size(); i++) {
			text.append(rowLine(i + 1, last.get(i))).append('\n');
		}
		return text.toString();
	}
}
