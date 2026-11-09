package com.example.serverradio;

/** Общий (серверный) прокси. Клиентский наследник — client.ClientProxy. */
public class CommonProxy {

    public void preInit() {}

    public void openRadioGui() {}

    public void onStart(RadioNet.YtStart m) {}

    public void onStop() {}

    public void onState(RadioNet.YtState m) {}
}
