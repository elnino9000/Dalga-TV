package app.dalgatv.izle;

import java.util.*;

// Each refresh builds a new list. Never carry a live flag forward from a previous scan.
final class LiveScan {
 static final int SLOTS=6;
 static final long PULSE_MS=10000;
 static final long INTERVAL_MS=90000;
 static final String[] INDEXES={Feeds.SPORTS,Feeds.NOW,Feeds.INDEX,Feeds.TURKISH,Feeds.RUSSIAN};
 // A feed snapshot may enrich a currently live fixture, never create one.
 static void attachCurrent(List<Feeds.Match> rows,String catalog,long now){
  rows.removeIf(m->!LiveGate.eligible(m,now));
  if(catalog!=null&&!catalog.isEmpty()&&!rows.isEmpty()){
   try{Feeds.attach(rows,catalog,now);}catch(Exception ignored){}
  }
  Competitions.filter(rows);
 }
 static void merge(List<Feeds.Match> rows,String[] pages,long now){

  for(int i=0;i<5;i++){
   String page=pages[i];
   if(page==null||page.isEmpty())continue;
   try{
    if(i<2)Feeds.allSports(rows,page);
    else Feeds.events(rows,page);
   }catch(RuntimeException ignored){}
  }
  attachCurrent(rows,pages.length>5?pages[5]:null,now);
  rows.sort(Comparator.<Feeds.Match>comparingInt(Competitions::priority).thenComparingInt(m->-m.evidence.size()));
 }

