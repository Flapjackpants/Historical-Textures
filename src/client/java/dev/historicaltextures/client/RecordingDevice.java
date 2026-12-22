package dev.historicaltextures.client;

import com.mojang.blaze3d.audio.DeviceList;
import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.config.ModConfig;

import java.nio.charset.StandardCharsets;

/**
 * Sends game audio to both the headphones and BlackHole through a macOS Multi-Output Device.
 * The device is private to this process, so macOS removes it when the game exits.
 */
public final class RecordingDevice {
	public static final String VIRTUAL = "BlackHole 2ch";
	static final String NAME = "Historical Textures Recording";
	private static final int SYSTEM = 1;
	private static final int UTF8 = 0x08000100;

	private record Output(int id, String name, String uid) {}

	private static int device;
	private static String route;
	private static String pending;
	private static String defaultDevice;
	private static volatile String headphones;
	private static String status = "";

	private RecordingDevice() {}

	public static boolean supported() { return Platform.isMac(); }
	/** The output that plays music while automatic routing is active, otherwise null. */
	public static String headphones() { return headphones; }
	public static String status() { return status; }

	/** Runs just before Minecraft opens its audio device. Null means System Default. */
	public static String choose(String preferred) {
		headphones = null;
		pending = null;
		if (!supported()) return preferred;
		try {
			String problem = prepare(preferred);
			if (problem == null) return NAME;
			status = problem;
		} catch (RuntimeException | LinkageError exception) {
			fail(exception);
		}
		close();
		return preferred;
	}

	/** Minecraft falls back to another device when the requested one does not open. */
	public static void opened(String name) {
		if (pending == null) return;
		if (NAME.equals(name)) {
			headphones = pending;
			status = "OBS: record " + VIRTUAL + ". Music: " + headphones;
			HistoricalTextures.LOGGER.info("Recording to {}, music plays on {}", VIRTUAL, headphones);
		} else {
			fail(new IllegalStateException("Minecraft opened " + name));
			close();
		}
		pending = null;
	}

	/** Keeps Minecraft from leaving this device until the real system default changes. */
	public static String expectedDefault(String current) {
		return headphones != null && current != null && current.equals(defaultDevice) ? NAME : current;
	}

	private static String prepare(String preferred) {
		if (!ModConfig.get().automaticRecording()) return "Automatic setup is off.";
		Output virtual = null;
		Output speakers = null;
		int defaultId = property(SYSTEM, "dOut", "glob").getInt(0);
		Memory ids = property(SYSTEM, "dev#", "glob");
		for (long i = 0; i < ids.size(); i += 4) {
			int id = ids.getInt(i);
			if (property(id, "stm#", "outp") == null) continue;
			var output = new Output(id, string(id, "lnam"), string(id, "uid "));
			if (VIRTUAL.equals(output.name())) virtual = output;
			if (id == defaultId) speakers = output;
		}
		if (virtual == null) return VIRTUAL + " not found. Install it and restart.";
		if (preferred != null) return "Set Minecraft's sound device to System Default.";
		Memory transport = speakers == null ? null : property(speakers.id(), "tran", "glob");
		if (transport == null || transport.getInt(0) == code("grup") || speakers.equals(virtual)) {
			return "Choose headphones as your Mac's sound output.";
		}
		if (!MusicDevices.names().contains(speakers.name())) return "Cannot play music on " + speakers.name() + ".";

		if (device == 0 || !speakers.uid().equals(route)) {
			close();
			device = create(speakers.uid(), virtual.uid());
			route = speakers.uid();
		}
		// OpenAL only opens devices found by its latest scan.
		defaultDevice = DeviceList.query().defaultDevice();
		pending = speakers.name();
		return null;
	}

	private static int create(String speakers, String virtual) {
		byte[] plist = """
				<plist version="1.0"><dict>
				<key>name</key><string>%s</string>
				<key>uid</key><string>dev.historicaltextures.recording.%d</string>
				<key>private</key><integer>1</integer>
				<key>stacked</key><integer>1</integer>
				<key>master</key><string>%s</string>
				<key>subdevices</key><array>
				<dict><key>uid</key><string>%3$s</string></dict>
				<dict><key>uid</key><string>%s</string><key>drift</key><integer>1</integer></dict>
				</array></dict></plist>""".formatted(NAME, ProcessHandle.current().pid(), escape(speakers), escape(virtual))
				.getBytes(StandardCharsets.UTF_8);
		var core = CoreFoundation.INSTANCE;
		Pointer data = core.CFDataCreate(null, plist, plist.length);
		Pointer description = core.CFPropertyListCreateWithData(null, data, 0, null, null);
		core.CFRelease(data);
		if (description == null) throw new IllegalStateException("Invalid device description");
		try {
			var id = new IntByReference();
			int error = CoreAudio.INSTANCE.AudioHardwareCreateAggregateDevice(description, id);
			if (error != 0) throw new IllegalStateException("Core Audio error " + error);
			return id.getValue();
		} finally {
			core.CFRelease(description);
		}
	}

	private static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;");
	}

	private static void close() {
		if (device != 0) CoreAudio.INSTANCE.AudioHardwareDestroyAggregateDevice(device);
		device = 0;
		route = null;
	}

	private static void fail(Throwable error) {
		status = "Automatic setup failed. See the game log.";
		HistoricalTextures.LOGGER.warn("Could not set up recording automatically", error);
	}

	private static Memory property(int object, String selector, String scope) {
		int[] address = {code(selector), code(scope), 0};
		var size = new IntByReference();
		if (CoreAudio.INSTANCE.AudioObjectGetPropertyDataSize(object, address, 0, null, size) != 0 || size.getValue() == 0) return null;
		var data = new Memory(size.getValue());
		return CoreAudio.INSTANCE.AudioObjectGetPropertyData(object, address, 0, null, size, data) == 0 ? data : null;
	}

	private static String string(int object, String selector) {
		Memory data = property(object, selector, "glob");
		if (data == null) return "";
		Pointer text = data.getPointer(0);
		byte[] bytes = new byte[1024];
		CoreFoundation.INSTANCE.CFStringGetCString(text, bytes, bytes.length, UTF8);
		CoreFoundation.INSTANCE.CFRelease(text);
		return Native.toString(bytes, StandardCharsets.UTF_8);
	}

	private static int code(String text) {
		return text.charAt(0) << 24 | text.charAt(1) << 16 | text.charAt(2) << 8 | text.charAt(3);
	}

	private interface CoreAudio extends Library {
		CoreAudio INSTANCE = Native.load("CoreAudio", CoreAudio.class);
		int AudioObjectGetPropertyDataSize(int object, int[] address, int qualifierSize, Pointer qualifier, IntByReference size);
		int AudioObjectGetPropertyData(int object, int[] address, int qualifierSize, Pointer qualifier, IntByReference size, Pointer data);
		int AudioHardwareCreateAggregateDevice(Pointer description, IntByReference device);
		int AudioHardwareDestroyAggregateDevice(int device);
	}

	private interface CoreFoundation extends Library {
		CoreFoundation INSTANCE = Native.load("CoreFoundation", CoreFoundation.class);
		Pointer CFDataCreate(Pointer allocator, byte[] bytes, long length);
		Pointer CFPropertyListCreateWithData(Pointer allocator, Pointer data, long options, Pointer format, Pointer error);
		byte CFStringGetCString(Pointer text, byte[] buffer, long size, int encoding);
		void CFRelease(Pointer object);
	}
}
