package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.cover.CoverStore;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Keeps covers as textures that only exist in memory. An image source is the name of a texture in the style of a
 * Minecraft resource.
 */
final class TextureCoverStore implements CoverStore {

    private final String namespace;
    private final Textures textures;
    private final Map<String, String> sources = new ConcurrentHashMap<>();
    private final AtomicInteger count = new AtomicInteger();

    /** What this class needs from FancyMenu. */
    interface Textures {

        void register(String location, byte[] png) throws IOException;

        boolean isRegistered(String location);

        void release(String location);
    }

    /** @param namespace the first part of all names, usually the id of the mod */
    public TextureCoverStore(String namespace, Textures textures) {
        this.namespace = Objects.requireNonNull(namespace, "namespace");
        this.textures = Objects.requireNonNull(textures, "textures");
    }

    @Override
    public String add(String hash, byte[] png) throws IOException {
        String known = this.sources.get(hash);
        if (known != null && this.textures.isRegistered(known)) {
            return known;
        }
        // Always a new name: FancyMenu remembers when it could not find one, for example after a reload of the resources.
        String source = this.namespace + ":cover/" + hash + "-" + this.count.incrementAndGet();
        this.textures.register(source, png);
        this.sources.put(hash, source);
        return source;
    }

    @Override
    public boolean contains(String source) {
        return this.sources.containsValue(source) && this.textures.isRegistered(source);
    }

    @Override
    public void remove(String source) {
        if (this.sources.values().remove(source)) {
            this.textures.release(source);
        }
    }

    @Override
    public void clear() {
        List.copyOf(this.sources.values()).forEach(this::remove);
    }

    /** Without a name FancyMenu shows nothing. */
    @Override
    public String none() {
        return "";
    }
}
