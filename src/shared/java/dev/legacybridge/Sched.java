package dev.legacybridge;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Small scheduler helper. */
final class Sched {
    private Sched() {
    }

    interface Handle {
        void cancel();
    }

    static void sync(JavaPlugin plugin, Runnable task) {
        Bukkit.getScheduler().runTask(plugin, task);
    }

    static void later(JavaPlugin plugin, Runnable task, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(plugin, task, delayTicks);
    }

    static Handle timerAsync(JavaPlugin plugin, Runnable task, long delayTicks, long periodTicks) {
        final BukkitTask bukkitTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, task, delayTicks, periodTicks);
        return new Handle() {
            @Override
            public void cancel() {
                bukkitTask.cancel();
            }
        };
    }
}
