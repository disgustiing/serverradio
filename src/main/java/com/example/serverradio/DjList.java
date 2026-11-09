package com.example.serverradio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

/** Список DJ (кто может включать треки): config/serverradio-djs.txt, строка «uuid ник». */
public final class DjList {

    private static final Map<UUID, String> DJS = new LinkedHashMap<UUID, String>();

    private DjList() {}

    private static Path path() {
        return RadioConfig.configDir.toPath()
            .resolve("serverradio-djs.txt");
    }

    public static synchronized void load() {
        DJS.clear();
        Path p = path();
        if (!Files.exists(p)) return;
        try {
            for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split("\\s+", 2);
                try {
                    DJS.put(UUID.fromString(parts[0]), parts.length > 1 ? parts[1] : parts[0]);
                } catch (IllegalArgumentException ignored) {
                    // битая строка — пропускаем
                }
            }
        } catch (IOException e) {
            PutinRadio.LOGGER.warn("Не удалось прочитать список DJ", e);
        }
    }

    private static void save() {
        List<String> lines = new ArrayList<String>();
        for (Map.Entry<UUID, String> e : DJS.entrySet()) {
            lines.add(e.getKey() + " " + e.getValue());
        }
        try {
            Files.write(path(), lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            PutinRadio.LOGGER.warn("Не удалось сохранить список DJ", e);
        }
    }

    public static synchronized boolean contains(UUID id) {
        return DJS.containsKey(id);
    }

    /** @return true, если игрок добавлен (false — уже был в списке) */
    public static synchronized boolean add(GameProfile profile) {
        boolean added = DJS.put(profile.getId(), profile.getName()) == null;
        save();
        return added;
    }

    /** @return true, если игрок был в списке и удалён */
    public static synchronized boolean remove(GameProfile profile) {
        boolean removed = DJS.remove(profile.getId()) != null;
        if (removed) save();
        return removed;
    }

    public static synchronized List<String> names() {
        return new ArrayList<String>(DJS.values());
    }
}
