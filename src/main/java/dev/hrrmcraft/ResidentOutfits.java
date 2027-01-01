package dev.hrrmcraft;

import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import static net.minecraft.world.entity.npc.villager.VillagerProfession.*;

/** A purely cosmetic client render state. The original profession and trade offers are untouched. */
final class ResidentOutfits {
    record Outfit(ResourceKey<VillagerProfession> profession,int badge){}
    static final Outfit MAYOR=new Outfit(CLERIC,5);
    static final Outfit[] JOBS={
        new Outfit(FLETCHER,1),new Outfit(MASON,1),new Outfit(FARMER,1),new Outfit(BUTCHER,2),
        new Outfit(FARMER,3),new Outfit(ARMORER,3),new Outfit(LEATHERWORKER,2),new Outfit(FISHERMAN,2),
        new Outfit(CARTOGRAPHER,3),new Outfit(LIBRARIAN,3),new Outfit(BUTCHER,1),new Outfit(FISHERMAN,1),
        new Outfit(TOOLSMITH,1),new Outfit(WEAPONSMITH,1),new Outfit(SHEPHERD,1),new Outfit(MASON,4),
        new Outfit(LIBRARIAN,1),new Outfit(CARTOGRAPHER,5),new Outfit(FLETCHER,3)
    };
    static void register(RegisterRenderStateModifiersEvent e){e.registerEntityModifier(VillagerRenderer.class,ResidentOutfits::apply);}
    static void apply(Villager v,VillagerRenderState state){
        if(v.isBaby()||state.villagerData==null||v.getCustomName()==null)return;
        for(var c:v.getCustomName().getSiblings())if(c.getContents() instanceof TranslatableContents tr){
            String key=tr.getKey();Outfit outfit=null;
            if(key.equals("hc.role.mayor"))outfit=MAYOR;
            else if(key.startsWith("hc.job."))try{int j=Integer.parseInt(key.substring(7));if(j>=0&&j<JOBS.length)outfit=JOBS[j];}catch(NumberFormatException ignored){}
            if(outfit!=null){state.villagerData=state.villagerData.withProfession(v.registryAccess(),outfit.profession()).withLevel(outfit.badge());return;}
        }
    }
}
