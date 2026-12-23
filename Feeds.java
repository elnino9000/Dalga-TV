package app.dalgatv.izle;
import java.util.*;
import java.net.*;
import java.io.*;
import java.text.*;
import org.jsoup.*;
import org.jsoup.nodes.*;
import org.json.*;

class Feeds {
 // Only scanner executors use this scope. Playback and Cast have independent connections.
 static final class ScanScope implements java.util.concurrent.ThreadFactory {
  private static final ThreadLocal<ScanScope> owner=new ThreadLocal<>();
  private final Set<HttpURLConnection> active=new HashSet<>();
  private boolean cancelled;
  public Thread newThread(Runnable worker){
   return new Thread(()->{
    owner.set(this);
    try{worker.run();}finally{owner.remove();}
   },"Lydia-scan");
  }
  <T> T call(java.util.concurrent.Callable<T> work)throws Exception{
   ScanScope parent=owner.get();
   owner.set(this);
   try{return work.call();}
   finally{if(parent==null)owner.remove();else owner.set(parent);}
  }
  static HttpURLConnection open(URL url)throws IOException{
   ScanScope scope=owner.get();
   if(scope==null)return (HttpURLConnection)url.openConnection();
   synchronized(scope){
    if(scope.cancelled||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    HttpURLConnection connection=(HttpURLConnection)url.openConnection();
    scope.active.add(connection);
    return connection;
   }
  }
  static void release(HttpURLConnection connection){
   ScanScope scope=owner.get();
   if(scope!=null)synchronized(scope){scope.active.remove(connection);}
   connection.disconnect();
  }
  synchronized void cancel(){
   cancelled=true;
   if(active.isEmpty())return;
   List<HttpURLConnection> closing=new ArrayList<>(active);
   active.clear();
   // Disconnect can block on a network read. Keep that work off the UI thread.
   new Thread(()->{
    for(HttpURLConnection c:closing)try{c.disconnect();}catch(RuntimeException ignored){}
   },"Lydia-close").start();
  }
 }
 static final String TV="https://www.livesoccertv.com", IL="https://sport1.maariv.co.il/broadcast-schedule/";
 // Transitions are accepted only within a live feed or an active fixture.
 static String phase(String value){
  String s=norm(value==null?"":value).replaceFirst("^status","");
  switch(s){
   case "ht":case "halftime":case "iy":case "devrearasi":case "перерыв":return "HT";
   case "etb":case "aetbreak":case "etbreak":case "breakbeforeextratime":case "beforeextratime":
   case "extratimebreak":case "awaitingextratime":case "extratimeinterval":case "uzatmaoncesi":
   case "uzatmalaroncesi":case "uzatmaoncesiara":case "uzatmalaroncesiara":return "Uzatma öncesi";
   case "eth":case "etht":case "extratimehalftime":case "uzatmadevrearasi":return "Uzatma arası";
   case "penalties":case "penaltyshootout":case "pen":case "pens":case "penaltilar":return "Penaltılar";
   case "beforepenalties":case "awaitingpenalties":case "penaltybreak":case "breakbeforepenalties":
   case "penaltilaroncesi":return "Penaltılar öncesi";
   case "int":case "interrupted":case "interruption":case "paused":case "break":case "interval":
   case "temporarysuspension":case "temporarilysuspended":case "temporarilystopped":
   case "shortbreak":case "macdurdu":case "geciciolarakdurduruldu":case "oyundurdu":
   case "перерван":case "прерван":return "Oyun durdu";
   default:return "";
  }
 }
 static boolean inactive(String value){
  return value!=null&&value.trim().matches("(?iu)FT|NS|AET|AP|Finished|Ended|Final|Full[ _-]?Time|After Extra Time|After Penalties|Not Started|Postp.*|Canc.*|Aban.*|Susp.*|Delay.*|Ertelendi|İptal|Maç Bitti");
 }
 static class Match {
  String home,away,league,time,score="",path="",country="",url="";
  Map<String,String> stations=new LinkedHashMap<>(),checked=new LinkedHashMap<>();
  final Set<String> evidence=new LinkedHashSet<>();
  String report(){return evidence.isEmpty()?"Canlı etkinlik":String.join(" · ",evidence);}
  boolean live(long now){
   if(scheduled||evidence.isEmpty()||evidence.contains("Son kontrol"))return false;
   if(start>0&&(start>now+300000L||now-start>14400000L))return false;
   return !inactive(time);
  }
  boolean scheduled,guideReversed;
  long start;
  String eventId="",competition="",sport="Futbol";
  boolean multi;
  Set<String> left=new LinkedHashSet<>(),right=new LinkedHashSet<>();
  String homeCode="",awayCode="";
  private MatchNames profile;
  MatchNames names(){
   MatchNames p=profile;
   if(p==null||!p.home.original.equals(home)||!p.away.original.equals(away)||p.leftCount!=left.size()||p.rightCount!=right.size()){
    profile=p=new MatchNames(home==null?"":home,away==null?"":away,left,right);
   }
   return p;
  }
  void alias(String a,String b){
   left.add(norm(a));right.add(norm(b));
   String x=TeamNames.key(a),y=TeamNames.key(b);
   if(x.length()>=5)left.add(x);
   if(y.length()>=5)right.add(y);
  }
  boolean pair(String a,String b){return (same(home,a)||left.contains(norm(a)))&&(same(away,b)||right.contains(norm(b)));}
  String search(){
   alias(home,away);
   return keys(left,home)+" "+keys(right,away);
  }
  boolean inTitle(String title){
   alias(home,away);
   return mentions(left,home,title)&&mentions(right,away,title);
  }
  Match copy(){
   Match m=new Match();m.multi=multi;m.sport=sport;m.home=home;m.away=away;m.league=league;m.time=time;m.score=score;m.path=path;m.country=country;m.url=url;m.event=event;m.eventId=eventId;m.competition=competition;m.scheduled=scheduled;m.guideReversed=guideReversed;m.start=start;
   m.homeCode=homeCode;m.awayCode=awayCode;
   m.stationOnly.addAll(stationOnly);m.airIds.putAll(airIds);m.evidence.addAll(evidence);m.routes.putAll(routes);m.videoHeights.putAll(videoHeights);m.checkedSizes.putAll(checkedSizes);m.checkedFps.putAll(checkedFps);m.alternatePages.putAll(alternatePages);m.checked.putAll(checked);m.left.addAll(left);m.right.addAll(right);m.stations.putAll(stations);m.web.putAll(web);return m;
  }
  final Set<String> stationOnly=new HashSet<>();
  final Map<String,Long> airIds=new LinkedHashMap<>();
  Map<String,String> alternatePages=new HashMap<>();
  final Map<String,Integer> checkedSizes=new HashMap<>(),checkedFps=new HashMap<>();
  Map<String,Integer> videoHeights=new HashMap<>();
  Map<String,String> routes=new LinkedHashMap<>();
  String event=""; Map<String,String> web=new LinkedHashMap<>();
  boolean turkish(){
   if("turkey".equals(country)||"turkiye".equals(country)||norm(competition+" "+league).matches("^(turkey|turkiye|турция|superlig|tff).*"))return true;
   return false;
  }
  Map<String,String> ranked(){
   List<String> labels=new ArrayList<>(web.keySet());
   labels.sort(Comparator.comparingInt(k->web.get(k).startsWith("acestream:")?3:
    norm(k).matches(".*(turkish|turkce|турецкий).*")?0:web.get(k).startsWith(LIVE+"/webplayer")?1:2));
   Map<String,String> ordered=new LinkedHashMap<>();
   for(String k:labels)ordered.put(k,web.get(k));
   return ordered;
  }
  String name(){return away.isEmpty()?home:home+" - "+away;}
 }
 static final String WORLD="https://raw.githubusercontent.com/elnino9000/Dalga-TV/main/live.json";
 static int attach(List<Match> games,String raw,long now)throws Exception{
  return world(new ArrayList<>(games),raw,now,true);
 }
 static int world(List<Match> games,String raw,long now)throws Exception{
  return world(games,raw,now,false);
 }
 private static int world(List<Match> games,String raw,long now,boolean linksOnly)throws Exception{
  JSONObject root=new JSONObject(raw);
  long age=now-root.getLong("updated");
  if(age< -120000||age>10800000)return 0;
  boolean stale=age>1500000;
  JSONArray rows=root.getJSONArray("matches");
  int accepted=0;
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.getJSONObject(i);
   String home=row.getString("home"),away=row.getString("away"),id=row.optString("id");
   long start=row.optLong("start");
   if(start>0&&(now-start>14400000||start-now>300000))continue;
   Match m=null;
   for(Match old:games)if(!id.isEmpty()&&id.equals(old.eventId)){m=old;break;}
   Match incoming=new Match();incoming.home=home;incoming.away=away;incoming.start=start;
   incoming.country=row.optString("country");incoming.league=row.optString("league");
   incoming.competition=row.optString("competition");incoming.eventId=id;
   TeamIndex.include(row.optJSONArray("homeNames"),incoming.left);
   TeamIndex.include(row.optJSONArray("awayNames"),incoming.right);
   if(m==null&&row.optString("sport","Futbol").equals("Futbol"))
    m=stale?lookup(games,home,away,"",start):catalogMatch(games,incoming);
   if(linksOnly&&m==null)continue;
   boolean sameLiveId=m!=null&&!id.isEmpty()&&id.equals(m.eventId)&&m.evidence.contains("LiveTV");
   if(stale&&!sameLiveId&&(m==null||m.scheduled||m.start==0||start==0||Math.abs(m.start-start)>300000||!m.pair(home,away)))continue;
   if(m==null){
    m=new Match();m.home=home;m.away=away;m.league=row.optString("league");m.country=row.optString("country");
    m.sport=row.optString("sport","Futbol");m.time="CANLI";m.start=start;games.add(m);
   }
   if(!m.eventId.isEmpty()&&!id.isEmpty()&&!m.eventId.equals(id))continue;
   if(m.start==0)m.start=start;
   if(m.country.isEmpty())m.country=row.optString("country");
   if(!stale&&!linksOnly){
    JSONArray evidence=row.optJSONArray("evidence");
    if(evidence!=null)for(int e=0;e<evidence.length();e++)m.evidence.add(evidence.getString(e));
   }
   if(m.competition.isEmpty())m.competition=row.optString("competition");
   if(m.eventId.isEmpty())m.eventId=id;
   boolean flipped=m.pair(away,home)||m.names().direction(incoming.names(),true)<0;
   m.alias(flipped?away:home,flipped?home:away);
   (flipped?m.right:m.left).addAll(incoming.left);
   (flipped?m.left:m.right).addAll(incoming.right);
   JSONArray stations=stale&&sameLiveId?new JSONArray():row.getJSONArray("stations");
   for(int j=0;j<stations.length();j++)m.stations.putIfAbsent(stations.getString(j),"");
   JSONObject onAir=stale?null:row.optJSONObject("airIds");
   if(onAir!=null)for(Iterator<String> iter=onAir.keys();iter.hasNext();){
    String channel=iter.next();long stop=onAir.optLong(channel);
    if(stop>now&&stop-now<=18000000&&channel.matches("[a-z0-9._@+-]{3,120}"))m.airIds.put(channel,stop);
   }
   JSONArray verified=stale&&sameLiveId?null:row.optJSONArray("checked");
   if(verified!=null)for(int j=0;j<verified.length();j++){
    JSONObject entry=verified.getJSONObject(j);
    String u=entry.optString("url"),label=entry.optString("name");
    if("station".equals(entry.optString("association",stations.length()>0?"station":"fixture")))m.stationOnly.add(u);
    else m.stationOnly.remove(u);
    int fps=(int)Math.round(entry.optDouble("fps",0));
    if(fps>=10&&fps<=120)m.checkedFps.put(u,fps);
    int size=entry.optInt("height");
    if(size>=120&&size<=4320)m.checkedSizes.merge(u,size,Math::max);
    if(!label.isEmpty()&&u.matches("https?://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}(:[0-9]{1,5})?/[^?# ]+[.]m3u8")&&!m.checked.containsValue(u))
     m.checked.put("▶ "+(entry.optInt("height")>0?entry.optInt("height")+"p · ":"")+label+" · "+(m.checked.size()+1),u);
   }
   JSONObject hints=stale?null:row.optJSONObject("videoHeights");
   JSONObject links=row.getJSONObject("players");
   for(Iterator<String> it=links.keys();it.hasNext();){
    String name=it.next(),link=links.getString(name);
    if(name.startsWith("▶"))continue;
    if(hints!=null&&supported(link)&&id.matches("[0-9]+")&&link.matches(".*[?&]eid="+id+"(&.*)?")){
     int measured=hints.optInt(link);
     if(measured>=120&&measured<=4320){
      m.videoHeights.merge(link,measured,Math::max);
     }
     JSONObject originals=row.optJSONObject("routes"),alternates=row.optJSONObject("alternatePages");
     if(measured>=1080&&originals!=null&&alternates!=null&&playerRedirect(originals.optString(link),alternates.optString(link)))
      m.alternatePages.put(link,alternates.optString(link));
    }
    if(m.web.containsValue(link)){
     JSONObject routes=row.optJSONObject("routes");
     if(routes!=null&&playerPage(routes.optString(link)))m.routes.put(link,routes.optString(link));
     continue;
    }
    if(!link.matches("acestream://[a-fA-F0-9]{40}")&&
      !(link.startsWith(LIVE+"/webplayer")&&id.matches("[0-9]+")&&link.matches(".*[?&]eid="+id+"(&.*)?")))continue;
    if(m.web.containsKey(name))name+=" · "+(m.web.size()+1);
    JSONObject pages=row.optJSONObject("routes");
    if(pages!=null&&playerPage(pages.optString(link)))m.routes.put(link,pages.optString(link));
    m.web.put(name,link);
   }
   accepted++;
  }
  return accepted;
 }
 static String get(String url)throws Exception{return withMirror(url,6500,9000);}
 static String quick(String url)throws Exception{return withMirror(url,4000,5500);}
 static String withMirror(String url,int connect,int read)throws Exception{
  try{return readPage(url,connect,read);}
  catch(IOException failed){
   String backup=NetworkPolicy.mirror(url);
   if(backup.isEmpty()||url.equals(WORLD))throw failed;
   return readPage(backup,connect,read);
  }
 }
 static String readPage(String url,int connect,int read)throws Exception{
  HttpURLConnection c=ScanScope.open(new URL(url));
  try{
  boolean list=url.endsWith(".m3u")||url.endsWith("/playlist.m3u8");
  c.setUseCaches(list);c.setRequestProperty("Cache-Control",list?"max-age=0":"no-cache");
  c.setConnectTimeout(connect);c.setReadTimeout(read);c.setRequestProperty("User-Agent",NetworkPolicy.AGENT);
  if(url.equals(Scout.SCORES))c.setRequestProperty("Accept","application/json");
  try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
   StringBuilder b=new StringBuilder();char[] v=new char[8192];int n;
   while((n=r.read(v))!=-1&&b.length()<5000000){
    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    b.append(v,0,n);
   }
   return b.toString();
  }
  }finally{ScanScope.release(c);}
 }
 static String norm(String s){return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD).replaceAll("[^\\p{L}0-9]","");}
 static String keys(Set<String> set,String name){
  return String.join(" ",set);
 }
 static boolean mentions(Set<String> set,String name,String text){
  for(String k:set)if((k.length()>=4||k.equals(norm(name)))&&text.contains(k))return true;
  return false;
 }
 static String slug(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-");}
 static List<Match> live(String raw,List<String> leagues)throws Exception{
  List<Match> out=new ArrayList<>();JSONObject root=new JSONObject(raw.trim().replaceFirst("^\uFEFF",""));
  long ts=root.optLong("Ts",0);
  if(ts>1000000000000L)ts/=1000;
  if(ts>0&&Math.abs(System.currentTimeMillis()/1000-ts)>600)throw new IOException("stale");
  JSONArray l=root.getJSONArray("Stages");
  boolean structure=l.length()==0;
  int expected=0;
  for(int i=0;i<l.length();i++){
   JSONObject stage=l.optJSONObject(i);if(stage==null)continue;
   JSONArray es=stage.optJSONArray("Events");if(es==null)continue;
   structure=true;
   String country=stage.optString("Ccd"),path="/competitions/"+slug(country)+"/"+slug(stage.optString("Scd"))+"/";
   if(country.equals("saudi-arabia")&&stage.optString("Scd").matches("saudi-professional-league|saudi-pro-league|pro-league"))path=SAUDI;
   if(country.equals("africa")&&stage.optString("Scd").startsWith("champions-league"))path="/competitions/international/caf-champions-league/";
   if(path.equals("/competitions/croatia/1st-league/"))path="/competitions/croatia/1-hnl/";
   if(path.equals("/competitions/turkey/1st-lig/"))path="/competitions/turkey/1-lig/";
   path=path.replaceFirst("-[0-9]{4}/$","/");
   if(path.equals("/competitions/iran/persian-gulf-pro-league/"))path="/competitions/iran/pro-league/";
   if(path.equals("/competitions/indonesia/super-league/"))path="/competitions/indonesia/liga-super-indonesia/";
   for(int j=0;j<es.length();j++){
    JSONObject e=es.optJSONObject(j);if(e==null)continue;
    if(inactive(e.optString("Eps")))continue;
    expected++;
    if(e.optString("Eps").trim().isEmpty())continue;
    try{
     Match m=new Match();m.home=e.getJSONArray("T1").getJSONObject(0).getString("Nm");m.away=e.getJSONArray("T2").getJSONObject(0).getString("Nm");
     m.country=country;m.league=stage.optString("Cnm")+" · "+stage.optString("Snm");m.path=NetworkPolicy.validPath(path)?path:"";
     long[] times=Kickoff.parse(e.optString("Esd"),"","UTC");
     if(times.length==1)m.start=times[0];
     if(ts<=0&&m.start==0)continue;
     m.homeCode=TeamIndex.code(e.getJSONArray("T1").getJSONObject(0));
     m.awayCode=TeamIndex.code(e.getJSONArray("T2").getJSONObject(0));
     TeamIndex.alternates(e.getJSONArray("T1").getJSONObject(0),m.left);
     TeamIndex.alternates(e.getJSONArray("T2").getJSONObject(0),m.right);
     m.time=e.optString("Eps");m.score=e.optString("Tr1")+" : "+e.optString("Tr2");
     JSONObject media=e.optJSONObject("Media");
     if(media!=null)for(Iterator<String> it=media.keys();it.hasNext();){
      JSONArray a=media.optJSONArray(it.next());if(a==null)continue;
      for(int t=0;t<a.length();t++){JSONObject item=a.getJSONObject(t);if("TV_CHANNEL".equals(item.optString("type")))m.stations.put(item.optString("eventId"),"");}
     }
     m.evidence.add("LiveScore");out.add(m);
    }catch(JSONException ignored){}
   }
  }
  if(!structure||expected>0&&out.isEmpty())throw new IOException("schema");
  return out;
 }
 static final String ISRAEL="/competitions/israel/premier-league/";
 // A catalog may have translations unavailable to the local score provider.
 // Resolve both sides before dropping a row. Never guess between equal candidates.
 static Match catalogMatch(List<Match> games,Match query){
  Match result=null;int best=0;
  String country=Competitions.region(query);
  for(Match game:games){
   if(!"Futbol".equals(game.sport))continue;
   if(!query.eventId.isEmpty()&&!game.eventId.isEmpty()&&!query.eventId.equals(game.eventId))continue;
   boolean timed=query.start>0&&game.start>0;
   if(timed&&Math.abs(query.start-game.start)>600000)continue;
   int rank=game.names().direction(query.names(),true);
   if(rank==0)continue;
   String region=Competitions.region(game);
   boolean local=!country.isEmpty()&&country.equals(region);
   if(!timed&&!local&&rank!=200)continue;
   if(rank==0||rank<0&&!timed&&!local)continue;
   rank=Math.abs(rank);
   if(rank<200){
    if(!country.isEmpty()&&!region.isEmpty()&&!local)continue;
    if(!timed&&(!local||rank<168))continue;
   }
   if(rank>best){best=rank;result=game;}
   else if(rank==best)result=null;
  }
  return result;
 }
 static Match lookup(List<Match> games,String home,String away,String path,long start){
  Match candidate=null;int best=0;
  MatchNames query=new MatchNames(home,away);
  for(Match m:games){
   if(!m.sport.equals("Futbol")&&path!=null)continue;
   boolean timed=start>0&&m.start>0;
   if(timed&&Math.abs(m.start-start)>600000)continue;
   if(path!=null&&path.startsWith("/competitions/")&&!path.startsWith("/competitions/international/")&&!m.country.isEmpty()
     &&!Scout.countryKey(path.split("/")[2]).equals(Scout.countryKey(m.country)))continue;
   int score=m.names().score(query,false,timed);
   if(timed)score=Math.max(score,m.names().score(query,true,true));
   if(!timed&&score<200)continue;
   if(score>best){candidate=m;best=score;}
   else if(score==best)candidate=null;
  }
  return candidate;
 }
 static void arabic(List<Match> games,String html){
  for(Element a:Jsoup.parse(html).select("a[href^=/ksa-league/] .allData")){
   if(!a.select(".matchStatus span").text().matches("الشوط الأول|الشوط الثاني|استراحة|بين الشوطين"))continue;
   String h=a.select(".teamA p").text(),b=a.select(".teamB p").text();
   if(h.isEmpty()||b.isEmpty())continue;
   long kickoff;
   try{
    java.time.ZoneId z=java.time.ZoneId.of("Africa/Cairo");
    java.time.ZonedDateTime local=java.time.ZonedDateTime.now(z);
    java.time.ZonedDateTime date=local.toLocalDate().atTime(java.time.LocalTime.parse(a.select(".time").text())).atZone(z);
    if(date.isAfter(local.plusHours(12)))date=date.minusDays(1);
    kickoff=date.toInstant().toEpochMilli();
   }catch(Exception bad){continue;}
   long age=System.currentTimeMillis()-kickoff;if(age< -300000||age>10800000)continue;
   Match m=lookup(games,h,b,SAUDI,kickoff);
   if(m==null){
    m=new Match();m.home=h;m.away=b;m.start=kickoff;m.path=SAUDI;m.country="saudi-arabia";m.league="Suudi Arabistan · Pro Lig";m.time="CANLI";
    if(a.select(".score").size()==2)m.score=a.select(".score").first().text()+" : "+a.select(".score").last().text();games.add(m);
   }
   m.evidence.add("Yallakora");if(!m.pair(b,h))m.alias(h,b);String ch=a.select(".channel").text();
   if(!ch.isEmpty()){m.stations.put(ch,"");if(ch.startsWith("ثمانية"))m.stations.put(ch.replace("ثمانية","Thmanyah"),"");}
  }
 }
 static final String SAUDI="/competitions/saudi-arabia/pro-league/";
 // Localized pages share the canonical match path, numeric event ID and UTC time.
 // Only enrich existing fixtures. A translation never establishes live status.
 static int translations(List<Match> games,String html){
  Map<String,Match> ids=new HashMap<>();
  for(Match m:games)if(m.start>0&&m.url.startsWith(TV+"/match/")&&m.url.matches(".*#[0-9]+")){
   if(ids.containsKey(m.url))ids.put(m.url,null);else ids.put(m.url,m);
  }
  if(ids.isEmpty()||html.isEmpty())return 0;
  int added=0;
  for(Element a:Jsoup.parse(html).select("tr.matchrow .match-name-col a[title][href]")){
   String url=TV+a.attr("href").replaceFirst("^/[a-z]{2}/match/","/match/");
   Match m=ids.get(url);
   if(m==null)continue;
   Element row=a.closest("tr");
   if(!url.endsWith("#"+row.id())||!Long.toString(m.start).equals(row.select(".ts[dv]").attr("dv")))continue;
   String[] names=a.attr("title").split(" +(?:vs[.]?|x|[-–—]) +");
   if(names.length!=2||names[0].length()>100||names[1].length()>100)continue;
   int before=m.left.size()+m.right.size();
   if(m.guideReversed)m.alias(names[1],names[0]);else m.alias(names[0],names[1]);
   if(m.left.size()+m.right.size()>before)added++;
  }
  return added;
 }
 static void detect(List<Match> games,String html,String path){
  detect(games,html,path,System.currentTimeMillis());
 }
 static void detect(List<Match> games,String html,String path,long now){
  for(Element a:Jsoup.parse(html).select("tr[data-ko] .match-name-col a[title],tr.matchrow .match-name-col a[title]")){
   String[] sides=MatchNames.split(a.attr("title"));
   if(sides==null||!a.attr("href").startsWith("/match/"))continue;
   Element row=a.closest("tr");
   if(row.attr("data-timer").matches("(?i)FT|AET|AP|postp.*|cancel.*|abandon.*"))continue;
   String raw=row.select(".ts[dv]").attr("dv");
   if(raw.matches("[0-9]{10}"))raw+="000";
   if(raw.matches("[0-9]{13}")){
    long age=now-Long.parseLong(raw);
    if(age>14400000||age< -600000)continue;
   }
   long start=raw.matches("[0-9]{13}")?Long.parseLong(raw):0;
   Match m=lookup(games,sides[0],sides[1],path,start);
   boolean scoped=path.startsWith("/competitions/")&&path.split("/").length==4;
   if(scoped&&m==null&&start>0){
    String region=Scout.countryKey(path.split("/")[2]);
    List<Match> reversed=new ArrayList<>();
    for(Match game:games)if(region.equals(Scout.countryKey(game.country))&&
      (game.start==0||Math.abs(game.start-start)<=600000)&&
      game.pair(sides[1],sides[0]))reversed.add(game);
    if(reversed.size()==1)m=reversed.get(0);
   }
   if(!row.hasClass("livematch")&&(m==null||start==0||m.start==0&&(!scoped||m.evidence.isEmpty())))continue;
   if(!row.hasClass("livematch")&&m.evidence.contains("Live Soccer TV")&&!m.url.isEmpty())continue;
   if(m!=null&&scoped&&!m.country.isEmpty()&&!path.startsWith("/competitions/international/")&&
      !Scout.countryKey(m.country).equals(Scout.countryKey(path.split("/")[2])))continue;
   if(m==null){
    m=new Match();m.home=sides[0];m.away=sides[1];m.league="Uluslararası futbol";games.add(m);
   }
   if(row.hasClass("livematch"))m.evidence.add("Live Soccer TV");
   if(m.start==0)m.start=start;
   if(scoped&&m.country.isEmpty())m.country=path.split("/")[2];
   m.guideReversed=m.names().direction(new MatchNames(sides[0],sides[1]),true)<0;
   if(m.guideReversed)m.alias(sides[1],sides[0]);
   else m.alias(sides[0],sides[1]);
   if(path.equals(ISRAEL)){m.path=path;m.country="israel";m.league="İsrail · Premier Lig";}
   if(path.equals(SAUDI)){
    m.path=path;m.country="saudi-arabia";m.league="Suudi Arabistan · Pro Lig";
   }
   m.url=TV+a.attr("href");
   if(m.time==null||m.scheduled){m.time=row.select(".inprogress").text();if(m.time.isEmpty())m.time="CANLI";}
   if(m.score.isEmpty())m.score=a.select("score").text();
   m.scheduled=false;
   for(Element ch:row.select(".channels-col a[href^=/channels/]")){
    String station=ch.text();
    if(station.equalsIgnoreCase("NOW")&&!ch.attr("href").contains("turkey"))continue;
    m.stations.put(station,TV+ch.attr("href"));
   }
  }
 }
 static String team(String s){
  String n=norm(s);
  // Strip standalone suffixes before collapsing spaces (Sevilla FC vs AFC).
  String base=norm(s.trim().replaceFirst("(?iu) +(?:afc|fc|fk|cf)$",""));
  if(base.length()>=5)n=base;
  return n;
 }
 static boolean same(String a,String b){
  String x=team(a),y=team(b);
  if(x.isEmpty()||y.isEmpty())return false;
  if(x.equals(y))return true;
  x=x.replaceFirst("^(fc|afc|fk|cf)(?=.{5})","").replaceFirst("(?<=.{5})(fc|afc|fk|cf)$","");
  y=y.replaceFirst("^(fc|afc|fk|cf)(?=.{5})","").replaceFirst("(?<=.{5})(fc|afc|fk|cf)$","");
  return x.equals(y)||TeamNames.equivalent(a,b);
 }
 static void tr(List<Match> games,String html)throws Exception{
  SimpleDateFormat fmt=new SimpleDateFormat("yyyy/MM/dd HH:mm",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("Europe/Istanbul"));
  for(Element a:Jsoup.parse(html).select("a.event-list__row")){
   if(a.select("img[alt=Futbol]").isEmpty())continue;
   String[] p=a.attr("href").split("/"),names=a.select(".event-list__name").text().split(" - ");
   if(p.length<8||names.length!=2)continue;
   String hour=a.select(".event-list__time").text();
   long kickoff;
   try{kickoff=fmt.parse(p[4]+"/"+p[5]+"/"+p[6]+" "+hour).getTime();long age=System.currentTimeMillis()-kickoff;if(age<0||age>10800000)continue;}catch(Exception bad){continue;}
   Match m=lookup(games,names[0],names[1],"",kickoff);
   if(m==null)continue;
   for(Element img:a.select("img[alt]")){String channel=img.attr("alt");if(!channel.matches("(?i)Futbol|Yayın Yok|.*youtube.*|.*espn.*"))m.stations.put(channel,"");}
   // A schedule alone does not establish live status.
  }
 }
 static void guide(Match m,String raw){
  for(Element a:Jsoup.parse(raw).select("tr[data-ko] .match-name-col a[title],tr.matchrow .match-name-col a[title]")){
   String[] names=MatchNames.split(a.attr("title"));
   if(names==null)continue;
   Element row=a.closest("tr");if(!row.hasClass("livematch")&&row.select(".inprogress").text().isEmpty())continue;
   String ko=row.select(".ts[dv]").attr("dv");
   if(ko.matches("[0-9]{10}"))ko+="000";
   if(m.start>0&&ko.matches("[0-9]{13}")&&Math.abs(m.start-Long.parseLong(ko))>600000)continue;
   int orientation=m.names().direction(new MatchNames(names[0],names[1]),m.start>0&&ko.matches("[0-9]{13}"));
   if(orientation==0)continue;
   m.guideReversed=orientation<0;
   if(m.guideReversed)m.alias(names[1],names[0]);else m.alias(names[0],names[1]);
   if(a.attr("href").startsWith("/match/"))m.url=TV+a.attr("href");
   for(Element ch:row.select(".channels-col a[href^=/channels/]")){
    String station=ch.text();
    if(station.equalsIgnoreCase("NOW")&&!ch.attr("href").contains("turkey"))continue;
    m.stations.put(station,TV+ch.attr("href"));
   }
   return;
  }
 }
 static void eventMedia(Match m,String raw,String base){
  if(base.isEmpty())return;
  for(Element source:Jsoup.parse(raw,base).select("video[src],video source[src],a[itemprop=contentUrl][href],meta[itemprop=contentUrl][content]")){
   String url=source.absUrl(source.hasAttr("src")?"src":source.hasAttr("href")?"href":"content");
   if(!url.matches("https?://[A-Za-z0-9.-]+[.][A-Za-z]{2,}(:[0-9]{1,5})?/[^?# ]+[.](m3u8|mpd)")||m.checked.containsValue(url))continue;
   m.checked.put("▶ Maç yayını · "+(m.checked.size()+1),url);
  }
 }
 static void extra(Match m,String raw){
  eventMedia(m,raw,m.url);
  for(Element a:Jsoup.parse(raw).select("table.ichannels a[href^=/channels/]"))m.stations.put(a.text()+" · "+a.closest("tr").select(".flag").text(),TV+a.attr("href"));
 }
 static boolean localStation(String station){
  String[] parts=station.split(" · ",2);
  if(parts.length==1)return !norm(station).equals("now");
  return Scout.countryKey(parts[1]).equals("turkey");
 }
 static class Level {
  String url;
  int w,h;
  long rate;
  Level(String u,int width,int height,long b){url=u;w=width;h=height;rate=b;}
  String title(){return h<=0?"Otomatik":w+"×"+h+" · "+tier(w,h);}
 }
 static String tier(int w,int h){
  return w>=3840&&h>=2160?"UHD":w>=2560&&h>=1440?"QHD":w>=1920&&h>=1080?"Full HD":w>=1280&&h>=720?"HD":"SD";
 }
 static List<Level> variants(String base,String manifest)throws Exception{
  return variants(base,manifest,false);
 }
 private static List<Level> variants(String base,String manifest,boolean sampleOnly)throws Exception{
  List<Level> out=new ArrayList<>();
  if(sampleOnly)manifest=manifest.replaceFirst("^\uFEFF","").trim();
  if(!manifest.startsWith("#EXTM3U")||(!sampleOnly&&manifest.contains("TYPE=AUDIO"))||manifest.contains("#EXT-X-DEFINE"))return out;
  String[] lines=manifest.split("\\r?\\n");
  for(int i=0;i+1<lines.length;i++){
   String meta=lines[i].trim();
   if(!meta.startsWith("#EXT-X-STREAM-INF:"))continue;
   java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:,|:)\\s*BANDWIDTH=(\\d+)").matcher(meta);
   java.util.regex.Matcher r=java.util.regex.Pattern.compile("RESOLUTION=(\\d+)[xX](\\d+)").matcher(meta);
   int j=i+1;
   while(j<lines.length&&(lines[j].trim().isEmpty()||lines[j].trim().startsWith("#")&&!lines[j].trim().startsWith("#EXT")))j++;
   if(j>=lines.length)break;
   String path=lines[j].trim();
   boolean size=r.find(),band=m.find();
   if((!band&&(!sampleOnly||!size))||path.startsWith("#")||path.isEmpty())continue;
   try{
    String u=new URL(new URL(base),path).toString();
    if(u.startsWith("https://")||u.startsWith("http://"))out.add(new Level(u,size?Integer.parseInt(r.group(1)):0,size?Integer.parseInt(r.group(2)):0,band?Long.parseLong(m.group(1)):0));
   }catch(NumberFormatException|MalformedURLException invalid){/* Skip only this variant. */}
  }
  out.sort((a,b)->a.h!=b.h?Integer.compare(b.h,a.h):Long.compare(b.rate,a.rate));
  return out;
 }
 static List<Level> levels(String url)throws Exception{
  URLConnection c=new URL(url).openConnection();c.setConnectTimeout(4500);c.setReadTimeout(5500);
  try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
   StringBuilder b=new StringBuilder();String line;
   while((line=r.readLine())!=null&&b.length()<150000){
    if(line.startsWith("#EXTINF:"))break;
    b.append(line).append('\n');
   }
   return variants(c.getURL().toString(),b.toString());
  }
 }
 static String highest(String url,String manifest)throws Exception{
  List<Level> levels=variants(url,manifest);
  return levels.isEmpty()?url:levels.get(0).url;
 }
 static final String RULES=WORLD.replace("live.json","events.json");
 static void correct(Match m,JSONObject rules){
  JSONObject event=rules.optJSONObject(m.eventId);
  if(event==null)return;
  for(String link:new ArrayList<>(m.web.values())){
   if(!supported(link))continue;
   String lid=link.replaceFirst("^.*[?&]lid=","").split("&")[0];
   String rule=event.optString(lid);
   if(rule.equals("exclude"))m.web.values().remove(link);
   else if(playerPage(rule))m.routes.put(link,rule);
  }
 }
 // Remote discovery accepts direct public HLS paths only.
 static boolean validSport(String u){
  return (u.startsWith("http://")&&!u.startsWith("http://edge01.cdn.omxx.net.")&&
    u.matches("http://[a-zA-Z0-9.-]+[.][a-zA-Z0-9]{1,63}(:[0-9]{1,5})?/[a-zA-Z0-9_./-]+[.]m3u8"))||
   u.matches("https://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}/[a-zA-Z0-9_./:-]+[.]m3u8");
 }
 static Map<String,String> sportOptions(Match game,JSONObject rules){
  Map<String,String> result=new LinkedHashMap<>();
  JSONArray sources=rules.optJSONArray("sports");
  if(sources==null)return result;
  for(int i=0;i<sources.length();i++){
   JSONObject row=sources.optJSONObject(i);
   if(row==null)continue;
   String url=row.optString("url"),name=row.optString("name");
   if(!validSport(url)||name.isEmpty()||result.containsValue(url))continue;
   boolean matches=!game.eventId.isEmpty()&&game.eventId.equals(row.optString("event"));
   String region=row.optString("region","tr");
   for(String station:game.stations.keySet()){
    String[] parts=station.split(" · ",2);
    StationId id=StationId.parse(station);
    if(id!=null&&!id.region.isEmpty()){
     if(!region.equals(id.region))continue;
    }else if(parts.length>1){
     if(!region.equals(Directory.countries.get(norm(parts[1]))))continue;
    }else if(!region.equals("tr")||(!game.turkish()&&!norm(parts[0]).endsWith("turkey")))continue;
    if(Directory.key(parts[0]).equals(Directory.key(name)))matches=true;
   }
   int h=row.optInt("height");
   if(matches&&h>0&&h<=4320){
    String title="▶ "+h+"p · "+region.toUpperCase(Locale.ROOT)+" · "+name+" · "+(url.startsWith("http:")?"HTTP":"HTTPS");
    String label=title;
    for(int n=2;result.containsKey(label);n++)label=title+" · "+n;
    result.put(label,url);
   }
  }
  return result;
 }
 static final java.util.regex.Pattern PLAYER_LINK=java.util.regex.Pattern.compile("https://livetv[.]sx/webplayer[0-9]*[.]php[?]t=(ifr|alieztv|tvope)&[A-Za-z0-9_=&.-]+");
 static boolean supported(String link){
  return PLAYER_LINK.matcher(link).matches();
 }
 static boolean playerRedirect(String original,String redirect){
  if(!playerPage(original)||!playerPage(redirect))return false;
  if(original.startsWith("https://aliez.click/aliez-player.php?")||original.startsWith("https://emb.tvp")){
   return redirect.startsWith("https://emb.tvp")&&redirect.endsWith(original.substring(original.indexOf("?id=")));
  }
  if(!original.startsWith("https://emb.apl"))return false;
  String id=original.split("[?]id=")[1].split("&")[0];
  return redirect.equals(original.replace("://emb.","://embx"+id+"."));
 }
 static boolean playerPage(String url){
  return url.matches("https://(aliez[.]click/((tv|sx)/[a-zA-Z0-9_-]+[.]php|aliez-player[.]php[?]id=[0-9]+)|emb[.]tvp[0-9]+[.]xyz/p2p/[?]id=[0-9]+|emb(?:x[0-9]+)?[.]apl[0-9]+[.]xyz/player/live[.]php[?]id=[0-9]+(&w=[0-9]+&h=[0-9]+)?)");
 }
 static String embed(String html){
  for(Element frame:Jsoup.parse(html,LIVE).select("iframe[src]")){
   String page=frame.attr("src").replace("\n","").replace("\r","").trim();
   if(page.startsWith("//"))page="https:"+page;
   if(playerPage(page))return page;
  }
  return "";
 }
 static String media(String html){
  java.util.regex.Matcher match=java.util.regex.Pattern.compile("pl[.]init\\('((?:https:)?//[a-zA-Z0-9-]+[.]azplay[0-9]+[.]me/hls/stream[a-zA-Z0-9]+/index[.]m3u8(?:[?][^'\\s<>]*)?)'").matcher(html);
  if(!match.find())return "";
  String url=match.group(1);
  return url.startsWith("//")?"https:"+url:url;
 }
 // For plain live HLS, inspect real transport packets without allocating a decoder
 // per fixture. Unsupported formats continue through the Media3 frame probe.
 static boolean videoPackets(byte[] data,int length){
  if(length<188*3||data[0]!=0x47||data[188]!=0x47||data[376]!=0x47)return false;
  for(int offset=0;offset+188<=length;offset+=188){
   if(data[offset]!=0x47)return false;
   if((data[offset+1]&0xc0)!=0x40||(data[offset+3]&0xc0)!=0||(data[offset+3]&0x10)==0)continue;
   int p=offset+4;
   if((data[offset+3]&0x20)!=0)p+=1+(data[p]&255);
   if(p+9>offset+188||data[p]!=0||data[p+1]!=0||data[p+2]!=1||(data[p+3]&0xf0)!=0xe0)continue;
   int payload=p+9+(data[p+8]&255);
   for(int j=payload;j+4<offset+188;j++)if(data[j]==0&&data[j+1]==0&&data[j+2]==1){
    int type=data[j+3]&31;
    int hevc=(data[j+3]&126)>>1;
    if(type==1||type==5||type==7||type==9||hevc==32||hevc==33||hevc==35)return true;
   }
  }
  return false;
 }
 static final class Sample{
  final byte[] data;
  final int kbps;
  boolean fromMaster;
  int decoderTarget;
  String standalone="",deliveryHost="";
  Sample(byte[] bytes,long length,double seconds){
   data=bytes;
   double rate=seconds>0?length*0.008/seconds:0;
   kbps=rate>=100&&rate<100000?(int)Math.round(rate):0;
  }
 }
 static Sample videoSample(String media,java.util.function.ToIntFunction<byte[]> measure)throws Exception{
  if(!media.matches("https://[A-Za-z0-9-]+[.]azplay[0-9]+[.]me/hls/[^ ]+"))return null;
  return liveSample(media,measure);
 }
 // Only probe unencrypted HLS and explicitly recognized delivery networks.
 // Keep the master URL for playback, including external audio renditions.
 static boolean normalPort(URL url){
  int port=url.getPort();
  if("https".equals(url.getProtocol()))return port==-1||port==443;
  return "http".equals(url.getProtocol())&&(port==-1||port==80||port==8000||port==8001||port==8008||port==8080||port==8808||port==8888);
 }
 static boolean sameOrigin(URL root,URL child){
  return child.getUserInfo()==null&&normalPort(root)&&normalPort(child)&&
    root.getProtocol().equals(child.getProtocol())&&root.getHost().equalsIgnoreCase(child.getHost())&&
    (root.getPort()<0?root.getDefaultPort():root.getPort())==(child.getPort()<0?child.getDefaultPort():child.getPort());
 }
 // CDN handoffs observed on public playlists. Do not transfer cookies,
 // authorization headers or query parameters between hosts.
 static boolean delivery(URL root,URL child){
  if(sameOrigin(root,child))return true;
  if(!"https".equals(root.getProtocol())||!"https".equals(child.getProtocol())
      ||!normalPort(root)||!normalPort(child)||root.getUserInfo()!=null||child.getUserInfo()!=null)return false;
  String src=root.getHost().toLowerCase(Locale.ROOT),dst=child.getHost().toLowerCase(Locale.ROOT);
  // Only observed publisher pairs, never transfer to an arbitrary CDN tenant.
  if(src.equals("demiroren.daioncdn.net")||src.equals("ciner.daioncdn.net")||
     src.equals("tv8.daioncdn.net")||src.equals("dogus.daioncdn.net")){
   return dst.equals(src.replace(".daioncdn.net","-live.daioncdn.net"));
  }
  if(src.equals("trt.daioncdn.net"))return dst.endsWith(".medya.trt.com.tr");
  return src.endsWith(".il.cdn-redge.media")&&dst.endsWith(".il.cdn-redge.media");
 }
 // Only the measured origin paired with this exact catalogue entry may serve
 // a cross-origin rendition. Never apply this to redirects or segment hops.
 static boolean pairedLayer(URL root,URL child,String approved){
  if(approved==null||!root.getProtocol().equals("https")||root.getUserInfo()!=null||
     child.getUserInfo()!=null||child.getRef()!=null||!normalPort(child)||
     !approved.equals(child.getProtocol()+"://"+child.getAuthority()))return false;
  try{
   InetAddress[] addresses=InetAddress.getAllByName(child.getHost());
   for(InetAddress a:addresses){
    if(a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress()||a.isMulticastAddress())return false;
    byte[] ip=a.getAddress();
    if(ip.length==16&&(ip[0]&254)==252)return false;
    if(ip.length==4&&(ip[0]==0||(ip[0]&255)>=240||ip[0]==100&&(ip[1]&192)==64))return false;
   }
   return addresses.length>0;
  }catch(Exception invalid){return false;}
 }
 // ATV publishes a bandwidth-only master with a rotating HTTP rendition.
 // Limit the exception to this exact pair, never redirects or other feeds.
 static boolean atvMaster(URL root){
  return "https".equals(root.getProtocol())&&"raw.githubusercontent.com".equals(root.getAuthority())
    &&"/kadirsener1/livetv/refs/heads/main/vavoo/atv.m3u8".equals(root.getPath())
    &&root.getQuery()==null&&root.getRef()==null;
 }
 static boolean atvLayer(URL root,URL child){
  return atvMaster(root)&&"http".equals(child.getProtocol())&&"31.43.191.202:8008".equals(child.getAuthority())
    &&child.getPath().matches("/sunshine/[A-Za-z0-9_-]+/hls/index[.]m3u8")
    &&child.getQuery()==null&&child.getRef()==null;
 }
 static List<String> hdLayers(String base,String manifest)throws Exception{
  return hdLayers(base,manifest,null,new HashSet<>());
 }
 static List<String> hdLayers(String base,String manifest,String approved,Set<String> lowOnly)throws Exception{
  URL root=new URL(base);
  Set<String> choices=new LinkedHashSet<>();
  Set<String> unknown=new LinkedHashSet<>(),lower=new LinkedHashSet<>();
  if(root.getUserInfo()==null&&normalPort(root)){
   for(Level layer:variants(base,manifest,true)){
    URL child=new URL(layer.url);
    if(layer.h>4320||(!delivery(root,child)&&!atvLayer(root,child)&&!pairedLayer(root,child,approved))||layer.url.equals(base))continue;
    // A high bitrate is only a sampling hint. Publish the measured size.
    if(layer.h>=1080)choices.add(layer.url);
    else if(layer.h==0&&layer.rate>=256000)unknown.add(layer.url);
    else if(layer.h>0)lower.add(layer.url);
   }
  }
  choices.addAll(unknown);
  lowOnly.addAll(lower);lowOnly.removeAll(choices);
  choices.addAll(lower);
  return new ArrayList<>(choices);
 }
 // Media3 follows the original master, with its audio and CDN renditions.
 // This hint schedules decoding only. It is never proof of picture size.
 static Sample playerProbe(String manifest){
  if(!manifest.startsWith("#EXTM3U")||manifest.contains("#EXT-X-ENDLIST")||
    manifest.contains("#EXT-X-KEY")||manifest.contains("#EXT-X-SESSION-KEY"))return null;
  if(!manifest.contains("#EXT-X-STREAM-INF:")&&!manifest.contains("#EXTINF:"))return null;
  Sample sample=new Sample(new byte[0],0,0);
  // A request for a decoder check only, never a measured height.
  sample.decoderTarget=1080;
  return sample;
 }
 static int decoderTarget(String base,String manifest)throws Exception{
  int peak=0;
  for(Level layer:variants(base,manifest,true)){
   URL child=new URL(layer.url);
   if(!normalPort(child)||child.getUserInfo()!=null||layer.h>4320)continue;
   if(base.startsWith("https:")&&!"https".equals(child.getProtocol()))continue;
   peak=Math.max(peak,layer.h);
  }
  return peak;
 }
 static String bestLayer(String base,String manifest)throws Exception{
  List<String> layers=hdLayers(base,manifest);
  return layers.isEmpty()?"":layers.get(0);
 }
 static final class Denied extends IOException{}
 static Sample liveSample(String media,java.util.function.ToIntFunction<byte[]> measure)throws Exception{
  return liveSample(media,true,measure,null);
 }
 interface LayerReader{Sample read(String layer)throws Exception;}
 static Sample bestSample(List<String> layers,LayerReader read,java.util.function.ToIntFunction<byte[]> measure){
  return bestSample(layers,read,measure,Collections.emptySet());
 }
 static Sample bestSample(List<String> layers,LayerReader read,java.util.function.ToIntFunction<byte[]> measure,Set<String> lowOnly){
  Sample best=null;int height=0;
  long start=System.nanoTime();
  for(String layer:layers){
   // Never skip unknown variants. Even a mislabeled low tier is probed
   // when no Full HD sample has been confirmed.
   if(height>=1080&&lowOnly.contains(layer))continue;
   if(System.nanoTime()-start>9000000000L||Thread.currentThread().isInterrupted())break;
   try{
    Sample sample=read.read(layer);
    if(sample==null)continue;
    int h=measure.applyAsInt(sample.data);
    if(best==null||h>height){sample.fromMaster=true;best=sample;height=h;}
    if(height>=4320)break;
   }catch(InterruptedException stop){Thread.currentThread().interrupt();break;}
    catch(Exception unavailable){/* Keep any earlier successful sample. */}
  }
  return best;
 }
 static Sample liveSample(String media,boolean master,java.util.function.ToIntFunction<byte[]> measure,String approved)throws Exception{
  return liveSample(media,master,measure,approved,null);
 }
 static Sample liveSample(String media,boolean master,java.util.function.ToIntFunction<byte[]> measure,String approved,
                          java.util.function.BiConsumer<Sample,Integer> progress)throws Exception{
  URL root=new URL(media);
  if(root.getUserInfo()!=null||!normalPort(root)||
     (master&&!root.getPath().toLowerCase(Locale.ROOT).matches(".*[.]m3u8?")))return null;
  return manifestSample(root,master,measure,2,approved,progress);
 }
 private static Sample manifestSample(URL root,boolean master,java.util.function.ToIntFunction<byte[]> measure,int redirects,String approved,java.util.function.BiConsumer<Sample,Integer> progress)throws Exception{
  String media=root.toString();
  HttpURLConnection manifest=ScanScope.open(root);
  manifest.setConnectTimeout(3500);manifest.setReadTimeout(atvMaster(root)?9000:4500);
  manifest.setInstanceFollowRedirects(false);manifest.setUseCaches(false);
  manifest.setRequestProperty("User-Agent",NetworkPolicy.AGENT);
  String body;
  try{
   int status=manifest.getResponseCode();
   if(status==401||status==403||status==410)throw new Denied();
   if(redirects>0&&(status==301||status==302||status==303||status==307||status==308)){
    String path=manifest.getHeaderField("Location");
    if(path==null||path.trim().isEmpty())return null;
    URL target=new URL(root,path);
    if(!delivery(root,target)||target.toString().equals(media))return null;
    manifest.disconnect();
    return manifestSample(target,master,measure,redirects-1,null,progress);
   }
   if(status!=200)return null;
   try(InputStream input=manifest.getInputStream()){
    byte[] bytes=new byte[32768];int used=0;
    while(used<bytes.length){
     int count=input.read(bytes,used,bytes.length-used);if(count<0)break;used+=count;
     if(used==bytes.length&&used<2097152)bytes=Arrays.copyOf(bytes,used*2);
    }
    if(used==bytes.length)return null;
    body=new String(bytes,0,used,"UTF-8");
   }
  }finally{ScanScope.release(manifest);}
  body=body.replaceFirst("^\uFEFF","").trim();
  if(body.contains("#EXT-X-KEY")||body.contains("#EXT-X-SESSION-KEY"))return null;
  if(body.contains("#EXT-X-DEFINE:")||body.contains("#EXT-X-BYTERANGE:")||body.contains("BYTERANGE="))
   return playerProbe(body);
  if(body.contains("#EXT-X-STREAM-INF")){
   if(!master)return null;
   // Only a self-contained rendition can be handed off without losing audio.
   boolean externalAudio=body.contains("TYPE=AUDIO")||body.contains("AUDIO=");
   Set<String> lowOnly=new HashSet<>();
   Sample measured=bestSample(hdLayers(media,body,approved,lowOnly),layer->{
    Sample selected=liveSample(layer,false,measure,approved,progress);
    if(selected!=null&&!externalAudio)selected.standalone=layer;
    return selected;
   },measure,lowOnly);
   int target=decoderTarget(media,body);
   // No usable same-origin segment. Keep just the advertised ceiling so
   // the player can inspect the complete master, never a synthetic height.
   if(measured==null&&target>=1080)measured=new Sample(new byte[0],0,0);
   if(measured!=null)measured.decoderTarget=target;
   return measured;
  }
  if(!body.startsWith("#EXTM3U")||body.contains("#EXT-X-ENDLIST")||!body.contains("#EXT-X-MEDIA-SEQUENCE")||!body.contains("#EXTINF:"))return null;
  List<String> segments=new ArrayList<>();
  double seconds=0,previous=0,older=0,pending=0;
  for(String raw:body.split("\r?\n")){
   String line=raw.trim();
   if(line.startsWith("#EXTINF:")){
    try{pending=Double.parseDouble(line.substring(8).split(",",2)[0]);}catch(NumberFormatException invalid){pending=0;}
   }else if(!line.isEmpty()&&!line.startsWith("#")){
    segments.add(line);older=previous;previous=seconds;seconds=pending;pending=0;
   }
  }
  if(segments.size()<2)return playerProbe(body);
  byte[] init=null;
  if(body.contains("#EXT-X-MAP:")){
   java.util.regex.Matcher map=java.util.regex.Pattern.compile("#EXT-X-MAP:.*?URI=\"([^\"]+)\"").matcher(body);
   if(!map.find()||body.contains("BYTERANGE="))return null;
   URL header=new URL(root,map.group(1));
   if(map.find()||!delivery(root,header))return null;
   HttpURLConnection c=ScanScope.open(header);
   c.setConnectTimeout(3500);c.setReadTimeout(4500);c.setInstanceFollowRedirects(false);
   c.setRequestProperty("User-Agent",NetworkPolicy.AGENT);
   try{
    if(c.getResponseCode()!=200)return null;
    try(InputStream in=c.getInputStream()){
     byte[] bytes=new byte[262144];int n=0;
     while(n<bytes.length){
      int r=in.read(bytes,n,bytes.length-n);if(r<0)break;n+=r;
     }
     if(n==bytes.length||n<12)return null;
     init=Arrays.copyOf(bytes,n);
    }
   }finally{ScanScope.release(c);}
  }
  Sample fallback=null;
  for(int lag:new int[]{2,1,3}){
   if(lag>segments.size()||Thread.currentThread().isInterrupted())break;
   try{
    URL segment=new URL(root,segments.get(segments.size()-lag));
    Sample sample=readPart(root,segment,lag==3?older:lag==2?previous:seconds,init,approved!=null);
    if(sample!=null){
     sample.deliveryHost=segment.getHost();
     int height=measure.applyAsInt(sample.data);
     if(height>=1080&&progress!=null)progress.accept(sample,height);
     if(height>0)return sample;
     // The first transport packets may contain no parameter set.
     fallback=sample;
    }
   }catch(Denied denied){throw denied;}catch(IOException unavailable){}
  }
  if(fallback!=null&&fallback.decoderTarget==0)fallback.decoderTarget=1080;
  return fallback;
 }
 // Inspect only complete init boxes. A partial mdat is sufficient for a sample,
 // but the init segment alone cannot establish that live video is arriving.
 static int fragmentedHeight(byte[] data){
  java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(data);
  int h=0;boolean fragment=false;
  for(int pos=0;pos<=data.length-8;){
   int size=b.getInt(pos),type=b.getInt(pos+4);
   if(type==0x6d646174&&fragment&&size>1024&&data.length-pos>1024)return h; // mdat
   if(size<8||size>data.length-pos)return 0;
   if(type==0x6d6f6f76)h=visualHeight(b,pos+8,pos+size,0); // moov
   if(type==0x6d6f6f66)fragment=true; // moof
   pos+=size;
  }
  return 0;
 }
 private static final int[] BOX_PATH={0x7472616b,0x6d646961,0x6d696e66,0x7374626c,0x73747364}; // trak/mdia/minf/stbl/stsd
 private static int visualHeight(java.nio.ByteBuffer b,int pos,int end,int depth){
  while(pos<=end-8){
   int size=b.getInt(pos),type=b.getInt(pos+4);
   if(size<8||size>end-pos)return 0;
   if(type==BOX_PATH[depth]){
    if(depth+1<BOX_PATH.length){
     int h=visualHeight(b,pos+8,pos+size,depth+1);
     if(h>0)return h;
    }else if(size>=52&&b.getInt(pos+12)==1){
     int entry=b.getInt(pos+16),codec=b.getInt(pos+20);
     if(entry<36||entry>size-16)return 0;
     // avc1, avc3, hvc1, hev1, av01, vp09
     if(codec==0x61766331||codec==0x61766333||codec==0x68766331||codec==0x68657631||codec==0x61763031||codec==0x76703039){
      int w=b.getShort(pos+48)&65535,h=b.getShort(pos+50)&65535;
      if(w>=h&&w<=8192&&h>=120&&h<=4320)return h;
     }
    }
   }
   pos+=size;
  }
  return 0;
 }
 private static Sample readPart(URL root,URL part,double previous,byte[] init,boolean cadence)throws Exception{
  if(!delivery(root,part))return null;
  HttpURLConnection c=ScanScope.open(part);
  c.setConnectTimeout(5500);c.setReadTimeout(6500);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
  c.setRequestProperty("User-Agent",NetworkPolicy.AGENT);c.setRequestProperty("Accept-Encoding","identity");
  try{
   int status=c.getResponseCode();
   if(status==403||status==401)throw new Denied();
   if(status!=200)return null;
   try(InputStream in=c.getInputStream()){
   byte[] buf=new byte[188*(cadence?2048:1024)];int n=0;
   while(n<buf.length){
    int r=in.read(buf,n,buf.length-n);if(r<0)break;n+=r;
   }
   if(init!=null){
    byte[] data=Arrays.copyOf(init,init.length+n);
    System.arraycopy(buf,0,data,init.length,n);
    return fragmentedHeight(data)>0?new Sample(data,c.getContentLengthLong(),previous):null;
   }
   return videoPackets(buf,n)?new Sample(Arrays.copyOf(buf,n),c.getContentLengthLong(),previous):null;
   }
  }finally{ScanScope.release(c);}
 }
 static String resolve(String link,String page)throws Exception{return resolve(link,page,false);}
 static String resolve(String link,String page,boolean scan)throws Exception{
  if(!supported(link))return "";
  if(!playerPage(page))page=embed(scan?quick(link):get(link));
  if(!playerPage(page))return "";
  String html=scan?quick(page):get(page);
  if(page.startsWith("https://aliez.click/")&&!page.contains("/aliez-player.php")){
   for(Element frame:Jsoup.parse(html,page).select("iframe[src^=/aliez-player.php]")){
    String child=frame.absUrl("src");
    if(playerPage(child))return media(scan?quick(child):get(child));
   }
  }
  return media(html);
 }
 static final String LIVE="https://livetv.sx", INDEX=LIVE+"/enx/allupcomingsports/1/";
 static final String TURKISH=LIVE+"/tr/allupcomingsports/1/";
 static final String RUSSIAN=LIVE+"/ru/allupcomingsports/1/";
 static void fetchPlayers(Match m,String html)throws Exception{
  eventMedia(m,html,m.event);
  players(m,html);
  renewPlayers(m,html);
 }
 static void renewPlayers(Match m,String html)throws Exception{
  if(!html.contains("renewlinks2(")||m.event.isEmpty())return;
  String id=m.event.substring(m.event.lastIndexOf("/eventinfo/")+11).split("_")[0];
  if(!id.matches("[0-9]+"))return;
  HttpURLConnection c=(HttpURLConnection)new URL(LIVE+"/ajax/renewlinks.php").openConnection();
  c.setConnectTimeout(4000);c.setReadTimeout(4500);c.setDoOutput(true);
  c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
  try{
   try(OutputStream os=c.getOutputStream()){os.write(("eid="+id+"&lng=en").getBytes("UTF-8"));}
   try(InputStream in=c.getInputStream()){players(m,Jsoup.parse(in,"UTF-8",LIVE).html());}
  }finally{c.disconnect();}
 }
 static final String SPORTS=LIVE+"/enx/allupcomingsports/", NOW=LIVE+"/enx/allupcoming/";
 static String sportName(String name){
  switch(name){
   case "Football":return "Futbol";
   case "Basketball":case "NBA":return "Basketbol";
   case "Ice Hockey":case "NHL":return "Buz hokeyi";
   case "Tennis":return "Tenis";
   case "Volleyball":return "Voleybol";
   case "Handball":return "Hentbol";
   case "Boxing":return "Boks";
   case "American Football":return "Amerikan futbolu";
   case "Baseball":return "Beyzbol";
   case "Motor Sport":case "Motorsport":return "Motor sporları";
   case "Cricket":return "Kriket";
   case "Rugby League":case "Rugby Union":return "Ragbi";
   case "Water Sports":return "Su sporları";
   case "Table Tennis":return "Masa tenisi";
   case "Cycling":return "Bisiklet";
   case "Winter Sport":return "Kış sporları";
   default:return name.isEmpty()?"Spor":name;
  }
 }
 static void allSports(List<Match> out,String raw){
  if(raw.isEmpty())return;
  Document doc=Jsoup.parse(raw);
  Map<String,Match> ids=new HashMap<>();
  for(Match game:out)if(!game.eventId.isEmpty())ids.put(game.eventId,game);
  for(Element a:doc.select("a.live[href^=/enx/eventinfo/]")){
   String caption=a.text().trim(),href=a.attr("href");
   if(caption.isEmpty()||!href.matches("/enx/eventinfo/[0-9]+_[a-zA-Z0-9_-]+/"))continue;
   Element td=a.closest("td"),row=a.closest("tr");
   if(td==null||row==null||td.select("img[src$=/live.gif]").isEmpty())continue;
   String id=href.substring("/enx/eventinfo/".length()).split("_")[0];
   String icon=row.select("img[alt][src*=/icons/]").attr("alt");
   String sport=sportName(icon.split("[.] ",2)[0]);
   String league=td.select(".evdesc").text().replaceFirst("^.*?[(]","").replaceFirst("[)]$","");
   String[] sides=caption.split(" +[–—-] +",2);
   Match game=ids.get(id);
   if(game==null&&sides.length==2&&sport.equals("Futbol")){
    for(Match old:out)if(old.eventId.isEmpty()&&old.pair(sides[0],sides[1])){game=old;break;}
   }
   if(game==null){
    game=new Match();game.home=sides[0];game.away=sides.length==2?sides[1]:"";
    game.league=league;game.competition=league;game.time="CANLI";game.sport=sport;
    out.add(game);
   }
   if(sides.length==2)game.alias(sides[0],sides[1]);
   if(game.event.isEmpty())game.event=LIVE+href;
   game.eventId=id;game.evidence.add("LiveTV");game.multi=true;ids.put(id,game);
  }
 }
 static void events(List<Match> out,String raw){
  Document doc=Jsoup.parse(raw);
  if(!doc.title().toLowerCase(Locale.ROOT).matches(".*(football|футбол|futbol).*"))return;
  Set<String> ids=new HashSet<>();
  for(Element a:doc.select("table[width=90%] a.live[href*=/eventinfo/]")){
   Element td=a.closest("td");String href=a.attr("href");
   if(td==null||td.select("img[src$=/live.gif]").isEmpty()||!href.matches("/(?:(?:enx|tr|ru)/)?eventinfo/[0-9]+_[a-zA-Z0-9_-]+/"))continue;
   String[] teams=MatchNames.split(a.text());
   if(teams==null||!ids.add(href.split("_")[0]))continue;
   Match m=null;
   String id=href.substring(href.lastIndexOf("/eventinfo/")+11).split("_")[0];
   for(Match g:out)if(id.equals(g.eventId)){m=g;break;}
   MatchNames query=new MatchNames(teams[0],teams[1]);
   boolean flip=false;
   if(m!=null)flip=m.names().direction(query,true)<0;
   else{
    int best=0;
    for(Match g:out)if(g.sport.equals("Futbol")&&g.eventId.isEmpty()){
     int rank=g.names().direction(query,false);
     if(Math.abs(rank)>best){m=g;best=Math.abs(rank);flip=rank<0;}
     else if(Math.abs(rank)==best)m=null;
    }
   }
   if(m==null){
    m=new Match();m.home=teams[0];m.away=teams[1];m.time="CANLI";m.league=td.select(".evdesc").text().replaceFirst("^.*?\\(","").replaceFirst("\\)$","");
    out.add(m);
   }
   if(href.startsWith("/enx/")||m.competition.isEmpty())m.competition=td.select(".evdesc").text().replaceFirst("^.*?[(]","").replaceFirst("[)]$","");
   m.evidence.add("LiveTV");m.alias(flip?teams[1]:teams[0],flip?teams[0]:teams[1]);m.eventId=id;
   if(m.event.isEmpty()||href.startsWith("/enx/"))m.event=LIVE+href;
  }
 }
 // The interface language is independent of the media, channel and event IDs.
 static String playerKey(String link){
  return supported(link)?link.replaceFirst("&lang=[A-Za-z0-9_-]+(?=&|$)",""):link;
 }
 static void players(Match m,String raw){
  if(m.event.isEmpty())return;
  String id=m.event.substring(m.event.lastIndexOf("/eventinfo/")+11).split("_")[0];
  Set<String> seen=new HashSet<>();
  for(String old:m.web.values())seen.add(playerKey(old));
  for(Element a:Jsoup.parse(raw).select("a[href^=/webplayer]")){
   String path=a.attr("href");
   if(!path.matches("/webplayer[0-9]*\\.php\\?[a-zA-Z0-9_=&.-]+"))continue;
   Map<String,String> q=new HashMap<>();
   for(String pair:path.substring(path.indexOf('?')+1).split("&")){
    String[] parts=pair.split("=",2);if(parts.length==2)q.put(parts[0],parts[1]);
   }
   if(!id.equals(q.get("eid"))||!(m.multi?q.getOrDefault("si","").matches("[1-9][0-9]{0,3}"):"1".equals(q.get("si")))||"youtube".equalsIgnoreCase(q.get("t"))||!q.containsKey("lid")||!seen.add(playerKey(LIVE+path)))continue;
   if("acestream".equals(q.get("t"))){
    String hash=q.get("c");
    if(hash!=null&&hash.matches("[A-Fa-f0-9]{40}"))m.web.put("Ace Stream · "+q.get("lid")+" ↗","acestream://"+hash);
    continue;
   }
   Element row=a.closest("tr");
   String lang=row==null?"":row.select("img[src*=/linkflag/]").attr("title");
   if(row!=null&&!row.select("img[src$=/linkflag/10.png]").isEmpty())lang="Türkçe";
   String rate=row==null?"":row.select(".bitrate").text();
   if(!rate.matches("[0-9]{3,5}kbps"))rate="";
   if(m.web.containsValue(LIVE+path))continue;
   String label="LiveTV · "+lang+" · "+q.get("lid")+(rate.isEmpty()?"":" · "+rate)+" ↗";
   String key=label;
   for(int j=2;m.web.containsKey(key);j++)key=label+" · "+j;
   m.web.put(key,LIVE+path);
  }
 }
 static void telegram(Match m,String raw,String channel,long now){
  String home=norm(m.home),away=norm(m.away);
  if(Math.min(home.length(),away.length())<3)return;
  for(Element p:Jsoup.parse(raw).select("[data-post]")){
   try{
    long ts=java.time.OffsetDateTime.parse(p.select("time[datetime]").attr("datetime")).toEpochSecond();
    if(ts>now||now-ts>7200)continue;
    String body=norm(p.select(".tgme_widget_message_text").text());
    if(!m.inTitle(body))continue;
    for(Element a:p.select(".tgme_widget_message_text a[href^=https]")){
     String u=a.attr("href");
     if(u.matches("https://(?:matchtv\\.ru|(?:www\\.)?vkvideo\\.ru|rutube\\.ru|tvstart\\.ru|vk\\.ru)/(?:.*?/)?(?:video|live|broadcast|stream|matchtvvideo)[^ ]*")&&!m.web.containsValue(u))
       m.web.put("@"+channel+" · Video "+(m.web.size()+1)+" ↗",u);
    }
   }catch(Exception ignored){}
  }
 }
 static List<String[]> mergeLists(List<String[]> prior,List<String[]> incoming){
  Map<String,String[]> rows=new LinkedHashMap<>();
  for(String[] row:prior)rows.put(row[1],row);
  for(String[] row:incoming)rows.put(row[1],row);
  return new ArrayList<>(rows.values());
 }
 static List<String[]> playlist(String raw){
  List<String[]> links=new ArrayList<>();String name="",id="";
  Map<String,String> fields=new LinkedHashMap<>();
  for(String line:raw.split("\\r?\\n")){
   line=line.trim();
   if(line.startsWith("#EXTINF:")){
    fields.clear();name="";id=Directory.channelId(line);boolean quoted=false;
    for(int i=8;i<line.length();i++){
     char ch=line.charAt(i);
     if(ch=='"')quoted=!quoted;
     if(!quoted&&ch==','){name=line.substring(i+1).trim();break;}
    }
   }
   else if(line.startsWith("#EXTVLCOPT:")){
    int eq=line.indexOf('=');
    if(eq>11)StreamOptions.put(fields,line.substring(11,eq),line.substring(eq+1));
   }else if(line.startsWith("#EXTHTTP:"))fields.putAll(StreamOptions.parse(line.substring(9)));
   else if(line.startsWith("#KODIPROP:inputstream.adaptive.stream_headers="))
    StreamOptions.pairs(fields,line.substring(line.indexOf('=')+1));
   else if(!line.isEmpty()&&!line.startsWith("#")){
    try{
     int sep=line.indexOf('|');
     if(sep>0){StreamOptions.pairs(fields,line.substring(sep+1));line=line.substring(0,sep);}
     String media=NetworkPolicy.media(line);
     if(!name.isEmpty()&&!media.isEmpty())links.add(new String[]{name,media,id,fields.isEmpty()?"":new JSONObject(fields).toString()});
    }catch(Exception ignored){}
    name="";
   }
  }
  return links;
 }
 static String stationKey(String name){
  String clean=name.replaceFirst("(?i)^\\s*(?:TR|TUR|Türkiye|Turkey)\\s*[:|/-]\\s*","")
    .replaceFirst("(?i)(?:[ |._-]+|^)(?:TR|TUR|Türkiye|Turkey)$","");
  String key=norm(clean).replaceFirst("(?:fhd|fullhd|uhd|hd|sd|4k|(?:360|480|540|576|720|1080|1440|2160)[pi](?:[0-9]{2})?|[0-9]{2}fps)+$","");
  return Directory.key(key);
 }
 static boolean listed(Match m,String[] row,long now){
  if(row.length>2&&!row[2].isEmpty()&&m.airIds.getOrDefault(row[2],0L)>now)return true;
  return listed(m,row[0]);
 }
 static boolean listed(Match m,String name){
  if(Directory.VERSUS.matcher(name).find()&&Directory.matches(m,name))return true;
  if(m.inTitle(norm(name)))return true;
  String key=stationKey(name);
  for(String s:m.stations.keySet()){
   if(!StationId.compatible(name,s))continue;
   String ch=stationKey(s.split(" · ")[0]);
   if(ch.length()>=3&&(key.equals(ch)||key.equals(ch+norm(m.country))))return true;
  }
  return false;
 }
}
