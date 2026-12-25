package dev.musicbridge.fancymenu.cover;

import dev.musicbridge.fancymenu.config.BridgeConfig;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Keeps covers in memory and remembers what has happened to them. The sources begin with the name of the store. */
public final class MemoryCovers implements CoverStore {

    public final BridgeConfig.Covers settings;
    public final Map<String, byte[]> covers = new ConcurrentHashMap<>();
    public final List<String> removed = new CopyOnWriteArrayList<>();
    private final String name;

    public MemoryCovers(String name, BridgeConfig.Covers settings) {
        this.name = name;
        this.settings = settings;
    }

    @Override
    public String add(String hash, byte[] png) {
        String source = this.name + "/" + hash;
        this.covers.put(source, png);
        return source;
    }

    @Override
    public boolean contains(String source) {
        return this.covers.containsKey(source);
    }

    @Override
    public void remove(String source) {
        if (this.covers.remove(source) != null) {
            this.removed.add(source);
        }
    }

    @Override
    public void clear() {
        List.copyOf(this.covers.keySet()).forEach(this::remove);
    }

    @Override
    public String none() {
        return this.name + "/none";
    }

    /** For covers with a single color. */
    public Color colorOf(String source) {
        return new Color(TestImages.decode(this.covers.get(source)).getRGB(0, 0));
    }
}
