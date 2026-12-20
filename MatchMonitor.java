package app.dalgatv.izle;

import android.content.SharedPreferences;
import android.os.SystemClock;
import java.util.*;

// Main-thread session telemetry. Persist only bounded, anonymous quality statistics.
// No playlist, signed URL, fixture name or account data goes to disk or logcat.
final class MatchMonitor {
 static final long TTL=6*60*60*1000L;
 private SharedPreferences store;
 private final Map<String,String> stages=new LinkedHashMap<String,String>(){
  protected boolean removeEldestEntry(Map.Entry<String,String> e){return size()>2048;}
 };
 private final Map<String,Long> history=new HashMap<>();
 void load(SharedPreferences prefs){
  store=prefs;
  long now=System.currentTimeMillis();
  for(Map.Entry<String,?> e:prefs.getAll().entrySet())if(e.getValue() instanceof Long){
   long v=(Long)e.getValue();
   if(fresh(v,now))history.put(e.getKey(),v);
  }
 }
 private final Map<String,String> keys=new LinkedHashMap<String,String>(){
  protected boolean removeEldestEntry(Map.Entry<String,String> e){return size()>2048;}
 };
 String id(String url){
  if(url==null)return "none";
  // A diagnostic token only. Never used for matching or rejecting links.
  return keys.computeIfAbsent(url,value->{
   try{
    byte[] bytes=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    StringBuilder key=new StringBuilder(12);
    for(int i=0;i<6;i++)key.append(Integer.toHexString(256+(bytes[i]&255)).substring(1));
    return key.toString();
   }catch(java.security.NoSuchAlgorithmException missing){throw new IllegalStateException(missing);}
  });
 }
 void mark(String url,String stage){
  String key=id(url);
  if(!stage.equals(stages.put(key,stage)))
   android.util.Log.d("LydiaTrace","source="+key+" stage="+stage);
 }
 private static boolean fresh(long packed,long now){
  long age=now-(packed>>>8);
  return age>=0&&age<TTL;
 }
 int score(String url){
  Long v=history.get(id(url));
  return v==null||!fresh(v,System.currentTimeMillis())?0:(int)(v&255)-100;
 }
 void observe(String url,int delta){
  if(url==null||url.isEmpty())return;
  int value=Math.max(-50,Math.min(50,score(url)*3/4+delta));
  String key=id(url);
  history.put(key,(System.currentTimeMillis()<<8)|(value+100));
  if(history.size()>192)history.remove(Collections.min(history.keySet(),Comparator.comparingLong(history::get)));
  if(store!=null){
   SharedPreferences.Editor editor=store.edit();
   if(store.getAll().size()>192){
    editor.clear();history.forEach((k,v)->editor.putLong(k,v));
   }else editor.putLong(key,history.get(key));
   editor.apply();
  }
 }
 private long started,stallAt=-1,stallMs;
 private int stalls;
 void start(String url){
  started=SystemClock.elapsedRealtime();stalls=0;stallAt=-1;stallMs=0;
  mark(url,"selected");
 }
 void buffering(boolean stalled){
  long now=SystemClock.elapsedRealtime();
  if(stalled&&stallAt<0){stallAt=now;stalls++;}
  if(!stalled&&stallAt>=0){stallMs+=now-stallAt;stallAt=-1;}
 }
 void sample(String url,int height,int fps,int kbps,long lag){
  long elapsed=SystemClock.elapsedRealtime()-started;
  if(elapsed<10000||!LiveGate.fullHd(height))return;
  long duration=stallMs+(stallAt<0?0:SystemClock.elapsedRealtime()-stallAt);
  int frozen=(int)Math.min(100,100*duration/elapsed);
  int penalty=Math.min(40,frozen+stalls*5)+(lag>LiveBalance.MAX?8:0);
  observe(url,8-penalty);
  mark(url,"frame_"+height+"p_fps_"+fps+"_kbps_"+kbps+"_lagMs_"+(lag<0?-1:lag)+"_stalls_"+stalls+"_bufferPct_"+frozen);
 }
}
