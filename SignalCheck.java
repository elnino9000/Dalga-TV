package app.dalgatv.izle;

import java.util.*;
import java.util.concurrent.*;
import android.os.*;


final class SignalCheck {
 static class Signal {
  final int height,rate;
  final long when=SystemClock.elapsedRealtime();
  final String host,reason;
  final int decoderTarget;
  Signal(int h,int rate){this(h,rate,"");}
  Signal(int h,int rate,String host){this(h,rate,host,h>0?"":"Oynatma hatası");}
  Signal(int h,int rate,String host,String why){this(h,rate,host,why,0);}
  Signal(int h,int rate,String host,String why,int target){
   height=h;this.rate=rate;this.host=host;reason=why;decoderTarget=target;
  }
 }
 final Handler main=new Handler(Looper.getMainLooper());
 final Feeds.ScanScope requests=new Feeds.ScanScope();
 final ThreadPoolExecutor threads=(ThreadPoolExecutor)Executors.newFixedThreadPool(4,requests);
 final Set<String> pending=new HashSet<>();
 final Map<String,Signal> results=new HashMap<>();
 boolean closed,scheduled;
 int session;
 final Map<String,Integer> lastHeight=new HashMap<>();
 void refresh(){
  // Retain live measurements until their normal expiry and let pending checks finish.
  results.entrySet().removeIf(e->e.getValue().height<1080||valid(e.getKey())==null);
 }
 void restart(){
  session++;
  threads.getQueue().clear();
  pending.clear();generation.clear();
  lastHeight.clear();
  results.forEach((url,s)->{if(s.height>=1080)lastHeight.put(url,s.height);});
  results.clear();
 }
 final Map<String,Integer> generation=new HashMap<>();
 void record(String url,int h,int rate){
  if(closed)return;
  generation.merge(url,1,Integer::sum);
  if(history!=null)history.observe(url,h>=1080);
  Signal old=results.get(url);
  results.put(url,new Signal(h>=1080?h:0,rate>0||old==null?rate:old.rate,old==null?"":old.host));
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
 void close(){closed=true;session++;pending.clear();requests.cancel();threads.shutdownNow();main.removeCallbacksAndMessages(null);}
 Signal valid(String url){
  Signal s=results.get(url);
  return s!=null&&SystemClock.elapsedRealtime()-s.when<(s.height>0?180000:45000)&&!NetworkPolicy.expired(url,System.currentTimeMillis())?s:null;
 }
 int height(String url){Signal s=valid(url);return s==null||s.height<1080?0:s.height;}
 void scan(Collection<BroadcastGuide.Channel> channels){
  scan(channels,false);
 }
 void scan(Collection<BroadcastGuide.Channel> channels,boolean library){
  if(closed||library&&pending.size()>=8)return;
  int epoch=session;
  Map<String,Integer> tasks=new LinkedHashMap<>();
  for(BroadcastGuide.Channel c:channels)c.urls.forEach((url,h)->tasks.merge(url,Math.max(h,lastHeight.getOrDefault(url,0)),Math::max));
  List<String> sorted=new ArrayList<>(tasks.keySet());
  // Visit new library entries first, then recheck older measurements fairly.
  Comparator<String> quality=Comparator.comparingInt(u->-tasks.get(u));
  sorted.sort(library?Comparator.comparingLong((String u)->{
   Signal last=results.get(u);
   return last==null?-1L:last.when;
  }).thenComparing(quality):quality);
  for(String url:sorted){
   if(library&&pending.size()>=8)break;
   Signal old=valid(url);
   if(pending.contains(url)||NetworkPolicy.expired(url,System.currentTimeMillis()))continue;
   if(old!=null&&(library||old.height<1080||SystemClock.elapsedRealtime()-old.when<135000))continue;
   pending.add(url);
   int token=generation.getOrDefault(url,0);
   threads.execute(()->{
    Signal result;
    try{
     Feeds.Sample sample=Feeds.liveSample(url,VideoHeight::read);
     int h=sample==null?0:VideoHeight.read(sample.data);
     String why=h>=1080?"":h>0?h+"p ölçüldü":sample==null?"Akış okunamadı":"Görüntü ölçülemedi";
     result=new Signal(h>=1080?h:0,sample==null?0:sample.kbps,sample==null?"":sample.deliveryHost,why,sample!=null&&h==0?sample.decoderTarget:0);
    }catch(Feeds.Denied denied){result=new Signal(0,0,"","Erişim reddedildi");}
     catch(java.net.SocketTimeoutException timeout){result=new Signal(0,0,"","Zaman aşımı");}
     catch(Exception e){result=new Signal(0,0,"","Bağlantı hatası");}
    Signal value=result;
    main.post(()->{
     if(closed||session!=epoch)return;
     pending.remove(url);
     if(generation.getOrDefault(url,0)==token){
      results.put(url,value);
      if(history!=null&&value.decoderTarget<1080)history.observe(url,value.height>=1080);
     }
     if(!scheduled){scheduled=true;main.postDelayed(()->{scheduled=false;if(!closed)changed.run();},140);}
    });
   });
  }
 }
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
 String host(String url){
  Signal s=results.get(url);
  return s==null||s.host.isEmpty()?origin(url):s.host.toLowerCase(Locale.ROOT);
 }
 List<String> allReady(BroadcastGuide.Channel c,Set<String> tried){
  List<String> list=new ArrayList<>();
  for(String url:c.urls.keySet())if(!tried.contains(url)&&height(url)>=1080)list.add(url);
  list.sort(Comparator.comparingInt((String u)->-results.get(u).height).thenComparingInt(u->-results.get(u).rate));
  return list;
 }
 List<String> ready(BroadcastGuide.Channel c,Set<String> tried){
  List<String> list=allReady(c,tried);
  Set<String> hosts=new HashSet<>();
  list.removeIf(url->!hosts.add(host(url)));
  return list;
 }
 int best(BroadcastGuide.Channel c){int h=0;for(String u:c.urls.keySet())h=Math.max(h,height(u));return h;}
}
