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

import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.level.saveddata.*;

final class Ledger extends SavedData {
    static final Gson JSON=new Gson();
    static final class State {
        int version=1;
        List<Town> towns=new ArrayList<>();
        Set<Long> protectedBlocks=new HashSet<>();
    }
    static final Codec<Ledger> CODEC=Codec.BYTE_BUFFER.xmap(buf->new Ledger(JSON.fromJson(StandardCharsets.UTF_8.decode(buf.duplicate()).toString().trim(),State.class)),
            d->ByteBuffer.wrap(JSON.toJson(d.state).getBytes(StandardCharsets.UTF_8)));
    static final SavedDataType<Ledger> TYPE=new SavedDataType<>("hrrmcraft",Ledger::new,CODEC,null);
    final State state;
    final Map<UUID,Town> index=new HashMap<>();
    final Map<UUID,Menu.Link> links=new HashMap<>();
    final Map<UUID,QuestGuide.State> guideViews=new HashMap<>();
    final Map<UUID,Dialogue.Session> conversations=new HashMap<>();
    int cursor;
    Ledger(){this(new State());}
    Ledger(State s){
        state=s;
        for(var t:s.towns)for(var key:t.folk.keySet())index.put(UUID.fromString(key),t);
    }
    static Ledger get(ServerLevel l){return l.getDataStorage().computeIfAbsent(TYPE);}
    Town near(BlockPos pos,int range){
        Town best=null;double dist=range*range;
        for(Town t:state.towns){
            double d=BlockPos.of(t.bell).distSqr(pos);
            if(d<=dist){dist=d;best=t;}
        }
        return best;
    }
    Town join(ServerLevel l,Villager v,BlockPos bell){
        if(index.containsKey(v.getUUID()))return index.get(v.getUUID());
        Town t=near(bell,72);
        if(t==null){
            if(state.towns.size()>=Settings.TOWNS.get()||!l.hasChunkAt(bell)||!l.getBlockState(bell).is(Blocks.BELL))return null;
            t=new Town();t.bell=bell.asLong();
            var biome=l.getBiome(bell).unwrapKey().map(b->b.identifier().getPath()).orElse("");
            t.style=biome.contains("desert")?1:biome.contains("savanna")?2:biome.contains("snow")||biome.contains("taiga")?3:biome.contains("jungle")?4:0;
            int k=Math.floorMod(bell.hashCode(),64);
            t.name=new String[]{"Oak","Mill","Fox","Sun","Pine","Red","Ash","Dawn"}[k%8]+new String[]{"ford","mere","wick","hill","wood","vale","gate","brook"}[k/8];
            state.towns.add(t);
        }
        if(t.folk.size()>=Settings.LIMIT.get())return null;
        t.hire(v.getStringUUID());index.put(v.getUUID(),t);setDirty();return t;
    }
}
