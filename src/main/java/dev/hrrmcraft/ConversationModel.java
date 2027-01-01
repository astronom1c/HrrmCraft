package dev.hrrmcraft;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Optional OpenAI-compatible provider. No requests in STORY mode. No access to world state on worker threads. */
final class ConversationModel {
    static final ExecutorService WORKERS = new ThreadPoolExecutor(1,2,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(4),r->{Thread t=new Thread(r,"HrrmCraft-dialogue");t.setDaemon(true);return t;},
        new ThreadPoolExecutor.AbortPolicy());
    static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    record Message(String role,String content){}
    record Provider(String mode,String endpoint,String model,String key){}
    record Answer(String text,boolean generated){}
    static Provider config(){
        return new Provider("LOCAL",Settings.LOCAL_ENDPOINT.get(),Settings.LOCAL_MODEL.get(),"");
    }
    static boolean allowed(Provider p){
        try {
            URI u=URI.create(p.endpoint());
            if(u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null||u.getQuery()!=null||p.model().isBlank())return false;
            String h=u.getHost().toLowerCase(Locale.ROOT);
            boolean loop=h.equals("127.0.0.1")||h.equals("localhost")||h.equals("[::1]")||h.equals("::1");
            return p.mode.equals("LOCAL")&&loop&&u.getScheme().equalsIgnoreCase("http");
        }catch(Exception e){return false;}
    }
    static String clean(String s,int max){
        if(s==null)return "";
        String out=s.replaceAll("[\\p{Cntrl}\\u00a7]"," ").replaceAll("\\s+"," ").strip();
        int n=out.codePointCount(0,out.length());return n>max?out.substring(0,out.offsetByCodePoints(0,max)):out;
    }
    static CompletableFuture<Answer> generate(Provider p,List<Message> messages,String fallback){
        if(!allowed(p))return CompletableFuture.completedFuture(new Answer(fallback,false));
        try{return CompletableFuture.supplyAsync(()->request(p,messages,fallback),WORKERS).orTimeout(25,TimeUnit.SECONDS).exceptionally(e->new Answer(fallback,false));}
        catch(RejectedExecutionException e){return CompletableFuture.completedFuture(new Answer(fallback,false));}
    }
    static Answer request(Provider p,List<Message> messages,String fallback){
        try{
            if(!allowed(p))return new Answer(fallback,false);
            var body=new JsonObject();body.addProperty("model",p.model);body.addProperty("stream",false);
            body.addProperty("max_tokens",100);body.add("messages",new Gson().toJsonTree(messages));
            var builder=HttpRequest.newBuilder(URI.create(p.endpoint)).timeout(Duration.ofSeconds(20))
                .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString(),StandardCharsets.UTF_8));

            var response=HTTP.send(builder.build(),HttpResponse.BodyHandlers.ofInputStream());
            try(InputStream in=response.body()){
                if(response.statusCode()!=200)return new Answer(fallback,false);
                byte[] bytes=in.readNBytes(65537);if(bytes.length>65536)return new Answer(fallback,false);
                var json=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
                String answer=clean(json.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString(),350);
                if(answer.length()>240){int end=answer.lastIndexOf('.',230);if(end<45)end=answer.lastIndexOf(' ',230);answer=end>0?answer.substring(0,end+1).strip()+"…":answer.substring(0,230)+"…";}
                return answer.isBlank()?new Answer(fallback,false):new Answer(answer,true);
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();return new Answer(fallback,false);}
        catch(Exception e){return new Answer(fallback,false);}
    }
}
