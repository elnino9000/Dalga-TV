package app.dalgatv.izle;

import java.util.*;

// One refresh generation. A URL shared by several listings is probed only once.
final class LiveGate {
 static final int MIN_HEIGHT=1080;
 static boolean fullHd(int h){return h>=MIN_HEIGHT;}
 // Server measurements are candidates only. Never add them to passed.
 LinkedHashMap<String,String> remote(Feeds.Match m,Map<String,String> resolved,Map<String,Integer> local,long now){
  LinkedHashMap<String,String> choices=new LinkedHashMap<>();
  long age=now-m.measuredAt;
  if(m.measuredAt<=0||age< -120000||age>900000||!eligible(m,now)||m.evidence.contains("Son kontrol"))return choices;
  for(Map.Entry<String,Integer> item:m.serverHeights.entrySet()){
   String link=item.getKey(),media=resolved.get(link);
   if(!fullHd(item.getValue())||!Feeds.supported(link)||!m.web.containsValue(link)||
      !m.eventId.matches("[0-9]+")||!link.matches(".*[?&]eid="+m.eventId+"(&.*)?")||
      !Feeds.playerPage(m.routes.getOrDefault(link,"")))continue;
   if(media!=null&&(conflicts.contains(media)||local.containsKey(media)&&!fullHd(local.get(media))))continue;
   choices.put("▶ "+item.getValue()+"p · Sunucu ölçümü · "+(choices.size()+1),link);
  }
  return Scout.order(choices,Collections.emptySet(),false);
 }
 enum State { CHECKING, QUEUED, LOW, FAILED, NONE }
 State status(Feeds.Match game,Map<String,String> options,Map<String,String> resolved,
    Set<String> resolving,String probe,boolean fetching,Map<String,Integer> heights){
  boolean waiting=false,failed=false,low=false;
  for(String url:game.web.values()){
   if(!Feeds.supported(url))continue;
   if(resolving.contains(url))return State.CHECKING;
   if(!resolved.containsKey(url))waiting=true;
   else if(resolved.get(url).isEmpty())failed=true;
  }
  for(String url:options.values()){
   if(url.equals(probe))return State.CHECKING;
   if(conflicts.contains(url)){failed=true;continue;}
   if(heights.containsKey(url)&&!fullHd(heights.get(url))){low=true;continue;}
   if(!attempted.contains(url))waiting=true;
   else if(!passed.containsKey(url))failed=true;
  }
  if(waiting)return State.QUEUED;
  if(low)return State.LOW;
  if(failed)return State.FAILED;
  return fetching?State.CHECKING:State.NONE;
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
  if(game.scheduled||game.evidence.isEmpty())return false;
  if(game.start>0&&(game.start>now+300000L||now-game.start>14400000L))return false;
  return game.time==null||!game.time.trim().matches("(?i)FT|NS|AET|AP|Finished|Ended|Final|Full Time|Postp.*|Canc.*|Aban.*|Susp.*|Delay.*");
 }
 final Set<String> attempted=new HashSet<>();
 final Map<String,Long> lastAttempt=new HashMap<>();
 long turn;
 void reset(){
  attempted.clear();passed.clear();conflicts.clear();
  if(lastAttempt.size()>2000)lastAttempt.clear();
 }
 void retryFailures(String inFlight){
  attempted.removeIf(url->!url.equals(inFlight)&&!passed.containsKey(url));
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
    if(conflicts.contains(url)||attempted.contains(url)||heights.containsKey(url)&&!fullHd(heights.get(url)))continue;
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
     if(conflicts.contains(url)||attempted.contains(url)||heights.containsKey(url)&&!fullHd(heights.get(url)))continue;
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
