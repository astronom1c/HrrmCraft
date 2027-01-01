package dev.hrrmcraft;

import java.util.*;
import net.minecraft.core.BlockPos;

/** Visual territory index in 16x16 chunks. Display only; it does not claim blocks or prevent interactions. */
final class Territory {
    static int radius(Town t){
        BlockPos b=BlockPos.of(t.bell);int cx=b.getX()>>4,cz=b.getZ()>>4,r=1;
        for(var s:t.buildings){BlockPos p=BlockPos.of(s.pos);r=Math.max(r,Math.max(Math.abs((p.getX()>>4)-cx),Math.abs((p.getZ()>>4)-cz)));}
        if(t.site!=null){BlockPos p=BlockPos.of(t.site.pos);r=Math.max(r,Math.max(Math.abs((p.getX()>>4)-cx),Math.abs((p.getZ()>>4)-cz)));}
        return Math.clamp(Math.max(r,1+t.tier()/2),1,6);
    }
    static List<Menu.Zone> zones(Ledger d,Town current){
        BlockPos origin=BlockPos.of(current.bell);int cx=origin.getX()>>4,cz=origin.getZ()>>4;
        record Claim(Town t,int x,int z,int radius){}
        var claims=new ArrayList<Claim>();
        for(Town t:d.state.towns){BlockPos b=BlockPos.of(t.bell);int x=b.getX()>>4,z=b.getZ()>>4;
            if(Math.abs(x-cx)<=16&&Math.abs(z-cz)<=16)claims.add(new Claim(t,x,z,radius(t)));
        }
        var result=new ArrayList<Menu.Zone>();int[] colors={0xFFBD86EC,0xFFE9A545,0xFF55B8E8,0xFFD66C97,0xFFD9D36B};
        for(int x=cx-9;x<=cx+9;x++)for(int z=cz-9;z<=cz+9;z++){
            Claim best=null;int dist=Integer.MAX_VALUE;
            for(Claim c:claims){int dx=x-c.x,dz=z-c.z;if(Math.abs(dx)>c.radius||Math.abs(dz)>c.radius)continue;
                int score=dx*dx+dz*dz;
                if(score<dist||score==dist&&(best==null||c.t.id.compareTo(best.t.id)<0)){best=c;dist=score;}
            }
            if(best!=null)result.add(new Menu.Zone(x,z,best.t.name,best.t==current?0xFF7BE29D:colors[Math.floorMod(best.t.id.hashCode(),colors.length)]));
        }
        return List.copyOf(result);
    }
}