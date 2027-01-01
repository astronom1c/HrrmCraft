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

import net.minecraft.world.item.*;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.event.EventHooks;

final class Work {
    static boolean go(ServerLevel l,Town t,Person p,Villager v,BlockPos dest,String task,int reach){
        p.task=task;
        if(!l.hasChunkAt(dest)){p.task="unloaded";return false;}
        long now=l.getGameTime();
        if(p.target!=dest.asLong()){p.target=dest.asLong();p.attempts=0;p.nextMove=0;p.lastProgress=now;p.lastPosition=v.blockPosition().asLong();}
        if(v.blockPosition().distSqr(dest)<=reach*reach){
            p.attempts=0;p.stalls=0;p.station=p.target;v.getLookControl().setLookAt(dest.getX()+.5,dest.getY()+.5,dest.getZ()+.5);
            return true;
        }
        if(v.blockPosition().asLong()!=p.lastPosition){p.lastPosition=v.blockPosition().asLong();p.lastProgress=now;p.attempts=0;}
        if(now<t.nextPath||now<p.nextMove)return false;
        t.nextPath=now+6;p.nextMove=now+45;
        if(++p.attempts>8&&now-p.lastProgress>220){
            p.task="blocked";t.failures++;p.attempts=0;
            if(t.tree==p.target)t.tree=0;
            if(t.farm==p.target)t.farm=0;
            p.work=now+180;
            if(++p.stalls>=2&&(p.job==Job.BUILDER||p.job==Job.LOGGER)){
                Person next=null;double best=Double.MAX_VALUE;
                for(var entry:t.folk.entrySet()){
                    Person q=entry.getValue();
                    if(q==p||q.job==Job.LOGGER||q.job==Job.BUILDER||q.timber!=0||q.stuckUntil>now)continue;
                    if(l.getEntity(UUID.fromString(entry.getKey())) instanceof Villager alternate&&alternate.isAlive()&&!alternate.isPassenger()){
                        double dist=alternate.blockPosition().distSqr(BlockPos.of(t.bell));
                        if(dist<best){next=q;best=dist;}
                    }
                }
                if(next!=null){
                    if(p.job==Job.BUILDER&&t.site!=null)t.site.worker="";
                    Job role=p.job;p.job=next.job;next.job=role;
                    next.timber=p.timber;p.timber=0;p.stuckUntil=now+6000;p.stalls=0;
                    next.attempts=0;next.stalls=0;next.work=now+10;
                    t.note("replace",next.name);
                }
            }
            return false;
        }
        t.paths++;
        v.getBrain().setMemoryWithExpiry(MemoryModuleType.WALK_TARGET,new WalkTarget(dest,.65f,Math.max(1,reach-1)),80);
        if(v.getNavigation().isDone()||now-p.lastProgress>100)v.getNavigation().moveTo(dest.getX()+.5,dest.getY(),dest.getZ()+.5,.65);
        return false;
    }
    static void scan(ServerLevel l,Ledger d,Town t){
        BlockPos c=BlockPos.of(t.bell);int r=Settings.RADIUS.get()+6,w=r*2+1;
        for(int i=0;i<32;i++){
            int k=(int)Math.floorMod((long)++t.scan*(w*2+1),w*w);
            BlockPos at=c.offset(k%w-r,0,k/w-r);
            if(!l.hasChunkAt(at))continue;
            BlockPos top=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,at);
            BlockPos ground=top.below();
            BlockState b=l.getBlockState(ground),u=l.getBlockState(top);
            if(t.tree==0&&b.is(BlockTags.LOGS)&&ground.distSqr(c)>64){
                BlockPos base=ground;
                for(int j=0;j<7&&l.getBlockState(base.below()).is(b.getBlock());j++)base=base.below();
                if(height(l,d,base)>0)t.tree=base.asLong();
            }
            if(t.farm==0&&u.is(Blocks.WHEAT)&&u.getValue(CropBlock.AGE)==7)t.farm=top.asLong();
            if(t.water==0&&b.is(Blocks.WATER))t.water=ground.asLong();
            if(t.flower==0&&u.is(Blocks.SHORT_GRASS))t.flower=top.asLong();
            if(t.mine==0&&b.is(Blocks.IRON_ORE)&&!d.state.protectedBlocks.contains(ground.asLong()))t.mine=ground.asLong();
        }
    }
    static int height(ServerLevel l,Ledger d,BlockPos pos){
        var b=l.getBlockState(pos);
        if(!b.is(BlockTags.LOGS)||!Plans.ground(l.getBlockState(pos.below())))return 0;
        int n=0,leaves=0;
        while(n<8&&l.getBlockState(pos.above(n)).is(b.getBlock())){
            var q=pos.above(n++);
            if(d.state.protectedBlocks.contains(q.asLong()))return 0;
            for(Direction dir:Direction.Plane.HORIZONTAL){
                if(!l.hasChunkAt(q.relative(dir)))return 0;
                var side=l.getBlockState(q.relative(dir));
                if(side.is(BlockTags.LEAVES)&&side.hasProperty(LeavesBlock.PERSISTENT)&&!side.getValue(LeavesBlock.PERSISTENT))leaves++;
                else if(!Plans.open(side)&&!side.is(Blocks.TALL_GRASS)&&!side.is(Blocks.VINE))return 0;
            }
        }
        return n>=4&&n<8&&leaves>=4&&l.getBlockState(pos.above(n)).is(BlockTags.LEAVES)?n:0;
    }
    static boolean timber(ServerLevel l,Ledger d,Town t,Person p,Villager v){
        if(p.timber>0){
            if(!go(l,t,p,v,BlockPos.of(t.bell),"carry",3)||!t.change(WOOD,p.timber))return false;
            p.timber=0;return true;
        }
        if(t.tree==0||t.qty(WOOD)>180){p.task=t.qty(WOOD)>180?"idle":"tree";return false;}
        BlockPos pos=BlockPos.of(t.tree);
        if(!go(l,t,p,v,pos,"chop",3))return false;
        int n=height(l,d,pos);t.tree=0;
        if(n==0||!Settings.HARVEST.get())return false;
        Block log=l.getBlockState(pos).getBlock();
        Block sap=log==Blocks.OAK_LOG?Blocks.OAK_SAPLING:log==Blocks.BIRCH_LOG?Blocks.BIRCH_SAPLING:
            log==Blocks.SPRUCE_LOG?Blocks.SPRUCE_SAPLING:log==Blocks.ACACIA_LOG?Blocks.ACACIA_SAPLING:
            log==Blocks.JUNGLE_LOG?Blocks.JUNGLE_SAPLING:log==Blocks.CHERRY_LOG?Blocks.CHERRY_SAPLING:null;
        if(sap==null)return false;
        // Reserve the bottom section for coppicing; only the upper logs become boards.
        for(int y=n-1;y>0;y--)if(l.removeBlock(pos.above(y),false))p.timber+=4;
        if(l.getBlockState(pos).is(log))l.setBlockAndUpdate(pos,sap.defaultBlockState());
        return p.timber>0;
    }
    static boolean harvest(ServerLevel l,Town t,Person p,Villager v){
        if(t.farm==0){p.task="field";return false;}
        var pos=BlockPos.of(t.farm);
        if(!go(l,t,p,v,pos,"reap",2))return false;
        t.farm=0;
        var crop=l.getBlockState(pos);
        if(!crop.is(Blocks.WHEAT)||crop.getValue(CropBlock.AGE)<7||t.qty(WHEAT)>=1000||!Settings.HARVEST.get())return false;
        if(!l.setBlockAndUpdate(pos,Blocks.WHEAT.defaultBlockState()))return false;
        t.change(WHEAT,1);if(t.qty(WHEAT)%12==0)t.note("harvest",p.name);
        return true;
    }
    static boolean shear(ServerLevel l,Town t,Person p,Villager v){
        if(!Settings.HARVEST.get()||t.qty(WOOL)>15)return false;
        var flock=l.getEntitiesOfClass(Sheep.class,new AABB(BlockPos.of(t.bell)).inflate(36,9,36),Sheep::readyForShearing);
        if(flock.isEmpty()){p.task="flock";return false;}
        var sheep=flock.getFirst();
        if(!go(l,t,p,v,sheep.blockPosition(),"shear",3)||!sheep.readyForShearing())return false;
        sheep.setSheared(true);t.change(WOOL,1);return true;
    }
    static boolean furnish(ServerLevel l,Town t,Person p,Villager v){
        if(!Settings.BUILDING.get()||t.qty(WOOL)<3||t.qty(WOOD)<3)return false;
        for(Site s:t.buildings)if(s.type<=1&&!s.furnished){
            var foot=BlockPos.of(s.pos).offset(1,0,2);var head=foot.south();
            if(!go(l,t,p,v,foot,"bed",3))return true;
            if(!l.hasChunkAt(head)||!l.isEmptyBlock(head)||!l.isEmptyBlock(foot)||!Plans.ground(l.getBlockState(head.below()))||!Plans.ground(l.getBlockState(foot.below())))continue;
            var state=Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
            if(!l.setBlock(foot,state,2))return true;
            if(!l.setBlock(head,state.setValue(BedBlock.PART,BedPart.HEAD),3)){l.removeBlock(foot,false);return true;}
            t.change(WOOL,-3);t.change(WOOD,-3);s.furnished=true;t.note("bed",p.name);return true;
        }
        return false;
    }
    static boolean produce(ServerLevel l,Ledger d,Town t,Person p,Villager v){
        BlockPos c=BlockPos.of(t.bell);
        switch(p.job){
            case LOGGER: return timber(l,d,t,p,v);
            case BUILDER: if(furnish(l,t,p,v))return false; return Plans.place(l,d,t,p,v);
            case FARMER: if(t.farm!=0)return harvest(l,t,p,v);
                if(t.qty(WHEAT)>=3&&!has(t,Job.BAKER))return bake(l,t,p,v,station(t,p.job));
                return shear(l,t,p,v);
            case GARDENER: if(t.farm!=0)return harvest(l,t,p,v);
                if(t.flower!=0&&t.qty(WHEAT)>=9&&Settings.HARVEST.get()){
                    var at=BlockPos.of(t.flower);
                    if(!go(l,t,p,v,at,"plant",2))return false;
                    t.flower=0;
                    if(l.getBlockState(at).is(Blocks.SHORT_GRASS)&&l.getBlockState(at.below()).is(Blocks.GRASS_BLOCK)&&l.setBlockAndUpdate(at,Blocks.HAY_BLOCK.defaultBlockState())){
                        // A haystack needs nine wheat, including the first sheaf.
                        if(t.qty(WHEAT)>=9)return t.change(WHEAT,-9);
                        l.setBlockAndUpdate(at,Blocks.SHORT_GRASS.defaultBlockState());
                    }
                }
                return false;
            case BAKER: return bake(l,t,p,v,station(t,p.job));
            case RANCHER: return shear(l,t,p,v);
            case GUARD:
                var threats=l.getEntitiesOfClass(Monster.class,new AABB(c).inflate(20,6,20),m->m.isAlive()&&m.getTarget() instanceof Villager);
                if(threats.isEmpty()){int sector=Math.floorMod((int)(l.getGameTime()/240),4);BlockPos edge=c.relative(new Direction[]{Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}[sector],12);if(l.hasChunkAt(edge))go(l,t,p,v,l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,edge),"guard",3);return false;}
                Monster m=threats.getFirst();
                return go(l,t,p,v,m.blockPosition(),"guard",3)&&v.hasLineOfSight(m)&&m.hurtServer(l,l.damageSources().mobAttack(v),3);
            case MEDIC:
                var hurt=l.getEntitiesOfClass(Villager.class,new AABB(c).inflate(26,8,26),a->a.getHealth()<a.getMaxHealth()&&a.isAlive());
                if(hurt.isEmpty()||t.qty(BREAD)==0)return false;
                Villager patient=hurt.getFirst();
                if(!go(l,t,p,v,patient.blockPosition(),"heal",3))return false;
                t.change(BREAD,-1);patient.heal(4);t.note("heal",p.name);return true;
            case MINER:
                if(t.mine==0){p.task="ore";return false;}
                var ore=BlockPos.of(t.mine);
                if(!go(l,t,p,v,ore,"mine",3))return false;
                t.mine=0;
                if(Settings.HARVEST.get()&&l.getBlockState(ore).is(Blocks.IRON_ORE)&&!d.state.protectedBlocks.contains(ore.asLong())&&l.removeBlock(ore,false))return t.change(IRON,1);
                return false;
            case FISHER:
                var fish=l.getEntitiesOfClass(LivingEntity.class,new AABB(c).inflate(32,10,32),Pets::wildFish);
                if(fish.isEmpty()||!Settings.HARVEST.get())return false;
                var f=fish.getFirst();
                if(!go(l,t,p,v,f.blockPosition(),"fish",3)||!Pets.wildFish(f)||!v.hasLineOfSight(f)||!t.change(FISH,1))return false;
                f.discard();return true;
            default:return civic(l,d,t,p,v,c);
        }
    }
    // Real workplaces when the village has built them; a bell is only the temporary office.
    static BlockPos station(Town t,Job role){
        int kind=switch(role){
            case BAKER,COOK -> 9;
            case FARMER,GARDENER -> 5;
            case MERCHANT -> 3;
            case SMITH -> 7;
            case RANCHER -> 8;
            case TEACHER -> 11;
            case MEDIC -> 12;
            case POSTMAN,COURIER -> 13;
            case ARCHITECT,CLERK,BANKER -> 2;
            case GUARD -> 20;
            case MINER -> 8;
            default -> 4;
        };
        return t.buildings.stream().filter(s->s.type==kind).findFirst()
            .map(s->BlockPos.of(s.pos).offset(Plans.get(s).width()/2,0,-1)).orElse(BlockPos.of(t.bell));
    }
    static void leisure(ServerLevel l,Town t,String key,Person p,Villager v,long now){
        if(p.converseUntil>now||p.work>now||v.isTrading()||v.isSleeping()||v.isNoAi())return;
        if(v.getBrain().isActive(Activity.PANIC)||v.getBrain().isActive(Activity.RAID)||v.getBrain().isActive(Activity.HIDE))return;
        p.work=now+100;
        if(t.mayor.equals(key)&&VillageGuide.hall(t).isPresent()){
            go(l,t,p,v,VillageGuide.center(t),"meeting",3);return;
        }
        if(!p.friend.isBlank()){
            try{if(l.getEntity(UUID.fromString(p.friend)) instanceof Villager f&&f.isAlive()&&f.distanceToSqr(v)<144){
                go(l,t,p,v,f.blockPosition(),"social",3);return;
            }}catch(IllegalArgumentException ignored){}
        }
        go(l,t,p,v,BlockPos.of(t.bell),"social",4);
    }
    static boolean has(Town t,Job job){return t.folk.values().stream().anyMatch(a->a.job==job);}
    static boolean bake(ServerLevel l,Town t,Person p,Villager v,BlockPos c){
        if(t.qty(WHEAT)<3){p.task="field";return false;}
        if(!go(l,t,p,v,c,"bake",3)||!t.craft(WHEAT,3,BREAD,1))return false;
        if(t.qty(BREAD)>6&&v.getInventory().canAddItem(new ItemStack(Items.BREAD))){
            v.getInventory().addItem(new ItemStack(Items.BREAD));t.change(BREAD,-1);
        }
        return true;
    }
    static boolean civic(ServerLevel l,Ledger d,Town t,Person p,Villager v,BlockPos c){
        if(p.job==Job.COURIER){
            for(var entry:t.folk.entrySet()){
                var q=entry.getValue();
                if(q.timber<=0)continue;
                if(l.getEntity(UUID.fromString(entry.getKey())) instanceof Villager other){
                    if(!go(l,t,p,v,other.blockPosition(),"carry",3))return false;
                    p.timber+=q.timber;q.timber=0;return false;
                }
            }
            if(p.timber>0)return timber(l,d,t,p,v);
            return shear(l,t,p,v);
        }
        if(!go(l,t,p,v,station(t,p.job),"desk",3))return false;
        switch(p.job){
            case SMITH:
                if(t.qty(WOOD)>0&&t.craft(IRON,2,TOOL,1)){t.change(WOOD,-1);return true;}break;
            case COOK:
                if(t.qty(FISH)>t.pets.size()&&t.qty(WOOD)>0&&t.craft(FISH,1,MEAL,1)){t.change(WOOD,-1);return true;}break;
            case TEACHER:
                for(var q:t.folk.values())if(q.xp<p.xp+5&&q.xp<20){q.xp++;return true;}break;
            case ARCHITECT: if(t.site==null){Plans.survey(l,d,t);return t.site!=null;}break;
            case BANKER: case CLERK:
                for(var q:t.folk.values())if(q.wallet>18&&t.treasury<60){q.wallet-=2;t.treasury+=2;return false;}break;
            case MERCHANT: case POSTMAN:
                for(Town o:d.state.towns)if(o!=t&&t.relations.containsKey(o.id)&&o.qty(BREAD)>6&&t.qty(BREAD)<3&&t.qty(WOOD)>12){
                    if(route(l,c,BlockPos.of(o.bell))){trade(t,o);return true;}
                }break;
            default:break;
        }
        return false;
    }
    static boolean route(ServerLevel l,BlockPos a,BlockPos b){
        if(a.distSqr(b)>256*256)return false;
        for(int i=0;i<=32;i++)if(!l.hasChunkAt(a.offset((b.getX()-a.getX())*i/32,0,(b.getZ()-a.getZ())*i/32)))return false;
        return true;
    }
    static void trade(Town t,Town o){
        if(o.qty(BREAD)<3||t.qty(WOOD)<6||t.qty(BREAD)>99997||o.qty(WOOD)>99994)return;
        t.change(WOOD,-6);o.change(WOOD,6);o.change(BREAD,-3);t.change(BREAD,3);
        int score=Math.min(10,t.relations.getOrDefault(o.id,0)+2);
        t.relations.put(o.id,score);o.relations.put(t.id,score);t.note("trade",o.name);o.note("trade",t.name);
    }
    static void act(ServerLevel l,Ledger d,Town t,String key,Person p,long now){
        if(now<p.work||!(l.getEntity(UUID.fromString(key)) instanceof Villager v)||!v.isAlive()||v.isBaby())return;
        if(now<p.converseUntil){p.task="talking";return;}
        if(v.isTrading()||v.isSleeping()||v.isPassenger()||v.isNoAi()){p.task="rest";return;}
        var brain=v.getBrain();
        if(brain.isActive(Activity.PANIC)||brain.isActive(Activity.RAID)||brain.isActive(Activity.HIDE)){p.task="danger";return;}
        if(!EventHooks.canEntityGrief(l,v)){p.task="protected";return;}
        p.task="idle";
        if(p.hunger>=6&&(t.qty(BREAD)>0||t.qty(MEAL)>0)){
            if(go(l,t,p,v,station(t,Job.BAKER),"eat",3)){
                int before=p.hunger;t.meal(p);if(p.hunger>=6&&t.change(MEAL,-1))p.hunger=0;
                if(p.hunger<before){p.work=now+80;p.task="eat";return;}
            }else {p.work=now+40;return;}
        }
        long delay=p.job==Job.BUILDER?Settings.BUILD.get():60+p.mood*7;
        p.work=now+Math.max(5,(delay*100/Settings.SPEED.get())*(p.hunger>=8?2:1));
        if(p.tired>=15){p.tired=0;p.task="rest";p.work+=140;return;}
        if(produce(l,d,t,p,v)){
            p.tired++;
            if(p.tired%5==0)p.hunger=Math.min(10,p.hunger+1);
            t.meal(p);
            if(p.hunger>5&&t.change(MEAL,-1))p.hunger=0;
            if(t.qty(TOOL)>0&&p.xp%20==0){t.change(TOOL,-1);p.work=now+10;}
            int shift=p.job==Job.BUILDER?12:p.job==Job.LOGGER?2:3;
            t.reward(p,p.shifts++%shift==0?Settings.WAGE.get():0);v.swing(InteractionHand.MAIN_HAND);
            if(Settings.AUDIO.get()){
                var sound=switch(p.job){
                    case LOGGER->net.minecraft.sounds.SoundEvents.WOOD_BREAK;
                    case BUILDER->net.minecraft.sounds.SoundEvents.WOOD_PLACE;
                    case FARMER,GARDENER->net.minecraft.sounds.SoundEvents.VILLAGER_WORK_FARMER;
                    case FISHER->net.minecraft.sounds.SoundEvents.VILLAGER_WORK_FISHERMAN;
                    case SMITH,MINER->net.minecraft.sounds.SoundEvents.VILLAGER_WORK_TOOLSMITH;
                    case BAKER,COOK->net.minecraft.sounds.SoundEvents.VILLAGER_WORK_BUTCHER;
                    case RANCHER->net.minecraft.sounds.SoundEvents.VILLAGER_WORK_SHEPHERD;
                    case TEACHER,CLERK->net.minecraft.sounds.SoundEvents.VILLAGER_WORK_LIBRARIAN;
                    case MERCHANT,BANKER->net.minecraft.sounds.SoundEvents.VILLAGER_TRADE;
                    default->net.minecraft.sounds.SoundEvents.VILLAGER_AMBIENT;
                };
                l.playSound(null,v.blockPosition(),sound,net.minecraft.sounds.SoundSource.NEUTRAL,.5f,1f);
            }
            if(Settings.FX.get()){
                Item icon=switch(p.job){
                    case LOGGER -> Items.WOODEN_AXE;
                    case BUILDER -> Items.OAK_PLANKS;
                    case FARMER,GARDENER -> Items.WHEAT;
                    case BAKER,COOK -> Items.BREAD;
                    case RANCHER -> Items.SHEARS;
                    case GUARD -> Items.SHIELD;
                    case MEDIC -> Items.APPLE;
                    case MINER -> Items.STONE_PICKAXE;
                    case FISHER -> Items.COD;
                    default -> Items.EMERALD;
                };
                l.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM,new ItemStack(icon)),v.getX(),v.getY()+1.3,v.getZ(),3,.2,.1,.2,.04);
            }
            if(Settings.FX.get())l.sendParticles(ParticleTypes.HAPPY_VILLAGER,v.getX(),v.getY()+2,v.getZ(),2,.2,.1,.2,0);
        }
    }
}
