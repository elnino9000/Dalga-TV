package app.dalgatv.izle;

import java.util.*;
import java.time.*;
import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

// An edition is a channel in one territory. Never match a bare name across countries.
final class BroadcastGuide {
 static final String FIRST="tr/beinsports1";
 static final String ODD="https://www.oddalerts.com/tv-guide";
 static final Locale TR=new Locale("tr");
 static final Map<String,String> countryNames=localizedCountries();
 static Map<String,String> localizedCountries(){
  Map<String,String> codes=new HashMap<>();
  for(String code:Locale.getISOCountries()){
   Locale place=new Locale("",code);
   codes.put(Feeds.norm(place.getDisplayCountry(TR)),code.toLowerCase(Locale.ROOT));
  }
  return codes;
 }
 static String iso(String name){
  String k=Feeds.norm(name);
  if(k.matches("uk|england|scotland|wales|northernireland"))return "gb";
  if(k.equals("republicofireland"))return "ie";
  if(k.equals("southkorea"))return "kr";
  if(k.equals("russia"))return "ru";
  if(k.equals("bosniaandherzegovina")||k.equals("bosniaherzegovina"))return "ba";
  if(k.equals("britishvirginislands"))return "vg";
  if(k.equals("czechrepublic"))return "cz";
  if(k.equals("palestine"))return "ps";
  if(k.equals("kosovo"))return "xk";
  if(k.equals("international"))return "int";
  if(k.equals("uae"))return "ae";
  if(k.length()==2&&Directory.countries.containsValue(k))return k;
  return Directory.countries.getOrDefault(k,countryNames.getOrDefault(k,""));
 }
 static String key(String name,String region){
  String cleaned=name.replace("+"," Plus ").replaceAll("(?i)\\s*\\((?:[0-9]{3,4}p|HD|FHD)\\)$","").trim();
  int tail=cleaned.lastIndexOf(' ');
  if(tail>2&&region.length()==2){
   String suffix=cleaned.substring(tail+1);
   if(region.equals(iso(suffix))&&(suffix.length()>2||suffix.equalsIgnoreCase(region)||suffix.equalsIgnoreCase("UK")))cleaned=cleaned.substring(0,tail);
  }
  // Move edition qualifiers past the number, never drop a number or tier.
  cleaned=cleaned.replaceAll("(?i)\\b(Premium|Extra|Max) +([0-9]{1,2})$","$2 $1");
  StationId id=StationId.parse(cleaned);
  if(id!=null&&!id.region.isEmpty()&&!id.region.equals(region))return "";
  String title=Directory.key(cleaned);
  if(region.equals("tr")){
   if(title.equals("ssport1"))title="ssport";
   if(title.equals("nowtv"))title="now";
  }
  if(region.equals("it")&&(title.equals("solocalcio")||title.equals("solocalcioitalia")))title="sportitaliasolocalcio";
  if(region.equals("il")){
   if(title.equals("sport5"))title="5sport";
   if(title.equals("sport5stars"))title="5stars";
  }
  return title.isEmpty()?"":region+"/"+title;
 }
 static class Channel {
  final String name,region,id;
  int nationalOrder=Integer.MAX_VALUE;
  boolean national(){return "tr".equals(region);}
  boolean inMenu(boolean nationalMenu){return nationalMenu==national();}
  final Map<String,String> deliveryOrigins=new HashMap<>();
  final Map<String,Integer> fpsHints=new HashMap<>();
  void inheritMenu(Channel from){
   fpsHints.putAll(from.fpsHints);deliveryOrigins.putAll(from.deliveryOrigins);
   nationalOrder=Math.min(nationalOrder,from.nationalOrder);
  }
  String territory(){
   if(!region.matches("[a-z]{2}"))return "🌐 "+country();
   int base=0x1f1e6-'a';
   return new StringBuilder().appendCodePoint(base+region.charAt(0))
    .appendCodePoint(base+region.charAt(1)).append(" ").append(country()).toString();
  }
  final Set<String> guides=new LinkedHashSet<>();
  final Map<String,Integer> urls=new LinkedHashMap<>();
  Channel(String n,String r){name=n;region=r;id=key(n,r);}
  String searchText(){
   String names=region.equals("gb")?" UK England İngiltere Birleşik Krallık":"";
   return name+" "+country()+" "+region+" "+new Locale("",region).getDisplayCountry(Locale.ENGLISH)+names;
  }
  String country(){return region.equals("int")?"Uluslararası":region.isEmpty()?"Bölge belirtilmedi":new Locale("",region).getDisplayCountry(TR);}
  void offer(String url,int hint){
   try{if(!NetworkPolicy.media(url).isEmpty()&&!NetworkPolicy.expired(url,System.currentTimeMillis()))urls.merge(url,hint,Math::max);}catch(Exception ignored){}
  }
 }
 static class Game {
  final Feeds.Match match;
  final Map<String,Channel> channels=new LinkedHashMap<>();
  final Channel backup=new Channel("Maça özel yayın","");
  Game(Feeds.Match m){match=m;}
  void add(String name,String country,String source){
   String r=iso(country);
   StationId parsed=StationId.parse(name);
   if(r.isEmpty()&&parsed!=null&&parsed.region.length()==2)r=parsed.region;
   final String edition=r;
   String k=key(name,r);
   if(k.isEmpty()||name.isEmpty()||name.length()>100||name.toLowerCase(Locale.ROOT).contains("radio"))return;
   channels.computeIfAbsent(k,x->new Channel(name,edition)).guides.add(source);
  }
  void station(String station,String source){
   String[] fields=station.split(" · ",2);
   add(fields[0],fields.length>1?fields[1]:"",source);
  }
  void attach(Map<String,Channel> pool){
   for(Channel c:channels.values()){
    if(c.region.isEmpty())continue;
    Channel known=pool.get(c.id);
    if(known!=null){c.urls.putAll(known.urls);c.inheritMenu(known);}
   }
   Set<String> names=new HashSet<>();
   for(Channel c:channels.values())if(!c.region.isEmpty())names.add(key(c.name,""));
   channels.values().removeIf(c->c.region.isEmpty()&&names.contains(c.id));
   for(Channel c:channels.values())backup.urls.keySet().removeAll(c.urls.keySet());
   if(!backup.urls.isEmpty())channels.put("event",backup);
  }
 }
 final List<Game> games=new ArrayList<>();
 final List<Feeds.Match> matches=new ArrayList<>();
 final Map<Feeds.Match,Game> lookup=new IdentityHashMap<>();
 final ScoreBoard.Index index=new ScoreBoard.Index();
 void add(Feeds.Match m){
  Game g=new Game(m);games.add(g);matches.add(m);lookup.put(m,g);index.register(m);
 }
 void odd(String html,long now){
  org.jsoup.nodes.Document doc=Jsoup.parse(html);
  for(Element chip:doc.select(".tvg-channels .tvg-chip[title]")){
   String title=chip.attr("title");int sep=title.lastIndexOf(": ");
   if(sep<1)continue;
   String name=title.substring(0,sep).trim();
   if(name.length()>100||Feeds.norm(name).contains("radio"))continue;
   for(String country:title.substring(sep+2).replaceFirst(" and [0-9]+ more$","").split(", *"))
    remember(name,iso(country));
  }
  for(Element row:doc.select(".tvg-row[data-row]")){
   if(row.hasClass("tvg-row--finished"))continue;
   String h=row.select(".tvg-team .tvg-row__link span:not(.tvg-sr)").first()!=null?
    row.select(".tvg-team .tvg-row__link span:not(.tvg-sr)").first().text():"";
   String a=row.select(".tvg-team > span[aria-hidden=true]").text();
   if(h.isEmpty()||a.isEmpty())continue;
   boolean live=row.hasClass("tvg-row--live");
   long time=0;
   if(!live)try{
    time=Instant.parse(row.select("time[datetime]").attr("datetime")).toEpochMilli();
    if(time<now-600000||time>now+86400000)continue;
   }catch(Exception invalid){continue;}
   Feeds.Match m=Feeds.lookup(matches,h,a,"",time);
   if(m==null){
    Feeds.Match lookupRow=new Feeds.Match();lookupRow.home=h;lookupRow.away=a;lookupRow.start=time;
    m=index.guide(lookupRow);
   }
   if(m==null){
    m=new Feeds.Match();m.home=h;m.away=a;m.start=time;m.league=row.select(".tvg-row__comp").text();
    m.time=row.select(".tvg-row__time").text();m.scheduled=!live;m.evidence.add("OddAlerts");
    add(m);
   }
   if(live&&m.scheduled){m.scheduled=false;m.time="CANLI";m.evidence.add("OddAlerts");}
   Game g=lookup.get(m);
   for(Element chip:row.select(".tvg-channels .tvg-chip")){
    String name=chip.children().select("span").first()==null?"":chip.children().select("span").first().text();
    String title=chip.attr("title");
    if(title.contains(": "))name=title.substring(0,title.lastIndexOf(": "));
    String regions=title.startsWith(name+":")?title.substring(name.length()+1):chip.select("small").text();
    for(String country:regions.replaceFirst(" and [0-9]+ more$","").split(", *"))g.add(name,country.trim(),"OddAlerts");
   }
  }
 }
 // A schedule can lag behind a live feed. Retain the guide's regional stations.
 Game liveRow(Feeds.Match row){
  Feeds.Match hit=index.guide(row);
  if(hit==null){add(row);return lookup.get(row);}
  if(hit.scheduled){
   hit.scheduled=false;hit.time=row.time;
   if(row.start>0)hit.start=row.start;
  }
  hit.evidence.addAll(row.evidence);
  return lookup.get(hit);
 }
 void report(String body,long now)throws Exception{
  long stamp=NetworkPolicy.stamp(body,now);
  if(stamp<=0||now-stamp>900000)return;
  JSONArray air=new JSONObject(body).optJSONArray("air");
  if(air!=null){
   Scout.air(matches,air,now);
   for(Game g:games)if("Futbol".equals(g.match.sport))for(String st:g.match.stations.keySet())g.station(st,"TV programı");
  }
  List<Feeds.Match> rows=new ArrayList<>();Feeds.world(rows,body,now);
  for(Feeds.Match row:rows){
   if(!"Futbol".equals(row.sport))continue;
   Game g=liveRow(row);
   for(String s:row.stations.keySet())g.station(s,"Yayın rehberi");
   // A measured station may only supplement the named regional edition.
   for(Map.Entry<String,String> e:row.checked.entrySet()){
    String u=e.getValue();int h=row.checkedSizes.getOrDefault(u,0);
    if(h<1080||!row.stationOnly.contains(u))continue;
    String[] fields=e.getKey().split(" · ");
    if(fields.length!=4)continue;
    String region=iso(fields[2]);
    if(region.isEmpty())continue;
    Channel c=g.channels.get(key(fields[1],region));
    if(c!=null)c.offer(u,h);
   }
   for(String url:row.checked.values())if(!row.stationOnly.contains(url)&&row.checkedSizes.getOrDefault(url,0)>=1080)
     g.backup.offer(url,row.checkedSizes.get(url));
  }
 }
 void regional(String[] spec,String html){
  List<Feeds.Match> copies=new ArrayList<>();
  for(Feeds.Match m:matches){Feeds.Match copy=m.copy();copy.stations.clear();copies.add(copy);}
  String region=iso(spec[1]);
  Scout.guide(copies,spec,html,label->remember(label,region));
  for(int i=0;i<games.size();i++)for(String s:copies.get(i).stations.keySet())games.get(i).station(s,spec[3]);
 }
 // Identity only. No signed URL or old event is promoted to current evidence.
 void seed(JSONArray rows){
  for(int i=0;i<rows.length();i++){
   JSONArray row=rows.optJSONArray(i);
   if(row!=null)remember(row.optString(0),row.optString(1));
  }
 }
 final Map<String,Channel> learned=new LinkedHashMap<>();
 void remember(String name,String region){
  if((region.length()==2||region.equals("int"))&&!name.isEmpty()&&!key(name,region).isEmpty())
   channel(learned,name,region);
 }
 final Map<String,Channel> broadcasters=new LinkedHashMap<>();
 final Map<String,Channel> liveStations=new LinkedHashMap<>();
 List<Channel> liveChannels(){
  List<Channel> active=new ArrayList<>(liveStations.values());
  for(Game g:games)if(!g.match.scheduled&&!g.backup.urls.isEmpty())active.add(g.backup);
  return active;
 }
 void connect(Map<String,Channel> pool){
  liveStations.clear();broadcasters.clear();
  remember("beIN SPORTS 1 TR","tr");
  Map<String,Game> owner=new HashMap<>();
  Set<String> ambiguous=new HashSet<>();
  for(Game g:games){
   g.attach(pool);
   for(Channel c:g.channels.values())if(c!=g.backup){
    Channel known=channel(broadcasters,c.name,c.region);
    known.guides.addAll(c.guides);
    known.urls.putAll(c.urls);known.inheritMenu(c);
   }
   if(g.match.scheduled||!g.match.live(System.currentTimeMillis()))continue;
   // A simulcast conflict prevents assigning the event. Keep the channel
   // itself accessible without making a claim about the current match.
   for(Channel c:g.channels.values())if(c!=g.backup&&!c.urls.isEmpty()){
    Channel station=channel(liveStations,c.name,c.region);
    station.guides.addAll(c.guides);station.urls.putAll(c.urls);
   }
   for(Channel c:g.channels.values())for(String url:c.urls.keySet()){
    Game first=owner.putIfAbsent(url,g);
    if(first!=null&&first!=g)ambiguous.add(url);
   }
  }
  for(Game g:games)if(!g.match.scheduled)for(Channel c:g.channels.values())c.urls.keySet().removeAll(ambiguous);
  for(Channel saved:learned.values()){
   Channel c=channel(broadcasters,saved.name,saved.region);
   Channel found=pool.get(c.id);
   if(found!=null){found.urls.forEach(c::offer);c.inheritMenu(found);}
  }
 }
 static Channel channel(Map<String,Channel> result,String name,String r){
  return result.computeIfAbsent(key(name,r),k->new Channel(name,r));
 }
 static void primary(Map<String,Channel> pool,String raw)throws Exception{
  JSONArray entries=new JSONObject(raw).getJSONArray("sources");
  Channel c=channel(pool,"beIN SPORTS 1 TR","tr");
  for(int i=0;i<entries.length();i++){
   JSONObject entry=entries.optJSONObject(i);
   if(entry==null||!entry.optString("region","tr").equalsIgnoreCase("tr"))continue;
   String url=entry.optString("url","");
   if(Feeds.validSport(url)){
    c.offer(url,entry.optInt("height"));
    String origin=entry.optString("deliveryOrigin","");
    if(c.urls.containsKey(url)&&!origin.isEmpty())c.deliveryOrigins.put(url,origin);
    int fps=entry.optInt("fps");
    if(c.urls.containsKey(url)&&fps>=10&&fps<=120)c.fpsHints.put(url,fps);
   }
  }
 }
 // The supplementary directory contains candidates, never measurements.
 static void primaryCandidates(Map<String,Channel> pool,String raw)throws JSONException{
  JSONObject entries=new JSONObject(raw).getJSONObject("candidates");
  for(Iterator<String> it=entries.keys();it.hasNext();){
   String url=it.next();
   if(Feeds.validSport(url)&&SportsDirectory.publicUrl(url))
    channel(pool,"beIN SPORTS 1 TR","tr").offer(url,0);
  }
 }
 // Older channel lists mix domestic and imported stations without country fields.
 static String edition(JSONObject row)throws JSONException{
  String explicit=iso(row.optString("country", ""));
  if(!explicit.isEmpty())return explicit;
  switch(Feeds.norm(row.getString("name"))){
   case "cbcsport":case "idmantv":return "az";
   case "sportitalia":case "acisporttv":return "it";
   case "teledeporte":case "teledeportertve":case "la1":case "realmadridtv":return "es";
   case "zdf":case "daserste":case "ard":case "morethansportstv":return "de";
   case "s4c":return "gb";
   case "cbsnews":case "livenowfromfox":case "cbssportsgolazonetwork":
   case "tennischannel2":case "floracing":return "us";
   case "france24english":return "fr";
   case "tabantv":case "barantv":case "aflaktv":case "khozestantv":return "ir";
   case "vtv6":return "vn";
   case "aliraqiasport":return "iq";
   case "jordansport":return "jo";
   case "ktvsport":return "kw";
   case "nbaantenaplay":return "ro";
   case "tycsports":return "ar";
   case "reuterstv":case "travelxp":case "moviesphere":case "moviemusicbystingray":return "int";
   case "brt1":return "";
   default:return row.optString("category","").matches("International|Dünya Spor")?"int":"tr";
  }
 }
 static void domestic(Map<String,Channel> pool,String raw)throws Exception{
  JSONArray list=new JSONArray(raw);
  for(int i=0;i<list.length();i++){
   JSONObject row=list.getJSONObject(i);String name=row.getString("name");
   String region=edition(row);
   if(key(name,region).isEmpty())continue;
   Channel c=channel(pool,name,region);
   String category=row.optString("category","");
   if(region.equals("tr")&&category.matches("Genel|Haber|Müzik|Kültür|Dizi ve film|Çocuk|İnanç|Ekonomi|Yaşam|Spor")&&!FIRST.equals(c.id)){
    c.nationalOrder=Math.min(c.nationalOrder,i);
   }
   JSONArray urls=row.getJSONArray("urls"),h=row.optJSONArray("heights");
   for(int j=0;j<urls.length();j++)c.offer(urls.getString(j),h==null?0:h.optInt(j));
  }
 }
 // Only materialize exact regional matches from the worldwide directory.
 static final java.util.regex.Pattern BACKUP=java.util.regex.Pattern.compile("(?i)\\btvg-backup(?:[-_]?[0-9]+)?\\s*=\\s*[\"']([^\"']+)[\"']");
 static final java.util.regex.Pattern GROUP_TITLE=java.util.regex.Pattern.compile("(?i)\\bgroup-title\\s*=\\s*[\"']([^\"']+)[\"']");
 static final java.util.regex.Pattern TVG_NAME=java.util.regex.Pattern.compile("(?i)\\btvg-name\\s*=\\s*[\"']([^\"']+)[\"']");
 static Collection<String> withPrimary(String primary,Set<String> mirrors){
  if(mirrors.isEmpty())return Collections.singletonList(primary);
  List<String> addresses=new ArrayList<>();
  addresses.add(primary);addresses.addAll(mirrors);
  return addresses;
 }
 void extend(Map<String,Channel> pool,String body){
  extend(pool,body,null);
 }
 void extend(Map<String,Channel> pool,String body,SportsDirectory sports){
  Set<String> wanted=new HashSet<>(learned.keySet());
  for(Game g:games)wanted.addAll(g.channels.keySet());
  if(wanted.isEmpty()&&sports==null)return;
  String label="",region="",id="",group="",tvgName="";int advertised=0;
  Set<String> mirrors=new LinkedHashSet<>();
  for(String line:body.split("\n")){
   line=line.trim();
   if(line.startsWith("#EXTINF:")){
    java.util.regex.Matcher displayName=TVG_NAME.matcher(line);
    tvgName=displayName.find()?displayName.group(1).trim():"";
    java.util.regex.Matcher category=GROUP_TITLE.matcher(line);
    group=category.find()?category.group(1).trim():"";
    java.util.regex.Matcher alt=BACKUP.matcher(line);
    mirrors.clear();
    while(alt.find()){
     String url=alt.group(1).trim();
     if(Feeds.validSport(url)&&SportsDirectory.publicUrl(url))mirrors.add(url);
    }
    advertised=Scout.hint(line.substring(line.lastIndexOf(',')+1));
    id=Directory.channelId(line);
    java.util.regex.Matcher m=Directory.ID.matcher(id);
    region=m.matches()?m.group(2):"";
    java.util.regex.Matcher country=Directory.COUNTRY.matcher(line);
    if(region.isEmpty()&&country.find())region=iso(country.group(1));
    if(region.equals("uk"))region="gb";
    if(id.contains("@")){
     String feed=id.substring(id.indexOf('@')+1);
     if(!feed.matches("sd|hd|fhd|uhd|4k|default|main|english"))region=iso(feed);
    }
    label=Directory.PAREN.matcher(line.substring(line.lastIndexOf(',')+1)).replaceAll("").replaceAll("[Ⓐ-Ⓩ]+$","").trim();
    if(label.isEmpty())label=tvgName;
   }else if(line.startsWith("#EXTVLCOPT")||line.startsWith("#KODIPROP"))label="";
   else if(!line.startsWith("#")&&!line.isEmpty()){
    if(label.isEmpty())continue;
    String primary=line;
    // Apply the same station/edition checks to every mirror, including TVG IDs.
    mirrors.remove(primary);
    for(String address:withPrimary(primary,mirrors)){
     line=address;
     int hint=primary.equals(line)?advertised:0;
     // A label may carry the edition even when tvg-country is absent.
     if(!label.isEmpty()&&(region.isEmpty()||region.equals("tr"))&&
       (label.toLowerCase(Locale.ROOT).contains("bein")||region.equals("tr")||label.contains("🇹🇷"))){
      if(StationId.trOne(label,region.equals("tr"))&&
        (tvgName.isEmpty()||StationId.parse(tvgName)==null||StationId.trOne(tvgName,true))){
       Channel first=channel(pool,"beIN SPORTS 1 TR","tr");
       if(SportsDirectory.publicUrl(line))first.offer(line,hint);
       continue;
      }
     }
     if(sports!=null&&!label.isEmpty()){
      String[] parts=id.split("@",2);
      if(!sports.names.containsKey(parts[0])){
       String bareId=Directory.ID.matcher(parts[0]).matches()?parts[0].substring(0,parts[0].lastIndexOf('.')):parts[0];
       if(sports.target(pool,label,region,group,line,hint,"")||
         sports.target(pool,tvgName,region,group,line,hint,"")||
         sports.target(pool,bareId,region,group,line,hint,"")){
         continue;
       }
       sports.addLabel(pool,label,region,group,line,hint);
      }
      else sports.add(pool,parts[0],parts.length>1?parts[1]:"",label,line,hint+"p");
     }
     if(!label.isEmpty()&&!region.isEmpty()&&wanted.contains(key(label,region))){
      Channel matched=channel(pool,label,region);
      matched.offer(line,hint);
     }
    }
    label="";
   }
  }
 }
 // Resolve a stable TVG identifier as well as the display title. Only unique
 // aliases from the corresponding country may contribute an address.
 void editions(Map<String,Channel> pool,String m3u,String raw)throws Exception{
  Set<String> wanted=new HashSet<>(learned.keySet());
  for(Game g:games)for(Channel c:g.channels.values())if(!c.region.isEmpty())wanted.add(c.id);
  Map<String,String> ids=new HashMap<>();
  Set<String> collisions=new HashSet<>();
  JSONArray records=new JSONArray(raw);
  for(int i=0;i<records.length();i++){
   JSONArray row=records.getJSONArray(i);
   String tvg=row.getString(0).toLowerCase(Locale.ROOT);
   int pos=tvg.lastIndexOf('.');
   if(pos<1)continue;
   String territory=iso(tvg.substring(pos+1));
   for(int j=1;j<row.length();j++){
    String name=key(row.getString(j),territory);
    if(!wanted.contains(name))continue;
    String existing=ids.putIfAbsent(name,tvg);
    if(existing!=null&&!existing.equals(tvg))collisions.add(name);
   }
  }
  Map<String,Set<String>> keys=new HashMap<>();
  ids.forEach((name,tvg)->{if(!collisions.contains(name))keys.computeIfAbsent(tvg,x->new HashSet<>()).add(name);});
  Map<String,Channel> hits=new HashMap<>();
  for(Game g:games)for(Channel c:g.channels.values())if(ids.containsKey(c.id)&&!collisions.contains(c.id))
   hits.put(c.id,channel(pool,c.name,c.region));
  for(Channel c:learned.values())if(ids.containsKey(c.id)&&!collisions.contains(c.id))
   hits.putIfAbsent(c.id,channel(pool,c.name,c.region));
  Set<String> selected=Collections.emptySet();int hint=0;
  for(String line:m3u.split("\n")){
   line=line.trim();
   if(line.startsWith("#EXTINF:")){
    String[] parts=Directory.channelId(line).split("@",2);
    selected=parts.length>1&&!parts[1].matches("sd|hd|fhd|uhd|4k")?Collections.emptySet():keys.getOrDefault(parts[0],Collections.emptySet());
    if(!selected.isEmpty())hint=Scout.hint(line.substring(line.lastIndexOf(',')+1));
   }else if(line.startsWith("#EXTVLCOPT")||line.startsWith("#KODIPROP"))selected=Collections.emptySet();
   else if(!line.isEmpty()&&!line.startsWith("#")){
    for(String id:selected)hits.get(id).offer(line,hint);
    selected=Collections.emptySet();
   }
  }
 }
 static void playlist(Map<String,Channel> pool,String body){
  Directory dir=new Directory();dir.parse(body);
  for(List<Directory.Entry> entries:dir.map.values())for(Directory.Entry e:entries){
   if(e.iso.isEmpty()||e.fixture!=null||key(e.label,e.iso).isEmpty())continue;
   channel(pool,e.label,e.iso).offer(e.url,e.height);
  }
 }
}
