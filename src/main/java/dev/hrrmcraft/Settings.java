package dev.hrrmcraft;

import net.neoforged.neoforge.common.ModConfigSpec;

final class Settings {
    private static final ModConfigSpec.Builder B=new ModConfigSpec.Builder();
    static final ModConfigSpec.IntValue LIMIT=B.defineInRange("residentsPerVillage",48,2,200),
        CATS=B.comment("Maximum adopted cats per village. Zero stops new adoptions. Existing pets keep their owners.")
            .defineInRange("catsPerVillage",3,0,16),
        TOWNS=B.defineInRange("villagesPerDimension",64,1,256),
        PERIOD=B.defineInRange("simulationIntervalTicks",16,5,120),
        BUILD=B.defineInRange("blockIntervalTicks",45,5,600),
        RADIUS=B.defineInRange("buildRadius",56,18,80),
        EVENTS=B.defineInRange("marketEveryDays",4,2,40),
        WAGE=B.defineInRange("grossWage",5,1,20),
        SPEED=B.defineInRange("developmentPercent",100,25,400);
    static final ModConfigSpec.BooleanValue DEBUG=B.define("diagnostics",false),
        AUDIO=B.define("sounds",true), FX=B.define("particles",true),
        NOTIFY=B.define("notifications",true),BUILDING=B.define("allowConstruction",true),
        HARVEST=B.define("allowHarvest",true);
    // Only the local, loopback model. No paid or external service.
    static final ModConfigSpec.ConfigValue<String> LOCAL_ENDPOINT=B.define("localDialogueEndpoint","http://127.0.0.1:11434/v1/chat/completions"),
        LOCAL_MODEL=B.define("localDialogueModel","qwen2.5:1.5b");
    static final ModConfigSpec SPEC=B.build();
}
