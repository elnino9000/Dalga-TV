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
  boolean hasAddresses(){
   return pool.values().stream().anyMatch(c->!c.urls.isEmpty())||
    guide.broadcasters.values().stream().anyMatch(c->!c.urls.isEmpty());
  }
  void mergeStations(Collection<BroadcastGuide.Channel> incoming){
   for(BroadcastGuide.Channel c:incoming){
    if(c.urls.isEmpty())continue;
    BroadcastGuide.Channel target=BroadcastGuide.channel(pool,c.name,c.region);
    c.urls.forEach(target::offer);
    BroadcastGuide.Channel station=guide.broadcasters.get(c.id);
    if(station!=null&&station!=target)c.urls.forEach(station::offer);
   }
  }
 }
 final Feeds.ScanScope requests=new Feeds.ScanScope();
 final ExecutorService io=Executors.newFixedThreadPool(7,requests),worker=Executors.newSingleThreadExecutor(requests);
 final Context app;
 final ExecutorService catalogIO=Executors.newFixedThreadPool(3,requests);
 final Map<String,Map<String,BroadcastGuide.Channel>> catalogHits=new LinkedHashMap<>();
 final Map<String,Long> catalogTimes=new HashMap<>();
 int cursor;
 // Keep parsed station matches only. Rotate through every configured list.
 void mergeCatalogs(Result r,Map<String,Future<String>> batch,long limit){
  for(Map.Entry<String,Future<String>> job:batch.entrySet()){
   if(closed)return;
   String body=done(job.getValue(),limit);
   if(!body.contains("#EXTINF:")){r.failed++;continue;}
   try{
    Map<String,BroadcastGuide.Channel> found=new LinkedHashMap<>();
    r.guide.extend(found,body);
    for(BroadcastGuide.Channel c:found.values())c.urls.keySet().removeIf(url->{
     try{
      java.net.URL target=new java.net.URL(url);
      String host=target.getHost().toLowerCase(Locale.ROOT);
      return !host.matches("[a-z0-9.-]+[.][a-z]{2,}")||host.endsWith(".local")||
        !Feeds.normalPort(target)||!target.getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8");
     }catch(Exception invalid){return true;}
    });
    catalogHits.put(job.getKey(),found);
    catalogTimes.put(job.getKey(),System.currentTimeMillis());
   }catch(RuntimeException ignored){r.failed++;}
  }
  long now=System.currentTimeMillis();
  for(Map.Entry<String,Map<String,BroadcastGuide.Channel>> entry:catalogHits.entrySet()){
   if(now-catalogTimes.get(entry.getKey())>1800000L)continue;
   for(BroadcastGuide.Channel c:entry.getValue().values()){
    BroadcastGuide.Channel target=BroadcastGuide.channel(r.pool,c.name,c.region);
    c.urls.forEach(target::offer);
   }
  }
 }
 final Map<String,String> saved=new ConcurrentHashMap<>();
 final Map<String,Long> times=new ConcurrentHashMap<>();
 // Worker-owned cache. Never retain signed media beyond its expiry.
 Map<String,BroadcastGuide.Channel> extra=Collections.emptyMap();
 String previousFeed="";
 volatile boolean closed;
 GuideStore(Context c){
  app=c.getApplicationContext();
  cursor=Math.max(0,app.getSharedPreferences("guide11",0).getInt("catalogCursor",0));
 }
 void close(){closed=true;requests.cancel();catalogIO.shutdownNow();worker.shutdownNow();io.shutdownNow();}
 String get(String url,long ttl,boolean fresh){
  long age=System.currentTimeMillis()-times.getOrDefault(url,0L);
  if(!fresh&&age>=0&&age<ttl)return saved.getOrDefault(url,"");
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
    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    if(out.size()+n>5000000)throw new IOException();
    out.write(chunk,0,n);
   }
   return out.toString(StandardCharsets.UTF_8.name());
  }
 }
 String done(Future<String> f,long until){
  if(closed)return "";
  try{return f.get(Math.max(0,until-System.nanoTime()),TimeUnit.NANOSECONDS);}
  catch(Exception e){f.cancel(true);return "";}
 }
 static Set<String> documents(android.content.SharedPreferences prefs){
  Set<String> docs=new LinkedHashSet<>(prefs.getStringSet("playlists",Collections.emptySet()));
  String old=prefs.getString("personal","");
  if(!old.isEmpty())docs.add(old);
  return docs;
 }
 static void learn(android.content.SharedPreferences memory,BroadcastGuide guide){
  android.content.SharedPreferences.Editor update=memory.edit();
  for(BroadcastGuide.Channel c:guide.learned.values())
   if(!memory.contains(c.id))update.putString(c.id,c.name);
  for(BroadcastGuide.Game game:guide.games)for(BroadcastGuide.Channel c:game.channels.values()){
   if(c==game.backup||c.region.isEmpty()||c.id.isEmpty())continue;
   if(!memory.contains(c.id))update.putString(c.id,c.name);
  }
  update.apply();
  for(Map.Entry<String,?> item:memory.getAll().entrySet()){
   int slash=item.getKey().indexOf('/');
   if(slash>0&&item.getValue() instanceof String)
    guide.remember((String)item.getValue(),item.getKey().substring(0,slash));
  }
 }
 JSONArray seed;
 void restore(BroadcastGuide guide){
  try{
   if(seed==null)seed=new JSONArray(read(app.getAssets().open("broadcasters.json")));
   guide.seed(seed);
  }catch(Exception ignored){}
  learn(app.getSharedPreferences("broadcast_memory_v1",0),guide);
 }
 Result directory(String path,boolean force){
  Result part=new Result();
  try{
   String body=get(path.startsWith("https://")?path:NetworkPolicy.ROOT+path,
     path.equals("bein.json")?120000:240000,force);
   if(path.equals("bein.json"))BroadcastGuide.primary(part.pool,body);
   else if(path.equals("channels.json"))BroadcastGuide.domestic(part.pool,body);
   else BroadcastGuide.playlist(part.pool,body);
  }catch(Exception ignored){part.failed++;}
  return part;
 }
 void collectDirectories(CompletionService<Result> queue,int count,long limit,Result total,
                         Consumer<Result> early)throws InterruptedException{
  for(int i=0;i<count&&!closed;i++){
   Future<Result> job=queue.poll(Math.max(0,limit-System.nanoTime()),TimeUnit.NANOSECONDS);
   if(job==null){total.failed+=count-i;break;}
   try{
    Result part=job.get();
    if(!part.hasAddresses()){total.failed++;continue;}
    // The UI and the worker must never mutate the same channel maps.
    total.mergeStations(part.pool.values());
    total.failed+=part.failed;
    if(!closed)early.accept(part);
   }catch(ExecutionException|CancellationException ex){total.failed++;}
  }
 }
 void load(boolean force,Consumer<Result> early,Consumer<Result> listener){
  if(closed)return;
  worker.execute(()->{
   if(closed)return;
   Result r=new Result();
   try{
    long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(16);
    Map<String,Future<String>> jobs=new LinkedHashMap<>();
    Map<String,String[]> guides=new LinkedHashMap<>();
    Map<String,Future<String>> batch=new LinkedHashMap<>();
    try{
     Scout config=new Scout(read(app.getAssets().open("sources.json")));
     guides.putAll(config.guides);
     List<String> lists=new ArrayList<>(config.catalogs);
     lists.remove("https://iptv-org.github.io/iptv/categories/sports.m3u");
     lists.remove("https://iptv-org.github.io/iptv/index.m3u");
     lists.remove("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8");
     // Process backup-bearing and domestic sports directories on the first round.
     lists.sort(Comparator.comparingInt((String path)->path.endsWith("/spor.m3u")||path.endsWith("/paket.m3u")?0:path.endsWith("/tr.m3u")?1:2));
     for(int i=0;i<Math.min(5,lists.size());i++){
      String url=lists.get(cursor%lists.size());cursor=(cursor+1)%lists.size();
      batch.put(url,catalogIO.submit(()->Feeds.quick(url)));
     }
    }catch(Exception ignored){r.failed++;}
    String[] directories={"bein.json","channels.json","sports.m3u","tools/football_hd.m3u",
     "https://iptv-org.github.io/iptv/categories/sports.m3u"};
    CompletionService<Result> queue=new ExecutorCompletionService<>(io);
    for(String path:directories)queue.submit(()->directory(path,force));
    jobs.put("odd",io.submit(()->get(BroadcastGuide.ODD,40000,force)));
    jobs.put("report",io.submit(()->get(Feeds.WORLD,35000,force)));
    jobs.put("free",io.submit(()->get("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8",240000,force)));
    jobs.put("streams",io.submit(()->get(SportsDirectory.FEED,600000,force)));
    jobs.put("world",io.submit(()->get("https://iptv-org.github.io/iptv/index.m3u",600000,force)));
    for(String url:guides.keySet())jobs.put(url,io.submit(()->get(url,600000,force)));
    if(force&&!closed){
     Result archive=new Result();
     restore(archive.guide);
     archive.guide.broadcasters.putAll(archive.guide.learned);
     if(!archive.guide.learned.isEmpty())early.accept(archive);
    }
    if(closed)return;
    collectDirectories(queue,directories.length,limit,r,early);
    if(closed)return;
    long now=System.currentTimeMillis();
    String odd=done(jobs.get("odd"),limit);
    try{
     if(!odd.isEmpty()){r.guide.odd(odd,now);r.guides++;}
     else r.failed++;
    }catch(RuntimeException invalid){r.failed++;}
    try{r.guide.report(done(jobs.get("report"),limit),now);}catch(Exception ignored){}
    for(Map.Entry<String,String[]> entry:guides.entrySet()){
     if(closed)return;
     String html=done(jobs.get(entry.getKey()),limit);
     if(html.isEmpty()){r.failed++;continue;}
     try{
      String[] spec=entry.getValue();
      r.guide.regional(new String[]{spec[0],spec[1],spec[2],new java.net.URL(entry.getKey()).getHost()},html);r.guides++;
     }catch(Exception ex){r.failed++;}
    }
    if(closed)return;
    restore(r.guide);
    String free=done(jobs.get("free"),limit);
    if(free.isEmpty())r.failed++;
    String world=done(jobs.get("world"),limit)+"\n"+free;
    for(String doc:documents(app.getSharedPreferences("guide11",0))){
     if(closed)return;
     try{
      String personal=read(app.getContentResolver().openInputStream(Uri.parse(doc)));
      BroadcastGuide.playlist(r.pool,personal);
      r.guide.extend(r.pool,personal);
     }catch(Exception e){r.failed++;}
    }
    r.guide.extend(r.pool,world);
    String stations=read(app.getAssets().open("stations.json"));
    try{r.guide.editions(r.pool,world,stations);}catch(Exception bad){r.failed++;}
    try{
     String streams=done(jobs.get("streams"),limit);
     if(!streams.isEmpty()&&streams.trim().endsWith("]")){
      if(!streams.equals(previousFeed)){
       Map<String,BroadcastGuide.Channel> next=new LinkedHashMap<>();
       new SportsDirectory(stations).read(next,streams);
       previousFeed=streams;extra=next;
      }
     }else r.failed++;
    }catch(Exception bad){r.failed++;}
    for(BroadcastGuide.Channel c:extra.values()){
     BroadcastGuide.Channel entry=BroadcastGuide.channel(r.pool,c.name,c.region);
     c.urls.forEach(entry::offer);
    }
    if(closed)return;
    mergeCatalogs(r,batch,limit);
    if(closed)return;
    if(!batch.isEmpty())app.getSharedPreferences("guide11",0).edit().putInt("catalogCursor",cursor).apply();
    r.guide.connect(r.pool);
   }catch(Exception ex){r.failed++;}
   r.success=r.hasAddresses();
   r.date=System.currentTimeMillis();
   if(!closed)listener.accept(r);
  });
 }
}
