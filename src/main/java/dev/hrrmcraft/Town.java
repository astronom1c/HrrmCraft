package dev.hrrmcraft;

import java.util.*;

final class Town {
    enum Job { LOGGER, BUILDER, FARMER, BAKER, GARDENER, GUARD, MEDIC, COURIER, MERCHANT, TEACHER, COOK, FISHER, MINER, SMITH, RANCHER, ARCHITECT, CLERK, BANKER, POSTMAN }
    enum Sex { MALE, FEMALE }
    static final Set<String> FEMALE_NAMES=Set.of("Nora","Marta","Alva","Dora","Ada","Lina","Kira","Sima","Mira","Ida");
    static Sex sexForName(String name){return name!=null&&FEMALE_NAMES.contains(name.split(" ",2)[0])?Sex.FEMALE:Sex.MALE;}
    enum Good { WOOD, WHEAT, BREAD, WOOL, IRON, FISH, MEAL, TOOL }
    static class Person {
        String name,task="idle",friend="";
        Job job;
        Sex sex; // null in legacy saves; canonical name supplies a stable migration
        Sex gender(){return sex==null?sexForName(name):sex;}
        String genderKey(){return gender()==Sex.FEMALE?"female":"male";}
        int mood, wallet, xp, hunger, tired, ties, timber;
        int shifts;
        long work, met;
        long target,station;
        transient int attempts,stalls;
        transient long stuckUntil,converseUntil,nextMove,lastProgress;
        transient long lastPosition;
        int skill(){return Math.min(5,1+xp/20);}
    }
    // The catalog contains references only. The animals themselves live in vanilla chunks.
    static class Pet {
        String owner,name;
        long lastMeal;
        Pet(String owner,String name,long now){this.owner=owner;this.name=name;lastMeal=now;}
        boolean needsFish(long now,boolean hurt){
            return now-lastMeal>=(hurt?600L:12000L);
        }
    }
    Map<UUID,Pet> pets=new LinkedHashMap<>();
    transient long checkPets,seekCat;
    transient int petCursor;
    Pet petOf(String owner){
        for(Pet pet:pets.values())if(owner.equals(pet.owner))return pet;
        return null;
    }
    Pet bind(UUID id,String owner,int limit,long now){
        if(pets.size()>=Math.min(16,limit)||pets.containsKey(id)||!folk.containsKey(owner)||petOf(owner)!=null)return null;
        if(!change(Good.FISH,-1))return null;
        String[] pool={"Miso","Pixel","Bublik","Murka","Keks","Mochi","Iskra","Pepper","Tofu","Sima","Puffy","Mango","Luna","Mars","Runa","Biscuit"};
        int offset=Math.floorMod(id.hashCode(),pool.length);
        Set<String> used=new HashSet<>();
        for(Pet pet:pets.values())used.add(pet.name);
        while(used.contains(pool[offset]))offset=(offset+1)%pool.length;
        Pet pet=new Pet(owner,pool[offset],now);
        pets.put(id,pet);
        note("kitten",title(owner)+" + "+pet.name);
        return pet;
    }
    boolean feed(UUID id,String owner,long now,boolean injured){
        Pet pet=pets.get(id);
        if(pet==null||!owner.equals(pet.owner)||!folk.containsKey(owner)||!pet.needsFish(now,injured))return false;
        if(!change(Good.FISH,-1))return false;
        pet.lastMeal=now;
        return true;
    }
    record Memory(String question,String answer){}
    record Offer(Good good,int need,int reward){}
    static class Visitor {
        int rep, wallet;
        int delivered,quest=-1,questNeed=3,questReward=4;
        transient long chatNext,chatWindow;
        transient int chatCount;
        Map<String,List<Memory>> dialogue=new LinkedHashMap<>();
        void remember(String npc,String question,String answer){
            if(dialogue==null)dialogue=new LinkedHashMap<>();
            if(!dialogue.containsKey(npc)&&dialogue.size()>=12)dialogue.remove(dialogue.keySet().iterator().next());
            var list=dialogue.computeIfAbsent(npc,k->new ArrayList<>());
            list.add(new Memory(question,answer));while(list.size()>3)list.removeFirst();
        }
        long questDay=-1;
        long welcome=-1;
        String patron="";
        boolean runs,shop;
        String name="", vote="";
        long last=-1,invite=-1,deal=-1;
    }
    static class Site {
        long pos;
        int type,step,cargo,style,obstructions,planVersion;
        String worker="";
        boolean furnished,signed,glazed;
        int floorStep;
        Site(long pos,int type,int style){this.pos=pos;this.type=type;this.style=style;}
    }
    record News(long day,String key,String detail){}
    String id=UUID.randomUUID().toString(), name, mayor="", reason="survey";
    long bell,term,day=-1,market=-1,lastLevy=-1;
    int style, focus, tax=2, treasury=160,order=-1,scan,plots,turn,prosperity;
    Map<String,Person> folk=new LinkedHashMap<>();
    Map<String,Visitor> guests=new LinkedHashMap<>();
    Map<String,Integer> relations=new LinkedHashMap<>();
    List<String> council=new ArrayList<>();
    List<News> news=new ArrayList<>();
    List<Site> buildings=new ArrayList<>();
    Site site;
    int[] stock=new int[Good.values().length];
    long farm,tree,mine,water,flower;
    int inspected;
    transient long checkAt,nextSign,nextMapStand,nextFloor;
    boolean mapStandBuilt;
    transient long paths, failures, nextPath,effort;
    transient int slice;
    static String[] names={"Ari","Nora","Bruno","Luka","Marta","Finn","Alva","Boris","Vito","Dora","Pip","Milo","Ada","Gleb","Lina","Otto","Kira","Tim","Sima","Nils","Mira","Lars","Ida","Kai"};
    Person hire(String key){
        Person p=new Person();
        int n=0;
        Set<String> used=new HashSet<>();
        for(Person other:folk.values())used.add(other.name);
        int h=Math.floorMod(key.hashCode(),names.length);
        do{p.name=names[(h+n)%names.length]+(n<names.length?"":" "+(n/names.length+1));n++;}while(used.contains(p.name));
        p.sex=sexForName(p.name);p.mood=h%4;
        p.job=vacancy();
        folk.put(key,p);
        note("arrive",p.name);
        return p;
    }
    Job vacancy(){
        for(Job j:Job.values())if(folk.values().stream().noneMatch(p->p.job==j))return j;
        return Job.values()[folk.size()%5];
    }
    void note(String key,String detail){
        news.add(new News(Math.max(0,day),key,detail));if(news.size()>40)news.removeFirst();
    }
    int qty(Good g){return stock[g.ordinal()];}
    boolean change(Good g,int delta){
        long result=(long)qty(g)+delta;
        if(result<0||result>100000)return false;
        stock[g.ordinal()]=(int)result;return true;
    }
    boolean craft(Good a,int amount,Good b,int out){
        if(amount<=0||out<=0||qty(a)<amount||qty(b)>100000-out)return false;
        change(a,-amount);change(b,out);return true;
    }
    int price(Good good){
        return Math.clamp(9-qty(good)/3+(good==Good.BREAD?3:0)-(day==market?1:0),2,12);
    }
    void reward(Person p,int gross){
        p.xp=Math.min(100000,p.xp+1);
        int wage=Math.min(treasury,gross-gross*tax/10);
        treasury-=wage;p.wallet+=wage;
    }
    // Once per dawn, the council can collect a small reserve from well-paid workers.
    void maintainReserve(){
        if(day<=lastLevy)return;
        lastLevy=day;
        if(treasury>=32||tax==0)return;
        int before=treasury;
        for(var p:folk.values()){
            int payment=Math.min(32-treasury,Math.max(0,p.wallet-10)*tax/10);
            p.wallet-=payment;treasury+=payment;
        }
        if(treasury>before)note("reserve","+"+(treasury-before));
    }
    void meal(Person p){
        int cost=price(Good.BREAD);
        if(p.hunger>=5 && qty(Good.BREAD)>0 && (p.wallet>=cost||p.hunger>=9)){
            int paid=Math.min(cost,p.wallet);
            change(Good.BREAD,-1); p.wallet-=paid;treasury+=paid;p.hunger=0;
        }
    }
    boolean load(Person p,String key,int remaining){
        if(site==null||site.cargo>0||remaining<=0||folk.get(key)!=p||p.job!=Job.BUILDER)return false;
        int amount=Math.min(Math.min(48,qty(Good.WOOD)),remaining);
        if(amount==0)return false;
        change(Good.WOOD,-amount);site.cargo=amount;site.worker=key;return true;
    }
    void resign(String key){
        Person p=folk.remove(key);
        if(p==null)return;
        if(p.job==Job.BUILDER||p.job==Job.LOGGER){
            for(var successor:folk.values()){
                if(successor.job!=Job.BUILDER&&successor.job!=Job.LOGGER&&successor.timber==0){
                    successor.job=p.job;
                    successor.work=0;break;
                }
            }
        }
        treasury+=p.wallet;change(Good.WOOD,p.timber);
        if(site!=null&&site.worker.equals(key)){site.worker="";}
        if(key.equals(mayor))mayor="";
        council.remove(key);note("lost",p.name);
    }
    Offer offer(String source){
        Person p=folk.get(source);
        Good good=qty(Good.WOOD)<32?Good.WOOD:qty(Good.WOOL)<3?Good.WOOL:Good.WHEAT;
        if(p==null)return new Offer(good,3,4);
        Good role=switch(p.job){
            case BUILDER,LOGGER,ARCHITECT -> Good.WOOD;
            case FARMER,BAKER,GARDENER -> Good.WHEAT;
            case RANCHER -> Good.WOOL;
            case COOK,FISHER -> Good.FISH;
            case SMITH,MINER -> Good.IRON;
            case MEDIC,GUARD -> Good.BREAD;
            default -> good;
        };
        int target=switch(role){case WOOD->48;case WHEAT->18;case BREAD->10;case WOOL->9;case FISH->Math.max(4,pets.size()*2);case IRON->8;default->8;};
        if(qty(role)>=target)role=good;
        int need=switch(role){case WOOD->6;case WHEAT->5;case BREAD,IRON->3;case WOOL,FISH->4;default->3;};
        int reward=need+(role==Good.IRON?4:2);
        return new Offer(role,need,reward);
    }
    boolean contract(Visitor g,String source){
        if(g.questDay==day||g.quest>=0)return false;
        var offer=offer(source);if(treasury<offer.reward())return false;
        g.quest=offer.good().ordinal();g.questNeed=offer.need();g.questReward=offer.reward();
        g.questDay=day;g.patron=source;g.delivered=0;
        return true;
    }
    boolean supply(Visitor g,Good good,boolean gift){
        if(good==null)return false;
        boolean requested=g.quest==good.ordinal();
        int pay=gift?0:Math.max(1,price(good)/2+(g.shop?1:0));
        if(good==Good.BREAD&&!gift)pay=Math.min(pay,Math.max(1,price(good)-2));
        int bonus=requested&&g.delivered+1>=Math.max(1,g.questNeed)?g.questReward:0;
        if(treasury<pay+bonus||!change(good,1))return false;
        treasury-=pay+bonus;g.wallet+=pay+bonus;
        g.rep=Math.min(100,g.rep+(gift?2:1)+bonus);
        if(requested&&++g.delivered>=Math.max(1,g.questNeed)){
            g.quest=-1;note("contract",g.name);g.delivered=0;
        }
        return true;
    }
    int tier(){
        int food=qty(Good.BREAD)+qty(Good.WHEAT)/3;
        return Math.min(4,Math.min((folk.size()+1)/4,Math.min(1+buildings.size()/2,
                1+(int)folk.values().stream().filter(p->p.xp>0&&p.hunger<8).count()/3+Math.min(food,1))));
    }
    String title(String key){
        if(folk.containsKey(key))return folk.get(key).name;
        return guests.containsKey(key)?guests.get(key).name:"—";
    }
    void elect(){
        if(folk.isEmpty()||(!mayor.isEmpty()&&term>day))return;
        Map<String,Integer> votes=new TreeMap<>();
        folk.keySet().forEach(k->votes.put(k,0));
        guests.forEach((k,v)->{if(v.runs&&v.rep>=10)votes.put(k,0);});
        for(var e:folk.entrySet()){
            String pick="";int best=Integer.MIN_VALUE;
            for(String k:votes.keySet()){
                Person p=folk.get(k);
                int rating=p==null?Math.min(55,guests.get(k).rep):p.skill()*3+Math.min(16,p.xp/3);
                if(e.getValue().friend.equals(k))rating+=6;
                if(k.equals(mayor))rating+=Math.min(6,prosperity);
                int score=rating+Math.floorMod(Objects.hash(k,e.getKey(),day),13);
                if(score>best){best=score;pick=k;}
            }
            votes.merge(pick,1,Integer::sum);
        }
        for(Visitor v:guests.values()){
            if(votes.containsKey(v.vote))votes.merge(v.vote,1,Integer::sum);
            v.vote="";v.runs=false;
        }
        List<String> result=new ArrayList<>(votes.keySet());
        result.sort(Comparator.comparingInt(votes::get).reversed());
        mayor=result.removeFirst();council=new ArrayList<>(result.subList(0,Math.min(3,result.size())));
        if(folk.containsKey(mayor)){focus=folk.get(mayor).mood;tax=1+focus;}
        term=day+5;prosperity=0;note("election",title(mayor)+" +"+votes.get(mayor));
    }
}
