package dev.legacybridge.inject;

import io.netty.channel.Channel;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Consumer;

/** Hooks Paper's channel initialisation listener API (Paper 1.19+). */
public final class PaperInjector {
    private static final String HOLDER = "io.papermc.paper.network.ChannelInitializeListenerHolder";
    private static final String LISTENER = "io.papermc.paper.network.ChannelInitializeListener";
    private static final String KEY = "net.kyori.adventure.key.Key";

    private final Consumer<Channel> onChannel;
    private Object key;
    private Class<?> holder;

    public PaperInjector(Consumer<Channel> onChannel) {
        this.onChannel = onChannel;
    }

    public static boolean available() {
        try {
            Class.forName(HOLDER);
            Class.forName(LISTENER);
            Class.forName(KEY);
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    public void inject() throws ReflectiveOperationException {
        Class<?> keyClass = Class.forName(KEY);
        Class<?> listenerClass = Class.forName(LISTENER);
        holder = Class.forName(HOLDER);
        key = keyClass.getMethod("key", String.class, String.class).invoke(null, "legacybridge", "injector");
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                if (method.getName().equals("afterInitChannel") && args != null && args.length == 1) {
                    onChannel.accept((Channel) args[0]);
                    return null;
                }
                if (method.getDeclaringClass() == Object.class) {
                    String name = method.getName();
                    if (name.equals("hashCode")) {
                        return System.identityHashCode(proxy);
                    }
                    if (name.equals("equals")) {
                        return proxy == args[0];
                    }
                    return "LegacyBridge channel listener";
                }
                return null;
            }
        };
        Object listener = Proxy.newProxyInstance(listenerClass.getClassLoader(), new Class<?>[]{listenerClass}, handler);
        Method add = holder.getMethod("addListener", keyClass, listenerClass);
        add.invoke(null, key, listener);
    }

    public void uninject() {
        if (holder != null && key != null) {
            try {
                holder.getMethod("removeListener", Class.forName(KEY)).invoke(null, key);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
            key = null;
        }
    }
}
