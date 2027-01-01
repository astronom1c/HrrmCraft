package dev.hrrmcraft;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QuestGuideTest{
 @Test void newAndExperiencedVisitors(){
    Town t=new Town();Town.Visitor v=new Town.Visitor();
    assertEquals(0,QuestProgress.view(null,v).stage());
    assertEquals(1,QuestProgress.view(t,null).stage());
    assertEquals(1,QuestProgress.view(t,v).stage());
    v.last=0;assertEquals(2,QuestProgress.view(t,v).stage());
    v.wallet=15;assertEquals(0,QuestProgress.view(t,v).stage());
 }
 @Test void reliableTaskStateAndReward(){
    Town t=new Town();t.day=3;
    Town.Visitor a=new Town.Visitor(),b=new Town.Visitor();
    assertTrue(t.contract(a,"somebody"));
    var q=QuestProgress.view(t,a);assertEquals(3,q.stage());assertEquals(a.quest,q.good());
    assertEquals(a.questReward,q.reward());assertEquals(a.questNeed,q.need());
    assertTrue(t.supply(a,Town.Good.values()[q.good()],true));
    assertEquals(1,QuestProgress.view(t,a).done());assertEquals(1,QuestProgress.view(t,b).stage());
    while(a.quest>=0)assertTrue(t.supply(a,Town.Good.values()[q.good()],true));
    assertEquals(0,QuestProgress.view(t,a).stage());assertEquals(q.reward(),a.wallet);
 }
}
