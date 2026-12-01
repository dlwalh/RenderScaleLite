package com.example.renderscalelite;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class RenderScaleLite implements ClientModInitializer {

    /** Cau hinh luu trong config/renderscalelite.json */
    public static class Config {
        public boolean enabled = true;
        public double scale = 0.75;      // 0.25 - 1.0
        public boolean adaptive = false; // tu chinh scale theo FPS
        public int targetFps = 45;
        public double minScale = 0.5;
        public double maxScale = 1.0;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config config = new Config();

    private static double currentScale = 0.75;
    private static boolean failed = false;

    // Do FPS cho che do adaptive
    private static long lastNanos = 0L;
    private static long accNanos = 0L;
    private static int accFrames = 0;

    private static KeyBinding toggleKey;
    private static KeyBinding downKey;
    private static KeyBinding upKey;

    @Override
    public void onInitializeClient() {
        loadConfig();
        currentScale = config.scale;

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Render Scale: bat/tat", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F9, "key.categories.misc"));
        downKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Render Scale: giam", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "key.categories.misc"));
        upKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Render Scale: tang", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "key.categories.misc"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                config.enabled = !config.enabled;
                failed = false;
                saveConfig();
                msg(client, "Render Scale: " + (config.enabled ? "BAT" : "TAT"));
            }
            while (downKey.wasPressed()) {
                setScale(config.scale - 0.05);
                msg(client, "Render Scale: " + Math.round(config.scale * 100) + "%");
            }
            while (upKey.wasPressed()) {
                setScale(config.scale + 0.05);
                msg(client, "Render Scale: " + Math.round(config.scale * 100) + "%");
            }
        });
    }

    private static void setScale(double s) {
        s = Math.round(s * 20.0) / 20.0;
        config.scale = Math.max(0.25, Math.min(1.0, s));
        currentScale = config.scale;
        saveConfig();
    }

    private static void msg(MinecraftClient client, String text) {
        if (client.player != null) {
            client.player.sendMessage(Text.literal(text), true);
        }
    }

    /** Duoc goi dau moi khung hinh tu mixin. */
    public static void update(MinecraftClient mc) {
        if (failed) return;

        Window window = mc.getWindow();
        Framebuffer fb = mc.getFramebuffer();
        int fw = window.getFramebufferWidth();
        int fh = window.getFramebufferHeight();
        if (fw <= 0 || fh <= 0) return;

        if (config.enabled && config.adaptive) {
            adapt();
        }

        double scale = config.enabled ? (config.adaptive ? currentScale : config.scale) : 1.0;
        scale = Math.max(0.25, Math.min(1.0, scale));

        int tw = Math.max(16, (int) Math.round(fw * scale));
        int th = Math.max(16, (int) Math.round(fh * scale));

        if (fb.textureWidth != tw || fb.textureHeight != th) {
            fb.resize(tw, th);
            // Loc tuyen tinh khi phong to khung hinh len man hinh
            fb.setTexFilter(scale < 0.999 ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        }
    }

    private static void adapt() {
        long now = System.nanoTime();
        if (lastNanos != 0L) {
            accNanos += now - lastNanos;
            accFrames++;
        }
        lastNanos = now;

        if (accNanos >= 500_000_000L && accFrames > 0) {
            double fps = accFrames * 1_000_000_000.0 / accNanos;
            accNanos = 0L;
            accFrames = 0;

            double min = Math.max(0.25, config.minScale);
            double max = Math.min(1.0, config.maxScale);
            if (fps < config.targetFps * 0.92) {
                currentScale = Math.max(min, currentScale - 0.05);
            } else if (fps > config.targetFps * 1.08) {
                currentScale = Math.min(max, currentScale + 0.05);
            }
        }
    }

    public static void disableAfterError(Throwable t) {
        if (!failed) {
            failed = true;
            System.err.println("[RenderScaleLite] Loi, mod tu tat: " + t);
            t.printStackTrace();
        }
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("renderscalelite.json");
    }

    public static void loadConfig() {
        Path p = configPath();
        try {
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    Config c = GSON.fromJson(r, Config.class);
                    if (c != null) config = c;
                }
            }
        } catch (Exception e) {
            System.err.println("[RenderScaleLite] Khong doc duoc config, dung mac dinh: " + e);
            config = new Config();
        }
        config.scale = Math.max(0.25, Math.min(1.0, config.scale));
        config.minScale = Math.max(0.25, Math.min(1.0, config.minScale));
        config.maxScale = Math.max(config.minScale, Math.min(1.0, config.maxScale));
        config.targetFps = Math.max(10, config.targetFps);
        saveConfig();
    }

    public static void saveConfig() {
        try (Writer w = Files.newBufferedWriter(configPath())) {
            GSON.toJson(config, w);
        } catch (IOException e) {
            System.err.println("[RenderScaleLite] Khong luu duoc config: " + e);
        }
    }
}
