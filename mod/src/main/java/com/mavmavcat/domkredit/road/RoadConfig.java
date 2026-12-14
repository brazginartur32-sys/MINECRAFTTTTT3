package com.mavmavcat.domkredit.road;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class RoadConfig {
    public boolean enabled = true;
    public int radius = 1400;
    public int maxPlaces = 11;
    public int villages = 3;
    public int seaBridgeMax = 180;
    public String seaBridgeType = "glass";
    public int domeMinLength = 50;
    public int turnThreshold = 35;
    public boolean blueStrip = true;
    public float hudSize = 1.0F;
    public boolean gpsHud = true;
    public boolean metro = true;
    private static RoadConfig instance;

    public static RoadConfig get() {
        if (instance == null) {
            instance = load();
        }

        return instance;
    }

    public static void reload() {
        instance = load();
    }

    private static RoadConfig load() {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("domkredit-roads.json");
        RoadConfig c = null;

        try {
            if (Files.exists(file)) {
                c = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), RoadConfig.class);
            }
        } catch (IOException | RuntimeException e) {
            c = null;
        }

        if (c == null) {
            c = new RoadConfig();
        }

        c.radius = Math.max(300, Math.min(4000, c.radius));
        c.maxPlaces = Math.max(3, Math.min(24, c.maxPlaces));
        c.villages = Math.max(0, Math.min(8, c.villages));
        c.seaBridgeMax = Math.max(0, Math.min(600, c.seaBridgeMax));
        c.turnThreshold = Math.max(15, Math.min(80, c.turnThreshold));
        c.hudSize = Math.max(0.6F, Math.min(1.8F, c.hudSize));

        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, gson.toJson(c), StandardCharsets.UTF_8);
        } catch (IOException var4) {
        }

        return c;
    }

    public boolean dome() {
        return "dome".equalsIgnoreCase(this.seaBridgeType);
    }
}
