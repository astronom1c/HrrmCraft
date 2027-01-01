package dev.hrrmcraft;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;

import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import static dev.hrrmcraft.Town.Good.FISH;

/** Runs only on the server thread. Never creates or respawns an animal. */
final class Pets {
    private Pets(){}
    static boolean stray(Cat cat){
        return cat.getType()==EntityType.CAT && cat.isAlive() && !cat.isBaby() && !cat.isTame()
            && cat.getOwnerReference()==null && !cat.hasCustomName() && !cat.isPersistenceRequired()
            && !cat.mayBeLeashed() && !cat.isPassenger() && !cat.isNoAi() && !cat.isInLove();
    }
    static boolean wildFish(LivingEntity entity){
        return entity instanceof AbstractFish fish && (fish.getType()==EntityType.COD||fish.getType()==EntityType.SALMON)
            && fish.isAlive() && !fish.fromBucket() && !fish.hasCustomName() && !fish.isPersistenceRequired()
            && !fish.isPassenger() && !fish.isNoAi();
    }
    private static boolean available(Villager v){
        var b=v.getBrain();
        return v.isAlive()&&!v.isBaby()&&!v.isNoAi()&&!v.isSleeping()&&!v.isTrading()&&!v.isPassenger()
            && !b.isActive(Activity.PANIC)&&!b.isActive(Activity.RAID)&&!b.isActive(Activity.HIDE);
    }
    private static boolean near(Villager v,LivingEntity target){
        return v.distanceToSqr(target)<=12.25 && v.hasLineOfSight(target);
    }
    private static void offer(ServerLevel level,Villager v,Cat cat,boolean adoption){
        v.getLookControl().setLookAt(cat,30,30);
        v.swing(InteractionHand.MAIN_HAND);
        if(Settings.AUDIO.get())cat.playSound(SoundEvents.CAT_EAT,.6f,1);
        if(Settings.FX.get()){
            if(adoption)level.broadcastEntityEvent(cat,(byte)7);
            else level.sendParticles(ParticleTypes.HEART,cat.getX(),cat.getY()+.8,cat.getZ(),2,.15,.1,.15,0);
        }
    }
    static boolean adopt(ServerLevel level,Ledger data,Town town,Villager owner,Cat cat,long now){
        if(!stray(cat)||!available(owner)||owner.level()!=level||cat.level()!=level
            ||data.index.get(owner.getUUID())!=town||!near(owner,cat)
            ||!cat.blockPosition().closerThan(BlockPos.of(town.bell),48)
            ||!EventHooks.canEntityGrief(level,owner))return false;
        // A second village must not reserve a cat whose entity/ledger saves arrived out of order.
        for(Town other:data.state.towns)if(other.pets.containsKey(cat.getUUID()))return false;
        var bond=town.bind(cat.getUUID(),owner.getStringUUID(),Settings.CATS.get(),now);
        if(bond==null)return false;
        cat.setOwner(owner);
        cat.setTame(true,true);
        cat.setOrderedToSit(false);
        cat.setCustomName(Component.literal(bond.name));
        cat.setPersistenceRequired();

        data.setDirty();
        offer(level,owner,cat,true);
        return true;
    }
    static void care(ServerLevel level,Ledger data,Town town,UUID id,long now,long clock){
        var bond=town.pets.get(id);
        if(bond==null||!(level.getEntity(id) instanceof Cat cat)||!cat.isAlive())return;
        var ref=cat.getOwnerReference();
        if(ref==null||!cat.isTame()||!bond.owner.equals(ref.getUUID().toString())){
            // A player or another mod changed this animal. Never force ownership back.
            town.pets.remove(id);data.setDirty();return;
        }
        if(!town.folk.containsKey(bond.owner)){
            // Confirmed death in the roster. Simply unloading the owner never enters here.
            cat.setOrderedToSit(false);cat.setOwner(null);cat.setTame(false,true);
            town.pets.remove(id);data.setDirty();return;
        }
        if(!(level.getEntity(ref.getUUID()) instanceof Villager owner)||!owner.isAlive())return;
        if(cat.mayBeLeashed()||cat.isPassenger()||cat.isNoAi())return;
        boolean home=owner.getBrain().getMemory(MemoryModuleType.HOME)
            .filter(h->h.dimension().equals(level.dimension())&&cat.blockPosition().closerThan(h.pos(),7)).isPresent();
        boolean quiet=owner.isSleeping()||clock>=12500&&clock<23000||clock>=8850&&clock<9500;
        boolean rest=quiet&&(home||cat.blockPosition().closerThan(BlockPos.of(town.bell),24))
            && cat.distanceToSqr(owner)<100 && !cat.isInWater() && !cat.isOnFire() && cat.hurtTime==0
            && !owner.getBrain().isActive(Activity.PANIC)&&!owner.getBrain().isActive(Activity.RAID);
        if(rest!=cat.isOrderedToSit())cat.setOrderedToSit(rest);
        if(cat.hasCustomName()){
            String name=cat.getCustomName().getString();
            if(!bond.name.equals(name)){bond.name=name;data.setDirty();}
        }
        boolean hurt=cat.getHealth()<cat.getMaxHealth();
        if(!bond.needsFish(now,hurt)||town.qty(FISH)==0||!available(owner))return;
        if(!near(owner,cat)){
            if(!rest&&cat.distanceToSqr(owner)<100)approach(town,owner,cat,now);
            return;
        }
        if(town.feed(id,owner.getStringUUID(),now,hurt)){
            if(hurt){
                cat.heal(4);
                if(cat.getHealth()>=cat.getMaxHealth())town.note("catcare",cat.getName().getString());
            }
            data.setDirty();offer(level,owner,cat,false);
        }
    }
    private static void approach(Town t,Villager v,LivingEntity target,long now){
        var p=t.folk.get(v.getStringUUID());
        if(p==null||p.timber!=0||p.job==Town.Job.BUILDER&&t.site!=null||now<t.nextPath
            ||!v.getNavigation().isDone()||v.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET))return;
        v.getBrain().setMemoryWithExpiry(MemoryModuleType.WALK_TARGET,new WalkTarget(target.blockPosition(),.5f,2),90);
        t.paths++;t.nextPath=now+5;
    }
    private static Villager closest(ServerLevel level,Town t,LivingEntity target,boolean needsSlot){
        Villager best=null;double dist=16*16;
        for(String key:t.folk.keySet()){
            if(needsSlot&&t.petOf(key)!=null)continue;
            if(level.getEntity(UUID.fromString(key)) instanceof Villager v&&available(v)){
                double sq=v.distanceToSqr(target);
                if(sq<dist){best=v;dist=sq;}
            }
        }
        return best;
    }
    // A village without a full-time fisher may take one reachable wild fish for a cat.
    private static void forage(ServerLevel l,Ledger data,Town t,AABB bounds,long now){
        if(!Settings.HARVEST.get()||Work.has(t,Town.Job.FISHER))return;
        var shoal=l.getEntitiesOfClass(AbstractFish.class,bounds,Pets::wildFish);
        // Keep owner searches bounded even next to densely stocked ponds.
        for(int i=0;i<Math.min(3,shoal.size());i++){
            var f=shoal.get(Math.floorMod(now/200+i,shoal.size()));
            var v=closest(l,t,f,false);
            if(v==null||!EventHooks.canEntityGrief(l,v))continue;
            if(near(v,f)){
                if(wildFish(f)&&t.change(FISH,1)){
                    f.discard();v.swing(InteractionHand.MAIN_HAND);data.setDirty();
                }
            }else approach(t,v,f,now);
            return;
        }
    }
    static void tick(ServerLevel l,Ledger d,Town t,long now,long clock){
        if(now<t.checkPets)return;
        t.checkPets=now+40;
        if(!t.pets.isEmpty()){
            // One existing cat per visit, UUID lookup only. No chunk tickets or new cat goals.
            int cursor=Math.floorMod(t.petCursor++,t.pets.size());
            var ids=t.pets.keySet().iterator();
            for(int i=0;i<cursor;i++)ids.next();
            care(l,d,t,ids.next(),now,clock);
        }
        if(t.folk.isEmpty()||clock<500||clock>=11800||now<t.seekCat)return;
        t.seekCat=now+200+Math.floorMod(t.id.hashCode(),41);
        int limit=Math.min(Settings.CATS.get(),t.folk.size());
        boolean room=t.pets.size()<limit;
        if(!room&&(t.pets.isEmpty()||t.qty(FISH)>=t.pets.size()))return;
        AABB area=new AABB(BlockPos.of(t.bell)).inflate(36,9,36);
        Cat stray=null;
        if(room){
            var local=l.getEntitiesOfClass(Cat.class,area,Pets::stray);
            if(!local.isEmpty())stray=local.get(Math.floorMod(now/200,local.size()));
        }
        if(t.qty(FISH)<t.pets.size()+(stray==null?0:1)){
            forage(l,d,t,area,now);
        }
        if(stray==null||t.qty(FISH)==0)return;
        var v=closest(l,t,stray,true);
        if(v==null)return;
        if(near(v,stray))adopt(l,d,t,v,stray,now);
        else approach(t,v,stray,now);
    }
    static void born(BabyEntitySpawnEvent event){
        if(event.getChild() instanceof Cat kitten && kitten.level() instanceof ServerLevel level
            && kitten.getOwnerReference()!=null){
            checkInheritance(Ledger.get(level),event,kitten);
        }
    }
    static void checkInheritance(Ledger data,BabyEntitySpawnEvent event,Cat kitten){
        // Vanilla can copy a parent’s owner even when the owner is a villager.
        UUID inherited=kitten.getOwnerReference().getUUID();
        Town t=data.index.get(inherited);
        if(t==null)return;
        for(var parent:new Entity[]{event.getParentA(),event.getParentB()}){
            var pet=t.pets.get(parent.getUUID());
            if(pet!=null&&pet.owner.equals(inherited.toString())){
                kitten.setOwner(null);kitten.setTame(false,true);
                return;
            }
        }
    }
    static void removed(EntityLeaveLevelEvent event){
        if(!(event.getEntity() instanceof Cat cat)||!(event.getLevel() instanceof ServerLevel level))return;
        var reason=cat.getRemovalReason();
        if(reason!=Entity.RemovalReason.KILLED&&reason!=Entity.RemovalReason.DISCARDED)return;
        var data=Ledger.get(level);
        for(Town t:data.state.towns){
            var lost=t.pets.remove(cat.getUUID());
            if(lost!=null){t.note("catgone",lost.name);data.setDirty();break;}
        }
    }
}
