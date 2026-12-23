package app.dalgatv.izle;

import java.util.*;
import java.util.concurrent.*;
import android.os.*;


final class SignalCheck {
 static class Signal {
  final int height,rate;
  float fps;
  final long when=SystemClock.elapsedRealtime();
  final String host,reason;
  final int decoderTarget;
  boolean decoderTried;
  String decoderReason="";
  long retryAt;
  Signal(int h,int rate){this(h,rate,"");}
  Signal(int h,int rate,String host){this(h,rate,host,h>0?"":"Oynatma hatası");}
  Signal(int h,int rate,String host,String why){this(h,rate,host,why,0);}
  Signal(int h,int rate,String host,String why,int target){
   height=h;this.rate=rate;this.host=host;reason=why;decoderTarget=target;
  }
 }
 // Retain a verified layer even if a later rendition times out.
 static final class Probe {
  volatile Signal best;
  void accept(Feeds.Sample sample,int height){
   if(height<1080||best!=null&&best.height>=height)return;
   Signal s=new Signal(height,sample.kbps,sample.deliveryHost);
   s.fps=VideoHeight.fps(sample.data);
   best=s;
  }
  Signal finish(Signal result){
   Signal saved=best;
   return saved!=null&&saved.height>result.height?saved:result;
  }
 }
 final Handler main=new Handler(Looper.getMainLooper());
 final ScanDeadlines deadlines=new ScanDeadlines();
 final Feeds.ScanScope requests=new Feeds.ScanScope();
 final ThreadPoolExecutor threads=(ThreadPoolExecutor)Executors.newFixedThreadPool(3,requests);
 final ThreadPoolExecutor selectedThreads=(ThreadPoolExecutor)Executors.newFixedThreadPool(2,requests);
 // Explicit probes (including the pinned channel) cannot consume library slots.
 static final int LIBRARY_WORKERS=6, LIBRARY_WINDOW=10;
 final ThreadPoolExecutor libraryThreads=(ThreadPoolExecutor)Executors.newFixedThreadPool(LIBRARY_WORKERS,requests);
 final Set<String> libraryPending=new HashSet<>();
 boolean libraryFull(){return libraryPending.size()>=LIBRARY_WINDOW;}
 final Set<String> active=new HashSet<>();
 final Set<String> pending=new HashSet<>();
 final Map<String,Signal> results=new HashMap<>();
 boolean closed,scheduled;
 int session;
 final Map<String,String> origins=new HashMap<>();
 final Set<String> retried=new HashSet<>(),backoff=new HashSet<>();
 final Map<String,Boolean> preferred=new HashMap<>();
 final Map<String,Integer> lastHeight=new HashMap<>();
 static final long RECHECK_MS=180000;
 boolean stale(String u){
  Signal s=results.get(u);
  if(s==null||s.height<1080)return false;
  long now=SystemClock.elapsedRealtime();
  return now>=s.retryAt&&now-s.when>=RECHECK_MS;
 }
 boolean deferTransient(String url,Signal failure){
  Signal s=valid(url);
  if(s==null||s.height<1080||s.retryAt!=0||
     !("Zaman aşımı".equals(failure.reason)||"Bağlantı hatası".equals(failure.reason)))return false;
  // Keep a previously verified stream through one transient recheck only.
  s.retryAt=SystemClock.elapsedRealtime()+5000;
  main.postDelayed(this::notifySoon,5000);
  return true;
 }
 void refresh(){
  // Retain live measurements until their normal expiry and let pending checks finish.
  results.entrySet().removeIf(e->e.getValue().height<1080||valid(e.getKey())==null);
 }
 void restart(){
  session++;
  deadlines.cancelAll();
  threads.getQueue().clear();selectedThreads.getQueue().clear();libraryThreads.getQueue().clear();
  active.clear();pending.clear();libraryPending.clear();generation.clear();
  lastHeight.clear();origins.clear();retried.clear();backoff.clear();preferred.clear();
  results.forEach((url,s)->{if(s.height>=1080)lastHeight.put(url,s.height);});
  results.clear();
 }
 final Map<String,Integer> generation=new HashMap<>();
 void record(String url,int h,int rate){record(url,h,rate,0);}
 void record(String url,int h,int rate,float fps){
  if(closed)return;
  generation.merge(url,1,Integer::sum);
  if(history!=null)history.observe(url,h>=1080);
  Signal old=results.get(url);
  Signal value=new Signal(h>=1080?h:0,rate>0||old==null?rate:old.rate,old==null?"":old.host);
  value.fps=fps>=10&&fps<=120?fps:old==null?0:old.fps;
  results.put(url,value);
 }
 List<BroadcastGuide.Channel> verified(Collection<BroadcastGuide.Channel> channels){
  List<BroadcastGuide.Channel> list=new ArrayList<>();
  for(BroadcastGuide.Channel c:channels)if(best(c)>=1080)list.add(c);
  list.sort(Comparator.comparingInt((BroadcastGuide.Channel c)->-best(c))
    .thenComparingInt(c->"tr".equals(c.region)?0:1).thenComparing(c->c.name));
  return list;
 }
 Availability history;
 Runnable changed;
 SignalCheck(Runnable fn){changed=fn;}
 void close(){closed=true;session++;backoff.clear();active.clear();pending.clear();libraryPending.clear();deadlines.close();requests.cancel();threads.shutdownNow();selectedThreads.shutdownNow();libraryThreads.shutdownNow();main.removeCallbacksAndMessages(null);}
 Signal valid(String url){
  Signal s=results.get(url);
  return s!=null&&(s.height>=1080||s.decoderTarget>=1080||SystemClock.elapsedRealtime()-s.when<45000)&&!NetworkPolicy.expired(url,System.currentTimeMillis())?s:null;
 }
 int height(String url){Signal s=valid(url);return s==null||s.height<1080?0:s.height;}
 // Report only the selected tab. One URL may serve several aliases.
 String progress(Collection<BroadcastGuide.Channel> stations,FootballChannels football,
                 FootballChannels.Schedule schedule,boolean national,boolean loading,long now){
  Set<String> addresses=new HashSet<>();
  int done=0;
  boolean discovering=false,retrying=false;
  for(BroadcastGuide.Channel c:stations){
   if(!c.inMenu(national)||c.urls.isEmpty()||football.rank(c,schedule,now)==FootballChannels.HIDDEN)continue;
   boolean open=false,confirmed=false;
   for(String u:c.urls.keySet()){
    if(NetworkPolicy.expired(u,now))continue;
    Signal s=results.get(u);
    boolean retry=backoff.contains(u);
    boolean finished=s!=null&&(s.decoderTarget<1080||s.decoderTried)&&!retry&&!pending.contains(u);
    if(addresses.add(u)&&finished)done++;
    confirmed|=s!=null&&s.height>=1080;
    open|=!finished;
    retrying|=retry||(!finished&&retried.contains(u));
   }
   discovering|=open&&!confirmed;
  }
  String count=done+"/"+addresses.size()+" adres";
  if(done<addresses.size()){
   String stage=discovering?"Yeni kanal":"Yedekler";
   if(retrying&&pending.isEmpty())stage="Tekrar deneme";
   return stage+" · "+count;
  }
  if(loading)return "Kataloglar taranıyor…";
  if(!pending.isEmpty()||!backoff.isEmpty())return national?"Spor Uluslararası taranıyor…":"TR ULUSAL taranıyor…";
  return addresses.isEmpty()?"":"Tamamlandı · "+count;
 }
 // Choose a single best untried address per station first. Preserve all
 // remaining alternatives for later rounds, regardless of the visible search.
 List<BroadcastGuide.Channel> nextStations(Collection<BroadcastGuide.Channel> channels,
       FootballChannels football,FootballChannels.Schedule schedule,boolean national,long now){
  return nextStations(channels,football,schedule,national,now,Collections.emptySet());
 }
 List<BroadcastGuide.Channel> nextStations(Collection<BroadcastGuide.Channel> channels,
       FootballChannels football,FootballChannels.Schedule schedule,boolean national,long now,Set<String> focus){
  class Pick {
   final BroadcastGuide.Channel channel;
   final String url;
   final int priority,quality;
   Pick(BroadcastGuide.Channel c,String u,int rank,int h){channel=c;url=u;priority=rank;quality=h;}
  }
  List<Pick> selected=new ArrayList<>();
  Pick reserve=null;
  boolean checkingBackup=false;
  for(BroadcastGuide.Channel c:channels){
   if(c.urls.isEmpty())continue;
   int rank=football.rank(c,schedule,now);
   boolean live=focus.contains(c.id);
   if(rank==FootballChannels.HIDDEN&&!live)continue;
   int attempted=0,quality=-1;
   int busy=0;boolean verified=false,fast=false;
   String next=null;
   for(Map.Entry<String,Integer> entry:c.urls.entrySet()){
    String u=entry.getKey();
    if(pending.contains(u)){busy++;continue;}
    Signal measured=results.get(u);
    if(measured!=null&&!stale(u)){attempted++;verified|=measured.height>=1080;continue;}
    int hint=Math.max(entry.getValue(),lastHeight.getOrDefault(u,0));
    if(NetworkPolicy.expired(u,now))continue;
    if(next!=null&&retried.contains(u)!=retried.contains(next)){
     if(retried.contains(u))continue;
     quality=-1;fast=false;
    }
    if(hint<quality)continue;
    boolean previous=history!=null&&preferred.computeIfAbsent(u,history::recentSuccess);
    if(hint>quality||previous&&!fast){next=u;quality=hint;fast=previous;}
   }
   if(verified&&busy>0)checkingBackup=true;
   if(next==null||busy>=2)continue;
   // Protect a single-origin stream while the rest of the library is discovered.
   if(verified&&busy==0&&c.inMenu(national)&&!retried.contains(next)){
    Set<String> hosts=new HashSet<>();
    for(String url:c.urls.keySet())if(height(url)>=1080)hosts.add(host(url));
    if(hosts.size()==1){
     String mirror=null;int bestHint=-1;
     for(Map.Entry<String,Integer> e:c.urls.entrySet()){
      String url=e.getKey();
      if(results.containsKey(url)||retried.contains(url)||NetworkPolicy.expired(url,now))continue;
      int h=Math.max(e.getValue(),lastHeight.getOrDefault(url,0));
      if(h>bestHint&&!hosts.contains(deliveryHost(c,url))){
       mirror=url;bestHint=h;
      }
     }
     if(mirror!=null){
      next=mirror;quality=bestHint;
      int score=rank*1000+Math.min(999,attempted);
      if(reserve==null||score<reserve.priority||score==reserve.priority&&quality>reserve.quality)
       reserve=new Pick(c,next,score,quality);
     }
    }
   }
   int order=(busy>0?50000:0)+(retried.contains(next)?200000:0)+(verified?100000:0)+(live?(c.national()?-21000:-20000):c.inMenu(national)?0:10000)+Math.min(999,attempted)*10+rank*2+(fast?0:1);
   if(verified&&live)order+=20000;
   if(national&&c.national()&&!verified&&busy==0&&attempted==0&&c.nationalOrder<30)
    order-=3000-c.nationalOrder;
   selected.add(new Pick(c,next,order,quality));
  }
  selected.sort(Comparator.comparingInt((Pick p)->p.priority).thenComparingInt(p->-p.quality));
  // Leave at least nine of the ten library slots for ordinary discovery.
  if(!checkingBackup&&reserve!=null){
   int slot=Math.max(0,LIBRARY_WINDOW-libraryPending.size()-1);
   if(slot<selected.size()&&selected.get(slot).priority<100000)selected.add(slot,reserve);
  }
  List<BroadcastGuide.Channel> batch=new ArrayList<>();
  Set<String> seen=new HashSet<>();
  for(Pick pick:selected){
   if(batch.size()+libraryPending.size()>=LIBRARY_WINDOW)break;
   if(!seen.add(pick.url))continue;
   BroadcastGuide.Channel item=new BroadcastGuide.Channel(pick.channel.name,pick.channel.region);
   item.urls.put(pick.url,pick.quality);
   if(BroadcastGuide.FIRST.equals(pick.channel.id))item.inheritMenu(pick.channel);
   batch.add(item);
  }
  return batch;
 }
 void scan(Collection<BroadcastGuide.Channel> channels){
  scan(channels,false);
 }
 void scan(Collection<BroadcastGuide.Channel> channels,boolean library){
  if(closed||library&&libraryFull())return;
  int epoch=session;
  Map<String,String> paired=new HashMap<>();
  for(BroadcastGuide.Channel c:channels)if(BroadcastGuide.FIRST.equals(c.id))
   for(String u:c.urls.keySet()){
    String updated=c.deliveryOrigins.get(u);
    if(updated!=null&&!updated.equals(origins.put(u,updated))&&height(u)==0)results.remove(u);
    paired.put(u,origins.getOrDefault(u,""));
   }
  Map<String,Integer> tasks=new LinkedHashMap<>();
  // Revisit confirmed URLs after their freshness interval. Share work across aliases.
  for(BroadcastGuide.Channel c:channels)c.urls.forEach((url,h)->{
   if(!pending.contains(url)&&(!library||!results.containsKey(url)||stale(url)))
    tasks.merge(url,Math.max(h,lastHeight.getOrDefault(url,0)),Math::max);
  });
  List<String> sorted=new ArrayList<>(tasks.keySet());
  if(!library)sorted.sort(Comparator.comparingInt(u->-tasks.get(u)));
  boolean interactive=!library&&channels.size()==1&&!BroadcastGuide.FIRST.equals(channels.iterator().next().id);
  if(!library&&channels.size()==1){
   BroadcastGuide.Channel c=channels.iterator().next();
   sorted.sort(Comparator.comparingInt((String u)->paired.getOrDefault(u,"").isEmpty()?1:0).thenComparingInt(u->-tasks.get(u)).thenComparingInt(u->-c.fpsHints.getOrDefault(u,0)));
   Set<String> seen=new HashSet<>();
   List<String> later=new ArrayList<>();
   for(String u:sorted)if(!seen.add(paired.getOrDefault(u,"").isEmpty()?origin(u):paired.get(u)))later.add(u);
   sorted.removeAll(later);sorted.addAll(later);
  }
  for(String url:sorted){
   if(library&&libraryFull())break;
   Signal old=valid(url);
   if(pending.contains(url)||NetworkPolicy.expired(url,System.currentTimeMillis()))continue;
   if(old!=null&&!stale(url))continue;
   pending.add(url);
   int token=generation.getOrDefault(url,0);
   String approved=paired.get(url);
   if(library)libraryPending.add(url);
   long budget=library&&!retried.contains(url)?15000:30000;
   Probe probe=new Probe();
   deadlines.<Signal>submit(library?libraryThreads:interactive?selectedThreads:threads,budget,()->{
    main.post(()->{if(!closed&&session==epoch&&pending.contains(url)){active.add(url);notifySoon();}});
    Signal result;
    try{
     Feeds.Sample sample=StreamFormat.dash(url)?StreamFormat.inspect(url):Feeds.liveSample(url,true,VideoHeight::read,approved,probe::accept);
     if(probe.best!=null)return probe.best;
     int h=sample==null?0:VideoHeight.read(sample.data);
     String why=h>=1080?"":h>0?h+"p ölçüldü":sample==null?"Akış okunamadı":"Görüntü ölçülemedi";
     result=new Signal(h>=1080?h:0,sample==null?0:sample.kbps,sample==null?"":sample.deliveryHost,why,sample!=null&&h<1080?sample.decoderTarget:0);
     if(h>=1080)result.fps=VideoHeight.fps(sample.data);
    }catch(Feeds.Denied denied){result=new Signal(0,0,"","Erişim reddedildi");}
     catch(java.net.SocketTimeoutException timeout){result=new Signal(0,0,"","Zaman aşımı");}
     catch(Exception e){result=new Signal(0,0,"","Bağlantı hatası");}
    return result;
   },job->{
    Signal measured;
    try{measured=job.get();}
    catch(CancellationException timeout){measured=new Signal(0,0,"","Zaman aşımı");}
    catch(Exception failed){measured=new Signal(0,0,"","Bağlantı hatası");}
    Signal value=probe.finish(measured);
    main.post(()->{
     if(closed||session!=epoch)return;
     active.remove(url);pending.remove(url);libraryPending.remove(url);
     if(generation.getOrDefault(url,0)==token){
      // A later directory may establish the CDN while this URL is in flight.
      String latest=origins.get(url);
      if(value.height==0&&latest!=null&&!latest.equals(approved)){
       BroadcastGuide.Channel retry=new BroadcastGuide.Channel("beIN SPORTS 1 TR","tr");
       retry.offer(url,tasks.get(url));retry.deliveryOrigins.put(url,latest);
       scan(Collections.singletonList(retry));notifySoon();return;
      }
      if(value.height==0&&deferTransient(url,value)){notifySoon();return;}
      // Retry a transient transport error once, after fresh addresses.
      if(library&&value.height==0&&height(url)==0&&("Zaman aşımı".equals(value.reason)||"Bağlantı hatası".equals(value.reason))&&retried.add(url)){
       results.put(url,value);backoff.add(url);
       main.postDelayed(()->{
        if(closed||epoch!=session)return;
        backoff.remove(url);results.remove(url,value);notifySoon();
       },3000);
       notifySoon();return;
      }
      results.put(url,value);
      if(history!=null&&value.decoderTarget<1080)history.observe(url,value.height>=1080);
     }
     notifySoon();
    });
   });
  }
 }
 void notifySoon(){if(!scheduled){scheduled=true;main.postDelayed(()->{scheduled=false;if(!closed)changed.run();},140);}}
 static String origin(String url){
  try{return new java.net.URL(url).getHost().toLowerCase(Locale.ROOT);}
  catch(Exception e){return "";}
 }
 List<String> ready(BroadcastGuide.Channel c){return ready(c,Collections.emptySet());}
 boolean canMeasure(String url){
  Signal s=valid(url);
  return s!=null&&s.height==0&&s.decoderTarget>=1080&&s.decoderTarget<=4320;
 }
 void retry(BroadcastGuide.Channel c){
  for(String url:c.urls.keySet()){
   Signal s=valid(url);
   if(s!=null&&s.height==0&&!s.reason.equals("Erişim reddedildi"))results.remove(url);
  }
  scan(Collections.singletonList(c));
 }
 static String deliveryHost(BroadcastGuide.Channel channel,String url){
  String paired=origin(channel.deliveryOrigins.getOrDefault(url,""));
  return paired.isEmpty()?origin(url):paired;
 }
 String stage(String url){
  Signal s=results.get(url);
  if(NetworkPolicy.expired(url,System.currentTimeMillis()))return "Süresi doldu";
  if(backoff.contains(url))return "Tekrar denenecek";
  if(pending.contains(url))return active.contains(url)?"Ön ölçüm":"Sırada";
  if(s==null)return "Bekliyor";
  if(s.height>=1080)return s.height+"p"+(s.fps>0?" · "+Math.round(s.fps)+" fps":"")+
    (s.rate>0?" · "+s.rate+" kbps":"")+(s.retryAt>0?" · Tekrar ölçülecek":"");
  if(s.decoderTried)return s.decoderReason;
  return s.decoderTarget>=1080?"Kare bekleniyor":s.reason;
 }
 String audit(Collection<String> addresses){
  int dash=0,hd=0,hls=0,other=0,frames=0;
  for(String url:addresses){
   Signal s=valid(url);
   if(s!=null&&s.decoderTarget>=1080&&!s.decoderTried)frames++;
   if(StreamFormat.dash(url)){dash++;if(height(url)>=1080)hd++;}
   else {hls++;if(height(url)>=1080)other++;}
  }
  return "\nDoğrulanan adresler\nHLS · "+other+"/"+hls+"    DASH · "+hd+"/"+dash+"\nKare kontrolünde · "+frames;
 }
 String host(String url){
  Signal s=results.get(url);
  return s==null||s.host.isEmpty()?origin(url):s.host.toLowerCase(Locale.ROOT);
 }
 List<String> allReady(BroadcastGuide.Channel c,Set<String> tried){
  List<String> list=new ArrayList<>();
  for(String url:c.urls.keySet())if(!tried.contains(url)&&height(url)>=1080)list.add(url);
  Comparator<String> order=Comparator.comparingInt((String u)->-results.get(u).height);
  if(BroadcastGuide.FIRST.equals(c.id))order=Comparator.comparingInt((String u)->results.get(u).fps>=25?0:1)
   .thenComparing(order).thenComparingDouble(u->-results.get(u).fps);
  list.sort(order.thenComparingInt(u->history!=null&&history.recentSuccess(u)?0:1)
    .thenComparingDouble(u->-results.get(u).fps).thenComparingInt(u->-results.get(u).rate));
  return list;
 }
 List<String> ready(BroadcastGuide.Channel c,Set<String> tried){
  List<String> list=allReady(c,tried);
  Set<String> hosts=new HashSet<>();
  list.removeIf(url->!hosts.add(host(url)));
  return list;
 }
 List<String> featured(BroadcastGuide.Channel c){
  List<String> ordered=allReady(c,Collections.emptySet());
  ordered.removeIf(u->results.get(u).fps<25);
  List<String> distinct=new ArrayList<>(),backups=new ArrayList<>();
  Set<String> seen=new HashSet<>();
  for(String u:ordered)(seen.add(host(u))?distinct:backups).add(u);
  distinct.addAll(backups);
  return distinct.subList(0,Math.min(5,distinct.size()));
 }
 int best(BroadcastGuide.Channel c){int h=0;for(String u:c.urls.keySet())h=Math.max(h,height(u));return h;}
}