 // Keep only a bounded number of lookups running. New games can join between
 // completions instead of waiting behind all alternatives of earlier games.
 final Map<String,Long> last=new HashMap<>();
 // Mid-scan updates must not invalidate working streams or pending checks.
 static boolean addNew(List<Feeds.Match> active,List<Feeds.Match> fresh,long now){
  boolean changed=false;
  for(Feeds.Match game:fresh){
   if(!LiveGate.eligible(game,now)||!Competitions.includes(game))continue;
   Feeds.Match match=null;
   for(Feeds.Match old:active)if(!game.eventId.isEmpty()&&game.eventId.equals(old.eventId)){match=old;break;}
   if(match==null)match=Feeds.lookup(active,game.home,game.away,null,game.start);
   if(match==null){
    // Keep the pulse snapshot independent of UI mutations and later feeds.
    active.add(game.copy());changed=true;continue;
   }
   if(match==game||game.evidence.contains("Son kontrol"))continue;
   if(!match.eventId.isEmpty()&&!game.eventId.isEmpty()&&!match.eventId.equals(game.eventId))continue;
   if(match.start>0&&game.start>0&&Math.abs(match.start-game.start)>600000)continue;
   boolean restored=match.evidence.contains("Son kontrol");
   int before=signals(match);
   match.evidence.remove("Son kontrol");
   Competitions.combine(match,game);
   if(restored||before!=signals(match))changed=true;
  }
  if(changed)active.sort(Comparator.comparingInt(Competitions::priority));
  return changed;
 }
 static int signals(Feeds.Match m){
  return m.airIds.size()+m.stations.size()+m.web.size()+m.checked.size()+m.evidence.size()+m.routes.size()+m.videoHeights.size()+m.alternatePages.size()+
    (m.event.isEmpty()?0:1)+(m.eventId.isEmpty()?0:1)+(m.url.isEmpty()?0:1)+(m.start>0?1:0);
 }
 static List<Feeds.Match> incoming(String url,String html,List<String> leagues,long now)throws Exception{
  List<Feeds.Match> rows=new ArrayList<>();
  if(url.equals(Feeds.INDEX)||url.equals(Feeds.TURKISH)||url.equals(Feeds.RUSSIAN))Feeds.events(rows,html);
  else if(url.equals(Feeds.SPORTS)||url.equals(Feeds.NOW))Feeds.allSports(rows,html);
  else if(url.equals(Scout.SCORES))rows=Feeds.live(html,leagues);
  else if(url.equals(Scout.FOOT))Scout.foot(rows,html,now,true);
  else if(url.equals(Scout.FLASH))Scout.flash(rows,html,true);
  else if(url.equals(Scout.STATS))Scout.stats(rows,html,true);
  Competitions.filter(rows);
  return rows;
 }
 static void reconcile(Feeds.Match game,Feeds.Match fresh){
  reconcile(game,fresh,Collections.emptySet());
 }
 static void reconcile(Feeds.Match game,Feeds.Match fresh,Set<String> pending){
  if(!game.eventId.equals(fresh.eventId)||!fresh.web.values().stream().anyMatch(Feeds::supported))return;
  // A partial language-specific page can omit a route sampled by the server.
  // Keep it as a candidate only. Local playback still requires a fresh check.
  game.web.values().removeIf(url->Feeds.supported(url)&&!pending.contains(url)&&!fresh.web.containsValue(url)
    &&!LiveGate.fullHd(game.videoHeights.getOrDefault(url,0)));
  game.routes.keySet().retainAll(game.web.values());
 }
 static boolean upgrade(int mode,int playing,int best){
  return playing>0&&best>=1080&&best>playing&&(mode==1||mode==2&&playing<1080);
 }
 // Prior height estimates alone never count as a device verification.
 final Map<String,Integer> previous=new HashMap<>(),current=new HashMap<>();
 void measured(String link,int height){if(height>0)current.put(link,height);}
 long turn;
 static int countForRanking(int h){return h>=1080?-h:h>0?1:0;}
 void reset(){
  if(!current.isEmpty()){previous.clear();previous.putAll(current);current.clear();}
  if(last.size()>4000)last.clear();
 }
 // Alternate between untested providers using actual measurements, never
 // treating a provider's earlier successes as proof of this link's quality.
 static String provider(String url){
  int start=url.indexOf("?t=");
  if(start<0)return "";
  int end=url.indexOf('&',start);
  return url.substring(start+3,end<0?url.length():end);
 }
 static int affinity(Map<String,int[]> history,String url){
  int[] counts=history.get(provider(url));
  if(counts==null||counts[0]<3)return 0;
  return 50-100*counts[1]/counts[0];
 }
 Map<String,String> batch(List<Feeds.Match> games,Set<String> done,Set<String> running,int slots,long now){
  Map<String,String> pending=new LinkedHashMap<>();
  Set<String> newGames=new HashSet<>();
  if(slots<=0)return pending;
  List<List<String>> choices=new ArrayList<>();
  Map<String,Integer> tried=new HashMap<>(),priority=new HashMap<>(),verified=new HashMap<>();
  Map<String,String> routes=new HashMap<>();
  Map<String,int[]> history=new HashMap<>();
  Map<String,Integer> order=new HashMap<>();
  Map<String,Integer> observations=new HashMap<>(previous);
  for(Feeds.Match game:games)observations.putAll(game.videoHeights);
  observations.putAll(current);
  observations.forEach((url,h)->{
   if(h<=0||!Feeds.supported(url))return;
   int[] counts=history.computeIfAbsent(provider(url),k->new int[2]);
   counts[0]++;if(LiveGate.fullHd(h))counts[1]++;
  });
  for(Feeds.Match game:games){
   if(game.web.isEmpty()||!LiveGate.eligible(game,now))continue;
   int count=0;
   Set<String> valid=new HashSet<>();
   for(String link:game.web.values()){
    if(done.contains(link)||running.contains(link)){count++;continue;}
    if(!Feeds.supported(link))continue;
    valid.add(link);
    int hint=Math.max(game.videoHeights.getOrDefault(link,0),previous.getOrDefault(link,0));
    verified.put(link,hint);
    if(game.routes.containsKey(link)&&Feeds.playerPage(game.routes.get(link)))routes.put(link,game.routes.get(link));
   }
   if(valid.isEmpty())continue;
   Map<String,String> ranked=game.ranked();
   List<String> links=new ArrayList<>(ranked.values());
   links.retainAll(valid);
   Map<String,Integer> rates=new HashMap<>(),sizes=new HashMap<>();
   ranked.forEach((label,url)->{rates.merge(url,Scout.rate(label),Math::max);sizes.merge(url,Scout.hint(label),Math::max);});
   // Probe a high bitrate alternative early, even when the default feed responds first.
   // Reported rates are hints only. Playback still requires a fresh video check.
   if(links.isEmpty())continue;
   for(String k:links)order.put(k,Scout.scanRank(Math.max(verified.get(k),sizes.get(k))));
   links.sort(Comparator.<String>comparingInt(order::get)
     .thenComparingInt(k->countForRanking(sizes.get(k)))
     .thenComparingInt(k->last.containsKey(k)?1:0)
     .thenComparingInt(k->affinity(history,k))
     .thenComparingInt(k->routes.containsKey(k)?0:1)
     .thenComparingInt(k->-rates.get(k))
     .thenComparingInt(k->k.contains("t=alieztv&")?0:1).thenComparingLong(k->last.getOrDefault(k,0L)));
   tried.put(links.get(0),count);priority.put(links.get(0),Competitions.priority(game));
   if(count==0&&game.start>0&&now-game.start<600000)newGames.add(links.get(0));
   choices.add(links);
  }
  choices.sort(Comparator.<List<String>>comparingInt(row->newGames.contains(row.get(0))?0:1).thenComparingInt(row->LiveGate.fullHd(verified.get(row.get(0)))?0:verified.get(row.get(0))==0?1:2).thenComparingInt(row->tried.get(row.get(0))).thenComparingInt(row->affinity(history,row.get(0))).thenComparingInt(row->priority.get(row.get(0))).thenComparingLong(row->last.getOrDefault(row.get(0),0L)));
  List<String> queue=new ArrayList<>();
  for(int i=0;!choices.isEmpty();i++){
   boolean more=false;
   for(List<String> row:choices){
    if(i>=row.size())continue;
    more=true;
    queue.add(row.get(i));
   }
   if(!more)break;
  }
  // Keep round-robin fairness between games at each quality level.
  queue.sort(Comparator.<String>comparingInt(order::get).thenComparingLong(k->last.getOrDefault(k,0L)));
  for(String key:queue){
   pending.put(key,routes.getOrDefault(key,""));
   last.put(key,++turn);
   if(pending.size()==slots)break;
  }
  return pending;
 }
}
