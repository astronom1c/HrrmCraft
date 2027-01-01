package dev.hrrmcraft;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import static dev.hrrmcraft.Town.Good.FISH;

final class PetChecks {
    static <T extends Mob> T natural(ServerLevel level, EntityType<T> type,BlockPos at){
        T mob=type.create(level,EntitySpawnReason.NATURAL);
        mob.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5);
        level.addFreshEntity(mob);
        return mob;
    }
    static void cats(GameTestHelper h){
        ServerLevel l=h.getLevel();
        BlockPos at=h.absolutePos(new BlockPos(4,2,20));
        for(int x=-4;x<=17;x++)for(int z=-4;z<=4;z++){
            l.setBlockAndUpdate(at.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
            for(int y=0;y<4;y++)l.setBlockAndUpdate(at.offset(x,y,z),Blocks.AIR.defaultBlockState());
        }
        var bell=at.north(3);
        l.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
        Villager owner=natural(l,EntityType.VILLAGER,at);
        Ledger d=new Ledger();Town t=d.join(l,owner,bell);
        Cat cat=natural(l,EntityType.CAT,at.east(2));
        h.assertTrue(!Pets.adopt(l,d,t,owner,cat,10)&&!cat.isTame(),"free taming");
        var cod=natural(l,EntityType.COD,at.south());
        cod.setFromBucket(true);
        h.assertTrue(!Pets.wildFish(cod),"bucket fish eligible");
        cod.setFromBucket(false);
        Pets.tick(l,d,t,50,2000);
        h.assertTrue(cod.isRemoved()&&cat.isOwnedBy(owner)&&cat.isTame()&&cat.hasCustomName(),"autonomous catch or adoption");
        h.assertTrue(t.pets.size()==1&&t.qty(FISH)==0,"fish not consumed exactly once");
        UUID id=cat.getUUID();
        t.change(FISH,4);
        h.assertTrue(!Pets.adopt(l,d,t,owner,cat,51)&&t.qty(FISH)==4,"duplicate");
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var other=natural(l,EntityType.CAT,at.north());
        other.tame(player);
        h.assertTrue(!Pets.stray(other)&&!Pets.adopt(l,d,t,owner,other,52)&&other.isOwnedBy(player),"player cat stolen");
        var kitten=cat.getBreedOffspring(l,other);
        var birth=new net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent(cat,other,kitten);
        h.assertTrue(kitten!=null&&kitten.isOwnedBy(owner),"vanilla inheritance");
        Pets.checkInheritance(d,birth,kitten);
        h.assertTrue(!kitten.isTame()&&kitten.getOwnerReference()==null&&t.pets.size()==1,"second inherited pet");
        var playersKitten=other.getBreedOffspring(l,cat);
        birth=new net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent(other,cat,playersKitten);
        Pets.checkInheritance(d,birth,playersKitten);
        h.assertTrue(playersKitten.isOwnedBy(player),"player kitten ownership");
        other.setNoAi(true);
        var named=natural(l,EntityType.CAT,at.west());
        named.setCustomName(Component.literal("Guest"));
        h.assertTrue(!Pets.stray(named),"named stray stolen");
        named.discard();
        var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,l.registryAccess());
        cat.saveWithoutId(output);
        var loaded=EntityType.CAT.create(l,EntitySpawnReason.NATURAL);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,l.registryAccess(),output.buildResult()));
        var saved=Ledger.CODEC.encodeStart(NbtOps.INSTANCE,d).getOrThrow();
        var restored=Ledger.CODEC.parse(NbtOps.INSTANCE,saved).getOrThrow();
        var r=restored.state.towns.getFirst();
        h.assertTrue(loaded.getUUID().equals(id)&&loaded.isOwnedBy(owner)&&loaded.isTame()
            &&loaded.getName().getString().equals(r.pets.get(id).name)&&r.pets.size()==1,"owner or name lost on save");
        cat.setHealth(cat.getMaxHealth()-4);
        Pets.care(l,restored,r,id,649,2000);
        h.assertTrue(r.qty(FISH)==4,"injury cooldown");
        Pets.care(l,restored,r,id,650,2000);
        Pets.care(l,restored,r,id,650,2000);
        h.assertTrue(cat.getHealth()==cat.getMaxHealth()&&r.qty(FISH)==3,"care paid twice");
        Pets.care(l,restored,r,id,12650,13000);
        h.assertTrue(cat.isOrderedToSit()&&r.qty(FISH)==2,"evening rest and meal");
        Pets.care(l,restored,r,id,12690,1000);
        h.assertTrue(!cat.isOrderedToSit()&&r.qty(FISH)==2,"morning wake up");
        owner.setNoAi(true);
        owner.snapTo(at.getX()+13.5,at.getY(),at.getZ()+.5);
        double initial=owner.distanceToSqr(cat);
        h.assertTrue(initial>100&&initial<144,"follow fixture outside walking range");
        for(int dt:new int[]{5,25,55,80})h.runAfterDelay(dt,()->System.out.println("CAT WALK tick="+cat.tickCount+" pos="+cat.position()+" owner="+owner.position()+" canMove="+!cat.unableToMoveToOwner()+" pathDone="+cat.getNavigation().isDone()+" sq="+owner.distanceToSqr(cat)));
        h.runAfterDelay(85,()->{
            h.assertTrue(owner.distanceToSqr(cat)<81,"vanilla follow did not walk closer");
            r.resign(owner.getStringUUID());
            Pets.care(l,restored,r,id,13000,2000);
            h.assertTrue(!cat.isTame()&&cat.getOwnerReference()==null&&r.pets.isEmpty(),"owner death handling");
            owner.discard();cat.discard();other.discard();h.succeed();
        });
    }
}
