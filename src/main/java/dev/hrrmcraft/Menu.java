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

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

final class Menu {
    record Page(String data) implements CustomPacketPayload {
        static final Type<Page> TYPE=new Type<>(Identifier.parse("hrrmcraft:page"));
        static final StreamCodec<RegistryFriendlyByteBuf,Page> CODEC=StreamCodec.composite(ByteBufCodecs.STRING_UTF8,Page::data,Page::new);
        public Type<Page> type(){return TYPE;}
    }
    record Line(String k,List<String> args){}
    record Pin(int x,int z,int type){}
    record Zone(int chunkX,int chunkZ,String town,int color){}
    record View(String token,String page,String town,int actor,List<Line> lines,List<String> actions,List<Pin> pins,int mapX,int mapZ,List<Zone> zones){}
    record Link(Town town,String actor,BlockPos origin,long until,View view,int price,int index){}
    static boolean admin(ServerPlayer player){
        var s=player.level().getServer();
        return s.isSingleplayerOwner(player.nameAndId())||s.getPlayerList().isOp(player.nameAndId());
    }
    static void register(RegisterPayloadHandlersEvent e){
        e.registrar("2").playBidirectional(Page.TYPE,Page.CODEC,(message,context)->{
            if(context.player() instanceof ServerPlayer player)select(player,message.data());
        });
    }
    static void open(ServerPlayer player,Town t,String actor,BlockPos at,String page){
        show(player,t,actor,at,page,"",0);
    }
    static void line(List<Line> lines,String key,Object... values){
        lines.add(new Line(key,Arrays.stream(values).map(Object::toString).toList()));
    }
    static void show(ServerPlayer player,Town t,String actor,BlockPos at,String page,String hint,int index){
        String uid=player.getStringUUID();
        Ledger d=Ledger.get(player.level());
        Visitor g=t.guests.computeIfAbsent(uid,k->new Visitor());g.name=player.getName().getString();
        Person p=t.folk.get(actor);
        List<Line> lines=new ArrayList<>();List<Pin> pins=new ArrayList<>();List<String> actions=new ArrayList<>();
        int price=Math.max(1,t.price(BREAD)-(g.deal==t.day?1:0));
        boolean leader=uid.equals(t.mayor);
        if(!hint.isEmpty())line(lines,hint);
        String back=p==null?"hall":"talk";
        switch(page){
            case "talk","chat","bio" -> {
                if(p==null)return;
                line(lines,"person",p.name,"@job."+p.job.ordinal(),"@mood."+p.mood);
                line(lines,"gender","@sex."+p.genderKey());
                line(lines,"action","@task."+p.task,p.skill(),g.rep);
                if(page.equals("bio")){
                    Pet pet=t.petOf(actor);
                    if(pet!=null)line(lines,"mycat",pet.name);
                    line(lines,"career",p.xp,p.wallet,p.hunger,p.tired);
                    line(lines,"friend",t.title(p.friend),Plans.coords(BlockPos.of(p.station==0?t.bell:p.station)));
                }else if(hint.isEmpty()){
                    String quote=player.level().getDayTime()%24000>12000?"sleep":g.rep<0?"angry":t.reason.equals("wood")&&p.job==Job.BUILDER?"need":g.rep>12?"pal":"q"+((p.mood+index)%6);
                    line(lines,quote);
                }
                actions.addAll(List.of("chat","bio","help","market","hall","guide"));
            }
            case "hall" -> {
                line(lines,"pop","@tier."+t.tier(),t.folk.size(),t.buildings.size());
                line(lines,"mayorstat",t.title(t.mayor));line(lines,"treasurystat",t.treasury,t.tax*10);
                line(lines,"reputation",g.rep);
                line(lines,VillageGuide.hall(t).isPresent()?"hallloc":"hallloc.temp",Plans.coords(VillageGuide.center(t)));

                line(lines,"progress",t.site==null?"—":"@type."+t.site.type,t.site==null?0:t.site.step,t.site==null?0:Plans.get(t.site).pieces().size(),"@task."+t.reason);

                if(Settings.DEBUG.get())line(lines,"debug",t.paths,t.failures,t.site==null?0:t.site.cargo);
                actions.addAll(List.of("people","map","help","warehouse","government","bank"));
            }
            case "warehouse" -> {
                for(Good good:Good.values())line(lines,"stock."+good.ordinal(),t.qty(good));line(lines,"cats",t.pets.size(),Settings.CATS.get(),t.qty(FISH));
                actions.addAll(List.of("market","help","bank","hall"));
            }
            case "bank" -> {
                line(lines,"bankbalance",g.wallet);
                line(lines,"coin.copper",1);
                line(lines,"coin.gold",10);
                line(lines,"coin.diamond",100);
                line(lines,"bankguide");
                actions.addAll(List.of("withdraw1","withdraw10","withdraw100","deposit","market","hall"));
            }
            case "government" -> {
                line(lines,"ruler",t.title(t.mayor),Math.max(0,t.term-t.day));
                line(lines,"team",String.join(", ",t.council.stream().map(t::title).toList()));
                line(lines,"cash",t.title(t.mayor),t.treasury,t.tax*10);
                actions.addAll(List.of("vote","laws","build","neighbors","news","hall"));
            }
            case "people" -> {
                var entries=new ArrayList<>(t.folk.entrySet());
                if(entries.isEmpty())return;
                var entry=entries.get(Math.floorMod(index,entries.size()));Person resident=entry.getValue();
                line(lines,"person",resident.name,"@job."+resident.job.ordinal(),"@mood."+resident.mood);
                line(lines,"gender","@sex."+resident.genderKey());
                line(lines,"role",entry.getKey().equals(t.mayor)?"@role.mayor":"@role.resident","@task."+resident.task);
                String location=player.level().getEntity(UUID.fromString(entry.getKey())) instanceof Villager v?Plans.coords(v.blockPosition()):"@notloaded";
                line(lines,"location",location,Math.floorMod(index,entries.size())+1,entries.size());
                actions.addAll(List.of("prev","next","locateresident","map","hall"));
            }
            case "vote" -> {
                var candidates=new ArrayList<>(t.folk.keySet());
                t.guests.forEach((key,v)->{if(v.runs)candidates.add(key);});
                if(candidates.isEmpty())return;
                line(lines,"ruler",t.title(t.mayor),Math.max(0,t.term-t.day));
                line(lines,"team",String.join(", ",t.council.stream().map(t::title).toList()));
                line(lines,"candidate",t.title(candidates.get(Math.floorMod(index,candidates.size()))),g.rep);
                line(lines,"ballot",t.title(g.vote));
                actions.addAll(List.of("prev","next","cast","run","hall","guide"));
            }
            case "laws" -> {
                line(lines,"tax",t.tax*10,"@focus."+t.focus);
                line(lines,"budget",t.treasury,Settings.WAGE.get());
                if(leader)actions.addAll(List.of("taxup","taxdown","priority"));
                else line(lines,"locked");
                actions.addAll(List.of("hall","vote","guide"));
            }
            case "build" -> {
                int i=Math.floorMod(index,Plans.IDS.length);
                line(lines,"project","@type."+i,Plans.get(Plans.newSite(0,i,t.style)).total());
                if(t.site!=null)line(lines,"site","@type."+t.site.type,Plans.coords(BlockPos.of(t.site.pos)),t.site.step,Plans.get(t.site).pieces().size());
                line(lines,"queue",t.order<0?"—":"@type."+t.order,"@task."+t.reason);
                actions.addAll(List.of("prev","next","help","hall","map"));
                if(leader)actions.add("order");else line(lines,"locked");
            }
            case "news" -> {
                int start=t.news.size()-1-Math.floorMod(index,Math.max(1,(t.news.size()+5)/6))*6;
                for(int i=start;i>=Math.max(0,start-5);i--){
                    News n=t.news.get(i);line(lines,"news."+n.key(),n.day(),n.detail());
                }
                actions.addAll(List.of("prev","next","hall","invite","guide","market"));
            }
            case "map" -> {
                var c=BlockPos.of(t.bell);line(lines,"center",Plans.coords(c));
                line(lines,VillageGuide.hall(t).isPresent()?"hallloc":"hallloc.temp",Plans.coords(VillageGuide.center(t)));
                if(!t.mayor.isBlank()&&player.level().getEntity(UUID.fromString(t.mayor)) instanceof Villager mayor){BlockPos m=mayor.blockPosition();pins.add(new Pin(m.getX()-c.getX(),m.getZ()-c.getZ(),-2));line(lines,"mayorloc",t.title(t.mayor),Plans.coords(m));}
                var sites=new ArrayList<>(t.buildings);if(t.site!=null)sites.add(t.site);
                for(var s:sites){
                    BlockPos a=BlockPos.of(s.pos);pins.add(new Pin(a.getX()-c.getX(),a.getZ()-c.getZ(),s.type));
                }
                for(String id:t.folk.keySet())if(!id.equals(t.mayor)&&player.level().getEntity(UUID.fromString(id)) instanceof Villager resident){BlockPos m=resident.blockPosition();pins.add(new Pin(m.getX()-c.getX(),m.getZ()-c.getZ(),-3));}
                if(!sites.isEmpty()){var s=sites.get(Math.floorMod(index,sites.size()));line(lines,"selected","@type."+s.type,Plans.coords(BlockPos.of(s.pos)));}
                line(lines,"maplegend");actions.addAll(List.of("prev","next","locatehall","locatemayor","hall","build"));
            }
            case "neighbors" -> {
                var list=d.state.towns.stream().filter(o->t.relations.containsKey(o.id)).toList();
                if(list.isEmpty())line(lines,"alone");
                else{
                    Town o=list.get(Math.floorMod(index,list.size()));
                    int relation=t.relations.get(o.id);
                    line(lines,"neighbor",o.name,Plans.coords(BlockPos.of(o.bell)),relation,"@rel."+(relation<0?0:relation==0?1:relation<5?2:3));
                    if(leader)actions.add("treaty");
                }
                actions.addAll(List.of("prev","next","hall","news"));
            }
            case "help","market" -> {
                line(lines,"purse",g.wallet,g.rep,price);
                if(g.quest<0){var offer=t.offer(actor.isEmpty()?t.mayor:actor);line(lines,"offer","@good."+offer.good().ordinal(),offer.need(),offer.reward());}
                else line(lines,"delivery","@good."+g.quest,g.delivered,g.questNeed,t.title(g.patron),g.questReward);
                line(lines,g.shop?"stall":"shopcost");
                actions.addAll(page.equals("help")?List.of("quest","give","sell","market","guide",back):List.of("give","sell","buy","bargain","shop","bank",back));
            }
            default -> {
                line(lines,"guide."+Math.floorMod(index,6));
                actions.addAll(List.of("prev","next","hall","help","news",p==null?"market":"talk"));
            }
        }
        int entity=player.level().getEntity(actor.isEmpty()?player.getUUID():UUID.fromString(actor)) instanceof Villager v?v.getId():-1;
        if(Dialogue.ru(player))lines=lines.stream().map(row->new Line(row.k(),row.args().stream().map(a->a.startsWith("@")?a:Names.local(a,true)).toList())).toList();
        BlockPos center=BlockPos.of(t.bell);List<Zone> zones=page.equals("map")?Territory.zones(d,t):List.of();
        if(page.equals("map")){
            var expanded=new ArrayList<>(lines);var seen=new LinkedHashMap<String,Zone>();var counts=new HashMap<String,Integer>();
            for(Zone z:zones){seen.putIfAbsent(z.town(),z);counts.merge(z.town(),1,Integer::sum);}
            for(Zone z:seen.values())line(expanded,"territoryrow",z.town(),counts.get(z.town()),z.color());
            lines=expanded;
        }
        View view=new View(UUID.randomUUID().toString(),page,t.name,entity,lines,actions,pins,center.getX(),center.getZ(),zones);
        d.links.put(player.getUUID(),new Link(t,actor,at,player.level().getGameTime()+1200,view,price,index));d.setDirty();
        PacketDistributor.sendToPlayer(player,new Page(Ledger.JSON.toJson(view)));
    }
    static void select(ServerPlayer player,String choice){
        if(choice.length()>65||!player.isAlive()||player.isSpectator())return;
        var l=player.level();Ledger d=Ledger.get(l);
        Link link=d.links.get(player.getUUID());
        if(link==null||link.until<l.getGameTime()||!choice.startsWith(link.view.token+"|"))return;
        String action=choice.substring(37);
        if(!link.view.actions.contains(action))return;
        d.links.remove(player.getUUID());
        Town t=link.town;String uid=player.getStringUUID();
        if(link.actor.isEmpty()){
            if(!l.hasChunkAt(link.origin)||player.blockPosition().distSqr(link.origin)>36)return;
            BlockState b=l.getBlockState(link.origin);
            if(!b.is(Blocks.BELL)&&!b.is(HrrmCraft.BOARD.get())&&!b.is(HrrmCraft.MAP_BOARD.get()))return;
        }else if(!(l.getEntity(UUID.fromString(link.actor)) instanceof Villager v)||!v.isAlive()||v.distanceToSqr(player)>36||!t.folk.containsKey(link.actor))return;
        Visitor g=t.guests.get(uid);if(g==null)return;
        String page=link.view.page,hint="";int i=link.index;
        boolean leader=uid.equals(t.mayor);
        switch(action){
            case "locatehall" -> {Dialogue.waypoint(player,t,"");return;}
            case "locatemayor" -> {if(!t.mayor.isBlank()){Dialogue.waypoint(player,t,t.mayor);return;}else hint="notloaded";}
            case "locateresident" -> {
                var people=new ArrayList<>(t.folk.keySet());
                if(!people.isEmpty()){Dialogue.waypoint(player,t,people.get(Math.floorMod(i,people.size())));return;}
            }
            case "prev" -> i--;
            case "next" -> i++;
            case "chat" -> {page="chat";i=Math.floorMod(i+1,6);if(g.last<t.day){g.rep=Math.min(100,g.rep+1);g.last=t.day;}}
            case "quest" -> {hint=t.contract(g,link.actor.isEmpty()?t.mayor:link.actor)?"accepted":"busy";}
            case "give","sell" -> {
                ItemStack stack=player.getMainHandItem();
                Good good=stack.is(ItemTags.PLANKS)?WOOD:stack.is(Items.WHEAT)?WHEAT:stack.is(Items.WHITE_WOOL)?WOOL:stack.is(Items.BREAD)?BREAD:stack.is(Items.IRON_INGOT)?IRON:(stack.is(Items.COD)||stack.is(Items.SALMON))?FISH:null;
                boolean requested=good!=null&&g.quest==good.ordinal();
                int count=requested&&action.equals("give")?Math.min(stack.getCount(),g.questNeed-g.delivered):1;
                int done=0;
                if(!player.isCreative()&&!stack.isEmpty())for(int n=0;n<count;n++){
                    if(!t.supply(g,good,action.equals("give")))break;
                    stack.shrink(1);done++;
                }
                hint=done==0?"fail":requested&&g.quest<0?"complete":"thanks";
                if(done>0&&g.rep%10==0)t.note("supply",g.name);
            }
            case "withdraw1","withdraw10","withdraw100" -> {
                int amount=Integer.parseInt(action.substring(8));
                hint=Bank.withdraw(player,g,amount)?"bankwithdrawn":"bankfail";
            }
            case "deposit" -> {hint=Bank.deposit(player,g)?"bankdeposited":"bankfail";}
            case "buy" -> {
                ItemStack loaf=new ItemStack(Items.BREAD);
                if(g.wallet<link.price||link.price!=Math.max(1,t.price(BREAD)-(g.deal==t.day?1:0))||t.qty(BREAD)<1||player.isCreative()||!player.getInventory().add(loaf))hint="fail";
                else{t.change(BREAD,-1);t.treasury+=link.price;g.wallet-=link.price;hint="ok";}
            }
            case "bargain" -> {if(g.rep>=4){g.deal=t.day;hint="ok";}else hint="refused";}
            case "shop" -> {if(g.wallet>=12&&!g.shop){g.shop=true;g.wallet-=12;t.treasury+=12;hint="ok";}else hint="fail";}
            case "run" -> {if(g.rep>=10){g.runs=true;hint="ok";}else hint="refused";}
            case "cast" -> {
                var keys=new ArrayList<>(t.folk.keySet());t.guests.forEach((key,r)->{if(r.runs)keys.add(key);});
                if(keys.isEmpty())return;g.vote=keys.get(Math.floorMod(i,keys.size()));hint="ok";
            }
            case "order" -> {if(!leader)return;t.order=Math.floorMod(i,Plans.IDS.length);hint="ok";}
            case "priority" -> {if(!leader)return;t.focus=(t.focus+1)%4;}
            case "taxup","taxdown" -> {if(!leader)return;t.tax=Math.clamp(t.tax+(action.equals("taxup")?1:-1),0,5);}
            case "invite" -> {
                if(g.invite!=t.day&&t.qty(BREAD)>=4){t.change(BREAD,-4);g.invite=t.day;t.market=t.day;t.note("party",g.name);g.rep=Math.min(100,g.rep+2);}
                else hint="fail";
                i=0;
            }
            case "treaty" -> {
                if(!leader)return;
                var list=d.state.towns.stream().filter(o->t.relations.containsKey(o.id)).toList();if(list.isEmpty())return;
                Town o=list.get(Math.floorMod(i,list.size()));
                if(t.treasury>=10&&t.relations.get(o.id)<5){t.treasury-=10;o.treasury+=10;t.relations.put(o.id,5);o.relations.put(t.id,5);t.note("ally",o.name);o.note("ally",t.name);}
            }
            default -> {page=action;i=0;}
        }
        if(Settings.AUDIO.get()&&!hint.isEmpty()){
            var sound=hint.equals("fail")||hint.equals("refused")||hint.equals("bankfail")?SoundEvents.VILLAGER_NO:
                hint.startsWith("bank")?SoundEvents.ITEM_PICKUP:action.equals("buy")||action.equals("sell")?SoundEvents.VILLAGER_TRADE:SoundEvents.VILLAGER_YES;
            l.playSound(null,player.blockPosition(),sound,net.minecraft.sounds.SoundSource.NEUTRAL,.6f,1);
        }
        show(player,t,link.actor,link.origin,page,hint,i);
    }
}
