package dev.musicbridge.fancymenu.integration;

import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Remembers the listeners. A real event bus only accepts most events of Forge while the game is running. */
final class TestBus {

    private final List<Consumer<Event>> listeners = new ArrayList<>();
    final IEventBus bus = (IEventBus) Proxy.newProxyInstance(TestBus.class.getClassLoader(),
            new Class<?>[] {IEventBus.class}, (proxy, method, arguments) -> {
                if (!method.getName().equals("addListener") || arguments.length != 1) {
                    throw new AssertionError("not expected: " + method);
                }
                add(arguments[0]);
                return null;
            });

    @SuppressWarnings("unchecked")
    private void add(Object listener) {
        this.listeners.add((Consumer<Event>) listener);
    }

    int size() {
        return this.listeners.size();
    }

    /** @param listener in the order in which they were added */
    void send(int listener, Event event) {
        this.listeners.get(listener).accept(event);
    }
}
