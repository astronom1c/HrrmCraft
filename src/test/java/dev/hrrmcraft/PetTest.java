package dev.hrrmcraft;

import java.util.UUID;
import static dev.hrrmcraft.Town.Good.FISH;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PetTest {
    @Test void noDuplicateClaimOrOverspend(){
        var town=new Town();town.hire("a");town.hire("b");
        UUID cat=UUID.randomUUID(),other=UUID.randomUUID();
        assertNull(town.bind(cat,"a",3,1));
        town.change(FISH,4);
        assertNull(town.bind(cat,"visitor",3,1));
        assertNull(town.bind(cat,"a",0,1));
        assertNotNull(town.bind(cat,"a",3,1));
        assertNull(town.bind(cat,"b",3,1));
        assertNull(town.bind(other,"a",3,1));
        assertNull(town.bind(other,"b",1,1));
        assertEquals(3,town.qty(FISH));
        assertEquals(1,town.pets.size());
        assertNotNull(town.bind(other,"b",2,3));
        assertNotEquals(town.petOf("a").name,town.petOf("b").name);
    }
    @Test void feedingNeedsOwnerSuppliesAndElapsedGameTime(){
        var t=new Town();t.hire("a");t.hire("b");
        UUID cat=UUID.randomUUID();t.change(FISH,1);
        t.bind(cat,"a",1,50);
        assertFalse(t.feed(cat,"a",12050,false));
        assertEquals(50,t.petOf("a").lastMeal);
        t.change(FISH,5);
        assertFalse(t.feed(cat,"b",12050,false));
        assertFalse(t.feed(cat,"a",12049,false));
        assertTrue(t.feed(cat,"a",12050,false));
        assertFalse(t.feed(cat,"a",12050,true));
        assertTrue(t.feed(cat,"a",12650,true));
        assertEquals(3,t.qty(FISH));
        t.resign("a");assertFalse(t.feed(cat,"a",30000,false));
    }
    @Test void fullVillageHasDistinctNamesAndBoundedLedger(){
        var t=new Town();t.change(FISH,32);
        for(int i=0;i<18;i++){
            String owner="worker"+i;t.hire(owner);
            // Equal hash codes force name collisions.
            var result=t.bind(new UUID(i,i),owner,16,10);
            assertEquals(i<16,result!=null);
        }
        assertEquals(16,t.pets.values().stream().map(p->p.name).distinct().count());
        assertEquals(16,t.qty(FISH));
    }
}
