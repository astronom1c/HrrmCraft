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

import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import java.io.*;

final class Plans {
    static final String[] IDS="home lodge hall market store farm workshop smithy yard bakery inn school clinic post plaza pavilion walk bridge lamp park tower wall gate".split(" ");
    record Piece(BlockPos offset,Block block,int cost,BlockState state){}
    record Plan(List<Piece> pieces,int width,int depth,int height,int total){}
    static final Map<Integer,Plan> cache=new HashMap<>();
    static Site newSite(long pos,int type,int style){
        Site site=new Site(pos,type,style);if(hasFloor(type))site.planVersion=type==2?4:2;return site;
    }
    static Plan get(Site site){
        return cache.computeIfAbsent(site.planVersion*1000+site.style*100+site.type,k->read(site.type,site.style,site.planVersion));
    }
    static Plan read(int type,int style,int version){
        String path="/data/hrrmcraft/structure/"+(type==2&&version>=4?"hall_v4":type==2&&version>=3?"hall_v3":type==2&&version>=1?"hall_v2":IDS[type])+".nbt";
        String wood=new String[]{"oak","birch","acacia","spruce","jungle"}[style];
        try(InputStream f=Objects.requireNonNull(Plans.class.getResourceAsStream(path))){
            CompoundTag root=NbtIo.readCompressed(f,NbtAccounter.create(512000));
            var names=root.getListOrEmpty("palette");
            var list=new ArrayList<Piece>();int total=0;
            int width=root.getListOrEmpty("size").getIntOr(0,5),height=root.getListOrEmpty("size").getIntOr(1,6),depth=root.getListOrEmpty("size").getIntOr(2,5);
            if(version>=2&&hasFloor(type)){list.addAll(floorPieces(type,style,width,depth));total=list.stream().mapToInt(Piece::cost).sum();}
            for(Tag entry:root.getListOrEmpty("blocks")){
                CompoundTag b=(CompoundTag)entry;
                CompoundTag entryState=(CompoundTag)names.get(b.getIntOr("state",0));
                String name=entryState.getStringOr("Name","").replace("oak",wood);
                Block block=BuiltInRegistries.BLOCK.getValue(Identifier.parse(name));
                if(block==Blocks.AIR)throw new IOException(name);
                var xyz=b.getListOrEmpty("pos");
                int cost=name.endsWith("_log")||block==Blocks.CRAFTING_TABLE||block==Blocks.COMPOSTER?4:block==Blocks.CHEST?8:1;
                BlockState blockState=block.defaultBlockState();CompoundTag props=entryState.getCompoundOrEmpty("Properties");
                for(String property:props.keySet()){
                    var prop=block.getStateDefinition().getProperty(property);
                    if(prop!=null)blockState=stateValue(blockState,prop,props.getStringOr(property,""));
                }
                list.add(new Piece(new BlockPos(xyz.getIntOr(0,0),xyz.getIntOr(1,0),xyz.getIntOr(2,0)),block,cost,blockState));total+=cost;
            }
            return new Plan(List.copyOf(list),width,depth,height,total);
        }catch(IOException ex){throw new IllegalStateException(path,ex);}
    }
    static <T extends Comparable<T>> BlockState stateValue(BlockState state,net.minecraft.world.level.block.state.properties.Property<T> prop,String value){
        return prop.getValue(value).map(v->state.setValue(prop,v)).orElse(state);
    }
    static boolean hasFloor(int type){return type>=0&&type<14&&type!=5;}
    static boolean floorCovered(int w,int depth,int x,int z){return x>0&&x<w-1&&(z>0&&z<depth-1||z==0&&(depth>=7||x==w/2));}
    static Block floorMaterial(int type,int style,int x,int z,int w){
        if(type==2)return x==w/2?Blocks.POLISHED_ANDESITE:Blocks.STONE_BRICKS;
        if(type==3||type==7||type==8)return Blocks.COBBLESTONE;
        if(type==12)return Blocks.SMOOTH_STONE;
        return new Block[]{Blocks.OAK_PLANKS,Blocks.BIRCH_PLANKS,Blocks.ACACIA_PLANKS,Blocks.SPRUCE_PLANKS,Blocks.JUNGLE_PLANKS}[style];
    }
    static List<Piece> floorPieces(int type,int style,int w,int depth){
        List<Piece> result=new ArrayList<>();
        if(!hasFloor(type))return result;
        for(int z=0;z<depth-1;z++)for(int x=1;x<w-1;x++)if(floorCovered(w,depth,x,z)){
            Block b=floorMaterial(type,style,x,z,w);result.add(new Piece(new BlockPos(x,-1,z),b,1,b.defaultBlockState()));
        }
        return result;
    }
    static boolean ground(BlockState s){
        return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.PODZOL)||s.is(Blocks.SAND)||s.is(Blocks.COARSE_DIRT);
    }
    static boolean open(BlockState s){return s.isAir()||s.is(Blocks.SHORT_GRASS)||s.is(Blocks.SNOW);}
    static boolean valid(ServerLevel l,Ledger d,BlockPos o,int w,int type){
        var plan=get(newSite(0,type,0));return valid(l,d,o,w,plan.depth,Math.max(6,plan.height),type);
    }
    static boolean valid(ServerLevel l,Ledger d,BlockPos o,int w,int depth,int height,int type){
        if(!l.isInWorldBounds(o.above(height))||!l.isInWorldBounds(o.below()))return false;
        for(int x=-1;x<=w;x++)for(int z=-2;z<=depth;z++){
            BlockPos p=o.offset(x,0,z);
            if(!l.hasChunkAt(p)||!l.getWorldBorder().isWithinBounds(p))return false;
            BlockState floor=l.getBlockState(p.below());
            if(!ground(floor)&&!(type==17&&z>0&&z<4&&floor.is(Blocks.WATER)))return false;
            if(d.state.protectedBlocks.contains(p.below().asLong()))return false;
            for(int y=0;y<height;y++){
                var q=p.above(y);
                if(!open(l.getBlockState(q))||d.state.protectedBlocks.contains(q.asLong()))return false;
            }
        }
        return true;
    }
    static void survey(ServerLevel l,Ledger d,Town t){
        if(t.site!=null||t.mayor.isEmpty()||!Settings.BUILDING.get()||t.folk.size()<2)return;
        int n=t.buildings.size();
        boolean needsHall=VillageGuide.hall(t).isEmpty()&&n>0;
        if(t.order<0&&!needsHall&&n>=Math.min(24,2+t.folk.size()+t.tier())){t.reason="idle";return;}
        int type=t.order>=0?t.order:n==0?0:needsHall?2:n==1?0:n==2?new int[]{1,3,14,20}[t.focus]:new int[]{5,4,6,3,11,12,10,9,13,19,22,7,8,15,16,1,18,14,0,20,5}[Math.min(20,n-3)];
        Plan proposed=get(newSite(0,type,t.style));int width=proposed.width;
        int r=type==2?Math.min(24,Settings.RADIUS.get()-6):Settings.RADIUS.get()-6;
        Random rand=new Random(t.bell+(++t.plots)*100003L);
        int x=rand.nextInt(-r,r+1),z=rand.nextInt(-r,r+1);
        if(x*x+z*z<144||x*x+z*z>r*r)return;
        BlockPos at=BlockPos.of(t.bell).offset(x,0,z);
        if(!l.hasChunkAt(at))return;
        BlockPos o=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,at);
        if(l.getBlockState(o.below()).is(Blocks.SNOW))o=o.below();
        for(Town other:d.state.towns)if(other.site!=null&&BlockPos.of(other.site.pos).distSqr(o)<144)return;
        t.reason="survey";
        if(!valid(l,d,o,width,proposed.depth,Math.max(6,proposed.height),type))return;
        t.site=newSite(o.asLong(),type,t.style);t.order=-1;t.reason=t.qty(WOOD)>0?"load":"wood";t.note("order",coords(o));
    }
    static String coords(BlockPos p){return p.getX()+" / "+p.getZ();}
    static boolean place(ServerLevel l,Ledger d,Town t,Person p,Villager v){
        Site s=t.site;
        if(s==null||!Settings.BUILDING.get())return false;
        Plan plan=get(s);
        if(!s.worker.isEmpty()&&!s.worker.equals(v.getStringUUID()))return false;
        BlockPos o=BlockPos.of(s.pos);
        if(s.step>=plan.pieces.size())return finish(l,t,s,plan,o);
        Piece piece=plan.pieces.get(s.step);
        if(s.cargo<piece.cost){
            BlockPos depot=BlockPos.of(t.bell);
            t.reason=t.qty(WOOD)>0?"load":"wood";
            if(!Work.go(l,t,p,v,depot,"load",3))return false;
            int extra=s.cargo;s.cargo=0;
            int left=plan.total;
            for(int i=0;i<s.step;i++)left-=plan.pieces.get(i).cost;
            boolean ok=t.load(p,v.getStringUUID(),left-extra);
            s.cargo+=extra;
            if(!ok)t.reason=p.task="wood";
            return false;
        }
        var target=o.offset(piece.offset);
        if(!l.hasChunkAt(target)||!l.hasChunkAt(o)||!l.hasChunkAt(o.offset(plan.width,0,plan.depth))){t.reason="unloaded";return false;}
        int dx=piece.offset.getX(),dz=piece.offset.getZ();
        BlockPos edge=edge(o,plan,dx,dz);
        // A builder can reach across a small wall from either side. Stay on the ground.
        BlockPos groundTarget=new BlockPos(target.getX(),o.getY(),target.getZ());
        if(v.blockPosition().distSqr(groundTarget)>16){
            if(!Work.go(l,t,p,v,edge,"build",2))return false;
        }else{
            p.attempts=0;p.stalls=0;p.task="build";p.station=s.pos;
            v.getLookControl().setLookAt(target.getX()+.5,target.getY()+.5,target.getZ()+.5);
        }
        if(v.getBoundingBox().intersects(new AABB(target))){
            v.getBrain().setMemoryWithExpiry(MemoryModuleType.WALK_TARGET,new WalkTarget(edge,.65f,0),45);
            if(l.getGameTime()>=t.nextPath){
                t.nextPath=l.getGameTime()+10;t.paths++;
                v.getNavigation().moveTo(edge.getX()+.5,edge.getY(),edge.getZ()+.5,.65);
            }
            return false;
        }
        boolean floor=piece.offset.getY()==-1;
        if(!(floor?ground(l.getBlockState(target)):open(l.getBlockState(target)))||d.state.protectedBlocks.contains(target.asLong())||
            !l.getWorldBorder().isWithinBounds(target)||!l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(target)).isEmpty()){
            t.reason=p.task="blocked";
            if(s.step==0&&++s.obstructions>=40&&t.change(WOOD,s.cargo)){
                t.order=s.type;t.site=null;t.reason="survey";
            }
            return false;
        }
        if(target.getY()==o.getY()&&!ground(l.getBlockState(target.below()))&&!(s.type==17&&l.getBlockState(target.below()).is(Blocks.WATER))&&
            !(s.planVersion>=2&&hasFloor(s.type)&&floorCovered(plan.width,plan.depth,dx,dz)&&l.getBlockState(target.below()).is(floorMaterial(s.type,s.style,dx,dz,plan.width)))){
            t.reason=p.task="blocked";return false;
        }
        if(!l.setBlockAndUpdate(target,piece.state()))return false;
        s.cargo-=piece.cost;s.step++;t.reason="build";
        if(s.step==plan.pieces.size())finish(l,t,s,plan,o);
        return true;
    }
    static BlockPos edge(BlockPos o,Plan plan,int dx,int dz){
        int a=dx+1,b=plan.width-dx,c=dz+1,d=plan.depth-dz;
        int min=Math.min(Math.min(a,b),Math.min(c,d));
        return min==c?o.offset(dx,0,-1):min==d?o.offset(dx,0,plan.depth):min==a?o.offset(-1,0,dz):o.offset(plan.width,0,dz);
    }
    static boolean finish(ServerLevel l,Town t,Site s,Plan plan,BlockPos o){
        for(Piece b:plan.pieces){
            BlockPos at=o.offset(b.offset);
            if(!l.hasChunkAt(at)){t.reason="unloaded";return false;}
            if(!l.getBlockState(at).is(b.block)){t.reason="blocked";return false;}
        }
        if(s.type<14)for(int z=-1;z<=1;z++)for(int y=0;y<2;y++)if(!open(l.getBlockState(o.offset(plan.width/2,y,z)))){t.reason="blocked";return false;}
        t.buildings.add(s);t.site=null;t.prosperity++;t.reason="idle";t.note("built",coords(o));
        if(t.buildings.size()==1)for(Person p:t.folk.values())if(p.job==Job.GARDENER){p.job=Job.COURIER;break;}
        return true;
    }
}
