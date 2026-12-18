package app.dalgatv.izle;

import java.util.*;

// One refresh generation. A URL shared by several listings is probed only once.
final class LiveGate {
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
