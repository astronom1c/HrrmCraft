package dev.hrrmcraft;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;

/** Terrain preview uses only chunks already present on the client. A single cached 64x64 texture, not per-frame scans. */
final class VillageMap implements AutoCloseable {
    static final int RES=64;
    static final Identifier ID=Identifier.parse("hrrmcraft:village_terrain");
    final int centerX,centerZ;
    int radius=32;DynamicTexture texture;
    VillageMap(int x,int z){centerX=x;centerZ=z;refresh();}
    void zoom(boolean in){int next=Math.clamp(in?radius/2:radius*2,16,128);if(next!=radius){radius=next;refresh();}}
    void refresh(){
        var mc=Minecraft.getInstance();if(mc.level==null)return;
        var level=mc.level;NativeImage img=new NativeImage(RES,RES,false);
        for(int z=0;z<RES;z++){
            int previous=Integer.MIN_VALUE;
            for(int x=0;x<RES;x++){
                int wx=centerX-radius+(int)((x+.5)*2*radius/RES),wz=centerZ-radius+(int)((z+.5)*2*radius/RES);
                BlockPos pos=new BlockPos(wx,0,wz);
                if(!level.hasChunkAt(pos)){img.setPixel(x,z,0xFF493F36);continue;}
                int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING,wx,wz)-1;
                MapColor c=MapColor.NONE;BlockPos at=new BlockPos(wx,y,wz);
                for(int depth=0;depth<6&&c==MapColor.NONE;depth++){
                    var state=level.getBlockState(at.below(depth));c=state.getMapColor(level,at.below(depth));
                }
                int color=c==MapColor.NONE?0x6E6854:c.col;
                float shade=previous==Integer.MIN_VALUE?1f:y>previous?1.13f:y<previous?.81f:.98f;previous=y;
                int red=Math.clamp((int)(((color>>16)&255)*shade),0,255);
                int green=Math.clamp((int)(((color>>8)&255)*shade),0,255);
                int blue=Math.clamp((int)((color&255)*shade),0,255);
                img.setPixel(x,z,0xff000000|(red<<16)|(green<<8)|blue);
            }
        }
        if(texture!=null)mc.getTextureManager().release(ID);
        texture=new DynamicTexture(()->"HrrmCraft terrain",img);mc.getTextureManager().register(ID,texture);texture.upload();
    }
    boolean contains(int dx,int dz){return Math.abs(dx)<radius&&Math.abs(dz)<radius;}
    int point(int start,int offset,int size){return start+size/2+offset*size/(radius*2);}
    void draw(GuiGraphics g,int x,int y,int size,Menu.View v){
        var mc=Minecraft.getInstance();g.fill(x-2,y-2,x+size+2,y+size+2,0xFF372D21);
        if(texture!=null)g.blit(RenderPipelines.GUI_TEXTURED,ID,x,y,0,0,size,size,RES,RES,RES,RES);
        else g.fill(x,y,x+size,y+size,0xFF635447);
        g.enableScissor(x,y,x+size,y+size);
        for(var zone:v.zones()){
            int dx=zone.chunkX()*16-centerX,dz=zone.chunkZ()*16-centerZ;
            if(dx>radius||dx+16<-radius||dz>radius||dz+16<-radius)continue;
            int a=point(x,dx,size),b=point(y,dz,size),c=point(x,dx+16,size),d=point(y,dz+16,size);
            int tint=0x35000000|(zone.color()&0xFFFFFF),edge=0x99000000|(zone.color()&0xFFFFFF);
            g.fill(a,b,c,d,tint);g.fill(a,b,c,b+1,edge);g.fill(a,b,a+1,d,edge);g.fill(c-1,b,c,d,edge);g.fill(a,d-1,c,d,edge);
        }
        int color=0x506B7A58;
        for(int wx=Math.floorDiv(centerX-radius,16)*16;wx<=centerX+radius;wx+=16){int a=point(x,wx-centerX,size);g.fill(a,y,a+1,y+size,color);}
        for(int wz=Math.floorDiv(centerZ-radius,16)*16;wz<=centerZ+radius;wz+=16){int b=point(y,wz-centerZ,size);g.fill(x,b,x+size,b+1,color);}
        int cx=x+size/2,cy=y+size/2;g.renderItem(new ItemStack(Items.BELL),cx-8,cy-8);
        for(var pin:v.pins()){
            if(!contains(pin.x(),pin.z()))continue;
            int a=point(x,pin.x(),size),b=point(y,pin.z(),size);
            int dot=pin.type()==-3?2:pin.type()==-2?4:3;
            int c=pin.type()==-2?0xFFFFDA50:pin.type()==-3?0xFF8FEDA1:pin.type()==2?0xFFE8733B:0xFF59C8BF;
            g.fill(a-dot-1,b-dot-1,a+dot+1,b+dot+1,0xFF362A21);g.fill(a-dot,b-dot,a+dot,b+dot,c);
        }
        if(mc.player!=null){
            int dx=mc.player.getBlockX()-centerX,dz=mc.player.getBlockZ()-centerZ;
            if(contains(dx,dz)){
                int a=point(x,dx,size),b=point(y,dz,size);double angle=Math.toRadians(mc.player.getYRot());
                int nx=(int)Math.round(-Math.sin(angle)*6),nz=(int)Math.round(Math.cos(angle)*6);
                g.fill(a-3,b-3,a+4,b+4,0xFF183D58);g.fill(a-2,b-2,a+3,b+3,0xFFF6FFFF);
                g.fill(a+nx-2,b+nz-2,a+nx+3,b+nz+3,0xFF64BFFF);
            }
        }
        g.drawCenteredString(mc.font,"N",x+size/2,y+2,0xFFFFFFFF);
        g.drawString(mc.font,(radius*2)+"m",x+3,y+size-10,0xFFFFFFFF);
        g.disableScissor();
    }
    @Override public void close(){if(texture!=null){Minecraft.getInstance().getTextureManager().release(ID);texture=null;}}
}