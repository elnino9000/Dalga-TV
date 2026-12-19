package app.dalgatv.izle;

import java.util.*;

// Each refresh builds a new list. Never carry a live flag forward from a previous scan.
final class LiveScan {
 static final long INTERVAL_MS=90000;
 static final String[] INDEXES={Feeds.SPORTS,Feeds.NOW,Feeds.INDEX,Feeds.TURKISH,Feeds.RUSSIAN,Feeds.WORLD};
 static void merge(List<Feeds.Match> rows,String[] pages,long now){
  int before=rows.size();
  for(int i=0;i<5;i++){
   String page=pages[i];
   if(page==null||page.isEmpty())continue;
   try{
    if(i<2)Feeds.allSports(rows,page);
    else Feeds.events(rows,page);
   }catch(RuntimeException ignored){}
  }
  String saved=pages[5];
  if(saved!=null&&!saved.isEmpty()){
   boolean found=rows.size()>before;
   if(!found)for(Feeds.Match row:rows)if(row.evidence.contains("LiveTV")){found=true;break;}
   try{
    if(!found)Feeds.sportsBackup(rows,saved,now);
    Feeds.attach(rows,saved,now);
   }catch(Exception ignored){}
  }
  Competitions.filter(rows);
  rows.sort(Comparator.<Feeds.Match>comparingInt(Competitions::priority).thenComparingInt(m->-m.evidence.size()));
 }

 // Keep only a bounded number of lookups running. New games can join between
 // completions instead of waiting behind all alternatives of earlier games.
 final Map<String,Long> last=new HashMap<>();
 // A previous measurement affects the testing order only. Never reuse a pass.
 final Map<String,Integer> previous=new HashMap<>(),current=new HashMap<>();
 void measured(String link,int height){if(height>0)current.put(link,height);}
 long turn;
 static int countForRanking(int h){return h>=1080?-h:0;}
 void reset(){
  previous.clear();previous.putAll(current);current.clear();
  if(last.size()>4000)last.clear();
 }
 Map<String,String> batch(List<Feeds.Match> games,Set<String> done,Set<String> running,int slots,long now){
  Map<String,String> pending=new LinkedHashMap<>();
  if(slots<=0)return pending;
  List<List<String>> choices=new ArrayList<>();
  Map<String,Integer> tried=new HashMap<>(),priority=new HashMap<>();
  Map<String,String> routes=new HashMap<>();
  for(Feeds.Match game:games){
   if(game.web.isEmpty()||!LiveGate.eligible(game,now))continue;
   int count=0;
   Set<String> valid=new HashSet<>();
   for(String link:game.web.values()){
    if(done.contains(link)||running.contains(link)){count++;continue;}
    if(!Feeds.supported(link))continue;
    valid.add(link);
    if(game.routes.containsKey(link))routes.put(link,game.routes.get(link));
   }
   if(valid.isEmpty())continue;
   Map<String,String> ranked=game.ranked();
   List<String> links=new ArrayList<>(ranked.values());
   links.retainAll(valid);
   Map<String,Integer> rates=new HashMap<>();
   ranked.forEach((label,url)->rates.put(url,Scout.rate(label)));
   // Recheck the best Full HD or UHD option first, then explore untested alternatives.
   links.sort(Comparator.<String>comparingInt(k->countForRanking(previous.getOrDefault(k,0)))
     .thenComparingLong(k->last.getOrDefault(k,0L)).thenComparingInt(k->-rates.get(k)));
   tried.put(links.get(0),count);priority.put(links.get(0),Competitions.priority(game));
   choices.add(links);
  }
  choices.sort(Comparator.<List<String>>comparingInt(row->tried.get(row.get(0))).thenComparingInt(row->priority.get(row.get(0))).thenComparingLong(row->last.getOrDefault(row.get(0),0L)));
  for(int i=0;!choices.isEmpty();i++){
   boolean more=false;
   for(List<String> row:choices){
    if(i>=row.size())continue;
    more=true;
    String key=row.get(i);
    pending.put(key,routes.getOrDefault(key,""));
    last.put(key,++turn);
    if(pending.size()==slots)return pending;
   }
   if(!more)break;
  }
  return pending;
 }
}
