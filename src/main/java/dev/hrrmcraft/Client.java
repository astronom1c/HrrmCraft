package dev.hrrmcraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import java.util.*;

@Mod(value="hrrmcraft",dist=Dist.CLIENT)
public final class Client {
    public Client(IEventBus bus){bus.addListener(this::setup);}
    void setup(RegisterClientPayloadHandlersEvent event){
        event.register(Menu.Page.TYPE,(response,context)->{
            Minecraft mc=Minecraft.getInstance();
            if(mc.level!=null&&mc.player!=null&&mc.player.isAlive())mc.setScreen(new VillageScreen(Ledger.JSON.fromJson(response.data(),Menu.View.class)));
        });
    }
}
final class VillageScreen extends Screen {
    final Menu.View view;
    int x,y;
    long start;
    VillageScreen(Menu.View view){
        super(Component.translatable("hc."+view.page()));this.view=view;
    }
    public boolean isPauseScreen(){return false;}
    static Component tr(String s){return Component.translatable("hc."+s);}
    protected void init(){
        x=(width-300)/2;y=(height-220)/2;start=System.nanoTime();
        addRenderableWidget(Button.builder(Component.literal("×"),b->onClose()).bounds(x+273,y+7,20,20).build());
        int n=0;
        for(String a:view.actions()){
            int cx=x+9+144*(n%2),cy=y+135+(n/2)*26;
            addRenderableWidget(Button.builder(tr(a),b->{
                for(var w:children())if(w instanceof Button btn)btn.active=false;
                ClientPacketDistributor.sendToServer(new Menu.Page(view.token()+"|"+a));
            }).bounds(cx,cy,138,21).build());
            n++;
        }
    }
    void panel(GuiGraphics g,int xx,int yy,int w,int h,int fill){
        g.fill(xx-1,yy-1,xx+w+1,yy+h+1,0xFF211910);
        g.fill(xx,yy,xx+w,yy+h,0xFFFFF1CD);
        g.fill(xx+2,yy+2,xx+w,yy+h,0xFF725439);
        g.fill(xx+2,yy+2,xx+w-2,yy+h-2,fill);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        panel(g,x,y,300,220,0xFFE7D2A6);
        g.fill(x+6,y+6,x+294,y+28,0xFF195149);
        boolean face=Set.of("talk","chat","bio").contains(view.page());
        int flag=0xFF000000|((view.town().hashCode()&0x7F7F7F)+0x705038);
        g.fill(x+12,y+10,x+14,y+25,0xFFFFDEA5);g.fill(x+14,y+10,x+26,y+20,flag);
        g.fill(x+18,y+13,x+22,y+17,0xFFFFF6DD);
        g.drawString(font,view.town()+"   /   "+title.getString(),x+33,y+13,0xFFFFF6DD,false);
        if(face&&minecraft.level!=null&&minecraft.level.getEntity(view.actor()) instanceof LivingEntity actor){
            panel(g,x+10,y+35,72,90,0xFFAA8A64);
            InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+13,y+37,x+79,y+122,39,.06f,mx,my,actor);
        }
        int left=x+(face?90:15),top=y+40;
        if(view.page().equals("map")){
            g.fill(x+10,y+33,x+155,y+128,0xFFBFA878);
            for(int i=0;i<7;i++)g.fill(x+22+i*20,y+33,x+23+i*20,y+128,0xFFB59A6D);
            for(int i=0;i<4;i++)g.fill(x+10,y+50+i*20,x+155,y+51+i*20,0xFFB59A6D);
            g.renderItem(new ItemStack(Items.BELL),x+75,y+72);
            for(var pin:view.pins()){
                int a=x+83+pin.x()*4/5,b=y+80+pin.z()/2;
                g.fill(a-3,b-3,a+4,b+4,0xFF452F1C);g.fill(a-2,b-2,a+3,b+3,pin.type()<2?0xFFFFDF84:0xFF5EB198);
            }
            left=x+163;
        }
        int i=0;
        for(var l:view.lines()){
            Object[] args=l.args().stream().map(s->s.startsWith("@")?tr(s.substring(1)):Component.literal(s)).toArray();
            Component row=Component.translatable("hc."+l.k(),args);
            for(var wrap:font.split(row,x+292-left)){
                if(top>y+122)break;
                g.drawString(font,wrap,left,top,i==0?0xFF154C42:0xFF392A1F,false);top+=11;
            }
            top+=4;i++;
        }
        int progress=(int)Math.min(280,(System.nanoTime()-start)/700000L);
        g.fill(x+10,y+130,x+10+progress,y+131,0xFF916C43);
        super.render(g,mx,my,dt);
    }
}
