package dev.hrrmcraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import java.util.*;

@Mod(value="hrrmcraft",dist=Dist.CLIENT)
public final class Client {
    static int speaker=-1;static String speakerName="",bubble="";static long until;static boolean generated;
    static int wayEntity=-1;static net.minecraft.world.phys.Vec3 destination;static String wayLabel="";static long wayUntil;
    static int tagTick; static List<Villager> nearby=List.of();
    public Client(IEventBus bus){bus.addListener(this::setup);bus.addListener(ResidentOutfits::register);var events=NeoForge.EVENT_BUS;events.addListener(Client::hud);events.addListener(Client::refreshTags);events.addListener(Client::hideVanillaName);}
    static boolean managed(Villager v){var name=v.getCustomName();if(name==null)return false;return name.getSiblings().stream().anyMatch(c->c.getContents() instanceof TranslatableContents tr&&(tr.getKey().startsWith("hc.job.")||tr.getKey().equals("hc.role.mayor")));}
    static void hideVanillaName(RenderNameTagEvent.CanRender e){if(e.getEntity() instanceof Villager v&&managed(v))e.setCanRender(net.minecraft.util.TriState.FALSE);}
    static void refreshTags(ClientTickEvent.Post e){Minecraft mc=Minecraft.getInstance();if(mc.level==null||mc.player==null){nearby=List.of();QuestGuideOverlay.state=QuestGuide.NONE;return;}if(++tagTick%8!=0)return;nearby=mc.level.getEntitiesOfClass(Villager.class,new AABB(mc.player.blockPosition()).inflate(10),v->managed(v)&&v.isAlive()&&mc.player.hasLineOfSight(v));}
    record TagRect(int x,int y,int w,int h){boolean intersects(TagRect o){return x<o.x+o.w+3&&x+w+3>o.x&&y<o.y+o.h+3&&y+h+3>o.y;}}
    static void nameplates(Minecraft mc,GuiGraphics g){
        if(mc.screen!=null&&!(mc.screen instanceof VillagerChat))return;
        int focused=mc.hitResult instanceof EntityHitResult hit?hit.getEntity().getId():-1;
        var ordered=new ArrayList<>(nearby);ordered.sort(Comparator.comparingInt((Villager v)->v.getId()==focused?0:v.getId()==speaker?1:v.getCustomName()!=null&&v.getCustomName().getSiblings().stream().anyMatch(c->c.getContents() instanceof TranslatableContents tr&&tr.getKey().equals("hc.role.mayor"))?2:3).thenComparingDouble(v->v.distanceToSqr(mc.player)));
        List<TagRect> drawn=new ArrayList<>();int n=0;
        for(Villager v:ordered){if(mc.screen instanceof VillagerChat&&v.getId()!=speaker)continue;
            if(n++>=12||!v.isAlive()||v.level()!=mc.level||v.distanceToSqr(mc.player)>100||!managed(v))continue;
            var pos=v.position().add(0,v.getBbHeight()+.28,0);if(mc.player.getLookAngle().dot(pos.subtract(mc.gameRenderer.getMainCamera().position()))<=0)continue;
            var p=mc.gameRenderer.projectPointToScreen(pos);if(!Double.isFinite(p.x)||!Double.isFinite(p.y)||Math.abs(p.x)>1||Math.abs(p.y)>1)continue;
            var parts=v.getCustomName().getString().split(" \\| ",2);if(parts.length!=2)continue;
            boolean mayor=v.getCustomName().getSiblings().stream().anyMatch(c->c.getContents() instanceof TranslatableContents tr&&tr.getKey().equals("hc.role.mayor"));
            String role=parts[1],name=parts[0];int width=Math.max(mc.font.width(name),mc.font.width(role))+10;
            int x=(int)((p.x+1)*g.guiWidth()/2)-width/2,y=(int)((1-p.y)*g.guiHeight()/2)-23;
            if(x<0||x+width>g.guiWidth()||y<0||y+23>g.guiHeight())continue;
            TagRect rect=new TagRect(x,y,width,23);if(drawn.stream().anyMatch(rect::intersects))continue;drawn.add(rect);
            g.fill(x,y,x+width,y+23,0xC029241C);g.fill(x,y,x+width,y+1,mayor?0xFFFFCD4A:0xFF79AA86);
            g.drawCenteredString(mc.font,name,x+width/2,y+3,mayor?0xFFFFD35C:0xFFF9E6B1);
            g.drawCenteredString(mc.font,role,x+width/2,y+13,mayor?0xFFFFD35C:0xFFB7DDC1);
        }
    }
    void setup(RegisterClientPayloadHandlersEvent event){
        event.register(QuestGuide.State.TYPE,(response,context)->QuestGuideOverlay.state=response);
        event.register(Menu.Page.TYPE,(response,context)->{
            Minecraft mc=Minecraft.getInstance();
            if(mc.level!=null&&mc.player!=null&&mc.player.isAlive())mc.setScreen(new VillageScreen(Ledger.JSON.fromJson(response.data(),Menu.View.class)));
        });
        event.register(Dialogue.Packet.TYPE,(response,context)->{
            Minecraft mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||!mc.player.isAlive())return;
            if(response.kind().equals("waypoint")){
                try{String[] a=response.text().split("\\|");wayLabel=a[0];wayEntity=response.actor();
                    destination=new net.minecraft.world.phys.Vec3(Double.parseDouble(a[1])+.5,Double.parseDouble(a[2]),Double.parseDouble(a[3])+.5);
                    wayUntil=System.currentTimeMillis()+180000;if(mc.screen instanceof VillageScreen)mc.setScreen(null);
                }catch(RuntimeException ignored){}
            }else if(response.kind().startsWith("open_")){
                speaker=response.actor();speakerName=response.text();bubble="";generated=false;
                mc.setScreen(new VillagerChat(response));
            }else if(response.kind().equals("pending")){
                speaker=response.actor();bubble=Component.translatable("hc.dialog.pending").getString();until=System.currentTimeMillis()+25000;
            }else if(response.kind().startsWith("reply")||response.kind().equals("notice")||response.kind().equals("ended")){
                speaker=response.actor();bubble=response.text();generated=response.kind().equals("reply_ai");until=System.currentTimeMillis()+Math.clamp(bubble.length()*70L,10000,30000);
                if(mc.screen instanceof VillagerChat chat&&chat.matches(response))chat.receive(response);
                else mc.gui.getChat().addMessage(Component.literal(speakerName+": "+response.text()).withStyle(net.minecraft.ChatFormatting.GREEN));
            }
        });
    }
    static void hud(RenderGuiEvent.Post event){
        Minecraft mc=Minecraft.getInstance();if(mc.player==null||mc.level==null)return;GuiGraphics g=event.getGuiGraphics();
        nameplates(mc,g);QuestGuideOverlay.draw(mc,g);
        if(mc.screen==null&&mc.hitResult instanceof EntityHitResult hit&&hit.getEntity() instanceof Villager v&&mc.player.distanceToSqr(v)<=36){
            g.drawCenteredString(mc.font,Component.translatable("hc.talk.hint"),g.guiWidth()/2,g.guiHeight()/2+22,0xFFF9E6B1);
        }
        if(mc.screen==null&&destination!=null&&System.currentTimeMillis()<wayUntil){
            if(wayEntity>=0&&mc.level.getEntity(wayEntity) instanceof Villager resident)destination=resident.position();
            var diff=destination.subtract(mc.player.position());double dist=Math.hypot(diff.x,diff.z);
            double angle=net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(-diff.x,diff.z))-mc.player.getYRot());
            String dir=Math.abs(angle)<25?"forward":Math.abs(angle)>145?"back":angle>0?"right":"left";
            Component info=Component.translatable("hc.waypoint",Component.translatable("hc.way."+wayLabel),(int)Math.ceil(dist),Component.translatable("hc.dir."+dir));
            int width=mc.font.width(info)+14;g.fill(g.guiWidth()/2-width/2,6,g.guiWidth()/2+width/2,22,0xD0315B48);
            g.drawCenteredString(mc.font,info,g.guiWidth()/2,10,0xFFFFE6AC);
            if(dist<2.5)destination=null;
        }
        if(bubble.isBlank()||System.currentTimeMillis()>until||!(mc.level.getEntity(speaker) instanceof Villager v)||!v.isAlive()||
            mc.player.distanceToSqr(v)>49||!mc.player.hasLineOfSight(v))return;
        var pos=v.position().add(0,v.getBbHeight()+.70,0);
        if(mc.player.getLookAngle().dot(pos.subtract(mc.gameRenderer.getMainCamera().position()))<=0)return;
        var q=mc.gameRenderer.projectPointToScreen(pos);
        if(!Double.isFinite(q.x)||!Double.isFinite(q.y)||Math.abs(q.x)>1.1||Math.abs(q.y)>1.1)return;
        int visibleWidth=mc.screen instanceof VillagerChat chat?chat.x:g.guiWidth();
        int max=Math.min(210,visibleWidth-12);if(max<65)return;
        String preview=bubble;if(preview.length()>145)preview=preview.substring(0,preview.lastIndexOf(' ',145)>20?preview.lastIndexOf(' ',145):145)+"…";
        var lines=mc.font.split(Component.literal(preview),max-16);int h=lines.size()*11+23;
        int x=Math.clamp((int)((q.x+1)*g.guiWidth()/2)-max/2,4,Math.max(4,visibleWidth-max-4));
        int y=Math.clamp((int)((1-q.y)*g.guiHeight()/2)-h,24,Math.max(24,g.guiHeight()-h-4));
        g.fill(x-1,y-1,x+max+1,y+h+1,0xD0272218);g.fill(x,y,x+max,y+h,0xEAF5E9CC);
        g.fill(x,y,x+max,y+14,0xFF315B48);g.drawString(mc.font,speakerName,x+6,y+3,0xFFFFEAB2,false);
        int row=y+18;for(var line:lines){g.drawString(mc.font,line,x+8,row,0xFF30271C,false);row+=11;}
        int center=x+max/2;g.fill(center-4,y+h,center+4,y+h+3,0xEAF5E9CC);
    }
}
final class VillagerChat extends Screen {
    final Dialogue.Packet start;
    final ArrayList<ChatRow> log=new ArrayList<>();
    final ArrayList<Button> controls=new ArrayList<>();
    net.minecraft.client.gui.components.EditBox input;
    boolean waiting,ended;
    long sentAt;
    int x,y,w,h,top,bottom,scroll;
    record ChatRow(String text,boolean own){}
    VillagerChat(Dialogue.Packet start){
        super(Component.translatable("hc.dialog.title",start.text()));this.start=start;
        log.add(new ChatRow(Component.translatable("hc.dialog.greeting",start.text()).getString(),false));
    }
    boolean matches(Dialogue.Packet p){return start.token().equals(p.token());}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt){} // the world stays visible
    @Override protected void init(){
        w=Math.min(232,Math.max(164,width*45/100));w=Math.min(w,width-12);
        h=height-14;x=width-w-7;y=7;top=y+33;bottom=y+h-94;
        controls.clear();
        addRenderableWidget(Button.builder(Component.literal("X"),b->onClose()).bounds(x+w-24,y+6,18,18).build());
        int bw=(w-20)/2;
        String[] keys={"job","accept","deliver","hall","mayor","profile"};
        String[] text=Arrays.stream(keys).map(k->Component.translatable("hc.dialog.prompt."+k).getString()).toArray(String[]::new);
        for(int i=0;i<keys.length;i++){final String msg=text[i];int bx=x+8+(i%2)*(bw+4),by=bottom+6+(i/2)*20;
            var button=Button.builder(Component.translatable("hc.dialog.button."+keys[i]),b->handleChatInput(msg,false)).bounds(bx,by,bw,18).build();
            controls.add(addRenderableWidget(button));
        }
        input=addRenderableWidget(new net.minecraft.client.gui.components.EditBox(font,x+8,y+h-24,w-40,18,Component.translatable("hc.dialog.write")));
        input.setMaxLength(256);input.setHint(Component.translatable("hc.dialog.write"));
        var send=Button.builder(Component.literal(">"),b->handleChatInput(input.getValue(),false)).bounds(x+w-28,y+h-24,20,18).build();
        controls.add(addRenderableWidget(send));setInitialFocus(input);updateControls();
    }
    void updateControls(){for(Button b:controls)b.active=!waiting&&!ended;if(input!=null)input.setEditable(!ended);}
    void addRow(String text,boolean own){log.add(new ChatRow(text,own));while(log.size()>12)log.removeFirst();scroll=0;}
    void receive(Dialogue.Packet response){
        waiting=false;
        if(response.kind().equals("ended"))ended=true;
        addRow(response.text(),false);updateControls();
    }
    public void handleChatInput(String value,boolean unused){
        String text=value.strip();if(text.isEmpty()||waiting||ended)return;
        if(text.length()>256)text=text.substring(0,256);
        addRow(text,true);if(input!=null)input.setValue("");
        waiting=true;sentAt=System.currentTimeMillis();updateControls();
        ClientPacketDistributor.sendToServer(new Dialogue.Packet("ask",start.token(),start.actor(),text));
        if(input!=null)setInitialFocus(input);
    }
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent e){
        if((e.key()==257||e.key()==335)&&input!=null&&input.isFocused()){handleChatInput(input.getValue(),false);return true;}
        return super.keyPressed(e);
    }
    @Override public void tick(){
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;
        if(waiting&&System.currentTimeMillis()-sentAt>28000){waiting=false;addRow(Component.translatable("hc.dialog.timeout").getString(),false);updateControls();}
        if(!(mc.level.getEntity(start.actor()) instanceof Villager v)||!v.isAlive()||mc.player.distanceToSqr(v)>36){
            if(!ended){ended=true;waiting=false;addRow(Component.translatable("hc.dialog.toofar").getString(),false);updateControls();}return;
        }
        // Keep the resident to the left of the conversation panel. No teleportation or spectator camera.
        var p=v.position().add(0,v.getBbHeight()*.6,0).subtract(mc.player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-p.x,p.z))+12f;
        float pitch=(float)-Math.toDegrees(Math.atan2(p.y,Math.hypot(p.x,p.z)));
        mc.player.setYRot(net.minecraft.util.Mth.rotLerp(.22f,mc.player.getYRot(),yaw));
        mc.player.setXRot(net.minecraft.util.Mth.lerp(.22f,mc.player.getXRot(),Math.clamp(pitch,-60f,60f)));
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(mx>=x&&mx<=x+w&&my>=top&&my<=bottom){scroll=Math.max(0,scroll+(int)(dy*22));return true;}return super.mouseScrolled(mx,my,dx,dy);
    }
    @Override public void removed(){
        if(Minecraft.getInstance().getConnection()!=null)ClientPacketDistributor.sendToServer(new Dialogue.Packet("close",start.token(),start.actor(),""));
        super.removed();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        g.fill(x-1,y-1,x+w+1,y+h+1,0xF6272118);g.fill(x,y,x+w,y+h,0xF5EAD9B4);
        g.fill(x+4,y+4,x+w-4,y+29,0xFF315B48);
        g.drawString(font,start.text(),x+9,y+8,0xFFFFE6AC,false);
        Minecraft mc=Minecraft.getInstance();
        if(mc.level!=null&&mc.level.getEntity(start.actor()) instanceof Villager v&&v.getCustomName()!=null){
            String[] parts=v.getCustomName().getString().split(" \\| ",2);
            if(parts.length==2)g.drawString(font,parts[1],x+9,y+19,0xFFC9ECC7,false);
        }
        int textW=w-20;g.fill(x+7,top,x+w-7,bottom,0xFFF7EACE);
        record RenderLine(net.minecraft.util.FormattedCharSequence text,int color){}
        var wrapped=new ArrayList<RenderLine>();
        for(var row:log){
            String prefix=row.own?Component.translatable("hc.dialog.you").getString():start.text()+": ";
            for(var line:font.split(Component.literal(prefix+row.text),Math.max(42,textW)))wrapped.add(new RenderLine(line,row.own?0xFF6C4A20:0xFF234F40));
        }
        int capacity=Math.max(1,(bottom-top-13)/11);int max=Math.max(0,(wrapped.size()-capacity)*11);
        scroll=Math.min(scroll,max);
        int last=Math.max(0,wrapped.size()-scroll/11);int first=Math.max(0,last-capacity);
        int yy=top+5;
        for(int i=first;i<last;i++){var line=wrapped.get(i);if(yy+10>=bottom)break;g.drawString(font,line.text,x+10,yy,line.color,false);yy+=11;}
        if(waiting)g.drawString(font,Component.translatable("hc.dialog.pending"),x+10,bottom-12,0xFF8A6A35,false);
        super.render(g,mx,my,dt);
        net.minecraft.world.item.Item[] icons={Items.PAPER,Items.WRITABLE_BOOK,Items.CHEST,Items.OAK_SIGN,Items.GOLDEN_HELMET,Items.VILLAGER_SPAWN_EGG};
        for(int i=0;i<Math.min(6,controls.size());i++){Button b=controls.get(i);if(font.width(b.getMessage())+36<b.getWidth())g.renderItem(new ItemStack(icons[i]),b.getX()+1,b.getY()+1);}
    }
}
final class VillageScreen extends Screen {
    final Menu.View view;
    int x,y,w,h,bodyTop,bodyBottom,scroll,maxScroll,mapSize;
    VillageMap map;final Map<Button,ItemStack> buttonIcons=new LinkedHashMap<>();
    VillageScreen(Menu.View view){super(Component.translatable("hc."+view.page()));this.view=view;}
    public boolean isPauseScreen(){return false;}
    static Component tr(String s){return Component.translatable("hc."+s);}
    protected void init(){
        w=Math.min(405,width-12);h=Math.min(280,height-12);
        x=(width-w)/2;y=(height-h)/2;scroll=0;bodyTop=y+40;buttonIcons.clear();
        addRenderableWidget(Button.builder(Component.literal("X"),b->onClose()).bounds(x+w-24,y+6,18,18).build());
        int cols=w>=315?3:2,rows=(view.actions().size()+cols-1)/cols;
        bodyBottom=y+h-7-rows*23-10;
        if(view.page().equals("map")){mapSize=Math.max(24,Math.min(w/2-18,bodyBottom-bodyTop-18));if(map==null)map=new VillageMap(view.mapX(),view.mapZ());}
        int bw=(w-20-(cols-1)*4)/cols;
        int n=0;for(String a:view.actions()){
            int cx=x+10+(bw+4)*(n%cols),cy=bodyBottom+8+(n/cols)*23;
            Button button=addRenderableWidget(Button.builder(tr(a),b->{
                for(var child:children())if(child instanceof Button btn)btn.active=false;
                ClientPacketDistributor.sendToServer(new Menu.Page(view.token()+"|"+a));
            }).bounds(cx,cy,bw,20).build());buttonIcons.put(button,actionIcon(a));n++;
        }
    }
    void panel(GuiGraphics g,int xx,int yy,int ww,int hh,int fill){
        g.fill(xx-1,yy-1,xx+ww+1,yy+hh+1,0xFF211910);
        g.fill(xx,yy,xx+ww,yy+hh,0xFFFFF1CD);
        g.fill(xx+2,yy+2,xx+ww,yy+hh,0xFF725439);
        g.fill(xx+2,yy+2,xx+ww-2,yy+hh-2,fill);
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(map!=null&&mx>=x+12&&mx<=x+12+mapSize&&my>=bodyTop+4&&my<=bodyTop+4+mapSize){map.zoom(dy>0);return true;}
        if(mx>=x&&mx<=x+w&&my>=bodyTop&&my<=bodyBottom){
            scroll=Math.clamp(scroll-(int)(dy*22),0,maxScroll);return true;
        }
        return super.mouseScrolled(mx,my,dx,dy);
    }
    @Override public void removed(){if(map!=null){map.close();map=null;}super.removed();}
    static net.minecraft.world.item.Item typeIcon(int type){
        return switch(type){
            case 0->Items.OAK_DOOR;case 1->Items.WHITE_BED;case 2->Items.OAK_SIGN;case 3->Items.EMERALD;
            case 4->Items.CHEST;case 5->Items.WHEAT;case 6,7->Items.ANVIL;case 8->Items.IRON_PICKAXE;
            case 9->Items.BREAD;case 10->Items.RED_BED;case 11->Items.BOOK;case 12->Items.GOLDEN_APPLE;
            case 13->Items.PAPER;case 17->Items.OAK_PLANKS;case 18->Items.LANTERN;case 20->Items.SHIELD;
            case 21,22->Items.STONE_BRICKS;default->Items.OAK_SAPLING;
        };
    }
    static ItemStack actionIcon(String a){
        return new ItemStack(switch(a){
            case "hall","locatehall"->Items.OAK_SIGN;
            case "people","locateresident"->Items.VILLAGER_SPAWN_EGG;
            case "map"->Items.MAP;case "locatemayor","vote","run","cast"->Items.GOLDEN_HELMET;
            case "help","quest","guide"->Items.BOOK;case "market","bargain","shop"->Items.EMERALD;
            case "bank","deposit"->HrrmCraft.COPPER_COIN.get();case "withdraw1"->HrrmCraft.COPPER_COIN.get();
            case "withdraw10"->HrrmCraft.GOLD_COIN.get();case "withdraw100"->HrrmCraft.DIAMOND_COIN.get();
            case "warehouse","give","sell"->Items.CHEST;case "buy"->Items.BREAD;
            case "government","laws","priority"->Items.BOOK;case "build","order"->Items.STONE_BRICKS;
            case "neighbors","treaty"->Items.COMPASS;case "news"->Items.PAPER;
            default->Items.AIR;
        });
    }
    static ItemStack icon(Menu.Line line){
        String k=line.k();
        if(k.startsWith("coin."))return new ItemStack(switch(k){case "coin.gold"->HrrmCraft.GOLD_COIN.get();case "coin.diamond"->HrrmCraft.DIAMOND_COIN.get();default->HrrmCraft.COPPER_COIN.get();});
        if(k.startsWith("stock.")){int i=Integer.parseInt(k.substring(6));return new ItemStack(new net.minecraft.world.item.Item[]{Items.OAK_PLANKS,Items.WHEAT,Items.BREAD,Items.WHITE_WOOL,Items.IRON_INGOT,Items.COD,Items.COOKED_COD,Items.IRON_PICKAXE}[Math.clamp(i,0,7)]);}
        for(String a:line.args())if(a.startsWith("@type."))return new ItemStack(typeIcon(Integer.parseInt(a.substring(6))));
        for(String a:line.args())if(a.startsWith("@good.")){int i=Integer.parseInt(a.substring(6));return new ItemStack(new net.minecraft.world.item.Item[]{Items.OAK_PLANKS,Items.WHEAT,Items.BREAD,Items.WHITE_WOOL,Items.IRON_INGOT,Items.COD,Items.COOKED_COD,Items.IRON_PICKAXE}[Math.clamp(i,0,7)]);}
        return new ItemStack(switch(k){
            case "pop","person","role","location","candidate","gender"->Items.VILLAGER_SPAWN_EGG;
            case "purse","cash","bankbalance","budget","career","tax","treasurystat"->HrrmCraft.COPPER_COIN.get();
            case "ruler","mayorloc","mayorstat"->Items.GOLDEN_HELMET;
            case "center"->Items.BELL;
            case "hallloc","hallloc.temp"->Items.OAK_SIGN;
            case "progress","site","queue","project","selected"->Items.STONE_BRICKS;
            case "cats","mycat"->Items.CAT_SPAWN_EGG;
            case "maplegend"->Items.MAP;
            case "action","debug"->Items.IRON_PICKAXE;
            case "locked"->Items.IRON_DOOR;
            case "team","friend","neighbor","reputation"->Items.EMERALD;
            default->Items.BOOK;
        });
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        panel(g,x,y,w,h,0xFFE7D2A6);g.fill(x+6,y+6,x+w-6,y+30,0xFF195149);
        g.drawString(font,view.town()+" / "+title.getString(),x+12,y+14,0xFFFFF6DD,false);
        g.fill(x+8,bodyTop-3,x+w-8,bodyBottom,0xFFF5E7C6);
        boolean face=Set.of("talk","chat","bio").contains(view.page());
        int left=x+15,top=bodyTop+4-scroll;
        int faceBottom=Math.min(bodyBottom-6,bodyTop+96);
        if(face&&minecraft.level!=null&&minecraft.level.getEntity(view.actor()) instanceof LivingEntity actor&&faceBottom>bodyTop+25){
            panel(g,x+10,bodyTop,73,faceBottom-bodyTop,0xFFAA8A64);
            InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+13,bodyTop+3,x+79,faceBottom-2,Math.min(37,(faceBottom-bodyTop)/2),.06f,mx,my,actor);
            left=x+91;
        }
        if(map!=null){
            map.draw(g,x+12,bodyTop+4,mapSize,view);
            g.drawString(font,Component.translatable("hc.mapzoom"),x+12,bodyTop+mapSize+8,0xFF5E4A36,false);
            left=x+mapSize+22;
        }
        int textWidth=x+w-18-left-21,content=0,i=0;
        var wrapped=new ArrayList<List<net.minecraft.util.FormattedCharSequence>>();
        for(var l:view.lines()){
            Object[] args=l.args().stream().map(s->s.startsWith("@")?tr(s.substring(1)):Component.literal(s)).toArray();
            var lines=font.split(Component.translatable("hc."+l.k(),args),Math.max(40,textWidth));
            wrapped.add(lines);content+=l.k().equals("maplegend")?28:Math.max(16,lines.size()*11)+4;
        }
        maxScroll=Math.max(0,content-(bodyBottom-bodyTop-9));scroll=Math.min(scroll,maxScroll);top=bodyTop+4-scroll;
        for(var lines:wrapped){
            boolean legend=view.lines().get(i).k().equals("maplegend");
            int height=legend?28:Math.max(18,lines.size()*11)+5,row=top;
            if(legend){
                int[] colors={0xFFE8733B,0xFFFFDA50,0xFF8FEDA1,0xFF64BFFF};
                String[] names={"hall","mayor","resident","you"};
                int colWidth=(x+w-15-left)/2;
                for(int n=0;n<4;n++){
                    int lx=left+(n%2)*colWidth,ly=row+(n/2)*14+2;
                    if(ly>=bodyTop&&ly+10<bodyBottom){
                        g.fill(lx,ly+1,lx+8,ly+9,0xFF493F36);g.fill(lx+1,ly+2,lx+7,ly+8,colors[n]);
                        g.drawString(font,Component.translatable("hc.legend."+names[n]),lx+12,ly,0xFF392A1F,false);
                    }
                }
                top+=height;i++;continue;
            }
            var rowData=view.lines().get(i);
            if(row>=bodyTop&&row+16<bodyBottom){if(rowData.k().equals("territoryrow")){int c=Integer.parseInt(rowData.args().get(2));g.fill(left+3,row+3,left+13,row+13,0xFF34291D);g.fill(left+4,row+4,left+12,row+12,c);}else g.renderItem(icon(rowData),left,row);}
            int ty=row+2;for(var line:lines){if(ty>=bodyTop&&ty+10<bodyBottom)g.drawString(font,line,left+21,ty,i==0?0xFF154C42:0xFF392A1F,false);ty+=11;}
            top+=height;i++;
        }
        if(maxScroll>0){int track=bodyBottom-bodyTop-8;g.fill(x+w-12,bodyTop+3,x+w-9,bodyBottom-3,0xFFCEBA91);
            int thumb=Math.max(7,track*(bodyBottom-bodyTop)/Math.max(1,content)),off=(track-thumb)*scroll/Math.max(1,maxScroll);
            g.fill(x+w-12,bodyTop+3+off,x+w-9,bodyTop+3+off+thumb,0xFF685441);}
        g.fill(x+9,bodyBottom+3,x+w-9,bodyBottom+4,0xFF916C43);
        super.render(g,mx,my,dt);
        for(var e:buttonIcons.entrySet()){Button b=e.getKey();if(!e.getValue().isEmpty()&&font.width(b.getMessage())+36<b.getWidth())g.renderItem(e.getValue(),b.getX()+2,b.getY()+2);}
    }
}
