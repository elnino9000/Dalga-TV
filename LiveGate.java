package app.dalgatv.izle;

import java.util.*;

// One refresh generation. A URL shared by several listings is probed only once.
final class LiveGate {
 // One server snapshot, separate from the device's decoder state. Never
 // promote an untested player page or a station name to a playback option.
 static final class Shared {
  final long stamp;
  final Map<String,Integer> fixtureHints=new HashMap<>();
  final Map<String,String> audit=new LinkedHashMap<>();
  final Map<Feeds.Match,Map<String,String>> rows=new IdentityHashMap<>();
  org.json.JSONArray air;
  final Map<String,String> samples=new HashMap<>();
  final Set<String> stationOnly=new HashSet<>();
  final Map<String,String> picture=new HashMap<>();
  int evidence(String route,String media){
   String value=picture.getOrDefault(route,picture.get(media));
   if("teams".equals(value))return 3;
   if("pitch".equals(value))return 2;
   return "uncertain".equals(value)?0:1;
  }
  final Map<String,String> routes=new HashMap<>(),alternates=new HashMap<>();
  void bind(Feeds.Match copy,Feeds.Match target,Shared bound){
   Map<String,String> options=rows.get(copy);
   if(options==null)return;
   for(String link:options.values())if(routes.containsKey(link)){
    target.routes.put(link,routes.get(link));
    if(alternates.containsKey(link))target.alternatePages.put(link,alternates.get(link));
    else target.alternatePages.remove(link);
   }
   for(String link:options.values())if(picture.containsKey(link))bound.picture.put(link,picture.get(link));
   for(String link:options.values())if(samples.containsKey(link))bound.samples.put(link,samples.get(link));
   for(String link:options.values())if(stationOnly.contains(link))bound.stationOnly.add(link);
   bound.rows.put(target,options);
  }
  Shared(long stamp){this.stamp=stamp;}
  static Shared read(String raw,long now,ScoreBoard.Index index) throws Exception {
   return read(raw,now,index,new org.json.JSONObject());
  }
  static Shared read(String raw,long now,ScoreBoard.Index index,org.json.JSONObject rules) throws Exception {
   long stamp=NetworkPolicy.stamp(raw,now);
   if(stamp==0||now-stamp>1500000)return null;
   List<Feeds.Match> guides=new ArrayList<>();
   Feeds.world(guides,raw,now);
   Shared result=new Shared(stamp);
   org.json.JSONObject root=new org.json.JSONObject(raw);
   result.air=root.optJSONArray("air");
   org.json.JSONArray catalog=root.getJSONArray("matches");
   for(int i=0;i<catalog.length();i++){
    org.json.JSONObject scan=catalog.getJSONObject(i).optJSONObject("fixtureScan");
    org.json.JSONObject levels=scan==null?null:scan.optJSONObject("measured");
    if(levels!=null)for(Iterator<String> it=levels.keys();it.hasNext();){
     String key=it.next();int h=levels.optInt(key);
     if(h>=1080&&h<=4320&&key.matches("[0-9a-f]{64}"))result.fixtureHints.put(key,h);
    }
    org.json.JSONObject samples=catalog.getJSONObject(i).optJSONObject("samples");
    if(samples!=null)for(java.util.Iterator<String> it=samples.keys();it.hasNext();){
     String link=it.next(),value=samples.optString(link);
     if(value.matches("[0-9a-f]{32}"))result.samples.put(link,value);
    }
    org.json.JSONObject tags=catalog.getJSONObject(i).optJSONObject("picture");
    if(tags!=null)for(java.util.Iterator<String> it=tags.keys();it.hasNext();){
     String link=it.next();result.picture.put(link,tags.optString(link));
    }
   }
   Map<String,Feeds.Match> owners=new HashMap<>();
   Set<String> ambiguous=new HashSet<>();
   for(Feeds.Match guide:guides){
    if(!"Futbol".equals(guide.sport))continue;
    Set<String> observed=new HashSet<>(guide.web.values());
    observed.addAll(guide.checked.values());
    Feeds.Match fixture=index.guide(guide);
    for(String url:observed)result.audit.putIfAbsent(url,fixture==null?"unmatched":!eligible(fixture,now)?"inactive":"matched_unmeasured");
    if(fixture==null||!eligible(fixture,now))continue;
    Map<String,String> links=result.rows.computeIfAbsent(fixture,k->new LinkedHashMap<>());
    Map<String,Integer> verified=new LinkedHashMap<>();
    for(String url:guide.checked.values())if(Feeds.validSport(url))
     verified.put(url,guide.checkedSizes.getOrDefault(url,0));
    result.stationOnly.addAll(guide.stationOnly);
    Feeds.correct(guide,rules);
    for(String url:guide.videoHeights.keySet())if(guide.routes.containsKey(url)&&guide.web.containsValue(url)){
     result.routes.put(url,guide.routes.get(url));
     if(guide.alternatePages.containsKey(url))result.alternates.put(url,guide.alternatePages.get(url));
     verified.put(url,guide.videoHeights.get(url));
    }
    for(Map.Entry<String,Integer> e:verified.entrySet()){
     String url=e.getKey();
     Feeds.Match owner=owners.putIfAbsent(url,fixture);
     if(owner!=null&&owner!=fixture)ambiguous.add(url);
     int h=e.getValue(),fps=guide.checkedFps.getOrDefault(url,0);
     String prior=null;
     if(links.containsValue(url))for(Map.Entry<String,String> entry:links.entrySet())
      if(entry.getValue().equals(url)){prior=entry.getKey();break;}
     if(prior!=null){
      int prev=Scout.height(prior);
      if(prev>h||prev==h&&Scout.fps(prior)>=fps)continue;
      links.remove(prior);
     }
     result.audit.put(url,h<=0?"unmeasured":fullHd(h)?"catalog_"+h+"p":"below_floor");
     String label="▶ "+(h>0?h+"p · ":"")+(fps>0?fps+"fps · ":"")+"Katalog · ";
     int number=links.size()+1;
     while(links.containsKey(label+number))number++;
     links.put(label+number,url);
    }
   }
   for(Map<String,String> row:result.rows.values())row.values().removeAll(ambiguous);
   for(String url:ambiguous)result.audit.put(url,"ambiguous");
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
  result.values().removeIf(media->unavailable.contains(media)||NetworkPolicy.expired(media,now)||!allowed(game,media)||!fullHd(heights.getOrDefault(media,0)));
  return result;
 }
 // Retry pulses release attempted URLs. Keep their turn order so a
 // failing first batch cannot monopolize all transport slots again.
 final Map<String,Long> sampleTurns=new HashMap<>();
 long sampleTurn;
 final Set<String> unavailable=new HashSet<>();
 final Set<String> sampling=new HashSet<>(),sampled=new HashSet<>();
 // Run cheap transport checks alongside the one hardware decoder.
 // Defer a known low tier while a better option for this match is in flight.
 boolean waitingHigher(Map<String,String> row,Map<String,Integer> heights){
  for(Map.Entry<String,String> e:row.entrySet())
   if(sampling.contains(e.getValue())&&Scout.scanRank(Math.max(heights.getOrDefault(e.getValue(),0),Scout.hint(e.getKey())))<=0)return true;
  return false;
 }
 List<String> samples(List<? extends Map<String,String>> rows,Map<String,Integer> heights,int slots){
  List<String> next=new ArrayList<>();
  if(sampling.size()>=slots)return next;
  Map<String,Integer> ranks=new HashMap<>(),positions=new HashMap<>();
  for(boolean served:new boolean[]{false,true})for(Map<String,String> row:rows){
   if(visible(row).isEmpty()==served)continue;
   Map<Integer,Integer> counts=new HashMap<>();
   boolean pending=waitingHigher(row,heights);
   for(Map.Entry<String,String> entry:row.entrySet()){
    String url=entry.getValue();
    if(!(url.startsWith("https://")||url.startsWith("http://"))||!StreamOptions.forUrl(url).isEmpty()||
       !url.split("[?]",2)[0].toLowerCase(Locale.ROOT).endsWith(".m3u8")||
       conflicts.contains(url)||unavailable.contains(url)||attempted.contains(url)||sampled.contains(url)||(heights.containsKey(url)&&!passed.containsKey(url)))continue;
    int r=Scout.scanRank(Math.max(heights.getOrDefault(url,0),Scout.hint(entry.getKey())));
    if(r>0&&pending)continue;
    int position=counts.merge(r,1,Integer::sum);
    if(!ranks.containsKey(url))next.add(url);
    if(r<ranks.getOrDefault(url,Integer.MAX_VALUE)){
     ranks.put(url,r);positions.put(url,position);
    }
   }
  }
  next.sort(Comparator.<String>comparingInt(ranks::get).thenComparingLong(u->sampleTurns.getOrDefault(u,0L)).thenComparingInt(positions::get));
  if(!next.isEmpty()&&ranks.get(next.get(0))<=0)next.removeIf(url->ranks.get(url)>0);
  if(next.size()>slots-sampling.size())next.subList(slots-sampling.size(),next.size()).clear();
  for(String url:next)sampleTurns.put(url,++sampleTurn);
  sampled.addAll(next);sampling.addAll(next);attempted.addAll(next);
  return next;
 }
 final Map<String,Integer> targets=new HashMap<>();
 void sampled(String url,int height){sampled(url,height,0);}
 void sampled(String url,int height,int target){
  sampled.add(url);
  attempted.add(url);
  if(target>=1080)targets.put(url,target);
  sampling.remove(url);
  if(height<0){unavailable.add(url);passed.remove(url);}
  else{
   if(height>0)finish(url,url,true,true);
   if(!fullHd(height)||target>height)attempted.remove(url);
  }
 }
 final Map<String,String> passed=new HashMap<>();
 final Set<String> conflicts=new HashSet<>();
 final Map<String,Feeds.Match> owners=new HashMap<>();
 boolean allowed(Feeds.Match game,String url){
  return !conflicts.contains(url)&&owners.getOrDefault(url,game)==game;
 }
 // Prefer a player whose event identifier matches its fixture. A station
 // listing alone cannot decide between two simultaneous matches.
 void attribute(List<Feeds.Match> games,Map<Feeds.Match,? extends Map<String,String>> rows,Map<String,String> resolved){
  if(conflicts.isEmpty())return;
  Map<String,Integer> strengths=new HashMap<>();
  for(Feeds.Match game:games){
   Map<String,String> row=rows.get(game);
   if(row==null)continue;
   Set<String> exact=new HashSet<>();
   if(!game.eventId.isEmpty())for(String route:game.web.values()){
    String media=resolved.get(route);
    if(media!=null&&conflicts.contains(media)&&Arrays.asList(route.split("[?&]")).contains("eid="+game.eventId))exact.add(media);
   }
   for(String url:new HashSet<>(row.values())){
    if(!conflicts.contains(url))continue;
    int strength=exact.contains(url)?2:game.checked.containsValue(url)&&(!game.event.isEmpty()||!game.url.isEmpty())?1:0;
    if(strength==0)continue;
    int best=strengths.getOrDefault(url,0);
    if(strength>best){strengths.put(url,strength);owners.put(url,game);}
    else if(strength==best)owners.remove(url);
   }
  }
  conflicts.removeAll(owners.keySet());
 }
 void index(List<? extends Map<String,String>> rows){
  owners.clear();conflicts.clear();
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
  targets.clear();owners.clear();unavailable.clear();sampling.clear();sampled.clear();attempted.clear();conflicts.clear();
  sampleTurns.keySet().retainAll(current);
  attempted.addAll(passed.keySet());
 }
 static boolean expired(String media,Map<String,Long> checked,long elapsed,long wall){
  Long stamp=checked.get(media);
  return stamp==null||elapsed<stamp||elapsed-stamp>=EXPIRE_MS||NetworkPolicy.expired(media,wall);
 }
 void reset(){
  sampleTurns.clear();sampleTurn=0;
  targets.clear();owners.clear();unavailable.clear();sampling.clear();sampled.clear();attempted.clear();passed.clear();conflicts.clear();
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
  String best=null;long oldest=Long.MAX_VALUE;int rank=Integer.MAX_VALUE;
  for(boolean backup:new boolean[]{false,true})for(Map<String,String> row:rows){
   if(visible(row).isEmpty()==backup)continue;
   boolean defer=waitingHigher(row,heights);
   for(Map.Entry<String,String> entry:row.entrySet()){
    String url=entry.getValue();
    if(conflicts.contains(url)||attempted.contains(url)||unavailable.contains(url)||sampling.contains(url))continue;
    int hint=Math.max(targets.getOrDefault(url,0),Scout.hint(entry.getKey()));
    int r=Scout.scanRank(Math.max(heights.getOrDefault(url,0),hint));
    if(r>0&&defer)continue;
    long age=lastAttempt.getOrDefault(url,0L);
    if(r<rank||r==rank&&age<oldest){oldest=age;best=url;rank=r;}
   }
  }
  if(best!=null){attempted.add(best);lastAttempt.put(best,++turn);}
  return best;
 }
}
