package app.dalgatv.izle;

import java.util.*;
import java.util.concurrent.*;
import android.os.*;


final class SignalCheck {
 static class Signal {
  final int height,rate;
  final long when=SystemClock.elapsedRealtime();
  final String host;
  Signal(int h,int rate){this(h,rate,"");}
  Signal(int h,int rate,String host){height=h;this.rate=rate;this.host=host;}
 }
 final Handler main=new Handler(Looper.getMainLooper());
 final ThreadPoolExecutor threads=(ThreadPoolExecutor)Executors.newFixedThreadPool(4);
 final Set<String> pending=new HashSet<>();
 final Map<String,Signal> results=new HashMap<>();
 boolean closed,scheduled;
 int session;
 final Set<String> libraryTried=new HashSet<>();
 final Map<String,Integer> lastHeight=new HashMap<>();
 void restart(){
  session++;
  threads.getQueue().clear();
  pending.clear();generation.clear();libraryTried.clear();
  lastHeight.clear();
  results.forEach((url,s)->{if(s.height>=1080)lastHeight.put(url,s.height);});
  results.clear();
 }
 final Map<String,Integer> generation=new HashMap<>();
 void record(String url,int h,int rate){
  generation.merge(url,1,Integer::sum);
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
 Runnable changed;
 SignalCheck(Runnable fn){changed=fn;}
 void close(){closed=true;threads.shutdownNow();main.removeCallbacksAndMessages(null);}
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
  sorted.sort(Comparator.comparingInt(u->-tasks.get(u)));
  for(String url:sorted){
   if(library&&pending.size()>=8)break;
   if(valid(url)!=null||pending.contains(url)||NetworkPolicy.expired(url,System.currentTimeMillis()))continue;
   if(library&&!libraryTried.add(url))continue;
   pending.add(url);
   int token=generation.getOrDefault(url,0);
   threads.execute(()->{
    Signal result;
    try{
     Feeds.Sample sample=Feeds.liveSample(url,VideoHeight::read);
     int h=sample==null?0:VideoHeight.read(sample.data);
     result=new Signal(h>=1080?h:0,sample==null?0:sample.kbps,sample==null?"":sample.deliveryHost);
    }catch(Exception e){result=new Signal(0,0);}
    Signal value=result;
    main.post(()->{
     if(closed||session!=epoch)return;
     pending.remove(url);if(generation.getOrDefault(url,0)==token)results.put(url,value);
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
 List<String> ready(BroadcastGuide.Channel c,Set<String> tried){
  List<String> list=new ArrayList<>();
  for(String url:c.urls.keySet())if(!tried.contains(url)&&height(url)>=1080)list.add(url);
  list.sort(Comparator.comparingInt((String u)->-results.get(u).height).thenComparingInt(u->-results.get(u).rate));
  // Keep mirrors available for failover, without counting them as independent.
  Set<String> hosts=new HashSet<>();
  list.removeIf(url->{
   String host=results.get(url).host;
   return !hosts.add(host.isEmpty()?origin(url):host.toLowerCase(Locale.ROOT));
  });
  return list;
 }
 int best(BroadcastGuide.Channel c){int h=0;for(String u:c.urls.keySet())h=Math.max(h,height(u));return h;}
}
