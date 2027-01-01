package dev.hrrmcraft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.hrrmcraft.Town.Good.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.Gson;

class DialogueTest {
    @Test void roleSpecificJobsAreBoundedAndPaidOnce(){
        var town=new Town();town.day=1;town.hire("logger");var builder=town.hire("builder");
        assertEquals(Town.Job.BUILDER,builder.job);var guest=new Town.Visitor();
        var offer=town.offer("builder");assertEquals(WOOD,offer.good());assertEquals(6,offer.need());
        assertTrue(town.contract(guest,"builder"));assertFalse(town.contract(guest,"logger"));
        int treasury=town.treasury;
        for(int i=0;i<offer.need();i++)assertTrue(town.supply(guest,WOOD,true));
        assertEquals(-1,guest.quest);assertEquals(offer.reward(),guest.wallet);
        assertEquals(treasury-offer.reward(),town.treasury);assertTrue(town.supply(guest,WOOD,true));
        assertEquals(offer.reward(),guest.wallet);assertFalse(town.contract(guest,"builder"));
    }
    @Test void conversationMemoryPersistsAndIsBounded(){
        var guest=new Town.Visitor();
        for(int i=0;i<15;i++)for(int j=0;j<5;j++)guest.remember("npc"+i,"Q"+j,"A"+j);
        assertEquals(12,guest.dialogue.size());assertEquals(3,guest.dialogue.get("npc14").size());
        var gson=new Gson();var copy=gson.fromJson(gson.toJson(guest),Town.Visitor.class);
        assertEquals("Q4",copy.dialogue.get("npc14").getLast().question());
        var old=gson.fromJson("{\"quest\":0,\"delivered\":2}",Town.Visitor.class);
        assertEquals(3,old.questNeed);assertEquals(4,old.questReward);
    }
    @Test void providerMustBeExplicitAndRespectNetworkBoundaries(){
        assertFalse(ConversationModel.allowed(new ConversationModel.Provider("STORY","","","")));
        assertFalse(ConversationModel.allowed(new ConversationModel.Provider("LOCAL","http://example.org/v1/chat/completions","q","")));
        assertFalse(ConversationModel.allowed(new ConversationModel.Provider("ONLINE","http://example.org/v1/chat/completions","q","secret")));
        assertFalse(ConversationModel.allowed(new ConversationModel.Provider("ONLINE","https://example.org/v1/chat/completions","q","")));
        assertFalse(ConversationModel.allowed(new ConversationModel.Provider("ONLINE","https://example.org/v1/chat/completions","q","placeholder")));
        assertTrue(ConversationModel.allowed(new ConversationModel.Provider("LOCAL","http://127.0.0.1:11434/v1/chat/completions","q","")));
        assertEquals("hi there",ConversationModel.clean("hi\nthere",256));
    }
    @Test void localMockModelReceivesConversationAndReturnsReply() throws Exception {
        var server=HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),0);
        var received=new java.util.concurrent.atomic.AtomicReference<String>();
        server.createContext("/v1/chat/completions",e->{
            try(var in=e.getRequestBody()){received.set(new String(in.readAllBytes(),StandardCharsets.UTF_8));}
            byte[] body="{\"choices\":[{\"message\":{\"content\":\"Hrrm, welcome home!\"}}]}".getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,body.length);
            try(var out=e.getResponseBody()){out.write(body);}
        });
        server.start();
        try{
            var p=new ConversationModel.Provider("LOCAL","http://127.0.0.1:"+server.getAddress().getPort()+"/v1/chat/completions","test-model","");
            var messages=List.of(new ConversationModel.Message("system","You are a villager"),new ConversationModel.Message("user","Hi"));
            var reply=ConversationModel.request(p,messages,"fallback");
            assertTrue(reply.generated());assertEquals("Hrrm, welcome home!",reply.text());
            assertTrue(received.get().contains("test-model"));assertTrue(received.get().contains("You are a villager"));
        }finally{server.stop(0);}
        var unavailable=ConversationModel.request(new ConversationModel.Provider("STORY","","",""),List.of(),"fallback");
        assertFalse(unavailable.generated());assertEquals("fallback",unavailable.text());
    }
}