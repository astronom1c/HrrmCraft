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

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.material.MapColor;

@Mod("hrrmcraft")
public final class HrrmCraft {
    static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks("hrrmcraft");
    static final DeferredRegister.Items ITEMS=DeferredRegister.createItems("hrrmcraft");
    static final DeferredBlock<Block> BOARD=BLOCKS.registerSimpleBlock("notice",p->p.mapColor(MapColor.WOOD).strength(1.5f).sound(SoundType.WOOD).noOcclusion());
    static final DeferredItem<BlockItem> NOTICE=ITEMS.registerSimpleBlockItem("notice",BOARD);
    static final DeferredBlock<Block> MAP_BOARD=BLOCKS.registerSimpleBlock("map_board",p->p.mapColor(MapColor.WOOD).strength(1.5f).sound(SoundType.WOOD).noOcclusion());
    static final DeferredItem<BlockItem> MAP_ITEM=ITEMS.registerSimpleBlockItem("map_board",MAP_BOARD);
    static final DeferredItem<net.minecraft.world.item.Item> COPPER_COIN=ITEMS.registerSimpleItem("copper_coin");
    static final DeferredItem<net.minecraft.world.item.Item> GOLD_COIN=ITEMS.registerSimpleItem("gold_coin");
    static final DeferredItem<net.minecraft.world.item.Item> DIAMOND_COIN=ITEMS.registerSimpleItem("diamond_coin");
    public HrrmCraft(IEventBus mod,ModContainer container){
        container.registerConfig(ModConfig.Type.COMMON,Settings.SPEC);
        BLOCKS.register(mod);ITEMS.register(mod);mod.addListener(Menu::register);mod.addListener(Dialogue::register);mod.addListener(QuestGuide::register);mod.addListener(this::creative);
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(this::villager);bus.addListener(this::tick);bus.addListener(this::death);bus.addListener(Pets::removed);bus.addListener(Pets::born);
        bus.addListener(this::placed);bus.addListener(this::broken);
        bus.addListener(this::talk);bus.addListener(this::read);
    }
    void creative(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.INGREDIENTS)){
            e.accept(COPPER_COIN.get());e.accept(GOLD_COIN.get());e.accept(DIAMOND_COIN.get());
        }
    }
    void placed(BlockEvent.EntityPlaceEvent e){
        if(e.getEntity() instanceof ServerPlayer player&&player.level() instanceof ServerLevel){
            var d=Ledger.get((ServerLevel)player.level());
            if(d.state.protectedBlocks.add(e.getPos().asLong()))d.setDirty();
        }
    }
    void broken(BlockEvent.BreakEvent e){
        if(e.getLevel() instanceof ServerLevel l){
            var d=Ledger.get(l);if(d.state.protectedBlocks.remove(e.getPos().asLong()))d.setDirty();
        }
    }
    void death(LivingDeathEvent e){
        if(e.getEntity() instanceof Villager v&&v.level() instanceof ServerLevel l){
            Ledger d=Ledger.get(l);Town t=d.index.remove(v.getUUID());
            if(t!=null){
                t.resign(v.getStringUUID());
                if(e.getSource().getEntity() instanceof ServerPlayer a){
                    var visitor=t.guests.computeIfAbsent(a.getStringUUID(),k->new Visitor());
                    visitor.rep=Math.max(-100,visitor.rep-20);
                    if(t.mayor.equals(a.getStringUUID()))t.mayor="";
                }
                d.setDirty();
            }
        }
    }
    void villager(EntityTickEvent.Post e){
        if(!(e.getEntity() instanceof Villager v)||v.isBaby()||v.isNoAi()||!(v.level() instanceof ServerLevel l)||(l.getGameTime()+v.getId())%100!=0)return;
        var d=Ledger.get(l);
        if(d.index.containsKey(v.getUUID())){VillageGuide.identify(v,d.index.get(v.getUUID()));return;}
        var meeting=v.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
        if(meeting.isPresent()&&meeting.get().dimension().equals(l.dimension()))d.join(l,v,meeting.get().pos());
        else{
            var t=d.near(v.blockPosition(),44);
            if(t!=null)d.join(l,v,BlockPos.of(t.bell));
        }
    }
    void talk(PlayerInteractEvent.EntityInteract e){
        if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getTarget() instanceof Villager v)||v.isBaby()||
            !e.getEntity().isShiftKeyDown()||e.getEntity().isSpectator())return;
        if(e.getEntity() instanceof ServerPlayer player){
            Ledger d=Ledger.get((ServerLevel)v.level());Town t=d.index.get(v.getUUID());
            if(t==null){player.sendSystemMessage(Component.translatable("hc.wait"));return;}
            Dialogue.open(player,t,v);
        }
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
    }
    void read(PlayerInteractEvent.RightClickBlock e){
        if(e.getHand()!=InteractionHand.MAIN_HAND||e.getEntity().isSpectator())return;
        BlockState b=e.getLevel().getBlockState(e.getPos());
        if(!b.is(BOARD.get())&&!b.is(MAP_BOARD.get())&&!(b.is(Blocks.BELL)&&e.getEntity().isShiftKeyDown()))return;
        if(e.getEntity() instanceof ServerPlayer player){
            Ledger d=Ledger.get((ServerLevel)e.getLevel());Town t=d.near(e.getPos(),80);
            if(t==null&&b.is(Blocks.BELL)){
                ServerLevel l=(ServerLevel)e.getLevel();
                for(var v:l.getEntitiesOfClass(Villager.class,new AABB(e.getPos()).inflate(40),v->!v.isBaby()&&!v.isNoAi()))t=d.join(l,v,e.getPos());
            }
            if(t!=null)Menu.open(player,t,"",e.getPos(),b.is(MAP_BOARD.get())?"map":"hall");else player.sendSystemMessage(Component.translatable("hc.wait"));
        }
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
    }
    void tick(LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel l))return;
        long now=l.getGameTime();
        if(now%2!=0)return;
        Ledger d=Ledger.get(l);
        if(now%40==0)QuestGuide.tick(l,d);
        if(now%400==0){
            d.links.values().removeIf(x->x.until()<now);
            d.conversations.values().removeIf(x->x.until<now);
            if(Settings.NOTIFY.get())for(ServerPlayer player:l.players()){
                Town village=d.near(player.blockPosition(),44);if(village==null)continue;
                Visitor g=village.guests.computeIfAbsent(player.getStringUUID(),k->new Visitor());
                if(g.welcome<0){
                    g.welcome=now;g.name=player.getName().getString();
                    player.sendSystemMessage(Component.translatable("hc.welcome",village.name));
                    player.sendSystemMessage(Component.literal(VillageGuide.hallInfo(village,Dialogue.ru(player))));d.setDirty();
                }
            }
        }
        int size=d.state.towns.size();if(size==0)return;
        Town t=d.state.towns.get(Math.floorMod(d.cursor++,size));
        if(t.effort>now)return;
        t.effort=now+Settings.PERIOD.get();
        long day=l.getDayTime()/24000;long clock=l.getDayTime()%24000;
        boolean dawn=day>t.day;
        if(dawn){
            t.day=day;t.maintainReserve();
            if(day>0&&day%Settings.EVENTS.get()==0&&t.qty(BREAD)>2){t.market=day;t.note("fair",t.name);}
            if(t.qty(BREAD)==0&&day>0&&day%3==0)t.note("short",t.name);
            for(Town o:d.state.towns)if(o!=t&&BlockPos.of(o.bell).distSqr(BlockPos.of(t.bell))<1024*1024){
                int score=t.relations.computeIfAbsent(o.id,k->Math.floorMod(Objects.hash(t.name,o.name),3)-1);
                o.relations.putIfAbsent(t.id,score);
            }
            for(Person p:t.folk.values()){p.tired=0;p.hunger=Math.min(10,p.hunger+1);t.meal(p);}
            d.setDirty();
        }
        if(!t.folk.isEmpty()&&(t.mayor.isEmpty()||day>=t.term)){t.elect();d.setDirty();}
        if(!l.hasChunkAt(BlockPos.of(t.bell)))return;
        Pets.tick(l,d,t,now,clock);VillageGuide.sign(l,d,t);VillageGuide.mapStand(l,d,t);VillageGuide.refloor(l,d,t);
        if(t.folk.isEmpty())return;
        if(clock>11900||clock<300)return;
        Work.scan(l,d,t);Plans.survey(l,d,t);
        int n=t.folk.size(),count=Math.min(5,n);
        var keys=t.folk.keySet().toArray(String[]::new);
        for(int i=0;i<count;i++){
            int k=Math.floorMod(t.turn++,n);
            String key=keys[k];Person p=t.folk.get(key);
            if(clock<500+p.mood*170||clock>11100+p.mood*150||clock>8800&&clock<9700){
                p.task="rest";
                if(clock>8800&&clock<9700&&l.getEntity(UUID.fromString(key)) instanceof Villager social)Work.leisure(l,t,key,p,social,now);
                if(n>1&&clock>8800&&p.met<now&&l.getEntity(UUID.fromString(key)) instanceof Villager v){
                    String other=keys[(k+1)%n];
                    if(l.getEntity(UUID.fromString(other)) instanceof Villager f&&v.distanceToSqr(f)<49){
                        p.friend=other;p.ties=Math.min(100,p.ties+1);p.met=now+12000;
                    }
                }
            }else Work.act(l,d,t,key,p,now);
        }
        if(Settings.DEBUG.get()&&++t.slice%100==0)com.mojang.logging.LogUtils.getLogger().info("HrrmCraft {} pop={} paths={} timeouts={} reason={} step={} stock={}",t.name,n,t.paths,t.failures,t.reason,t.site==null?0:t.site.step,t.qty(WOOD));
        d.setDirty();
    }
}
