package app.dalgatv.izle;

import java.util.*;
import java.util.concurrent.*;
import android.os.*;
import java.util.function.Consumer;

final class SignalCheck {
 static class Signal {
  final int height,rate;
  final long when=SystemClock.elapsedRealtime();
  Signal(int h,int rate){height=h;this.rate=rate;}
 }
 final Handler main=new Handler(Looper.getMainLooper());
 final ThreadPoolExecutor threads=(ThreadPoolExecutor)Executors.newFixedThreadPool(4);
 final Set<String> pending=new HashSet<>();
 final Map<String,Signal> results=new HashMap<>();
 boolean closed;
 Runnable changed;
 SignalCheck(Runnable fn){changed=fn;}
 void close(){closed=true;threads.shutdownNow();main.removeCallbacksAndMessages(null);}
 Signal valid(String url){
  Signal s=results.get(url);
  return s!=null&&SystemClock.elapsedRealtime()-s.when<(s.height>0?180000:45000)&&!NetworkPolicy.expired(url,System.currentTimeMillis())?s:null;
 }
 int height(String url){Signal s=valid(url);return s==null||s.height<1080?0:s.height;}
 void scan(Collection<BroadcastGuide.Channel> channels){
  Map<String,Integer> tasks=new LinkedHashMap<>();
  for(BroadcastGuide.Channel c:channels)c.urls.forEach((url,h)->tasks.merge(url,h,Math::max));
  List<String> sorted=new ArrayList<>(tasks.keySet());
  sorted.sort(Comparator.comparingInt(u->-tasks.get(u)));
  for(String url:sorted){
   if(valid(url)!=null||!pending.add(url))continue;
   threads.execute(()->{
    Signal result;
    try{
     Feeds.Sample sample=Feeds.liveSample(url,VideoHeight::read);
     int h=sample==null?0:VideoHeight.read(sample.data);
     result=new Signal(h>=1080?h:0,sample==null?0:sample.kbps);
    }catch(Exception e){result=new Signal(0,0);}
    Signal value=result;
    main.post(()->{
     if(closed)return;
     pending.remove(url);results.put(url,value);
     main.removeCallbacks(changed);main.postDelayed(changed,140);
    });
   });
  }
 }
 List<String> ready(BroadcastGuide.Channel c){
  List<String> list=new ArrayList<>();
  for(String url:c.urls.keySet())if(height(url)>=1080)list.add(url);
  list.sort(Comparator.comparingInt((String u)->-height(u)).thenComparingInt(u->-results.get(u).rate));
  return list;
 }
 int best(BroadcastGuide.Channel c){int h=0;for(String u:c.urls.keySet())h=Math.max(h,height(u));return h;}
}
