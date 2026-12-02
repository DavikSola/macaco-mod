package com.macacomod;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MacacoMod implements ModInitializer {

    public static final String MOD_ID = "macaco-mod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        MacacoEntities.register();
        MacacoItems.register();

        LOGGER.info("Macaco Mod carregado!");
    }
}
