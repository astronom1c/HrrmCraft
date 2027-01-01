package dev.hrrmcraft;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.neoforged.neoforge.event.EventHooks;
import static dev.hrrmcraft.Town.*;

final class VillageGuide {
    static final String MANAGED="hrrmcraft.resident";
    static void identify(Villager v,Town t){
        Person p=t.folk.get(v.getStringUUID());if(p==null)return;
        if(v.hasCustomName()&&(!v.getTags().contains(MANAGED)||!v.getCustomName().getString().startsWith(p.name+" | ")&&!v.getCustomName().getString().startsWith(Names.local(p.name,true)+" | ")))return; // preserve player name tags
        boolean mayor=t.mayor.equals(v.getStringUUID());
        var label=Names.label(p.name).withStyle(mayor?ChatFormatting.GOLD:ChatFormatting.WHITE)
             .append(Component.literal(" | ").withStyle(ChatFormatting.GRAY))
             .append(Component.translatable(mayor?"hc.role.mayor":"hc.job."+p.job.ordinal())
                 .withStyle(mayor?ChatFormatting.YELLOW:ChatFormatting.GREEN))
             .append(Component.translatable("hc.sex."+p.genderKey()+".symbol").withStyle(ChatFormatting.GRAY));
        if(!label.equals(v.getCustomName()))v.setCustomName(label);
        v.addTag(MANAGED);v.setCustomNameVisible(false);
    }
    static Optional<Site> hall(Town t){return t.buildings.stream().filter(s->s.type==2).findFirst();}
    static BlockPos center(Town t){return hall(t).map(s->BlockPos.of(s.pos).offset(Plans.get(s).width()/2,0,-1)).orElse(BlockPos.of(t.bell));}
    static String hallInfo(Town t,boolean ru){
        if(hall(t).isPresent())return (ru?"Ратуша: ":"Town hall: ")+Plans.coords(center(t));
        if(t.site!=null&&t.site.type==2)return (ru?"Ратуша строится: ":"Town hall under construction: ")+Plans.coords(BlockPos.of(t.site.pos))+(ru?". Временно ратуша у колокола: ":". Temporary hall at bell: ")+Plans.coords(BlockPos.of(t.bell));
        return (ru?"Ратуша пока не построена. Временная ратуша у колокола: ":"Town hall not built yet. Temporary hall at bell: ")+Plans.coords(BlockPos.of(t.bell));
    }
    static String mayorInfo(ServerLevel l,Town t,boolean ru){
        String name=t.folk.containsKey(t.mayor)?Names.local(t.title(t.mayor),ru):t.title(t.mayor);if(t.mayor.isBlank())return ru?"Мэр ещё не избран.":"No mayor has been elected yet.";
        try{if(l.getEntity(UUID.fromString(t.mayor)) instanceof Villager v&&v.isAlive())
            return (ru?"Мэр ":"Mayor ")+name+(ru?" находится у ":" is at ")+Plans.coords(v.blockPosition())+".";
        }catch(IllegalArgumentException ignored){}
        return (ru?"Мэр: ":"Mayor: ")+name+(ru?". Точное положение неизвестно, ищи у ратуши или колокола.":". Current position unknown; check the hall or bell.");
    }
    static void mapStand(ServerLevel l,Ledger d,Town t){
        if(t.mapStandBuilt||!Settings.BUILDING.get()||l.getGameTime()<t.nextMapStand)return;t.nextMapStand=l.getGameTime()+200;
        boolean allowed=false;
        for(String id:t.folk.keySet())if(l.getEntity(UUID.fromString(id)) instanceof Villager v&&v.isAlive()&&EventHooks.canEntityGrief(l,v)){allowed=true;break;}
        if(!allowed)return;
        BlockPos bell=BlockPos.of(t.bell);int[][] candidates={{0,-4},{0,4},{-4,0},{4,0},{0,-6},{0,6}};
        for(int[] offset:candidates){
            BlockPos p=bell.offset(offset[0],0,offset[1]);if(!l.hasChunkAt(p))continue;
            BlockPos base=l.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p);
            boolean valid=true;for(int x=-1;x<=1;x++){var col=base.offset(x,0,0);
                if(!l.hasChunkAt(col)||!Plans.ground(l.getBlockState(col.below()))||d.state.protectedBlocks.contains(col.below().asLong())){valid=false;break;}
                for(int y=0;y<3;y++){var at=col.above(y);if(!Plans.open(l.getBlockState(at))||d.state.protectedBlocks.contains(at.asLong())||!l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new net.minecraft.world.phys.AABB(at)).isEmpty()){valid=false;break;}}
            }
            if(!valid)continue;
            for(int x=-1;x<=1;x++)l.setBlockAndUpdate(base.offset(x,0,0),Blocks.STONE_BRICKS.defaultBlockState());
            l.setBlockAndUpdate(base.above(),HrrmCraft.MAP_BOARD.get().defaultBlockState());
            l.setBlockAndUpdate(base.offset(-1,1,0),Blocks.OAK_FENCE.defaultBlockState());
            l.setBlockAndUpdate(base.offset(1,1,0),Blocks.OAK_FENCE.defaultBlockState());
            l.setBlockAndUpdate(base.offset(-1,2,0),Blocks.LANTERN.defaultBlockState());
            l.setBlockAndUpdate(base.offset(1,2,0),Blocks.LANTERN.defaultBlockState());
            t.mapStandBuilt=true;d.setDirty();return;
        }
    }
    static void sign(ServerLevel l,Ledger d,Town t){
        if(l.getGameTime()<t.nextSign||!Settings.BUILDING.get())return;t.nextSign=l.getGameTime()+200;
        boolean allowed=false;
        for(String id:t.folk.keySet())if(l.getEntity(UUID.fromString(id)) instanceof Villager v&&v.isAlive()&&EventHooks.canEntityGrief(l,v)){allowed=true;break;}
        if(!allowed)return;
        // Upgrade only intact pre-hotfix halls, without changing old construction cursors.
        for(Site site:t.buildings)if(site.type==2&&site.planVersion==3&&!site.glazed)glaze(l,d,site);
        // Put a sign beside (never in) the entrance. One finished building per visit.
        for(Site site:t.buildings){
            if(site.signed||site.type<0||site.type>=14)continue;
            BlockPos origin=BlockPos.of(site.pos);int center=Plans.get(site).width()/2;
            for(int dx:new int[]{center+1,center-1}){
                BlockPos at=origin.offset(dx,0,-1),above=at.above();
                if(!l.hasChunkAt(at)||!l.hasChunkAt(above)||!l.getWorldBorder().isWithinBounds(at)||
                   !Plans.ground(l.getBlockState(at.below()))||d.state.protectedBlocks.contains(at.asLong())||
                   d.state.protectedBlocks.contains(above.asLong()))continue;
                if(!Plans.open(l.getBlockState(at))||!Plans.open(l.getBlockState(above)))continue;
                if(!l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new net.minecraft.world.phys.AABB(at).expandTowards(0,1,0)).isEmpty())continue;
                boolean hall=site.type==2;
                if(hall&&!l.setBlockAndUpdate(at,HrrmCraft.BOARD.get().defaultBlockState()))continue;
                BlockPos signAt=hall?above:at;
                if(l.setBlockAndUpdate(signAt,Blocks.OAK_SIGN.defaultBlockState())&&l.getBlockEntity(signAt) instanceof SignBlockEntity sign){
                    var label=Component.translatable("hc.type."+site.type);
                    var text=sign.getFrontText().setMessage(1,label);
                    if(hall)text=text.setMessage(2,Component.literal(t.name));
                    sign.setText(text,true);sign.setText(text,false);sign.setWaxed(true);sign.setChanged();
                    var state=l.getBlockState(signAt);l.sendBlockUpdated(signAt,state,state,3);
                    site.signed=true;d.setDirty();return;
                }
            }
        }
    }
    static void glaze(ServerLevel l,Ledger d,Site site){
        BlockPos origin=BlockPos.of(site.pos);
        for(int z:new int[]{1,5}){
            BlockPos beam=origin.offset(4,3,z),ridge=origin.offset(4,7,z);
            if(!l.hasChunkAt(beam)||!l.hasChunkAt(ridge)||!l.getBlockState(beam).is(Blocks.SPRUCE_LOG)||!l.getBlockState(ridge).is(Blocks.SPRUCE_PLANKS))return;
        }
        boolean pending=false;
        for(int z:new int[]{1,5})for(int y=4;y<=6;y++){
            BlockPos at=origin.offset(4,y,z);
            if(d.state.protectedBlocks.contains(at.asLong())||!l.getBlockState(at).isAir()||!l.getWorldBorder().isWithinBounds(at))continue;
            if(!l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new net.minecraft.world.phys.AABB(at)).isEmpty()){pending=true;continue;}
            if(!l.setBlockAndUpdate(at,Blocks.GLASS.defaultBlockState()))pending=true;
        }
        site.glazed=!pending;d.setDirty();
    }
    /** Renovate only intact, mod-built pre-0.1.3 buildings, never player-owned floor blocks. */
    static void refloor(ServerLevel l,Ledger d,Town t){
        if(!Settings.BUILDING.get()||l.getGameTime()<t.nextFloor)return;t.nextFloor=l.getGameTime()+100;
        if(t.qty(Good.WOOD)<1)return;
        for(Site site:t.buildings){
            if(site.planVersion>=2||!Plans.hasFloor(site.type))continue;
            var old=Plans.get(site);int w=old.width();
            var tiles=Plans.floorPieces(site.type,site.style,w,old.depth());
            if(site.floorStep>=tiles.size())continue;
            BlockPos origin=BlockPos.of(site.pos);
            if(!l.hasChunkAt(origin))continue;
            var first=old.pieces().getFirst();if(!l.getBlockState(origin.offset(first.offset())).is(first.block()))continue;
            boolean allowed=false;
            for(String id:t.folk.keySet())if(l.getEntity(UUID.fromString(id)) instanceof Villager v&&v.isAlive()&&EventHooks.canEntityGrief(l,v)){allowed=true;break;}
            if(!allowed)return;
            for(int i=0;i<4&&site.floorStep<tiles.size();i++){
                var tile=tiles.get(site.floorStep);BlockPos at=origin.offset(tile.offset());
                if(!l.hasChunkAt(at))break;
                if(d.state.protectedBlocks.contains(at.asLong())||!Plans.ground(l.getBlockState(at))||!l.getWorldBorder().isWithinBounds(at)){
                    site.floorStep++;d.setDirty();continue;
                }
                if(t.qty(Good.WOOD)<tile.cost())break;
                if(!l.setBlockAndUpdate(at,tile.state()))break;
                t.change(Good.WOOD,-tile.cost());site.floorStep++;d.setDirty();
            }
            return;
        }
    }
}
