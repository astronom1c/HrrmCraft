package dev.hrrmcraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

final class QuestGuideOverlay {
    static QuestGuide.State state=QuestGuide.NONE;
    static final Item[] GOODS={Items.OAK_PLANKS,Items.WHEAT,Items.BREAD,Items.WHITE_WOOL,Items.IRON_INGOT,Items.COD,Items.COOKED_COD,Items.IRON_PICKAXE};
    static void draw(Minecraft mc,GuiGraphics g){
        var s=state;if(s.stage()==0||mc.screen!=null||mc.options.hideGui||mc.player.isSpectator()||g.guiWidth()<280)return;
        int w=Math.min(168,g.guiWidth()/2-8),x=g.guiWidth()-w-8,y=28;
        boolean task=s.stage()==3;int h=task?76:49;
        g.fill(x-1,y-1,x+w+1,y+h+1,0xCC31271D);g.fill(x,y,x+w,y+h,0xEEF4E8C9);
        g.fill(x,y,x+w,y+16,0xFF315B48);
        g.drawString(mc.font,Component.translatable(task?"hc.guide.quest":"hc.guide.welcome"),x+6,y+4,0xFFFFE6AC,false);
        if(task){
            int i=Math.clamp(s.good(),0,GOODS.length-1);g.renderItem(new ItemStack(GOODS[i]),x+5,y+18);
            g.drawString(mc.font,Component.translatable("hc.good."+i),x+25,y+19,0xFF392A1F,false);
            g.drawString(mc.font,Component.translatable("hc.guide.progress",s.done(),s.need()),x+25,y+30,0xFF315B48,false);
            int px=x+6,py=y+45,pw=w-12;g.fill(px,py,px+pw,py+5,0xFFBDA985);
            g.fill(px,py,px+(int)(pw*Math.clamp((double)s.done()/Math.max(1,s.need()),0,1)),py+5,0xFF528559);
            g.renderItem(new ItemStack(HrrmCraft.COPPER_COIN.get()),x+5,y+53);
            g.drawString(mc.font,Component.translatable("hc.guide.reward",s.reward()),x+25,y+55,0xFF392A1F,false);
            if(!s.patron().isBlank())g.drawString(mc.font,mc.font.plainSubstrByWidth(Component.translatable("hc.guide.patron",s.patron()).getString(),w-31),x+25,y+66,0xFF63563B,false);
        }else{
            int ty=y+21;for(var line:mc.font.split(Component.translatable(s.stage()==1?"hc.guide.talk":"hc.guide.ask"),w-12)){
                g.drawString(mc.font,line,x+6,ty,0xFF392A1F,false);ty+=10;if(ty>y+h-7)break;
            }
        }
    }
}
