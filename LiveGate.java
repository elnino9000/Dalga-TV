package app.dalgatv.izle;

import java.util.*;

// One refresh generation. A URL shared by several listings is probed only once.
final class LiveGate {
 static final int MIN_HEIGHT=1080;
 static boolean fullHd(int h){return h>=MIN_HEIGHT;}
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
  String upgrade=null;int highest=0;
  for(Map<String,String> row:rows){
   int playing=0;
   for(String media:visible(row).values())playing=Math.max(playing,heights.getOrDefault(media,0));
   for(Map.Entry<String,String> entry:row.entrySet()){
    String url=entry.getValue();
    if(conflicts.contains(url)||attempted.contains(url)||heights.containsKey(url)&&!fullHd(heights.get(url)))continue;
    int h=Scout.height(entry.getKey());
    if(h>=1080&&h>playing&&h>highest){upgrade=url;highest=h;}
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
