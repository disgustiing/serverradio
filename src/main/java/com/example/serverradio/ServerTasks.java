package com.example.serverradio;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Очередь задач, которые нужно выполнить в серверном потоке (пакеты приходят из сетевого). */
public final class ServerTasks {

    private static final Queue<Runnable> TASKS = new ConcurrentLinkedQueue<Runnable>();

    private ServerTasks() {}

    public static void post(Runnable r) {
        TASKS.add(r);
    }

    public static void runAll() {
        Runnable r;
        while ((r = TASKS.poll()) != null) {
            try {
                r.run();
            } catch (Throwable t) {
                PutinRadio.LOGGER.warn("Ошибка в серверной задаче радио", t);
            }
        }
    }
}
