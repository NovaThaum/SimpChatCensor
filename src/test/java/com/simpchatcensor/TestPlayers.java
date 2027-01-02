package com.simpchatcensor;

import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import org.bukkit.entity.Player;

import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.function.Consumer;

public final class TestPlayers {
    private static final UUID PLAYER_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");

    private TestPlayers() {
    }

    public static Player player(boolean bypass) {
        EntityScheduler scheduler = fakeEntityScheduler();
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("hasPermission")) {
                        return bypass && args != null && args.length == 1
                            && "simpchatcensor.bypass".equals(args[0]);
                    }
                    if (method.getName().equals("getScheduler")) {
                        return scheduler;
                    }
                    if (method.getName().equals("getUniqueId")) {
                        return PLAYER_ID;
                    }
                    if (method.getName().equals("getName")) {
                        return "Alice";
                    }
                    if (method.getName().equals("isOnline")) {
                        return true;
                    }
                    if (method.getName().equals("equals")) {
                        return proxy == args[0];
                    }
                    if (method.getName().equals("hashCode")) {
                        return System.identityHashCode(proxy);
                    }
                    if (method.getName().equals("toString")) {
                        return "TestPlayer";
                    }
                    return defaultValue(method.getReturnType());
                }
        );
    }

    private static EntityScheduler fakeEntityScheduler() {
        return (EntityScheduler) Proxy.newProxyInstance(
                EntityScheduler.class.getClassLoader(),
                new Class<?>[]{EntityScheduler.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("run")
                            && args != null
                            && args.length == 3
                            && args[1] instanceof Consumer<?> callback) {
                        @SuppressWarnings("unchecked")
                        Consumer<Object> consumer = (Consumer<Object>) callback;
                        consumer.accept(null);
                        return null;
                    }
                    if (method.getName().equals("execute")
                            && args != null
                            && args.length == 4
                            && args[1] instanceof Runnable task) {
                        task.run();
                        return true;
                    }
                    return defaultValue(method.getReturnType());
                }
        );
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        if (type == char.class) return '\0';
        return null;
    }
}
