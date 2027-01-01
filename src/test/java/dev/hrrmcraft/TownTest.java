package dev.hrrmcraft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.hrrmcraft.Town.Good.*;

class TownTest {
    @Test void stockAndCargo(){
        Town t=new Town();var a=t.hire("a");var b=t.hire("b");
        t.site=new Town.Site(23,0,0);
        assertFalse(t.load(b,"b",8));assertTrue(t.change(WOOD,20));
        assertFalse(t.load(a,"a",10));assertTrue(t.load(b,"b",8));
        assertFalse(t.load(b,"b",8));assertEquals(12,t.qty(WOOD));
        t.resign("b");assertEquals(8,t.site.cargo);assertEquals("",t.site.worker);
        assertFalse(t.change(WOOD,Integer.MAX_VALUE));assertFalse(t.change(WOOD,-13));
    }
    @Test void production(){
        Town t=new Town();t.change(WHEAT,2);
        assertFalse(t.craft(WHEAT,3,BREAD,1));assertEquals(2,t.qty(WHEAT));
        t.change(WHEAT,4);assertTrue(t.craft(WHEAT,3,BREAD,1));assertEquals(3,t.qty(WHEAT));
        assertEquals(1,t.qty(BREAD));int high=t.price(BREAD);t.change(BREAD,300);
        assertTrue(t.price(BREAD)<high);assertEquals(2,t.price(BREAD));
    }
    @Test void polls(){
        Town t=new Town();t.day=1;t.hire("a");t.hire("b");t.hire("c");
        Town.Visitor v=new Town.Visitor();v.runs=true;v.rep=55;t.guests.put("d",v);
        t.elect();assertEquals("d",t.mayor);assertEquals(3,t.council.size());
        int count=t.news.size();t.elect();assertEquals(count,t.news.size());
        t.day=6;t.elect();assertNotEquals("d",t.mayor);String old=t.mayor;t.resign(old);
        t.elect();assertNotEquals(old,t.mayor);assertFalse(t.mayor.isBlank());
    }
    @Test void jobPaysOnceAndRejectsAnEmptyTreasury(){
        var t=new Town();var v=new Town.Visitor();t.day=3;
        assertTrue(t.contract(v,"a"));assertFalse(t.contract(v,"b"));
        assertTrue(t.supply(v,WOOD,true));assertTrue(t.supply(v,WOOD,true));
        t.treasury=3;assertFalse(t.supply(v,WOOD,true));
        assertEquals(2,v.delivered);assertEquals(2,t.qty(WOOD));
        t.treasury=4;assertTrue(t.supply(v,WOOD,true));
        assertEquals(4,v.wallet);assertEquals(0,t.treasury);
        assertFalse(t.contract(v,"a"));assertTrue(t.supply(v,WOOD,true));
        assertEquals(4,v.wallet);
    }
    @Test void discountedBreadCannotBeResoldAtProfit(){
        Town t=new Town();var g=new Town.Visitor();g.shop=true;
        for(int i=1;i<=80;i++){
            t.treasury=160;g.wallet=0;
            t.stock[BREAD.ordinal()]=i;
            int price=Math.max(1,t.price(BREAD)-1);t.change(BREAD,-1);
            assertTrue(t.supply(g,BREAD,false));
            assertTrue(g.wallet<=price);assertEquals(i,t.qty(BREAD));
        }
    }
    @Test void separateVillagesAndReplacement(){
        Town a=new Town(),b=new Town();
        a.hire("a");a.hire("b");var spare=a.hire("c");
        b.hire("d");b.hire("e");a.change(WOOD,20);
        a.resign("b");assertEquals(Town.Job.BUILDER,spare.job);
        assertEquals(0,b.qty(WOOD));assertNotEquals(a.id,b.id);
        a.day=1;b.day=1;a.elect();b.elect();assertNotEquals(a.mayor,b.mayor);
    }
    @Test void councilReserveIsConservedAndCannotRepeat(){
        var t=new Town();var worker=t.hire("a");var poor=t.hire("b");
        t.treasury=0;worker.wallet=152;poor.wallet=8;t.day=4;t.tax=2;
        t.maintainReserve();assertEquals(28,t.treasury);assertEquals(8,poor.wallet);
        t.maintainReserve();assertEquals(28,t.treasury);
        assertEquals(160,worker.wallet+poor.wallet+t.treasury);
        t.tax=0;t.day++;t.maintainReserve();assertEquals(28,t.treasury);
    }
    @Test void genderStableForNewAndLegacyResidents(){
        Town.Person old=new Town.Person();old.name="Marta 2";assertEquals(Town.Sex.FEMALE,old.gender());
        old.name="Bruno";assertEquals(Town.Sex.MALE,old.gender());
        Town t=new Town();for(int k=0;k<60;k++){var resident=t.hire("person"+k);assertNotNull(resident.sex);assertEquals(Town.sexForName(resident.name),resident.gender());}
        assertTrue(t.folk.values().stream().anyMatch(p->p.gender()==Town.Sex.FEMALE));
        assertTrue(t.folk.values().stream().anyMatch(p->p.gender()==Town.Sex.MALE));
    }
    @Test void population(){
        for(int n:new int[]{50,100,250}){
            Town t=new Town();t.change(BREAD,2000);
            for(int i=0;i<n;i++)t.hire(""+i);
            for(int d=0;d<30;d++){
                t.day=d;t.elect();
                for(var p:t.folk.values()){p.hunger++;t.reward(p,5);t.meal(p);}
                assertEquals(160,t.treasury+t.folk.values().stream().mapToInt(p->p.wallet).sum());
                assertTrue(t.treasury>=0);assertTrue(t.qty(BREAD)>=0);
            }
            assertEquals(n,t.folk.values().stream().map(p->p.name).distinct().count());
            assertEquals(40,t.news.size());
        }
    }
}
