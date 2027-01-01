package dev.hrrmcraft;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.ai.memory.*;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import static dev.hrrmcraft.Town.*;
import static dev.hrrmcraft.Town.Good.*;

import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("hrrmcraft")
public class CheckMod {
    public CheckMod(IEventBus bus){
        DeferredRegister<Consumer<GameTestHelper>> checks=DeferredRegister.create(Registries.TEST_FUNCTION,"hrrmcraft");
        checks.register("works",()->CheckMod::works);checks.register("cats",()->PetChecks::cats);checks.register(bus);
    }
    static void works(GameTestHelper h){
        ServerLevel l=h.getLevel();BlockPos anchor=h.absolutePos(new BlockPos(2,2,2));
        for(int x=-1;x<=14;x++)for(int z=-2;z<=8;z++){
            l.setBlockAndUpdate(anchor.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
            for(int y=0;y<8;y++)l.setBlockAndUpdate(anchor.offset(x,y,z),Blocks.AIR.defaultBlockState());
        }
        l.setBlockAndUpdate(anchor,Blocks.BELL.defaultBlockState());
        Villager logger=h.spawn(EntityType.VILLAGER,3,2,2);
        Villager builder=h.spawn(EntityType.VILLAGER,3,2,3);
        Ledger d=new Ledger();Town t=d.join(l,logger,anchor);d.join(l,builder,anchor);
        t.day=1;t.elect();h.assertTrue(!t.mayor.isBlank(),"no mayor");
        var p=t.folk.get(logger.getStringUUID());var b=t.folk.get(builder.getStringUUID());
        BlockPos plot=anchor.offset(7,0,1);
        h.assertTrue(Plans.valid(l,d,plot,5,0),"flat plot unavailable");
        l.setBlockAndUpdate(plot,Blocks.CHEST.defaultBlockState());
        h.assertTrue(!Plans.valid(l,d,plot,5,0),"chest accepted");
        l.removeBlock(plot,false);
        for(int type=0;type<Plans.IDS.length;type++)for(int style=0;style<5;style++)
            h.assertTrue(Plans.get(new Site(0,type,style)).total()>0,"empty template");
        t.site=new Site(plot.asLong(),0,0);
        h.assertTrue(!Plans.place(l,d,t,b,builder),"built without wood");
        BlockPos tree=anchor.offset(3,0,0);
        for(int i=0;i<5;i++){
            l.setBlockAndUpdate(tree.above(i),Blocks.OAK_LOG.defaultBlockState());
            if(i==4)for(Direction dir:Direction.Plane.HORIZONTAL)l.setBlockAndUpdate(tree.above(i).relative(dir),Blocks.OAK_LEAVES.defaultBlockState());
        }
        l.setBlockAndUpdate(tree.above(5),Blocks.OAK_LEAVES.defaultBlockState());
        t.tree=tree.asLong();
        h.assertTrue(Work.timber(l,d,t,p,logger)&&Work.timber(l,d,t,p,logger),"timber failed");
        h.assertTrue(t.qty(WOOD)==16&&l.getBlockState(tree).is(Blocks.OAK_SAPLING),"tree balance");
        var plan=Plans.get(t.site);
        t.change(WOOD,plan.total()-16);
        for(int k=0;k<plan.pieces().size();k++){
            if(k==16){
                var ops=net.minecraft.nbt.NbtOps.INSTANCE;
                var encoded=Ledger.CODEC.encodeStart(ops,d).getOrThrow();
                byte[] payload=((net.minecraft.nbt.ByteArrayTag)encoded).getAsByteArray();
                h.assertTrue(payload[payload.length-1]==125,"padded save");
                d=Ledger.CODEC.parse(ops,encoded).getOrThrow();
                t=d.state.towns.getFirst();b=t.folk.get(builder.getStringUUID());
                h.assertTrue(t.site.step==k,"lost progress");
            }
            var piece=plan.pieces().get(k);
            if(t.site.cargo<piece.cost()){
                builder.snapTo(anchor.getX()+1.5,anchor.getY(),anchor.getZ()+.5);
                Plans.place(l,d,t,b,builder);
            }
            int x=piece.offset().getX(),z=piece.offset().getZ();
            BlockPos edge=z==0?plot.offset(x,0,-1):z==4?plot.offset(x,0,5):plot.offset(x<2?-1:5,0,z);
            builder.snapTo(edge.getX()+.5,edge.getY(),edge.getZ()+.5);
            h.assertTrue(Plans.place(l,d,t,b,builder),"piece "+k+" "+t.reason+" "+b.task);
        }
        h.assertTrue(t.qty(WOOD)==0&&t.site==null&&t.buildings.size()==1,"handover failed");
        t.change(WOOL,3);t.change(WOOD,3);
        builder.snapTo(plot.getX()-.5,plot.getY(),plot.getZ()+2.5);
        Work.furnish(l,t,b,builder);
        h.assertTrue(l.getBlockState(plot.offset(1,0,2)).is(Blocks.WHITE_BED),"no bed");
        // Existing managed building renovation must preserve a player-protected floor tile.
        BlockPos protectedFloor=plot.offset(1,-1,1);
        d.state.protectedBlocks.add(protectedFloor.asLong());
        t.change(WOOD,20);
        for(int i=0;i<5;i++){t.nextFloor=0;VillageGuide.refloor(l,d,t);}
        h.assertTrue(l.getBlockState(protectedFloor).is(Blocks.GRASS_BLOCK),"protected floor was overwritten");
        h.assertTrue(l.getBlockState(plot.offset(2,-1,1)).is(Blocks.OAK_PLANKS),"old home was not renovated");
        h.assertTrue(l.getBlockState(plot.offset(1,0,2)).is(Blocks.WHITE_BED),"renovation broke furniture");
        d.state.protectedBlocks.remove(protectedFloor.asLong());

        // New blueprint independently from legacy home and hall plans.
        BlockPos hall=anchor.offset(17,0,1);
        for(int x=-1;x<=9;x++)for(int z=-2;z<=7;z++){
            l.setBlockAndUpdate(hall.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
            for(int y=0;y<12;y++)l.setBlockAndUpdate(hall.offset(x,y,z),Blocks.AIR.defaultBlockState());
        }
        h.assertTrue(Plans.valid(l,d,hall,9,2),"new hall plot invalid");
        t.site=Plans.newSite(hall.asLong(),2,0);var newPlan=Plans.get(t.site);
        h.assertTrue(t.site.planVersion==4&&newPlan.pieces().stream().anyMatch(a->a.offset().getY()==-1),"new hall plan missing");
        h.assertTrue(newPlan.pieces().stream().anyMatch(a->a.block()==Blocks.SPRUCE_STAIRS&&a.state().getValue(StairBlock.FACING)==Direction.EAST),"new hall roof not oriented");
        t.change(WOOD,newPlan.total());
        for(int k=0;k<newPlan.pieces().size();k++){
            var piece=newPlan.pieces().get(k);
            if(t.site.cargo<piece.cost()){
                builder.snapTo(anchor.getX()+1.5,anchor.getY(),anchor.getZ()+.5);Plans.place(l,d,t,b,builder);
            }
            int x=piece.offset().getX(),z=piece.offset().getZ();
            BlockPos edge=Plans.edge(hall,newPlan,x,z);
            builder.snapTo(edge.getX()+.5,edge.getY(),edge.getZ()+.5);
            h.assertTrue(Plans.place(l,d,t,b,builder),"hall piece "+k+" "+t.reason+" "+b.task);
        }
        h.assertTrue(t.site==null&&t.buildings.size()==2,"hall handover failed");
        h.assertTrue(l.getBlockState(hall.offset(4,-1,2)).is(Blocks.POLISHED_ANDESITE)&&l.getBlockState(hall.offset(2,-1,2)).is(Blocks.STONE_BRICKS),"hall floor missing");
        h.assertTrue(l.getBlockState(hall.offset(4,0,0)).isAir()&&l.getBlockState(hall.offset(4,1,0)).isAir(),"hall entrance blocked");
        // Check every gable window and an existing v3 hall migration.
        for(int z:new int[]{1,5})for(int y=4;y<=6;y++)h.assertTrue(l.getBlockState(hall.offset(4,y,z)).is(Blocks.GLASS),"new gable window missing");
        Site completed=t.buildings.getLast();completed.planVersion=3;
        for(int z:new int[]{1,5})for(int y=4;y<=6;y++)l.setBlockAndUpdate(hall.offset(4,y,z),Blocks.AIR.defaultBlockState());
        BlockPos protectedGlass=hall.offset(4,5,1);
        l.setBlockAndUpdate(protectedGlass,Blocks.STONE_BRICKS.defaultBlockState());d.state.protectedBlocks.add(protectedGlass.asLong());
        VillageGuide.glaze(l,d,completed);
        h.assertTrue(completed.glazed&&l.getBlockState(protectedGlass).is(Blocks.STONE_BRICKS),"old hall update damaged protected block");
        for(int z:new int[]{1,5})for(int y=4;y<=6;y++)if(!hall.offset(4,y,z).equals(protectedGlass))h.assertTrue(l.getBlockState(hall.offset(4,y,z)).is(Blocks.GLASS),"old gable window missing");
        Town neighbor=new Town();neighbor.name="Map neighbor";neighbor.bell=anchor.offset(48,0,0).asLong();d.state.towns.add(neighbor);
        var zones=Territory.zones(d,t);String ownName=t.name;h.assertTrue(zones.stream().anyMatch(z->z.town().equals(ownName))&&zones.stream().anyMatch(z->z.town().equals(neighbor.name)),"territories missing");
        h.assertTrue(zones.stream().map(z->z.chunkX()+":"+z.chunkZ()).distinct().count()==zones.size(),"overlapping ownership");
        System.out.println("HALL V4 QA passed; "+newPlan.pieces().size()+" blocks, "+zones.size()+" territory chunks");
        h.succeed();
    }
}
