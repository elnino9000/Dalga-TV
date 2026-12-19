package app.dalgatv.izle;

import org.json.*;
import java.util.*;

// Results belong to this device. Remote measurements guide probe order only.
final class BeinHealth {
 static final long PERIOD=900000L, RETRY=60000L, MAX_AGE=21600000L;
 final JSONObject history;
 final Map<String,Integer> hints=new HashMap<>();
 BeinHealth(String saved){
  JSONObject parsed;
  try{parsed=new JSONObject(saved);}catch(Exception bad){parsed=new JSONObject();}
  history=parsed;
 }
 static boolean acceptable(int width,int height,int required,boolean audio,boolean live,boolean moving){
  return width>=1920&&height>=Math.max(1080,required)&&audio&&live&&moving;
 }
 void observe(String url,boolean ok,int points,long now){
  JSONObject prev=history.optJSONObject(url);
  int misses=prev==null?0:prev.optInt("miss");
  long last=prev==null?0:prev.optLong("checked");
  if(!ok&&misses>0&&now>=last&&now-last<RETRY)return;
  try{
   JSONObject row=new JSONObject();
   row.put("checked",now).put("miss",ok?0:Math.min(3,misses+1));
   row.put("good",ok?now:prev==null?0:prev.optLong("good"));
   row.put("score",ok?Math.max(1,Math.min(100,points)):Math.max(0,(prev==null?0:prev.optInt("score"))-30));
   history.put(url,row);
  }catch(JSONException impossible){throw new IllegalArgumentException(impossible);}
 }
 void low(String url,long now){
  try{history.put(url,new JSONObject().put("checked",now).put("miss",3));}
  catch(JSONException impossible){throw new IllegalArgumentException(impossible);}
 }
 boolean due(String url,long now){
  JSONObject r=history.optJSONObject(url);
  if(r==null)return true;
  long age=now-r.optLong("checked");
  int n=r.optInt("miss");
  return age<0||age>=(n==0||n>=3?PERIOD:RETRY);
 }
 boolean visible(String url,long now){
  JSONObject r=history.optJSONObject(url);
  if(r==null||r.optInt("miss")>=3||r.optLong("good")<=0)return false;
  long age=now-r.optLong("good");
  return age>=0&&age<MAX_AGE;
 }
 int score(String url){
  JSONObject r=history.optJSONObject(url);
  return r==null?hints.getOrDefault(url,0):r.optInt("score");
 }
 JSONObject merge(JSONObject rules,JSONObject reports,long now)throws JSONException{
  hints.clear();
  JSONArray entries=new JSONArray();
  JSONArray base=rules.optJSONArray("sports");
  Map<String,JSONObject> fixed=new HashMap<>();
  if(base!=null)for(int i=0;i<base.length();i++){
   JSONObject item=base.optJSONObject(i);
   if(item!=null&&item.optBoolean("fixedTV")&&"tr".equals(item.optString("region","tr"))&&
      "beIN Sports 1".equalsIgnoreCase(item.optString("name"))){
    item=new JSONObject(item.toString());
    fixed.put(item.optString("url"),item);
    entries.put(item);
   }else entries.put(base.get(i));
  }
  JSONArray data=reports.optJSONArray("sources");
  if(data!=null)for(int i=0;i<data.length();i++){
   JSONObject r=data.optJSONObject(i);
   if(r==null)continue;
   String url=r.optString("url");
   long age=now/1000-r.optLong("checked");
   if(!Feeds.validSport(url)||age<0||age>7200)continue;
   hints.put(url,r.optInt("score"));
   if(r.optInt("height")<1080||r.optInt("failures")>=3||r.optLong("lastOK")<=0)continue;
   JSONObject item=fixed.get(url);
   if(item==null){
    if(!r.optBoolean("discovered")||!url.startsWith("https://"))continue;
    item=new JSONObject().put("url",url).put("height",r.optInt("height"))
      .put("fixedTV",true).put("region","tr").put("name","beIN Sports 1")
      .put("matchOnly",r.optBoolean("matchOnly"));
    entries.put(item);
   }
   String group=r.optString("group");
   if(group.matches("tr-[a-f0-9]{24}")&&r.optInt("failures")==0){
    item.put("tvSource",group).put("matchOnly",r.optBoolean("matchOnly")).put("height",r.optInt("height"));
   }
   if("HTTP".equals(r.optString("transport")))item.put("transport","HTTP");
  }
  return new JSONObject().put("sports",entries);
 }
 List<Catalog.Source> menu(List<Catalog.Source> candidates,long now){
  List<Catalog.Source> rows=new ArrayList<>();
  for(Catalog.Source src:candidates){
   Catalog.Source copy=new Catalog.Source(src.key,src.event,src.format,src.height);
   for(String url:src.urls)if(visible(url,now))copy.urls.add(url);
   if(copy.urls.isEmpty())continue;
   copy.urls.sort((x,y)->Integer.compare(score(y),score(x)));
   rows.add(copy);
  }
  rows.sort((a,b)->{
   if(a.event!=b.event)return a.event?1:-1;
   if(a.height!=b.height)return Integer.compare(b.height,a.height);
   return Integer.compare(score(b.urls.get(0)),score(a.urls.get(0)));
  });
  return new ArrayList<>(rows.subList(0,Math.min(rows.size(),15)));
 }
}
