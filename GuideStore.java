package app.dalgatv.izle;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.nio.charset.StandardCharsets;
import android.content.Context;
import android.net.Uri;
import org.json.*;

final class GuideStore {
 static class Result {
  final BroadcastGuide guide=new BroadcastGuide();
  final Map<String,BroadcastGuide.Channel> pool=new LinkedHashMap<>();
  boolean success;
  int guides,failed;
  long date;
 }
 final ExecutorService io=Executors.newFixedThreadPool(7),worker=Executors.newSingleThreadExecutor(),scores=Executors.newFixedThreadPool(ScoreBoard.URLS.length);
 final Context app;
 final Map<String,String> saved=new ConcurrentHashMap<>();
 final Map<String,Long> times=new ConcurrentHashMap<>();
 volatile boolean closed;
 GuideStore(Context c){app=c.getApplicationContext();}
 void close(){closed=true;worker.shutdownNow();io.shutdownNow();scores.shutdownNow();}
 String get(String url,long ttl){
  long age=System.currentTimeMillis()-times.getOrDefault(url,0L);
  if(age>=0&&age<ttl)return saved.getOrDefault(url,"");
  try{
   String text=Feeds.quick(url);
   if(text.isEmpty()||url.equals(BroadcastGuide.ODD)&&!text.contains("tvg-row__match"))throw new IOException();
   saved.put(url,text);times.put(url,System.currentTimeMillis());return text;
  }catch(Exception ex){return age>=0&&age<ttl*2?saved.getOrDefault(url,""):"";}
 }
 static String read(InputStream stream)throws IOException{
  if(stream==null)throw new IOException();
  try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] chunk=new byte[16384];int n;
   while((n=in.read(chunk))!=-1){
    if(out.size()+n>5000000)throw new IOException();
    out.write(chunk,0,n);
   }
   return out.toString(StandardCharsets.UTF_8.name());
  }
 }
 static String done(Future<String> f,long until){
  try{return f.get(Math.max(0,until-System.nanoTime()),TimeUnit.NANOSECONDS);}
  catch(Exception e){f.cancel(true);return "";}
 }
 void load(boolean force,Consumer<Result> early,Consumer<Result> listener){
  worker.execute(()->{
   Result r=new Result();
   try{
    long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(16);
    Map<String,Future<String>> jobs=new LinkedHashMap<>();
    Map<String,String[]> guides=new LinkedHashMap<>();
    try{guides.putAll(new Scout(read(app.getAssets().open("sources.json"))).guides);}catch(Exception ignored){}
    String root=NetworkPolicy.ROOT;
    jobs.put("odd",io.submit(()->get(BroadcastGuide.ODD,force?5000:40000)));
    jobs.put("report",io.submit(()->get(Feeds.WORLD,35000)));
    for(String path:new String[]{"channels.json","sports.m3u","tools/football_hd.m3u"})
     jobs.put(path,io.submit(()->get(root+path,900000)));
    jobs.put("public",io.submit(()->get("https://iptv-org.github.io/iptv/categories/sports.m3u",900000)));
    jobs.put("world",io.submit(()->get("https://iptv-org.github.io/iptv/index.m3u",3600000)));
    for(String url:guides.keySet())jobs.put(url,io.submit(()->get(url,600000)));
    ScoreBoard board=ScoreBoard.load(Feeds::quick,Collections.emptyList(),scores,8500,partial->{
     if(closed)return;
     Result instant=new Result();instant.success=true;
     for(Feeds.Match m:partial.rows)if(m.live(System.currentTimeMillis()))instant.guide.add(m);
     if(!instant.guide.games.isEmpty())early.accept(instant);
    });
    long now=System.currentTimeMillis();
    for(Feeds.Match m:board.rows)if(m.live(now))r.guide.add(m);
    String odd=done(jobs.get("odd"),limit);
    if(!odd.isEmpty()){r.guide.odd(odd,now);r.guides++;}
    r.success=board.success||!odd.isEmpty();
    try{r.guide.report(done(jobs.get("report"),limit),now);}catch(Exception ignored){}
    try{BroadcastGuide.domestic(r.pool,done(jobs.get("channels.json"),limit));}catch(Exception ignored){}
    for(String path:new String[]{"sports.m3u","tools/football_hd.m3u"})BroadcastGuide.playlist(r.pool,done(jobs.get(path),limit));
    BroadcastGuide.playlist(r.pool,done(jobs.get("public"),limit));
    String doc=app.getSharedPreferences("guide11",0).getString("personal","");
    if(!doc.isEmpty())try{BroadcastGuide.playlist(r.pool,read(app.getContentResolver().openInputStream(Uri.parse(doc))));}catch(Exception e){r.failed++;}
    for(Map.Entry<String,String[]> entry:guides.entrySet()){
     if(closed)return;
     String html=done(jobs.get(entry.getKey()),limit);
     if(html.isEmpty()){r.failed++;continue;}
     try{
      String[] spec=entry.getValue();
      r.guide.regional(new String[]{spec[0],spec[1],spec[2],new java.net.URL(entry.getKey()).getHost()},html);r.guides++;
     }catch(Exception ex){r.failed++;}
    }
    String world=done(jobs.get("world"),limit);
    r.guide.extend(r.pool,world);
    try{r.guide.editions(r.pool,world,read(app.getAssets().open("stations.json")));}catch(Exception bad){r.failed++;}
    r.guide.connect(r.pool);
    r.guide.games.sort(Comparator.comparingInt((BroadcastGuide.Game g)->g.match.scheduled?1:0)
     .thenComparingInt(g->"tr".equals(BroadcastGuide.iso(g.match.country))||g.channels.values().stream().anyMatch(c->"tr".equals(c.region))?0:1)
     .thenComparingLong(g->g.match.start));
    r.date=System.currentTimeMillis();
   }catch(Exception ex){r.success=false;}
   if(!closed)listener.accept(r);
  });
 }
}
