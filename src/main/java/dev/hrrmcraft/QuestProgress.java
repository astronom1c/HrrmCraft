package dev.hrrmcraft;

/** Pure quest presentation model. It does not depend on Minecraft packets or mutable client state. */
final class QuestProgress {
    record Snapshot(int stage,int good,int done,int need,int reward,String patron){}
    static final Snapshot NONE=new Snapshot(0,-1,0,0,0,"");
    static Snapshot view(Town t,Town.Visitor g){
        if(t==null)return NONE;
        if(g==null)return new Snapshot(1,-1,0,0,0,"");
        if(g.quest>=0&&g.quest<Town.Good.values().length)return new Snapshot(3,g.quest,g.delivered,Math.max(1,g.questNeed),g.questReward,t.title(g.patron));
        if(g.questDay>=0||g.wallet>0||g.rep>=4)return NONE;
        return new Snapshot(g.last<0?1:2,-1,0,0,0,"");
    }
}
