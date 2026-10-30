package com.tacz.guns.compat.shouldersurfing;

import com.github.exopandora.shouldersurfing.api.client.event.handler.ComputePlayerAimStateEventHandler;
import com.github.exopandora.shouldersurfing.api.event.IEventBus;
import com.github.exopandora.shouldersurfing.api.plugin.IShoulderSurfingPlugin;
import com.tacz.guns.api.item.IGun;

public class ShoulderSurfingPlugin implements IShoulderSurfingPlugin {
    @Override
    public void register(IEventBus bus) {
        // 持枪时视为瞄准，镜头保持与准星对齐
        bus.register((ComputePlayerAimStateEventHandler) event -> {
            if (event.getEntity().getMainHandItem().getItem() instanceof IGun) {
                event.setResult(true);
            }
        });
    }
}
