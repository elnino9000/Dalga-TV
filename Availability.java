package app.dalgatv.izle;

import android.content.SharedPreferences;
import java.util.*;
import java.nio.charset.StandardCharsets;

// Hourly observations while the app runs. Never store the stream URL.
final class Availability {
 private final SharedPreferences prefs;
 private final Map<String,String> ids=new HashMap<>();
 Availability(SharedPreferences prefs){
  this.prefs=prefs;
  long oldest=hour()-23;
  SharedPreferences.Editor clean=prefs.edit();
  for(Map.Entry<String,?> item:prefs.getAll().entrySet())
   if(!(item.getValue() instanceof Long)||((Long)item.getValue()>>>24)<oldest)clean.remove(item.getKey());
  clean.apply();
 }
 private static long hour(){return System.currentTimeMillis()/3600000L;}
 private String id(String url){
  return ids.computeIfAbsent(url,u->UUID.nameUUIDFromBytes(u.getBytes(StandardCharsets.UTF_8)).toString());
 }
 // Two independent masks. A failure in a slot takes precedence over a success.
 static long roll(long state,long now){
  long delta=now-(state>>>24);
  if(delta<0||delta>=24)return 0;
  return (state<<delta)&0xffffffL;
 }
 void observe(String url,boolean ok){
  long now=hour();
  String key=(ok?"ok":"fail")+id(url);
  long old=prefs.getLong(key,0);
  long next=(now<<24)|roll(old,now)|1L;
  if(next!=old)prefs.edit().putLong(key,next).apply();
 }
 boolean recentSuccess(String url){
  String key=id(url);
  long now=hour();
  long good=roll(prefs.getLong("ok"+key,0),now);
  long bad=roll(prefs.getLong("fail"+key,0),now);
  return good!=0&&Long.lowestOneBit(good)<(bad==0?Long.MAX_VALUE:Long.lowestOneBit(bad));
 }
 String summary(String url){
  long now=hour();
  String key=id(url);
  long ok=roll(prefs.getLong("ok"+key,0),now);
  long fail=roll(prefs.getLong("fail"+key,0),now);
  int total=Long.bitCount(ok|fail);
  return total==0?"":"Son 24 saatte "+total+" saat dilimi kontrol edildi · "+Long.bitCount(fail)+" sorunlu";
 }
}
