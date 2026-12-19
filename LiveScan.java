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
  rows.sort(Comparator.<Feeds.Match>comparingInt(m->m.turkish()?0:1).thenComparingInt(m->-m.evidence.size()));
 }

 // Keep only a bounded number of lookups running. New games can join between
 // completions instead of waiting behind all alternatives of earlier games.
 final Map<String,Long> last=new HashMap<>();
 long turn;
 void reset(){if(last.size()>4000)last.clear();}
 Map<String,String> batch(List<Feeds.Match> games,Set<String> done,Set<String> running,int slots,long now){
  Map<String,String> pending=new LinkedHashMap<>();
  if(slots<=0)return pending;
  List<List<String>> choices=new ArrayList<>();
  Map<String,Integer> tried=new HashMap<>();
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
   links.sort(Comparator.comparingLong(k->last.getOrDefault(k,0L)));
   tried.put(links.get(0),count);
   choices.add(links);
  }
  choices.sort(Comparator.<List<String>>comparingInt(row->tried.get(row.get(0))).thenComparingLong(row->last.getOrDefault(row.get(0),0L)));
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
