package app.dalgatv.izle;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.nio.charset.StandardCharsets;
import android.content.Context;
import android.net.Uri;
import org.json.*;

class GuideStore {
 static class Result {
  final BroadcastGuide guide=new BroadcastGuide();
  FootballChannels.Schedule schedule=new FootballChannels.Schedule();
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
    target.inheritMenu(c);
    c.urls.forEach(target::offer);
    BroadcastGuide.Channel station=guide.broadcasters.get(c.id);
    if(station!=null&&station!=target){
     station.inheritMenu(c);
     c.urls.forEach(station::offer);
    }
   }
  }
 }
 final Feeds.ScanScope requests=new Feeds.ScanScope();
 final ExecutorService io=Executors.newFixedThreadPool(7,requests),worker=Executors.newSingleThreadExecutor(requests);
 final Context app;
 static final int CATALOG_WINDOW=6;
 final ScanDeadlines deadlines=new ScanDeadlines();
 final ExecutorService catalogIO=Executors.newFixedThreadPool(CATALOG_WINDOW,requests);
 // Only the worker parses and merges results. Download ahead without retaining
 // a body for every catalogue, and never wait on the first URL in a batch.
 final class Catalogs {
  final BlockingQueue<Future<String>> queue=new LinkedBlockingQueue<>();
  void submit(Callable<String> fetch){
   running++;
   deadlines.submit(catalogIO,16000,fetch,queue::add);
  }
  final Iterator<String> remaining;
  int running;
  Catalogs(List<String> lists){remaining=lists.iterator();fill();}
  void fill(){
   while(!closed&&running<CATALOG_WINDOW&&remaining.hasNext()){
    String url=remaining.next();
    submit(()->Feeds.quick(url));
   }
  }
  Result parse(BroadcastGuide guide,String body,SportsDirectory sports){
    Result partial=new Result();
    try{
     guide.extend(partial.pool,body,sports);
     for(BroadcastGuide.Channel c:partial.pool.values())c.urls.keySet().removeIf(url->{
      try{
       java.net.URL target=new java.net.URL(url);
       String host=target.getHost().toLowerCase(Locale.ROOT);
       return target.getUserInfo()!=null||target.getPath().matches("(?i)/live/[^/]+/[^/]+/[0-9]+[.](?:m3u8?|mpd)")||
         !host.matches("[a-z0-9.-]+[.][a-z]{2,}")||host.endsWith(".local")||
         !Feeds.normalPort(target)||NetworkPolicy.media(url).isEmpty();
      }catch(Exception invalid){return true;}
     });
     sports.classify(partial.pool.values());
    }catch(RuntimeException ignored){return null;}
    return partial;
  }
  // Preview only the bounded first window. Keep the originals queued so
  // later guide-only names still match when all programmes have arrived.
  final Set<Future<String>> previewed=new HashSet<>();
  void preview(SportsDirectory sports,Consumer<Result> early)throws InterruptedException{
   for(Future<String> job:queue){
    if(closed)return;
    if(!previewed.add(job))continue;
    try{
     String body=job.get();
     if(!body.contains("#EXTINF:"))continue;
     Result partial=parse(new BroadcastGuide(),body,sports);
     if(!closed&&partial!=null&&partial.hasAddresses())early.accept(partial);
    }catch(ExecutionException|CancellationException ignored){}
    return;
   }
  }
  String programme(Future<String> job,long limit,SportsDirectory sports,Consumer<Result> early)throws InterruptedException{
   while(!closed&&!job.isDone()&&System.nanoTime()<limit){
    preview(sports,early);
    long wait=Math.max(0,Math.min(limit-System.nanoTime(),TimeUnit.MILLISECONDS.toNanos(150)));
    try{return job.get(wait,TimeUnit.NANOSECONDS);}
    catch(TimeoutException retry){}catch(ExecutionException|CancellationException failed){return "";}
   }
   return done(job,limit);
  }
  void collect(Result r,SportsDirectory sports,Consumer<Result> early,boolean finish)throws InterruptedException{
   while(!closed&&running>0){
    Future<String> job=finish?queue.take():queue.poll();
    if(job==null)return;
    previewed.remove(job);running--;fill();
    String body;
    try{body=job.get();}catch(ExecutionException|CancellationException error){r.failed++;continue;}
    if(!body.contains("#EXTINF:")){r.failed++;continue;}
    Result partial=parse(r.guide,body,sports);
    if(partial==null){r.failed++;continue;}
    if(!closed&&partial.hasAddresses()){
     r.mergeStations(partial.pool.values());
     early.accept(partial);
    }
    if(!finish)return;
   }
  }
 }
 final Map<String,String> saved=new ConcurrentHashMap<>();
 final Map<String,Long> times=new ConcurrentHashMap<>();
 volatile boolean closed;
 GuideStore(Context c){
  app=c.getApplicationContext();

 }
 // The match tab never resets the station scan or its playback measurements.
 final ExecutorService matchWorker=Executors.newSingleThreadExecutor(requests);
 final ExecutorService programmeWorker=Executors.newFixedThreadPool(5,requests);
 LiveFixtures.Ids identities;
 final Map<String,List<LiveFixtures.Programme>> programmes=new HashMap<>();
 long nextEpg;
 final Map<String,Long> attempted=new HashMap<>();
 final Map<String,String> guideHealth=new ConcurrentHashMap<>();
 interface Update { void apply(BroadcastGuide guide)throws Exception; }
 Update source(int index,long now)throws Exception{
  if(index==0){
   String html=get(BroadcastGuide.ODD,40000,false);
   if(!html.contains("data-row")||!html.contains("tvg-row__match"))throw new IOException();
   return g->g.odd(html,now);
  }
  if(index==1){
   String body=get(Feeds.WORLD,35000,false);
   long stamp=NetworkPolicy.stamp(body,now);
   if(stamp<=0||now-stamp>900000)throw new IOException();
   return g->g.report(body,now);
  }
  List<Feeds.Match> rows=ScoreBoard.parse(index-2,Feeds.quick(ScoreBoard.URLS[index-2]),Collections.emptyList());
  return g->{for(Feeds.Match row:rows)g.liveRow(row);};
 }
 boolean collectLive(BroadcastGuide guide,long now,Consumer<LiveFixtures> publish,long timeout)throws InterruptedException{
  String[] labels={"OddAlerts","Lydia","LiveScore","Flashscore","Footlive"};
  CompletionService<Update> queue=new ExecutorCompletionService<>(programmeWorker);
  Map<Future<Update>,String> jobs=new LinkedHashMap<>();
  for(int i=0;i<labels.length;i++){
   int n=i;
   guideHealth.put(labels[i],"Bekliyor");
   jobs.put(queue.submit(()->source(n,now)),labels[i]);
  }
  long until=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeout);
  boolean success=false;
  try{
   while(!closed&&!jobs.isEmpty()){
    Future<Update> ready=queue.poll(Math.max(0,until-System.nanoTime()),TimeUnit.NANOSECONDS);
    if(ready==null)break;
    String name=jobs.remove(ready);
    try{
     int before=guide.games.size();
     ready.get().apply(guide);
     success=true;
     guideHealth.put(name,"Alındı · "+(guide.games.size()-before)+" yeni kayıt");
    }catch(Exception e){guideHealth.put(name,"Veri alınamadı");continue;}
    if(!closed&&guide.games.stream().anyMatch(g->g.match.live(now)&&!g.channels.isEmpty())){
     LiveFixtures snapshot=snapshot(guide,now);
     if(!snapshot.broadcasts.isEmpty())publish.accept(snapshot);
    }
   }
  }finally{
   jobs.forEach((task,name)->{task.cancel(true);guideHealth.put(name,"Zaman aşımı");});
  }
  return success;
 }
 void fixtures(Consumer<LiveFixtures> publish,Consumer<String> finished){
  matchWorker.execute(()->{
   String warning="";
   try{
    long now=System.currentTimeMillis();
    if(identities==null)identities=new LiveFixtures.Ids(read(app.getAssets().open("stations.json")),read(app.getAssets().open("guide_aliases.json")));
    BroadcastGuide guide=new BroadcastGuide();
    boolean success=collectLive(guide,now,publish,10000);
    if(!success)throw new IOException();
    Scout settings=new Scout(read(app.getAssets().open("sources.json")));
    int renew=3;
    for(Map.Entry<String,String[]> entry:settings.guides.entrySet()){
     if(closed)return;
     String u=entry.getKey(),page=saved.get(u);
     long age=now-times.getOrDefault(u,0L);
     if(renew>0&&age>420000&&now-attempted.getOrDefault(u,0L)>420000){
      renew--;attempted.put(u,now);io.submit(()->get(u,600000,true));
     }
     if(page==null||age>900000)continue;
     String[] spec=entry.getValue();
     try{guide.regional(new String[]{spec[0],spec[1],spec[2],new java.net.URL(u).getHost()},page);}
     catch(Exception ignored){}
    }
    if(closed)return;
    publish.accept(snapshot(guide,now));
    if(now>=nextEpg){
     CompletionService<List<LiveFixtures.Programme>> queue=new ExecutorCompletionService<>(programmeWorker);
     Map<Future<List<LiveFixtures.Programme>>,String> tasks=new LinkedHashMap<>();
     for(String country:Arrays.asList("TR","UK"))
      tasks.put(queue.submit(()->LiveFixtures.download(country,identities,now)),country);
     long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(22);
     boolean failed=false;
     while(!tasks.isEmpty()&&!closed){
      Future<List<LiveFixtures.Programme>> task=queue.poll(Math.max(0,end-System.nanoTime()),TimeUnit.NANOSECONDS);
      if(task==null)break;
      String country=tasks.remove(task);
      try{
       List<LiveFixtures.Programme> rows=task.get();
       programmes.put(country,rows);
       guideHealth.put("EPG "+country,rows.size()+" program filtreden geçti");
       if(!closed)publish.accept(snapshot(guide,System.currentTimeMillis()));
      }catch(ExecutionException|CancellationException error){guideHealth.put("EPG "+country,"Okunamadı");failed=true;}
     }
     if(!tasks.isEmpty())failed=true;
     tasks.forEach((task,country)->{task.cancel(true);guideHealth.put("EPG "+country,"Zaman aşımı");});
     nextEpg=now+(failed?300000:1800000);
    }
    if(closed)return;
    String doc=app.getSharedPreferences("guide11",0).getString("xmltv","");
    if(doc.isEmpty())programmes.remove("local");
    else if(!doc.equals(lastXml)||now>=nextXml){
     programmes.remove("local");
     try(InputStream in=LiveFixtures.xmlStream(app.getContentResolver().openInputStream(Uri.parse(doc)))){
      programmes.put("local",LiveFixtures.parse(in,identities,now));
      lastXml=doc;nextXml=now+1800000;
     }catch(Exception ignored){warning="XMLTV okunamadı";}
    }
    if(!closed&&!programmes.isEmpty())publish.accept(snapshot(guide,System.currentTimeMillis()));
   }catch(Exception unavailable){warning="Maç rehberi alınamadı";}
   finally{if(!closed)finished.accept(warning);}
  });
 }
 String lastXml="";
 long nextXml;
 LiveFixtures snapshot(BroadcastGuide guide,long now){
  List<LiveFixtures.Programme> all=new ArrayList<>();
  for(List<LiveFixtures.Programme> list:programmes.values())all.addAll(list);
  return new LiveFixtures(guide,identities,all,now);
 }
 void close(){closed=true;matchWorker.shutdownNow();programmeWorker.shutdownNow();deadlines.close();requests.cancel();catalogIO.shutdownNow();worker.shutdownNow();io.shutdownNow();}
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
 void restore(BroadcastGuide guide,SportsDirectory sports){
  sports.rememberTargets(guide);
  try{
   if(seed==null)seed=new JSONArray(read(app.getAssets().open("broadcasters.json")));
   guide.seed(seed);
  }catch(Exception ignored){}
  learn(app.getSharedPreferences("broadcast_memory_v1",0),guide);
 }
 Result directory(String path,boolean force,SportsDirectory sports){
  Result part=new Result();
  try{
   String body=get(path.startsWith("https://")?path:NetworkPolicy.ROOT+path,
     path.equals("bein.json")?120000:240000,force);
   if(path.equals(SportsDirectory.FEED)){
    sports.read(part.pool,body);
    sports.classify(part.pool.values());
   }else if(path.equals("bein.json"))BroadcastGuide.primary(part.pool,body);
   else if(path.equals("tools/bein_sources.json"))BroadcastGuide.primaryCandidates(part.pool,body);
   else if(path.equals("channels.json")){
    try{BroadcastGuide.domestic(part.pool,body);}catch(Exception invalid){part.failed++;}
    if(!part.hasAddresses()){
     String mirror=NetworkPolicy.mirror(NetworkPolicy.ROOT+path);
     if(!mirror.isEmpty()){body=get(mirror,240000,force);BroadcastGuide.domestic(part.pool,body);}
    }
    if(part.hasAddresses())app.getSharedPreferences("guide11",0).edit().putString("nationalCatalog",body).apply();
   }
   else{
    BroadcastGuide.playlist(part.pool,body);
    part.guide.extend(part.pool,body,sports);
   }
  }catch(Exception ignored){part.failed++;}
  return part;
 }
 int collectDirectories(CompletionService<Result> queue,int count,long limit,Result total,
                         Consumer<Result> early)throws InterruptedException{
  return collectDirectories(queue,count,limit,total,early,null,null);
 }
 int collectDirectories(CompletionService<Result> queue,int count,long limit,Result total,
                         Consumer<Result> early,Catalogs catalogs,SportsDirectory sports)throws InterruptedException{
  for(int i=0;i<count&&!closed;i++){
   Future<Result> job=queue.poll();
   while(job==null&&!closed&&System.nanoTime()<limit){
    if(catalogs!=null)catalogs.preview(sports,early);
    long remaining=Math.max(0,limit-System.nanoTime());
    job=queue.poll(catalogs==null?remaining:Math.min(remaining,TimeUnit.MILLISECONDS.toNanos(150)),TimeUnit.NANOSECONDS);
   }
   if(job==null){total.failed+=count-i;return count-i;}
   try{
    Result part=job.get();
    if(!part.hasAddresses()){total.failed++;continue;}
    // The UI and the worker must never mutate the same channel maps.
    total.mergeStations(part.pool.values());
    total.failed+=part.failed;
    if(!closed)early.accept(part);
   }catch(ExecutionException|CancellationException ex){total.failed++;}
  }
  return 0;
 }
 void load(boolean force,Consumer<Result> early,Consumer<Result> listener){
  if(closed)return;
  worker.execute(()->{
   if(closed)return;
   Result r=new Result();
   try{
    Map<String,Future<String>> jobs=new LinkedHashMap<>();
    Map<String,String[]> guides=new LinkedHashMap<>();
    List<String> lists=new ArrayList<>();
    try{
     Scout config=new Scout(read(app.getAssets().open("sources.json")));
     guides.putAll(config.guides);
     lists.addAll(new LinkedHashSet<>(config.catalogs));
     lists.remove("https://iptv-org.github.io/iptv/categories/sports.m3u");
     lists.remove("https://iptv-org.github.io/iptv/index.m3u");
     lists.remove("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8");
     // Process backup-bearing and domestic sports directories on the first round.
     lists.sort(Comparator.comparingInt((String path)->path.endsWith("/spor.m3u")||path.endsWith("/paket.m3u")?0:path.endsWith("/tr.m3u")?1:2));
    }catch(Exception ignored){r.failed++;}
    Catalogs catalogs=new Catalogs(lists);
    String stations=read(app.getAssets().open("stations.json"));
    SportsDirectory sports=new SportsDirectory(stations);
    try{sports.includeTargets(read(app.getAssets().open("guide_targets.json")));}
    catch(Exception unavailable){r.failed++;}
    try{sports.includeNational(read(app.getAssets().open("tr_national.json")));}
    catch(Exception unavailable){r.failed++;}
    long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(16);
    String[] directories={"channels.json","bein.json",SportsDirectory.FEED,"tools/bein_sources.json","sports.m3u","tools/football_hd.m3u",
     "https://iptv-org.github.io/iptv/categories/sports.m3u"};
    CompletionService<Result> queue=new ExecutorCompletionService<>(io);
    for(String path:directories)queue.submit(()->directory(path,force,sports));
    jobs.put("odd",io.submit(()->get(BroadcastGuide.ODD,40000,force)));
    jobs.put("report",io.submit(()->get(Feeds.WORLD,35000,force)));
    jobs.put("free",io.submit(()->get("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8",240000,force)));
    jobs.put("world",io.submit(()->get("https://iptv-org.github.io/iptv/index.m3u",600000,force)));
    for(String url:guides.keySet())jobs.put(url,io.submit(()->get(url,600000,force)));
    if(force&&!closed){
     Result archive=new Result();
     String cached=app.getSharedPreferences("guide11",0).getString("nationalCatalog","");
     if(!cached.isEmpty())try{
      Result previous=new Result();
      BroadcastGuide.domestic(previous.pool,cached);
      previous.pool.values().removeIf(c->!c.national());
      if(previous.hasAddresses()&&!closed)early.accept(previous);
     }catch(Exception invalid){app.getSharedPreferences("guide11",0).edit().remove("nationalCatalog").apply();}
     restore(archive.guide,sports);
     archive.guide.broadcasters.putAll(archive.guide.learned);
     if(!archive.guide.learned.isEmpty())early.accept(archive);
    }
    if(closed)return;
    int late=collectDirectories(queue,directories.length,limit,r,early,catalogs,sports);
    if(closed)return;
    long now=System.currentTimeMillis();
    String odd=catalogs.programme(jobs.get("odd"),limit,sports,early);
    try{
     if(!odd.isEmpty()){r.guide.odd(odd,now);r.guides++;}
     else r.failed++;
    }catch(RuntimeException invalid){r.failed++;}
    try{r.guide.report(catalogs.programme(jobs.get("report"),limit,sports,early),now);}catch(Exception ignored){}
    for(Map.Entry<String,String[]> entry:guides.entrySet()){
     if(closed)return;
     String html=catalogs.programme(jobs.get(entry.getKey()),limit,sports,early);
     if(html.isEmpty()){r.failed++;continue;}
     try{
      String[] spec=entry.getValue();
      r.guide.regional(new String[]{spec[0],spec[1],spec[2],new java.net.URL(entry.getKey()).getHost()},html);r.guides++;
     }catch(Exception ex){r.failed++;}
    }
    if(closed)return;
    // Publish the football programme before the slower catalog batches finish.
    r.schedule.index(r.guide,now);
    // Keep football evidence separate from the mixed-sport station archive.
    android.content.SharedPreferences past=app.getSharedPreferences("football_editions_v1",0);
    android.content.SharedPreferences.Editor additions=past.edit();
    for(String id:r.schedule.previous)if(!past.contains(id))additions.putBoolean(id,true);
    additions.apply();
    r.schedule.previous.addAll(past.getAll().keySet());
    Result programme=new Result();
    programme.schedule=r.schedule;
    early.accept(programme);
    restore(r.guide,sports);
    catalogs.collect(r,sports,early,false);
    String free=done(jobs.get("free"),limit);
    if(free.isEmpty())r.failed++;
    String world=done(jobs.get("world"),limit)+"\n"+free;
    for(String doc:documents(app.getSharedPreferences("guide11",0))){
     if(closed)return;
     try{
      String personal=read(app.getContentResolver().openInputStream(Uri.parse(doc)));
      BroadcastGuide.playlist(r.pool,personal);
      r.guide.extend(r.pool,personal,sports);
     }catch(Exception e){r.failed++;}
    }
    for(BroadcastGuide.Channel known:sports.nationalNames.values())r.guide.remember(known.name,"tr");
    r.guide.extend(r.pool,world,sports);
    try{r.guide.editions(r.pool,world,stations);}catch(Exception bad){r.failed++;}
    if(closed)return;
    sports.classify(r.pool.values());
    Result initial=new Result();
    initial.mergeStations(r.pool.values());
    if(initial.hasAddresses())early.accept(initial);
    catalogs.collect(r,sports,early,true);
    if(closed)return;
    // The initial deadline is for responsiveness. Reap delayed directories
    // once the other catalogues have been processed instead of losing them.
    if(late>0){
     r.failed-=late;
     collectDirectories(queue,late,System.nanoTime()+TimeUnit.SECONDS.toNanos(4),r,early);
    }
    r.guide.connect(r.pool);
    sports.classify(r.guide.broadcasters.values());
   }catch(Exception ex){r.failed++;}
   r.success=r.hasAddresses();
   r.date=System.currentTimeMillis();
   if(!closed)listener.accept(r);
  });
 }
}
