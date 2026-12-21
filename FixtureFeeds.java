package app.dalgatv.izle;

import java.net.URI;
import java.time.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

// Match-specific playlists are short-lived. Never persist or log their URLs.
final class FixtureFeeds {
 static final Pattern TIME=Pattern.compile("(?i)\\[(\\d{1,2})/(\\d{1,2}) +(\\d{1,2}[:.]\\d{2}(?: *[AP]M)?) +([^\\]]{1,48})\\]");
 static final Pattern REJECT=Pattern.compile("(?iu)\\b(?:replay|highlights|tekrar|özet|basketball|hockey|efootball|futsal|women|ladies|feminina|sub[ -]?\\d{2}|u[ -]?\\d{2})\\b");
 static final Pattern TVG=Pattern.compile("(?i)\\btvg-name=\"([^\"]{1,240})\"");
 static final Pattern PREFIX=Pattern.compile("^(?:[^\\p{L}\\p{N}\\[]|\\[[^\\]]+\\]|(?:\\d{1,2}/\\d{1,2} +)?\\d{1,2}:\\d{2} +)+");
 static String clean(String label){
  return PREFIX.matcher(label).replaceFirst("").split("\\s+\\|",2)[0]
   .replaceFirst("\\s+(?:\\([^)]*\\)\\s*)+$","").trim();
 }
 static String signature(String url){
  try{
   byte[] bytes=java.security.MessageDigest.getInstance("SHA-256").digest(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   StringBuilder key=new StringBuilder();
   for(byte b:bytes)key.append(Character.forDigit((b>>4)&15,16)).append(Character.forDigit(b&15,16));
   return key.toString();
  }catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
 }
 static final class Item {
  final String home,away,url;
  final long[] times;
  final MatchNames profile;
  Item(String a,String b,String link,long[] starts){home=a;away=b;url=link;times=starts;profile=new MatchNames(a,b);}
  // Some timed listings omit a trailing city, institution or sponsor on both sides.
  // Require two whole distinctive words per shortened side and a close kick-off.
  static boolean prefix(MatchNames.Side full,MatchNames.Side shortName){
   if(MatchNames.anchor(full,shortName))return true;
   if(!full.category.equals(shortName.category)||!full.digits.equals(shortName.digits)
      ||shortName.words.length<2||shortName.parts.isEmpty()||shortName.full.length()<9
      ||full.words.length<=shortName.words.length)return false;
   for(int i=0;i<shortName.words.length;i++)if(!full.words[i].equals(shortName.words[i]))return false;
   return true;
  }
  boolean matches(Feeds.Match m){
   if(!Kickoff.matches(times,m.start))return false;
   MatchNames names=m.names();
   if(names.broadcast(profile))return true;
   if(m.start<=0||times.length!=1||times[0]<=0||Math.abs(m.start-times[0])>120000)return false;
   boolean direct=prefix(names.home,profile.home)&&prefix(names.away,profile.away);
   boolean reverse=prefix(names.home,profile.away)&&prefix(names.away,profile.home);
   return direct!=reverse;
  }
 }
 static long[] kickoff(Matcher t,long now){
  ZoneId zone;
  try{zone=Kickoff.zone(t.group(4));}catch(DateTimeException bad){return Kickoff.INVALID;}
  int year=Instant.ofEpochMilli(now).atZone(zone).getYear();
  List<Long> stamps=new ArrayList<>();
  for(int y=year-1;y<=year+1;y++)try{
   LocalDate day=LocalDate.of(y,Integer.parseInt(t.group(2)),Integer.parseInt(t.group(1)));
   for(long stamp:Kickoff.local(day.atTime(Kickoff.clock(t.group(3))),zone))
    if(now-stamp>=-300000&&now-stamp<=14400000)stamps.add(stamp);
  }catch(DateTimeException bad){}
  long[] result=new long[stamps.size()];
  for(int i=0;i<result.length;i++)result[i]=stamps.get(i);
  return result;
 }
 static List<Item> parse(String body,Set<String> hosts,long now){
  List<Item> rows=new ArrayList<>();
  String title="",alternate="";
  for(String raw:body.split("\\r?\\n")){
   String line=raw.trim();
   if(line.startsWith("#EXTINF:")){
    Matcher tag=TVG.matcher(line);
    alternate=tag.find()?tag.group(1):"";
    title=line.indexOf(',')<0?"":line.substring(line.lastIndexOf(',')+1).trim();
    continue;
   }
   if(line.startsWith("#KODIPROP"))title=alternate="";
   if(line.startsWith("#")||line.isEmpty()||title.isEmpty()&&alternate.isEmpty())continue;
   String label=title,alt=alternate;title=alternate="";
   if(label.length()>240||line.length()>2048||REJECT.matcher(label).find()||REJECT.matcher(alt).find()||NetworkPolicy.expired(line,now))continue;
   URI uri;
   try{uri=URI.create(line);}catch(IllegalArgumentException bad){continue;}
   if(uri.getHost()==null||!hosts.contains(uri.getHost().toLowerCase(Locale.ROOT))||
      NetworkPolicy.media(line).isEmpty())continue;
   try{if(!Feeds.normalPort(uri.toURL()))continue;}catch(Exception bad){continue;}
   Matcher t=TIME.matcher(label);
   long[] start=t.find()?kickoff(t,now):Kickoff.UNKNOWN;
   if(start.length==0)continue;
   String[] sides=MatchNames.split(clean(label));
   if(sides==null&&!alt.isEmpty())sides=MatchNames.split(clean(alt));
   if(sides==null)sides=MatchNames.slug(line);
   if(sides==null)continue;
   String away=sides[1].replaceFirst(" +[1-9]$","").trim();
   if(Feeds.norm(sides[0]).length()<2||Feeds.norm(away).length()<2)continue;
   rows.add(new Item(sides[0],away,line,start));
  }
  return rows;
 }
 static Map<String,List<Item>> index(List<Item> rows){
  Map<String,List<Item>> result=new HashMap<>();
  for(Item row:rows){
   Set<String> keys=new LinkedHashSet<>();
   row.profile.index(keys);
   for(String key:keys)if(key.length()>=2)result.computeIfAbsent(key,k->new ArrayList<>()).add(row);
  }
  return result;
 }
 static void append(Feeds.Match game,Collection<Map<String,List<Item>>> catalogs,Map<String,String> out,long now){
  append(game,catalogs,out,now,Collections.emptyMap());
 }
 static void append(Feeds.Match game,Collection<Map<String,List<Item>>> catalogs,Map<String,String> out,long now,Map<String,Integer> hints){
  if(!game.live(now)||!"Futbol".equals(game.sport))return;
  int n=0;
  Set<String> found=new HashSet<>(out.values());
  Set<String> keys=new LinkedHashSet<>(game.left);keys.addAll(game.right);
  for(String team:new String[]{game.home,game.away}){
   keys.add(Feeds.team(team));keys.add(TeamNames.key(team));keys.add(TeamNames.simplified(team));keys.add(Feeds.norm(team));
  }
  game.names().index(keys);
  Set<Item> considered=new HashSet<>();
  List<Item> missed=new ArrayList<>();
  Map<String,MatchNames> confirmed=new LinkedHashMap<>();
  for(Map<String,List<Item>> catalog:catalogs){
   for(String key:keys){
    for(Item row:catalog.getOrDefault(key,Collections.emptyList())){
     if(!considered.add(row)||!Kickoff.matches(row.times,game.start))continue;
     if(!row.matches(game)){missed.add(row);continue;}
     if(!row.profile.home.parts.isEmpty()&&!row.profile.away.parts.isEmpty()&&
         row.profile.home.full.length()+row.profile.away.full.length()>
         game.names().home.full.length()+game.names().away.full.length())
      confirmed.putIfAbsent(row.profile.home.full+"|"+row.profile.away.full,row.profile);
     if(!found.add(row.url))continue;
     String label;
     int height=hints.isEmpty()?0:hints.getOrDefault(signature(row.url),0);
     do{label="▶ "+(height>=1080?height+"p · ":"")+"Maç yayını · "+(++n);}while(out.containsKey(label));
     out.put(label,row.url);
    }
   }
  }
  // One extra pass only. A longer form confirmed against the fixture can
  // support a dotted abbreviation. Never chain matches or persist aliases.
  if(confirmed.size()==1){
   MatchNames full=confirmed.values().iterator().next();
   for(Item row:missed){
    if(found.contains(row.url)||!full.broadcast(row.profile))continue;
    boolean aligned=MatchNames.anchor(full.home,row.profile.home)||MatchNames.anchor(full.away,row.profile.away)
      ||MatchNames.anchor(full.home,row.profile.away)||MatchNames.anchor(full.away,row.profile.home);
    if(!aligned||!(row.home.contains(".")||row.away.contains(".")))continue;
    found.add(row.url);
    String label;
    int height=hints.isEmpty()?0:hints.getOrDefault(signature(row.url),0);
    do{label="▶ "+(height>=1080?height+"p · ":"")+"Maç yayını · "+(++n);}while(out.containsKey(label));
    out.put(label,row.url);
   }
  }
 }
}
