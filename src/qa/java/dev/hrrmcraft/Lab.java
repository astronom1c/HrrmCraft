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

import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.Difficulty;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.io.File;
import java.nio.file.*;

@Mod(value="hrrmcraft",dist=Dist.CLIENT)
public class Lab {
    boolean started;
    final boolean dialogueQA=Boolean.getBoolean("hrrmcraft.qaDialogue");
    final boolean localQA=Boolean.getBoolean("hrrmcraft.qaLocal");
    final boolean guideQA=Boolean.getBoolean("hrrmcraft.qaGuide");
    final boolean hallQA=Boolean.getBoolean("hrrmcraft.qaHall");
    volatile String qaMessage="";
    Town dialogueTown;boolean capturedAI;
    Villager dialogueVillager;
    int tick,delay;
    volatile String capture="";
    volatile boolean clear,stop;
    boolean pets=new File("saves/PetLab2/level.dat").isFile();
    boolean reload;
    Villager subject;
    net.minecraft.world.entity.animal.feline.Cat kitten;
    void petDemo(ServerPlayer player,ServerLevel level,Ledger data){
        if(tick>590){stop=true;return;}
        if(data.state.towns.isEmpty())return;
        var town=data.state.towns.getFirst();
        if(tick==5){
            reload=!town.pets.isEmpty();
            System.out.println("PETLAB opened "+town.name+" cats="+town.pets.size()+" stock="+town.qty(FISH));
            level.setDayTime(52000);
        }
        BlockPos at=new BlockPos(291,-60,-497);
        if(tick==15){
            player.getAbilities().flying=true;player.onUpdateAbilities();
            player.teleportTo(level,291.5,-60,-492.5,Set.of(),180,12,false);
        }
        if(tick>=105&&tick<230&&subject==null&&level.hasChunkAt(at)){
            if(!reload){
                for(String id:town.folk.keySet()){
                    if(level.getEntity(UUID.fromString(id)) instanceof Villager found&&!found.isSleeping()&&!found.isTrading()&&!found.isNoAi()){
                        subject=found;break;
                    }
                }
                if(subject==null)return;
                subject.snapTo(at.getX()+1.3,at.getY(),at.getZ()+.5,0,0);
                subject.setYHeadRot(0);subject.setYBodyRot(0);
                kitten=PetChecks.natural(level,net.minecraft.world.entity.EntityType.CAT,at.west());
                kitten.snapTo(at.getX()-.35,at.getY(),at.getZ()+.5,0,0);
                kitten.setYHeadRot(0);kitten.setYBodyRot(0);
                town.change(FISH,4);
                town.checkPets=town.seekCat=0;
                Pets.tick(level,data,town,level.getGameTime(),4000);
            }else{
                var bond=town.pets.entrySet().iterator().next();
                if(!(level.getEntity(bond.getKey()) instanceof net.minecraft.world.entity.animal.feline.Cat loaded))return;
                if(!(level.getEntity(UUID.fromString(bond.getValue().owner)) instanceof Villager found))return;
                subject=found;kitten=loaded;
            }
            System.out.println("PETLAB matched="+kitten.isOwnedBy(subject)+" owner="+subject.getUUID()+" cat="+kitten.getUUID()
                +" name="+kitten.getName().getString()+" stock="+town.qty(FISH)+" count="+town.pets.size());
            if(!kitten.isOwnedBy(subject)){stop=true;return;}
            if(!reload){
                // Hold a pose only for the screenshot. Normal navigation is tested separately.
                subject.setNoAi(true);kitten.setNoAi(true);kitten.setCustomNameVisible(true);
                clear=true;
            }
        }
        if(tick==210&&subject!=null&&!reload)capture="cat-owner";
        if(tick==315&&subject!=null&&!reload){
            subject.setNoAi(false);kitten.setNoAi(false);kitten.setCustomNameVisible(false);
            level.getServer().saveEverything(false,true,true);
            System.out.println("PETLAB saved "+kitten.getUUID()+" "+subject.getUUID());
        }
        if(tick==240&&subject!=null&&reload){
            Menu.open(player,town,subject.getStringUUID(),subject.blockPosition(),"bio");
            capture="cat-profile";
        }
        if(tick==420){System.out.println("PETLAB done "+town.pets.size());stop=true;}
    }
    String world="HrrmLab";
    boolean copy=new File("saves/HrrmCopy/level.dat").exists();
    long start;
    public Lab(){
        NeoForge.EVENT_BUS.addListener(this::client);
        NeoForge.EVENT_BUS.addListener(this::server);
    }
    void client(ClientTickEvent.Post e){
        Minecraft mc=Minecraft.getInstance();
        if(!started&&mc.screen instanceof TitleScreen&&mc.getOverlay()==null){
            started=true;mc.options.pauseOnLostFocus=false;
            mc.options.renderDistance().set(6);mc.options.simulationDistance().set(5);
            if(dialogueQA){
                mc.options.hideGui=false;String name=guideQA?"HrrmGuideLab013B":hallQA?"HrrmTalkLabTownHallV4":localQA?"HrrmTalkLabMapCoins":"HrrmTalkLab2";
                WorldDataConfiguration data=WorldDataConfiguration.DEFAULT;
                LevelSettings settings=new LevelSettings(name,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(data.enabledFeatures()),data);
                mc.createWorldOpenFlows().createFreshLevel(name,settings,new WorldOptions(8745001L,true,false),WorldPresets::createFlatWorldDimensions,mc.screen);return;
            }
            if(pets){mc.createWorldOpenFlows().openWorld("PetLab2",mc::stop);return;}
            if(copy||new File("saves/"+world+"/level.dat").exists()){
                mc.createWorldOpenFlows().openWorld(copy?"HrrmCopy":world,mc::stop);return;
            }
            WorldDataConfiguration data=WorldDataConfiguration.DEFAULT;
            LevelSettings set=new LevelSettings(world,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(data.enabledFeatures()),data);
            mc.createWorldOpenFlows().createFreshLevel(world,set,new WorldOptions(8745001L,true,false),WorldPresets::createFlatWorldDimensions,mc.screen);
        }
        if(mc.level!=null&&mc.player!=null){
            if(localQA&&!capturedAI&&Client.generated&&mc.screen instanceof VillagerChat){capture="v012-local-ai-reply";capturedAI=true;}
            if(dialogueQA&&!qaMessage.isEmpty()&&mc.screen instanceof VillagerChat chat){String message=qaMessage;qaMessage="";chat.handleChatInput(message,false);}
            if(clear){mc.setScreen(null);mc.options.hideGui=true;clear=false;}
            if(hallQA&&!capture.isEmpty())mc.options.hideGui=capture.startsWith("v014-hall-");
            if(!capture.isEmpty()&&(!guideQA||mc.screen==null&&(!capture.equals("v013-active-job")||QuestGuideOverlay.state.stage()==3))&&++delay>32){
                System.out.println("LAB CAPTURE "+capture+" "+mc.screen);
                String file=capture;capture="";delay=0;
                Screenshot.grab(mc.gameDirectory,file+".png",mc.getMainRenderTarget(),1,c->System.out.println("LAB PHOTO "+file+" "+c.getString()));
            }
            if(stop){stop=false;mc.stop();}
        }
    }
    void dialogueDemo(ServerPlayer player,ServerLevel l,Ledger d){
        if(tick==5){
            BlockPos bell=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,player.blockPosition().offset(5,0,5));
            for(int x=-5;x<=18;x++)for(int z=-6;z<=8;z++){
                l.setBlockAndUpdate(bell.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
                for(int y=0;y<5;y++)l.setBlockAndUpdate(bell.offset(x,y,z),Blocks.AIR.defaultBlockState());
            }
            l.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
            for(int x=-7;x<11;x++)l.setBlockAndUpdate(bell.offset(x,-1,-3),Blocks.DIRT_PATH.defaultBlockState());
            for(int x=-14;x<-6;x++)for(int z=-7;z<0;z++)l.setBlockAndUpdate(bell.offset(x,-1,z),Blocks.WATER.defaultBlockState());
            for(int x=-8;x<15;x+=7)for(int z=6;z<18;z+=7){var tree=bell.offset(x,0,z);for(int a=0;a<5;a++)l.setBlockAndUpdate(tree.above(a),Blocks.OAK_LOG.defaultBlockState());for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)if(dx*dx+dz*dz<=5&&!(dx==0&&dz==0))l.setBlockAndUpdate(tree.offset(dx,4,dz),Blocks.OAK_LEAVES.defaultBlockState());}
            for(int i=0;i<4;i++){
                Villager v=PetChecks.natural(l,net.minecraft.world.entity.EntityType.VILLAGER,bell.offset(2+i*2,0,0));
                v.snapTo(bell.getX()+2.5+i*2,bell.getY(),bell.getZ()+.5,180,0);
                dialogueTown=d.join(l,v,bell);
            }
            if(dialogueTown==null){System.out.println("DIALOG QA missing town");stop=true;return;}
            dialogueTown.day=1;dialogueTown.elect();l.setDayTime(25500);
            BlockPos hall=bell.offset(8,0,1);Site site=Plans.newSite(hall.asLong(),2,0);
            if(hallQA)for(int x=0;x<9;x++)for(int z=0;z<7;z++)for(int y=0;y<12;y++)l.setBlockAndUpdate(hall.offset(x,y,z),Blocks.AIR.defaultBlockState());
            for(var piece:Plans.get(site).pieces())l.setBlockAndUpdate(hall.offset(piece.offset()),piece.state());
            site.step=Plans.get(site).pieces().size();dialogueTown.buildings.add(site);
            VillageGuide.sign(l,d,dialogueTown);VillageGuide.mapStand(l,d,dialogueTown);
            for(String id:dialogueTown.folk.keySet())if(l.getEntity(UUID.fromString(id)) instanceof Villager v){
                if(guideQA){int index=new ArrayList<>(dialogueTown.folk.keySet()).indexOf(id);dialogueTown.folk.get(id).job=new Job[]{Job.FARMER,Job.SMITH,Job.BUILDER,Job.FISHER}[index];}
                VillageGuide.identify(v,dialogueTown);v.setNoAi(true);v.setYRot(180);v.setYHeadRot(180);v.setYBodyRot(180);
                if(id.equals(dialogueTown.mayor))dialogueVillager=v;
            }
            if(dialogueVillager==null){stop=true;return;}
            BlockPos pos=dialogueVillager.blockPosition();
            player.teleportTo(l,pos.getX()+.5,pos.getY(),pos.getZ()-3+.5,Set.of(),0,0,false);
            if(hallQA){player.getAbilities().flying=true;player.onUpdateAbilities();player.teleportTo(l,hall.getX()-2.5,hall.getY()+4.5,hall.getZ()-8.5,Set.of(),-30,0,false);var neighbor=new Town();neighbor.name="Birchbrook";neighbor.bell=bell.offset(48,0,0).asLong();d.state.towns.add(neighbor);}
            d.setDirty();System.out.println("DIALOG QA setup "+dialogueTown.name+" mayor="+dialogueTown.title(dialogueTown.mayor)+" sign="+site.signed+" mapStand="+dialogueTown.mapStandBuilt);
        }
        if(dialogueVillager==null)return;
        if(guideQA){
            BlockPos bell=BlockPos.of(dialogueTown.bell);
            if(tick==12){
                // Arrange the cast and check that their original server professions are not modified.
                player.teleportTo(l,bell.getX()+5.5,bell.getY(),bell.getZ()-6+.5,Set.of(),0,0,false);
                var people=dialogueTown.folk.keySet().stream().map(UUID::fromString).map(l::getEntity).filter(v->v instanceof Villager).map(v->(Villager)v).toList();
                for(int i=0;i<people.size();i++){Villager v=people.get(i);v.snapTo(bell.getX()+2.5+i*2,bell.getY(),bell.getZ()+.5,180,0);v.setYRot(180);v.setYBodyRot(180);v.setYHeadRot(180);}
                System.out.println("GUIDE QA original professions="+people.stream().map(v->v.getVillagerData().profession().unwrapKey().orElseThrow().identifier().toString()).toList());

            }
            if(tick==90)capture="v013-outfits-welcome";
            if(tick==180){
                Visitor guest=dialogueTown.guests.computeIfAbsent(player.getStringUUID(),k->new Visitor());
                boolean accepted=dialogueTown.contract(guest,dialogueVillager.getStringUUID());
                guest.delivered=1;d.setDirty();System.out.println("GUIDE QA accepted="+accepted+" state="+QuestGuide.view(dialogueTown,guest,true));

            }
            if(tick==250)capture="v013-active-job";
            if(tick==325){
                Site market=Plans.newSite(bell.offset(-14,0,3).asLong(),3,0);
                BlockPos origin=BlockPos.of(market.pos);
                for(var piece:Plans.get(market).pieces())l.setBlockAndUpdate(origin.offset(piece.offset()),piece.state());
                market.step=Plans.get(market).pieces().size();dialogueTown.buildings.add(market);
                // The fixture residents are intentionally frozen, permission still uses real hooks.
                dialogueTown.nextSign=0;VillageGuide.sign(l,d,dialogueTown);
                System.out.println("GUIDE QA market sign="+market.signed);
                camera(player,origin.offset(2,0,0),4,1);capture="v013-building-sign";
            }
            if(tick==410){System.out.println("GUIDE QA done");stop=true;}return;
        }
        if(hallQA){
            BlockPos hall=BlockPos.of(dialogueTown.buildings.getFirst().pos);
            if(tick==90)capture="v014-hall-exterior";
            if(tick==175){player.teleportTo(l,hall.getX()+4.5,hall.getY(),hall.getZ()+1.85,Set.of(),0,12,false);capture="v014-hall-interior";}
            if(tick==265){Menu.open(player,dialogueTown,dialogueVillager.getStringUUID(),dialogueVillager.blockPosition(),"bio");capture="v013-gender-profile";}
            if(tick==350){Menu.open(player,dialogueTown,"",BlockPos.of(dialogueTown.bell),"map");capture="v013-territories";}
            if(tick==425)stop=true;return;
        }
        if(tick==40){Dialogue.open(player,dialogueTown,dialogueVillager);capture=localQA?"v012-local-chat":"v012-chat-final";}
        if(tick==95)qaMessage="where is the mayor?";
        if(tick==125)capture="v012-speech-final";
        if(tick==180){Menu.open(player,dialogueTown,"",BlockPos.of(dialogueTown.bell),"hall");capture="v012-hall";}
        if(tick==245){Menu.open(player,dialogueTown,"",BlockPos.of(dialogueTown.bell),"people");capture="v012-residents";}
        if(tick==310){Menu.open(player,dialogueTown,"",BlockPos.of(dialogueTown.bell),"map");capture="v012-map";}
        if(tick==385){Dialogue.open(player,dialogueTown,dialogueVillager);qaMessage="any jobs?";}
        if(tick==420)capture="v012-job-offer";
        if(tick==475){Dialogue.open(player,dialogueTown,dialogueVillager);qaMessage="accept";}
        if(tick==520){
            var guest=dialogueTown.guests.get(player.getStringUUID());
            System.out.println("DIALOG QA memory="+(guest==null?0:guest.dialogue.size())+" quest="+(guest==null?-2:guest.quest)+" need="+(guest==null?0:guest.questNeed));
            if(guest!=null&&guest.quest>=0){Menu.open(player,dialogueTown,dialogueVillager.getStringUUID(),dialogueVillager.blockPosition(),"help");capture="v012-job-active";}
        }
        if(tick==580&&localQA){Dialogue.open(player,dialogueTown,dialogueVillager);qaMessage="Как ты представляешь себе идеальный выходной?";}
        if(tick==1000&&localQA&&!capturedAI)capture="v012-local-ai-timeout";
        if(localQA&&tick==1020)System.out.println("DIALOG LOCAL GENERATED="+Client.generated+" reply="+Client.bubble);
        if(tick==1050&&localQA){
            var guest=dialogueTown.guests.get(player.getStringUUID());player.setGameMode(GameType.SURVIVAL);
            guest.wallet=123;boolean w1=Bank.withdraw(player,guest,1),w2=Bank.withdraw(player,guest,10),w3=Bank.withdraw(player,guest,100);
            boolean valid=w1&&w2&&w3&&guest.wallet==12;int count=0;
            for(int i=0;i<9;i++){if(Bank.value(player.getInventory().getItem(i))>0){player.getInventory().setSelectedSlot(i);if(Bank.deposit(player,guest))count++;}}
            valid=valid&&count==3&&guest.wallet==123;
            for(String coin:List.of("copper_coin","gold_coin","diamond_coin")){
                valid&=l.getServer().getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,net.minecraft.resources.Identifier.parse("hrrmcraft:"+coin))).isPresent();
            }
            System.out.println("BANK QA pass="+valid+" wallet="+guest.wallet+" refunded="+count);
            Bank.withdraw(player,guest,1);Bank.withdraw(player,guest,10);Bank.withdraw(player,guest,100);
            Menu.open(player,dialogueTown,dialogueVillager.getStringUUID(),dialogueVillager.blockPosition(),"bank");capture="v012-coins-bank";
        }
        if(tick==(localQA?1140:600)){System.out.println("DIALOG QA finished");stop=true;}
    }
    BlockPos startPos;
    static void camera(ServerPlayer p,BlockPos a,int back,int up){
        p.teleportTo(p.level(),a.getX()+.5,a.getY()+up,a.getZ()-back+.5,Set.of(),0,up>4?27:12,false);
    }
    void server(ServerTickEvent.Post e){
        var s=e.getServer();if(s.getPlayerList().getPlayers().isEmpty())return;
        var p=s.getPlayerList().getPlayers().getFirst();var l=s.overworld();var d=Ledger.get(l);tick++;
        if(dialogueQA){dialogueDemo(p,l,d);return;}
        if(pets){petDemo(p,l,d);return;}
        if(tick==5){
            System.out.println("LAB WORLD copy="+copy+" towns="+d.state.towns.size());
            if(!copy&&d.state.towns.isEmpty()){
                startPos=l.findNearestMapStructure(StructureTags.VILLAGE,p.blockPosition(),60,false);
                System.out.println("LAB VILLAGE "+startPos);
                if(startPos!=null){
                    startPos=new BlockPos(startPos.getX(),-60,startPos.getZ());
                    p.getAbilities().flying=true;p.onUpdateAbilities();camera(p,startPos,18,14);
                }
                l.setDayTime(1700);
            }
        }
        if(tick%100==0)System.out.println("LAB TICK "+tick+" towns="+d.state.towns.size()+" villagers="+l.getEntitiesOfClass(Villager.class,new AABB(p.blockPosition()).inflate(96)).size());
        if(tick==200&&d.state.towns.isEmpty()&&startPos!=null){
            var all=l.getEntitiesOfClass(Villager.class,new AABB(startPos).inflate(90));
            outer:for(int x=-55;x<=55;x++)for(int z=-55;z<=55;z++)for(int y=0;y<6;y++){
                var a=startPos.offset(x,y,z);
                if(l.hasChunkAt(a)&&l.getBlockState(a).is(Blocks.BELL)){
                    for(var a1:all)if(!a1.isBaby())d.join(l,a1,a);
                    break outer;
                }
            }
        }
        if(tick>1500&&d.state.towns.isEmpty()){stop=true;return;}
        if(d.state.towns.isEmpty())return;
        var t=d.state.towns.getFirst();var bell=BlockPos.of(t.bell);
        if(tick==110)camera(p,bell,18,10);
        if(tick==20&&copy){
            System.out.println("LAB RESTORED "+t.id+" "+t.name+" progress="+(t.site==null?-1:t.site.step)+" cargo="+(t.site==null?0:t.site.cargo));
        }
        if(tick==250&&!copy){
            camera(p,bell,18,10);
            // Give the flat test world a grove, without changing any village buildings.
            for(int x=-24;x<=24;x+=6)for(int z=-24;z<=24;z+=6){
                if(Math.abs(x)<18&&Math.abs(z)<18)continue;
                BlockPos tree=new BlockPos(bell.getX()+x,-60,bell.getZ()+z);
                if(!Plans.valid(l,d,tree.offset(-2,0,-2),5,0))continue;
                for(int y=0;y<5;y++)l.setBlockAndUpdate(tree.above(y),Blocks.OAK_LOG.defaultBlockState());
                for(int y=3;y<=5;y++)for(int a=-2;a<=2;a++)for(int b=-2;b<=2;b++){
                    var q=tree.offset(a,y,b);
                    if(l.isEmptyBlock(q)&&a*a+b*b<=(y==5?2:5))l.setBlockAndUpdate(q,Blocks.OAK_LEAVES.defaultBlockState());
                }
            }
        }
        if(tick==220)capture=copy?"village":"arrival";
        if(tick==550||tick==6700)s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),"spark tps");
        if(tick==340){
            for(var key:t.folk.keySet())if(l.getEntity(UUID.fromString(key)) instanceof Villager v){
                camera(p,v.blockPosition(),3,0);
                Menu.open(p,t,key,v.blockPosition(),"talk");capture=copy?"villager":"conversation";break;
            }
        }
        if(tick==520){Menu.open(p,t,"",bell,"hall");capture=copy?"townhall":"hall";}
        if(tick==700){
            clear=true;start=System.nanoTime();camera(p,bell,22,12);
            if(copy)l.setDayTime(49500);s.tickRateManager().requestGameToSprint(5700);
        }
        if(tick%200==0){
            if(t.site!=null&&l.hasChunkAt(BlockPos.of(t.site.pos))){
                var q=BlockPos.of(t.site.pos).offset(Plans.get(t.site).pieces().get(Math.min(t.site.step,Plans.get(t.site).pieces().size()-1)).offset());
                System.out.println("LAB TARGET "+q+" "+l.getBlockState(q)+" "+l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(q)).size()+" "+t.reason+" cargo="+t.site.cargo);
            }
            StringBuilder desc=new StringBuilder();t.folk.forEach((id,a)->{if(a.job.ordinal()<4)desc.append(a.job+" "+a.task+" xp="+a.xp+" held="+a.timber+" pos="+(l.getEntity(UUID.fromString(id)) instanceof Villager v?v.blockPosition():null)+" target="+BlockPos.of(a.target)+"; ");});
            long[] times=s.getTickTimesNanos().clone();Arrays.sort(times);
            System.out.println("LAB DATA "+tick+" n="+t.folk.size()+" bell="+bell+" stock="+Arrays.toString(t.stock)+" step="+(t.site==null?"-":t.site.step+" at "+BlockPos.of(t.site.pos))+" built="+t.buildings.size()+" paths="+t.paths+" timeouts="+t.failures+" median="+times[times.length/2]/1e6+" p95="+times[times.length*95/100]/1e6+" heapMiB="+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1048576+" "+desc);
        }
        if(tick==6430){
            if(t.site!=null||!t.buildings.isEmpty()){
                var site=t.buildings.isEmpty()?t.site:t.buildings.getFirst();
                camera(p,BlockPos.of(site.pos).offset(2,0,2),10,4);
            }
            s.saveEverything(false,true,true);
            System.out.println("LAB TIME "+(System.nanoTime()-start)/1e9);
        }
        if(tick==6540)capture=copy?"house":"site";
        if(tick==6770)stop=true;
    }
}
