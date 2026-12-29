package dev.legacybridge.inject;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInitializer;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Generic server hook for Spigot, Paper 1.8.8 and Paper 1.15.2 (and a fallback for Paper 1.19+). It wraps the
 * server bootstrap's child channel initializer so LegacyHead is added to every new connection.
 */
public final class SpigotInjector {
    private static final Method INIT = initMethod();

    private final Consumer<Channel> onChannel;
    private final List<Hook> hooks = new ArrayList<Hook>();

    public SpigotInjector(Consumer<Channel> onChannel) {
        this.onChannel = onChannel;
    }

    private static Method initMethod() {
        try {
            Method method = ChannelInitializer.class.getDeclaredMethod("initChannel", Channel.class);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public int inject(Object minecraftServer) throws ReflectiveOperationException {
        Object connection = findConnection(minecraftServer);
        if (connection == null) {
            throw new ClassNotFoundException("no ServerConnection found on " + minecraftServer.getClass().getName());
        }
        int hooked = 0;
        for (ChannelFuture future : findFutures(connection)) {
            if (hook(future.channel())) {
                hooked++;
            }
        }
        return hooked;
    }

    public void uninject() {
        for (Hook hook : hooks) {
            try {
                if (hook.field.get(hook.acceptor) == hook.wrapper) {
                    hook.field.set(hook.acceptor, hook.original);
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        hooks.clear();
    }

    private boolean hook(Channel channel) throws ReflectiveOperationException {
        for (Map.Entry<String, ChannelHandler> entry : channel.pipeline()) {
            ChannelHandler handler = entry.getValue();
            if (!handler.getClass().getName().contains("ServerBootstrapAcceptor")) {
                continue;
            }
            Field field = findField(handler.getClass(), "childHandler");
            ChannelHandler original = (ChannelHandler) field.get(handler);
            if (original instanceof Wrapper && ((Wrapper) original).owner == this) {
                return false;
            }
            Wrapper wrapper = new Wrapper(this, original);
            field.set(handler, wrapper);
            hooks.add(new Hook(handler, field, original, wrapper));
            return true;
        }
        return false;
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static boolean isConnectionType(Class<?> type) {
        String name = type.getSimpleName();
        return name.equals("ServerConnection") || name.equals("ServerConnectionListener");
    }

    static Object findConnection(Object server) throws ReflectiveOperationException {
        for (Class<?> type = server.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.getParameterCount() != 0 || !isConnectionType(method.getReturnType())) {
                    continue;
                }
                method.setAccessible(true);
                Object value = method.invoke(server);
                if (value != null) {
                    return value;
                }
            }
            for (Field field : type.getDeclaredFields()) {
                if (!isConnectionType(field.getType())) {
                    continue;
                }
                field.setAccessible(true);
                Object value = field.get(server);
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    static List<ChannelFuture> findFutures(Object connection) throws ReflectiveOperationException {
        List<ChannelFuture> futures = new ArrayList<ChannelFuture>();
        for (Class<?> type = connection.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!List.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                field.setAccessible(true);
                List<?> list = (List<?>) field.get(connection);
                if (list == null) {
                    continue;
                }
                synchronized (list) {
                    for (Object entry : list) {
                        if (entry instanceof ChannelFuture) {
                            futures.add((ChannelFuture) entry);
                        }
                    }
                }
            }
        }
        return futures;
    }

    private static final class Hook {
        final Object acceptor;
        final Field field;
        final ChannelHandler original;
        final ChannelHandler wrapper;

        Hook(Object acceptor, Field field, ChannelHandler original, ChannelHandler wrapper) {
            this.acceptor = acceptor;
            this.field = field;
            this.original = original;
            this.wrapper = wrapper;
        }
    }

    @ChannelHandler.Sharable
    private static final class Wrapper extends ChannelInitializer<Channel> {
        final SpigotInjector owner;
        private final ChannelHandler original;

        Wrapper(SpigotInjector owner, ChannelHandler original) {
            this.owner = owner;
            this.original = original;
        }

        @Override
        protected void initChannel(Channel channel) throws Exception {
            if (original instanceof ChannelInitializer) {
                try {
                    INIT.invoke(original, channel);
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof Exception) {
                        throw (Exception) cause;
                    }
                    throw e;
                }
            } else {
                channel.pipeline().addLast(original);
            }
            owner.onChannel.accept(channel);
        }
    }
}
