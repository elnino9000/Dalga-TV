package app.dalgatv.izle;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import org.json.*;
public class World {
 static ExecutorService pool=Executors.newFixedThreadPool(7);
 static Map<String,Future<String>> cache=new HashMap<>();
 static Future<String> fetch(String url){
  return cache.computeIfAbsent(url,key->pool.submit(()->{
   try{
    if(System.getenv("LOCAL_CURL")!=null){
     Process p=new ProcessBuilder("curl","-fsSL","--max-time","12",key).start();
     return new String(p.getInputStream().readAllBytes(),"UTF-8");
    }
    return Feeds.get(key);
   }catch(Exception err){return "";}
  }));
 }
 // Rotate countries within each tier and retain programmes until their end.
 static final java.util.regex.Pattern FOOTBALL=java.util.regex.Pattern.compile(
   "(?iu)football|futbol|fútbol|futebol|fußball|calcio|soccer|piłka nożna|футбол|كرة القدم|bundesliga|champions league|europa league|premier league|süper lig|liga portugal|serie [ab]|ligue [12]");
 static final java.util.regex.Pattern SPORT=java.util.regex.Pattern.compile(
   "(?iu)sport|spor|deporte|esporte|спорт|(?:^| )vs[.]? | gegen | contre | مقابل | против ");
 static JSONArray prepare(JSONArray slots,long stamp){
  Map<Integer,Map<String,Deque<JSONArray>>> tiers=new TreeMap<>();
  Set<String> seen=new HashSet<>();
  for(int i=0;i<slots.length();i++){
   JSONArray slot=slots.getJSONArray(i);
   long start=slot.getLong(0);
   String title=slot.getString(4),channel=slot.optString(5,"");
   if(start>stamp+1800000L||slot.getLong(1)<=stamp||
      !channel.matches("[a-zA-Z0-9._@+-]{3,120}")||!seen.add(slot.toString()))continue;
   String text=slot.getString(2)+" "+title;
   int tier=FOOTBALL.matcher(text).find()?0:SPORT.matcher(text).find()?1:2;
   tiers.computeIfAbsent(tier,k->new LinkedHashMap<>())
     .computeIfAbsent(slot.getString(3),k->new ArrayDeque<>()).add(slot);
  }
  JSONArray window=new JSONArray();
  for(Map<String,Deque<JSONArray>> group:tiers.values()){
   while(!group.isEmpty()){
    for(Iterator<Deque<JSONArray>> it=group.values().iterator();it.hasNext();){
     Deque<JSONArray> queue=it.next();
     window.put(queue.removeFirst());
     if(queue.isEmpty())it.remove();
    }
   }
  }
  return window;
 }
 // Exact programme IDs alone can resolve a station listed for concurrent matches.
 // A name, a country or a quality hint is insufficient evidence.
 static String channelKey(String id){
  java.util.regex.Matcher m=Directory.ID.matcher(id.toLowerCase(Locale.ROOT));
  if(!m.matches()||!id.matches("(?i)[a-z0-9._+-]+(?:@(?:hd|sd|fhd))?"))return "";
  String name=m.group(1).replaceFirst("[._-](?:hd|sd|fhd)$","").replaceAll("[._-]","");
  if(name.length()<3||name.matches("[0-9]+"))return "";
  return name+"."+m.group(2);
 }
 static class ProgrammeIndex{
  final Map<String,List<Directory.Entry>> exact=new HashMap<>(),aliases=new HashMap<>();
  final Set<String> ambiguous=new HashSet<>();
  ProgrammeIndex(Directory... directories){
   Map<String,String> owners=new HashMap<>();
   for(Directory d:directories)d.channels.forEach((id,entries)->{
    exact.computeIfAbsent(id,k->new ArrayList<>()).addAll(entries);
    String key=channelKey(id);
    if(key.isEmpty())return;
    String base=id.split("@",2)[0];
    if(!owners.computeIfAbsent(key,k->base).equals(base))ambiguous.add(key);
    aliases.computeIfAbsent(key,k->new ArrayList<>()).addAll(entries);
   });
  }
  Map<String,Directory.Entry> find(Feeds.Match game,long now){
   Map<String,Directory.Entry> found=new LinkedHashMap<>();
   game.airIds.forEach((id,stop)->{
    if(stop<=now)return;
    for(Directory.Entry e:exact.getOrDefault(id,Collections.emptyList()))found.put(e.url,e);
    String key=channelKey(id);
    if(!key.isEmpty()&&!ambiguous.contains(key))
     for(Directory.Entry e:aliases.getOrDefault(key,Collections.emptyList()))
      if(e.iso.equals(key.substring(key.length()-2)))found.putIfAbsent(e.url,e);
   });
   return found;
  }
 }
 // Live observations use the same deterministic identity index as Android.
 static List<Feeds.Match> enrich(List<Feeds.Match> primary,long stamp)throws Exception{
  ScoreBoard.Index index=new ScoreBoard.Index();
  for(Feeds.Match m:primary)index.add(m);
  int baseline=index.rows.size();
  for(int i=0;i<LiveResults.URLS.length;i++){
   String body=fetch(LiveResults.URLS[i]).get();
   String source=LiveResults.NAMES[i];
   if(body.isBlank()){System.out.println(source+" unavailable");continue;}
   List<Feeds.Match> extra;
   try{extra=new LiveResults(i,stamp).parse(body);}
   catch(Exception bad){System.out.println(source+" unreadable "+bad.getClass().getSimpleName());continue;}
   int before=index.rows.size();
   for(Feeds.Match m:extra)index.add(m);
   System.out.println(source+" live="+extra.size()+" new="+(index.rows.size()-before));
  }
  System.out.println("Fixture merge primary="+primary.size()+" distinct="+baseline+" combined="+index.rows.size());
  return index.rows;
 }
 // A missing country is only recoverable for a distinctive, single-market label.
 // Do not promote inferred names to exact XMLTV programme evidence.
 static class RegionalIndex{
  final Directory directory;
  final Map<String,List<Directory.Entry>> brands=new HashMap<>();
  static String brand(String label){
   String key=Directory.key(label.replaceFirst("(?i)\\s+FHD$",""));
   return key.replaceFirst("sports?(?:hd)?0*([1-9][0-9]*)$","sport$1");
  }
  RegionalIndex(Directory d){
   directory=d;
   for(List<Directory.Entry> group:d.map.values())for(Directory.Entry e:group){
    String key=brand(e.label);
    if(key.length()<5||key.startsWith("bein")||key.matches("(?:sport|sports|tv|canal|channel)[0-9]*"))continue;
    brands.computeIfAbsent(key,k->new ArrayList<>()).add(e);
   }
  }
  Map<String,Directory.Entry> find(Feeds.Match game){
   Feeds.Match scoped=game.copy();
   scoped.stations.keySet().removeIf(name->{
    String[] parts=name.split(" · ",2);
    StationId station=StationId.parse(name);
    if(station!=null&&!station.region.isEmpty())return false;
    return parts.length!=2||!Directory.countries.containsKey(Feeds.norm(parts[1]));
   });
   Map<String,Directory.Entry> hits=directory.find(scoped);
   for(String station:game.stations.keySet()){
    String[] parts=station.split(" · ",2);
    String iso=parts.length==2?Directory.countries.get(Feeds.norm(parts[1])):"";
    if(iso==null)continue;
    List<Directory.Entry> group=brands.get(brand(parts[0]));
    if(group==null)continue;
    Set<String> identities=new HashSet<>();
    for(Directory.Entry e:group)if(iso.isEmpty()||iso.equals(e.iso))
     identities.add(e.iso+"|"+Directory.key(e.label));
    if(identities.size()!=1)continue;
    for(Directory.Entry e:group)if(iso.isEmpty()||iso.equals(e.iso))hits.putIfAbsent(e.url,e);
   }
   return hits;
  }
 }
 // Match short-lived feeds in memory. Never publish the URLs or credentials.
 static List<Map<String,List<FixtureFeeds.Item>>> corroborate(List<Feeds.Match> matches,Scout scout,long stamp)throws Exception{
  ScoreBoard.Index index=new ScoreBoard.Index();
  for(Feeds.Match m:matches)if(m.live(stamp)&&"Futbol".equals(m.sport))index.register(m);
  int initial=matches.stream().mapToInt(m->m.left.size()+m.right.size()).sum();
  List<Feeds.Match> observations=new ArrayList<>();
  for(int i=0;i<LiveResults.EXTRA.length;i++){
   String data=fetch(LiveResults.EXTRA[i]).get();
   if(data.isBlank())continue;
   try{observations.addAll(new LiveResults(LiveResults.NAMES.length+i,stamp).parse(data));}
   catch(Exception bad){System.out.println(LiveResults.EXTRA_NAMES[i]+" unreadable");}
  }
  index.confirm(observations);
  Map<List<String>,Feeds.Match> guides=new LinkedHashMap<>();
  List<Map<String,List<FixtureFeeds.Item>>> playlists=new ArrayList<>();
  int available=0;
  for(Map.Entry<String,Set<String>> source:scout.fixtures.entrySet()){
   String body=fetch(source.getKey()).get();
   if(!body.contains("#EXTINF:"))continue;
   List<FixtureFeeds.Item> entries;
   try{entries=FixtureFeeds.parse(body,source.getValue(),stamp);}
   catch(RuntimeException bad){System.out.println("Unreadable fixture playlist");continue;}
   playlists.add(FixtureFeeds.index(entries));
   available++;
   for(FixtureFeeds.Item item:entries){
    if(item.times.length!=1)continue; // skip ambiguous DST times
    Feeds.Match g=new Feeds.Match();
    g.home=item.home;g.away=item.away;g.start=item.times[0];g.league="";
    guides.putIfAbsent(List.of(g.home,g.away,Long.toString(g.start)),g);
   }
  }
  index.learn(new ArrayList<>(guides.values()));
  int learned=matches.stream().mapToInt(m->m.left.size()+m.right.size()).sum()-initial;
  System.out.println("Cross-check observations="+observations.size()+" playlists="+available+"/"+scout.fixtures.size()+
    " fixture pairs="+guides.size()+" extra spellings="+learned);
  return playlists;
 }
 static void run()throws Exception{
  long stamp=System.currentTimeMillis();
  Scout scout=new Scout(Files.readString(Paths.get("assets/sources.json")));
  Future<String> foot=fetch(scout.scores),flash=fetch(Scout.FLASH),stats=fetch(Scout.STATS);
  Future<String> scores=fetch("https://prod-public-api.livescore.com/v1/api/app/live/soccer/0");
  for(String url:LiveResults.URLS)fetch(url);
  List<String> leagues=Collections.emptyList();
  List<Feeds.Match> matches=Scout.detect(scores.get(),foot.get(),flash.get(),stats.get(),leagues,stamp,true);
  matches=enrich(matches,stamp);
  boolean scoresOk=scores.get().contains("\"Stages\"");
  System.out.println("Live fixtures "+matches.size()+" confirmed by at least two sources "+matches.stream().filter(m->m.evidence.size()>=2).count());
  Future<String> day=fetch(Scout.dated(stamp,0)),yesterday=fetch(Scout.dated(stamp,-1));
  List<Future<String>> translations=new ArrayList<>();
  for(String lang:List.of("ru","tr","de","es","fr","it","pt","nl"))
   translations.add(fetch(Scout.dated(stamp,0).replace("/schedules/","/"+lang+"/schedules/")));
  Future<String> sports=fetch(Feeds.SPORTS),nowPage=fetch(Feeds.NOW);
  Future<String> tr=fetch(Feeds.TURKISH),program=fetch("https://www.sporekrani.com/");
  for(String url:LiveResults.EXTRA)fetch(url);
  for(String url:scout.fixtures.keySet())fetch(url);
  for(String url:scout.catalogs)fetch(url);
  Future<String> events=fetch(Feeds.INDEX),schedule=fetch(Feeds.TV+"/schedules/"),ru=fetch(Feeds.RUSSIAN);
  if(!matches.isEmpty())for(String url:scout.guides.keySet())fetch(url);
  var fixtures=corroborate(matches,scout,stamp);
  JSONArray privateRows=new JSONArray();
  Feeds.events(matches,events.get());Feeds.events(matches,tr.get());Feeds.events(matches,ru.get());
  Feeds.tr(matches,program.get());
  Feeds.detect(matches,schedule.get(),"");
  Feeds.detect(matches,day.get(),"");Feeds.detect(matches,yesterday.get(),"");
  int learned=0;
  for(Future<String> translation:translations)learned+=Feeds.translations(matches,translation.get());
  System.out.println("Localized fixture variants "+learned);
  Competitions.filter(matches);
  if(!matches.isEmpty())for(String url:scout.guides.keySet()){
   String body=fetch(url).get();
   if(body.isBlank()){System.out.println(scout.guides.get(url)[1]+" guide unavailable");continue;}
   int n=Scout.guide(matches,scout.guides.get(url),body);
   System.out.println(scout.guides.get(url)[1]+" guide matches "+n);
  }
  // Revisit earlier pages from the in-memory fetch cache after later guides
  // supplied a spelling or a translation. Never repeat the network requests.
  if(!matches.isEmpty())for(String url:scout.guides.keySet())
   Scout.guide(matches,scout.guides.get(url),fetch(url).get());
  System.out.println("Score and event rows "+matches.size());
  Set<String> paths=Scout.competitionPaths(matches,leagues,schedule.get(),day.get(),yesterday.get());
  for(String path:paths)fetch(Feeds.TV+path);
  for(String path:paths)Feeds.detect(matches,fetch(Feeds.TV+path).get(),path);
  Feeds.allSports(matches,sports.get());Feeds.allSports(matches,nowPage.get());
  Competitions.filter(matches);
  matches.removeIf(m->!m.live(stamp));
  matches.sort(Comparator.comparingInt(Competitions::priority));
  Path air=Paths.get("out/air.json");
  JSONArray slots=Files.exists(air)?new JSONArray(Files.readString(air)):new JSONArray();
  System.out.println("XMLTV channel matches "+Scout.air(matches,slots,stamp));
  JSONArray window=prepare(slots,stamp);
  // Localized indexes sometimes publish different links for the same event.
  // Never create a new fixture from an alternate player page.
  Map<String,Set<String>> extraPages=new HashMap<>();
  for(String index:List.of(events.get(),tr.get(),ru.get())){
   List<Feeds.Match> regional=new ArrayList<>();
   Feeds.events(regional,index);
   for(Feeds.Match page:regional)if(!page.eventId.isEmpty()&&!page.event.isEmpty())
    extraPages.computeIfAbsent(page.eventId,k->new LinkedHashSet<>()).add(page.event);
  }
  for(Feeds.Match m:matches){
   if(!m.event.isEmpty())fetch(m.event);
   for(String page:extraPages.getOrDefault(m.eventId,Collections.emptySet()))fetch(page);
   if(!m.url.isEmpty())fetch(m.url);
  }
  // Preserve regional channel names only while the same fixture is still live.
  List<Feeds.Match> previous=new ArrayList<>();
  try{Feeds.world(previous,Files.readString(Paths.get("live.json")),stamp);}catch(Exception ignored){}
  // Re-probe formerly HD players only on a matching live event. History
  // cannot create fixtures, grant playback or restore old media credentials.
  List<Feeds.Match> history=new ArrayList<>(previous);
  for(int n=0;n<3;n++)try{
   Path path=Paths.get("out/history-"+n+".json");
   if(!Files.isRegularFile(path))continue;
   String raw=Files.readString(path);
   long captured=new JSONObject(raw).getLong("updated");
   if(captured>stamp||stamp-captured>2700000L)continue;
   List<Feeds.Match> snapshot=new ArrayList<>();
   Feeds.world(snapshot,raw,captured);
   history.addAll(snapshot);
  }catch(Exception ignored){}
  List<String> playlists=new ArrayList<>();
  for(String url:scout.catalogs)playlists.add(fetch(url).get());
  if(Files.exists(Paths.get("sports.m3u")))playlists.add(Files.readString(Paths.get("sports.m3u")));
  Path hdFile=Paths.get("out/football_hd.m3u");
  Directory high=new Directory();
  String hdList=Files.readString(Files.exists(hdFile)?hdFile:Paths.get("tools/football_hd.m3u"));
  high.parse(hdList);
  Directory regionalHd=new Directory();
  Path regionFile=Paths.get("out/regional.m3u");
  if(Files.exists(regionFile))regionalHd.parse(Files.readString(regionFile));
  regionalHd.events.clear(); // require a guide ID or a named station with its country
  RegionalIndex regional=new RegionalIndex(regionalHd);
  playlists.add(hdList);
  Directory directory=Directory.build(playlists);
  ProgrammeIndex programmes=new ProgrammeIndex(directory,regionalHd);
  JSONArray catalog=new JSONArray(Files.readString(Paths.get("channels.json")));
  JSONObject corrections=new JSONObject(Files.readString(Paths.get("events.json")));
  // Scheduling only. Never expose a previous measurement as current evidence.
  JSONObject hints=new JSONObject();
  for(Feeds.Match old:previous){
   old.videoHeights.forEach((url,h)->hints.put(url,h));
   old.checkedSizes.forEach((url,h)->hints.put(url,h));
  }
  int additional=0;
  Map<Feeds.Match,Future<Feeds.Match>> renewals=new HashMap<>();
  for(Feeds.Match m:matches){
   if(!m.event.isEmpty()){
    String html=fetch(m.event).get();
    Feeds.players(m,html);Feeds.eventMedia(m,html,m.event);
    for(String extra:extraPages.getOrDefault(m.eventId,Collections.emptySet()))if(!extra.equals(m.event)){
     int before=m.web.size();
     Feeds.players(m,fetch(extra).get());
     additional+=m.web.size()-before;
    }
    if(html.contains("renewlinks2(")){
     Feeds.Match copy=m.copy();
     renewals.put(m,pool.submit(()->{
      try{Feeds.renewPlayers(copy,html);}catch(Exception ignored){}
      return copy;
     }));
    }
   }
   // Keep missing player candidates only for the same live event and only
   // for remeasurement. Never restore a prior height, route or media token.
   if(!m.eventId.isEmpty())for(Feeds.Match old:history)if(m.eventId.equals(old.eventId)){
    if(m.start>0&&old.start>0&&Math.abs(m.start-old.start)>600000)continue;
    Set<String> seen=new HashSet<>();
    for(String link:m.web.values())seen.add(Feeds.playerKey(link));
    old.web.forEach((name,link)->{
     int measured=old.videoHeights.getOrDefault(link,0);
     if(measured<1080||!Feeds.supported(link))return;
     hints.put(link,Math.max(measured,hints.optInt(link)));
     if(seen.add(Feeds.playerKey(link)))
      Competitions.append(m.web,Collections.singletonMap(name,link));
    });
   }
   for(String link:m.ranked().values())if(Feeds.supported(link))fetch(link);
  }
  for(Map.Entry<Feeds.Match,Future<Feeds.Match>> item:renewals.entrySet()){
   Feeds.Match game=item.getKey();
   Competitions.append(game.web,item.getValue().get().web);
   for(String link:game.web.values())if(Feeds.supported(link))fetch(link);
  }
  System.out.println("Additional localized player links "+additional);
  JSONArray output=new JSONArray();
  int web=0;
  for(Feeds.Match m:matches){
   if(!m.url.isEmpty())Feeds.extra(m,fetch(m.url).get());
   Feeds.correct(m,corrections);
   for(String link:m.ranked().values())if(Feeds.supported(link)&&!m.routes.containsKey(link)){
    String page=Feeds.embed(fetch(link).get());
    if(Feeds.playerPage(page))m.routes.put(link,page);
   }
   // Do not count the same final player twice even when two page IDs differ.
   Set<String> distinctPages=new HashSet<>();
   for(String link:m.ranked().values()){
    String page=m.routes.get(link);
    if(page!=null&&!distinctPages.add(page)){
     m.routes.remove(link);m.web.values().remove(link);
    }
   }
   for(Feeds.Match p:previous){
    boolean identity=!m.eventId.isEmpty()&&m.eventId.equals(p.eventId);
    boolean kickoff=m.start>0&&p.start==m.start&&p.pair(m.home,m.away);
    if(identity||kickoff)for(String n:p.stations.keySet())m.stations.putIfAbsent(n,"");
   }
   // Some international guides omit the country for Turkish TV brands.
   for(String station:new ArrayList<>(m.stations.keySet())){
    if(!station.contains(" · ")&&Directory.key(station).matches("tabiispor[0-9]?|trtspor[12]?|trt1|htspor|tivibuspor[1-4]?"))
     m.stations.putIfAbsent(station+" · Turkey","");
   }
   JSONObject row=new JSONObject().put("sport",m.sport).put("home",m.home).put("away",m.away).put("league",m.league).put("country",m.country).put("competition",m.competition).put("id",m.eventId).put("start",m.start);
   row.put("homeNames",new JSONArray(m.left)).put("awayNames",new JSONArray(m.right));
   row.put("evidence",new JSONArray(m.evidence));
   row.put("airIds",new JSONObject(m.airIds));
   row.put("routes",new JSONObject(m.routes));
   row.put("stations",new JSONArray(m.stations.keySet())).put("players",new JSONObject(m.web));
   Map<String,String> candidates=new LinkedHashMap<>();
   m.checked.forEach((label,link)->candidates.put(link,label));
   Map<String,Directory.Entry> matched=directory.find(m);
   for(Directory.Entry entry:matched.values())candidates.put(entry.url,entry.label+" · "+entry.iso.toUpperCase(Locale.ROOT));
   Set<String> names=new HashSet<>();
   for(String station:m.stations.keySet()){
    String[] fields=station.split(" · ",2);
    if(Feeds.localStation(station))names.add(Directory.key(fields[0]));
   }
   for(int i=0;i<catalog.length();i++){
    JSONObject channel=catalog.getJSONObject(i);
    String name=channel.getString("name");
    if(!names.contains(Directory.key(name)))continue;
    JSONArray urls=channel.getJSONArray("urls");
    for(int j=0;j<urls.length();j++)candidates.put(urls.getString(j),name);
   }
   // Check direct matches through the same live segment probe as playlist entries.
   Feeds.sportOptions(m,corrections).forEach((label,link)->{
    if(Feeds.validSport(link))candidates.putIfAbsent(link,label.substring(label.indexOf(" · ")+3));
   });
   JSONArray hd=new JSONArray();
   for(Directory.Entry entry:matched.values()){
    if(!high.urls.contains(entry.url)||!Feeds.validSport(entry.url))continue;
    if(entry.iso.isEmpty())candidates.put(entry.url,"Sportschau");
    hd.put(entry.url);
   }
   Map<String,Directory.Entry> regionHits=regional.find(m);
   for(Directory.Entry e:regionHits.values()){
    if(!Feeds.validSport(e.url)||candidates.containsKey(e.url))continue;
    candidates.put(e.url,e.label+" · "+e.iso.toUpperCase(Locale.ROOT));
    hd.put(e.url);
   }
   for(Directory.Entry e:matched.values())if(candidates.containsKey(e.url)){
    int hint=Math.max(high.heights.getOrDefault(e.url,0),directory.heights.getOrDefault(e.url,0));
    if(hint>0)hints.put(e.url,Math.max(hint,hints.optInt(e.url)));
   }
   for(Directory.Entry e:regionHits.values())if(candidates.containsKey(e.url)){
    int hint=regionalHd.heights.getOrDefault(e.url,0);
    if(hint>0)hints.put(e.url,Math.max(hint,hints.optInt(e.url)));
   }
   Map<String,Directory.Entry> scheduled=programmes.find(m,System.currentTimeMillis());
   for(Directory.Entry e:scheduled.values()){
    if(!Feeds.validSport(e.url)||candidates.containsKey(e.url))continue;
    candidates.put(e.url,e.label+" · "+e.iso.toUpperCase(Locale.ROOT));
    hd.put(e.url);
    if(e.height>0)hints.put(e.url,Math.max(e.height,hints.optInt(e.url)));
   }
   Set<String> onAir=new HashSet<>(scheduled.keySet());
   onAir.retainAll(candidates.keySet());
   row.put("scheduledUrls",new JSONArray(onAir));
   Set<String> specific=new HashSet<>(m.checked.values());
   specific.addAll(directory.programme(m).keySet());
   specific.retainAll(candidates.keySet());
   row.put("fixtureUrls",new JSONArray(specific));
   row.put("hdCandidates",hd);
   row.put("candidates",new JSONObject(candidates));
   Map<String,String> ephemeral=new LinkedHashMap<>();
   FixtureFeeds.append(m,fixtures,ephemeral,stamp);
   ephemeral.values().removeIf(url->!url.startsWith("https://")||NetworkPolicy.expired(url,System.currentTimeMillis()));
   privateRows.put(new JSONArray(ephemeral.values()));
   output.put(row);web+=m.web.size();
   System.out.println(m.name()+" guide="+m.stations.size()+" players="+m.web.size()+" regional="+regionHits.size()+" candidates="+candidates.size());
  }
  Files.writeString(Paths.get("out/scan-hints.json"),hints.toString());
  if(output.length()==0&&!scoresOk)throw new IllegalStateException("No match data received, keeping previous file");
  System.out.println("Total players "+web+" · Directory "+directory.urls.size());
  Files.write(Paths.get("live.json"),new JSONObject().put("updated",stamp).put("air",window).put("matches",output).toString().getBytes("UTF-8"));
  // Pipe the private inputs directly to the verifier. No temp file or command-line URLs.
  if("1".equals(System.getenv("VERIFY_MATCH_FEEDS"))){
   Process process=new ProcessBuilder("python3","tools/streams.py","--fixtures")
     .redirectOutput(ProcessBuilder.Redirect.INHERIT).redirectError(ProcessBuilder.Redirect.INHERIT).start();
   try(var input=process.getOutputStream()){input.write(privateRows.toString().getBytes("UTF-8"));}
   if(process.waitFor()!=0)throw new IllegalStateException("Match verification failed");
  }
 }
 public static void main(String[] args)throws Exception{try{run();}finally{pool.shutdownNow();}}
}
