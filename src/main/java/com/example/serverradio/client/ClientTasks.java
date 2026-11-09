package com.example.serverradio.client;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.example.serverradio.PutinRadio;

/** Задачи для главного потока клиента (пакеты и загрузки приходят из других потоков). */
public final class ClientTasks {

    private static final Queue<Runnable> TASKS = new ConcurrentLinkedQueue<Runnable>();

    private ClientTasks() {}

    public static void post(Runnable r) {
        TASKS.add(r);
    }

    public static void runAll() {
        Runnable r;
        while ((r = TASKS.poll()) != null) {
            try {
                r.run();
            } catch (Throwable t) {
                PutinRadio.LOGGER.warn("Ошибка в клиентской задаче радио", t);
            }
        }
    }
}
