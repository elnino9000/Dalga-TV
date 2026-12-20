package app.dalgatv.izle;

import java.util.*;

// One refresh generation. A URL shared by several listings is probed only once.
final class LiveGate {
 // One server snapshot, separate from the device's decoder state. Never
 // promote an untested player page or a station name to a playback option.
 static final class Shared {
  final long stamp;
  final Map<Feeds.Match,Map<String,String>> rows=new IdentityHashMap<>();
  Shared(long stamp){this.stamp=stamp;}
  static Shared read(String raw,long now,ScoreBoard.Index index) throws Exception {
   long stamp=NetworkPolicy.stamp(raw,now);
   if(stamp==0||now-stamp>1500000)return null;
   List<Feeds.Match> guides=new ArrayList<>();
   Feeds.world(guides,raw,now);
   Shared result=new Shared(stamp);
   Map<String,Feeds.Match> owners=new HashMap<>();
   Set<String> ambiguous=new HashSet<>();
   for(Feeds.Match guide:guides){
    if(!"Futbol".equals(guide.sport))continue;
    Feeds.Match fixture=index.guide(guide);
    if(fixture==null||!eligible(fixture,now))continue;
    Map<String,String> links=result.rows.computeIfAbsent(fixture,k->new LinkedHashMap<>());
    Map<String,Integer> verified=new LinkedHashMap<>();
    for(String url:guide.checked.values())if(Feeds.validSport(url))
     verified.put(url,guide.checkedSizes.getOrDefault(url,0));
    for(String url:guide.videoHeights.keySet())if(guide.routes.containsKey(url))
     verified.put(url,guide.videoHeights.get(url));
    for(Map.Entry<String,Integer> e:verified.entrySet()){
     String url=e.getKey();
     Feeds.Match owner=owners.putIfAbsent(url,fixture);
     if(owner!=null&&owner!=fixture)ambiguous.add(url);
     int h=e.getValue(),fps=guide.checkedFps.getOrDefault(url,0);
     if(!links.containsValue(url))links.put("▶ "+(h>0?h+"p · ":"")+
       (fps>0?fps+"fps · ":"")+"Katalog · "+(links.size()+1),url);
    }
   }
   for(Map<String,String> row:result.rows.values())row.values().removeAll(ambiguous);
   return result;
  }
  Map<String,String> options(Feeds.Match m,long now){
   if(stamp<=0||now-stamp>1500000||stamp-now>120000||!eligible(m,now))return Collections.emptyMap();
   return rows.getOrDefault(m,Collections.emptyMap());
  }
 }
 static final int MIN_HEIGHT=1080;
 static boolean fullHd(int h){return h>=MIN_HEIGHT;}
 // Only recent device measurements can make a live row playable.
 LinkedHashMap<String,String> playable(Feeds.Match game,Map<String,String> candidates,Map<String,Integer> heights,long now){
  if(!eligible(game,now))return new LinkedHashMap<>();
  LinkedHashMap<String,String> result=visible(candidates);
  result.values().removeIf(media->heights.getOrDefault(media,0)<=0);
  return result;
 }
 final Set<String> unavailable=new HashSet<>();
 final Set<String> sampling=new HashSet<>(),sampled=new HashSet<>();
 // Run cheap transport checks alongside the one hardware decoder.
 // Give each unserved fixture a turn before trying secondary sources.
 List<String> samples(List<? extends Map<String,String>> rows,Map<String,Integer> heights,int slots){
  List<String> next=new ArrayList<>();
  for(boolean served:new boolean[]{false,true})for(Map<String,String> row:rows){
   if(sampling.size()>=slots)return next;
   if(visible(row).isEmpty()==served)continue;
   for(String url:row.values()){
    if(!(url.startsWith("https://")||url.startsWith("http://"))||!StreamOptions.forUrl(url).isEmpty()||!url.split("[?]",2)[0].toLowerCase(Locale.ROOT).endsWith(".m3u8")||
       conflicts.contains(url)||attempted.contains(url)||sampled.contains(url)||(heights.containsKey(url)&&!passed.containsKey(url)))continue;
    sampled.add(url);sampling.add(url);attempted.add(url);next.add(url);break;
   }
  }
  return next;
 }
 void sampled(String url,int height){
  sampling.remove(url);
  if(height<0){unavailable.add(url);passed.remove(url);}
  else if(height==0)attempted.remove(url);
  else finish(url,url,true,true);
 }
 final Map<String,String> passed=new HashMap<>();
 final Set<String> conflicts=new HashSet<>();
 void index(List<? extends Map<String,String>> rows){
  conflicts.clear();
  Set<String> seen=new HashSet<>();
  for(Map<String,String> row:rows)
   for(String url:new HashSet<>(row.values()))if(!seen.add(url))conflicts.add(url);
 }
 static boolean eligible(Feeds.Match game,long now){
  return game.live(now);
 }
 final Set<String> attempted=new HashSet<>();
 final Map<String,Long> lastAttempt=new HashMap<>();
 long turn;
 static final long RECHECK_MS=60000,EXPIRE_MS=120000;
 // Retain only recent, unambiguous results belonging to a current fixture.
 void renew(Set<String> current,Map<String,Long> checked,long elapsed,long wall){
  passed.entrySet().removeIf(e->!current.contains(e.getKey())||conflicts.contains(e.getKey())
    ||expired(e.getValue(),checked,elapsed,wall));
  unavailable.clear();sampling.clear();sampled.clear();attempted.clear();conflicts.clear();
  attempted.addAll(passed.keySet());
 }
 static boolean expired(String media,Map<String,Long> checked,long elapsed,long wall){
  Long stamp=checked.get(media);
  return stamp==null||elapsed<stamp||elapsed-stamp>=EXPIRE_MS||NetworkPolicy.expired(media,wall);
 }
 void reset(){
  unavailable.clear();sampling.clear();sampled.clear();attempted.clear();passed.clear();conflicts.clear();
  if(lastAttempt.size()>2000)lastAttempt.clear();
 }
 void retryFailures(String inFlight){
  attempted.removeIf(url->!unavailable.contains(url)&&!sampling.contains(url)&&!url.equals(inFlight)&&!passed.containsKey(url));
 }
 void finish(String url,String media,boolean live,boolean frame){
  if(live&&frame&&media!=null&&!media.isEmpty())passed.put(url,media);
  else passed.remove(url);
 }
 LinkedHashMap<String,String> visible(Map<String,String> options){
  LinkedHashMap<String,String> result=new LinkedHashMap<>();
  for(Map.Entry<String,String> entry:options.entrySet()){
   String media=passed.get(entry.getValue());
   if(!conflicts.contains(entry.getValue())&&media!=null&&!result.containsValue(media))result.put(entry.getKey(),media);
  }
  return result;
 }
 // Prioritize fixtures without a working source. Rotate slow failures across scans.
 String next(List<? extends Map<String,String>> rows){
  return next(rows,Collections.emptyMap());
 }
 String next(List<? extends Map<String,String>> rows,Map<String,Integer> heights){
  // A quick 720p success should not place a known Full HD alternative behind
  // every unlabelled channel in every other fixture.
  String upgrade=null;int highest=0;long oldestUpgrade=Long.MAX_VALUE;
  for(Map<String,String> row:rows){
   int playing=0;
   for(String media:visible(row).values())playing=Math.max(playing,heights.getOrDefault(media,0));
   for(Map.Entry<String,String> entry:row.entrySet()){
    String url=entry.getValue();
    if(conflicts.contains(url)||attempted.contains(url))continue;
    int h=Scout.height(entry.getKey());
    long age=lastAttempt.getOrDefault(url,0L);
    if(fullHd(h)&&h>playing&&(h>highest||h==highest&&age<oldestUpgrade)){
     upgrade=url;highest=h;oldestUpgrade=age;
    }
   }
  }
  if(upgrade!=null){attempted.add(upgrade);lastAttempt.put(upgrade,++turn);return upgrade;}
  String best=null;long oldest=Long.MAX_VALUE;
  for(boolean backup:new boolean[]{false,true}){
   for(Map<String,String> row:rows){
    if(visible(row).isEmpty()==backup)continue;
    for(String url:row.values()){
     if(conflicts.contains(url)||attempted.contains(url))continue;
     long age=lastAttempt.getOrDefault(url,0L);
     if(age<oldest){oldest=age;best=url;}
     if(oldest==0)break;
    }
    if(oldest==0)break;
   }
   if(best!=null)break;
  }
  if(best!=null){attempted.add(best);lastAttempt.put(best,++turn);}
  return best;
 }
}
