package dev.hrrmcraft;

import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Read-only, private HUD snapshot. No client input or authority over tasks. */
final class QuestGuide {
    record State(int stage,int good,int done,int need,int reward,String patron) implements CustomPacketPayload{
        static final Type<State> TYPE=new Type<>(Identifier.parse("hrrmcraft:quest_guide"));
        static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,State::stage,ByteBufCodecs.VAR_INT,State::good,
            ByteBufCodecs.VAR_INT,State::done,ByteBufCodecs.VAR_INT,State::need,
            ByteBufCodecs.VAR_INT,State::reward,ByteBufCodecs.STRING_UTF8,State::patron,State::new);
        public Type<State> type(){return TYPE;}
    }
    static final State NONE=new State(0,-1,0,0,0,"");
    static void register(RegisterPayloadHandlersEvent e){e.registrar("2").playToClient(State.TYPE,State.CODEC);}
    static State view(Town t,Town.Visitor g,boolean ru){
        var v=QuestProgress.view(t,g);
        return new State(v.stage(),v.good(),v.done(),v.need(),v.reward(),Names.local(v.patron(),ru));
    }
    static void tick(ServerLevel l,Ledger d){
        Set<UUID> present=new HashSet<>();
        for(ServerPlayer p:l.players()){
            present.add(p.getUUID());String who=p.getStringUUID();
            Town town=d.near(p.blockPosition(),72),active=null;double best=Double.POSITIVE_INFINITY;
            // Keep the closest active job visible during trips away from the village.
            for(Town candidate:d.state.towns){
                Town.Visitor guest=candidate.guests.get(who);
                if(guest==null||guest.quest<0)continue;
                double dist=net.minecraft.core.BlockPos.of(candidate.bell).distSqr(p.blockPosition());
                if(dist<best){best=dist;active=candidate;}
            }
            if(active!=null)town=active;
            State state=p.isSpectator()?NONE:view(town,town==null?null:town.guests.get(who),Dialogue.ru(p));
            State old=d.guideViews.put(p.getUUID(),state);
            if(!state.equals(old)||l.getGameTime()%200==0)PacketDistributor.sendToPlayer(p,state);
        }
        d.guideViews.keySet().retainAll(present);
    }
}
