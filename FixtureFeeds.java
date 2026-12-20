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
 static final class Item {
  final String home,away,url;
  final long[] times;
  final MatchNames profile;
  Item(String a,String b,String link,long[] starts){home=a;away=b;url=link;times=starts;profile=new MatchNames(a,b);}
  boolean matches(Feeds.Match m){
   if(!Kickoff.matches(times,m.start))return false;
   return m.names().broadcast(profile);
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
  String title="";
  for(String raw:body.split("\\r?\\n")){
   String line=raw.trim();
   if(line.startsWith("#EXTINF:")){
    title=line.indexOf(',')<0?"":line.substring(line.lastIndexOf(',')+1).trim();
    continue;
   }
   if(line.startsWith("#KODIPROP"))title="";
   if(line.startsWith("#")||line.isEmpty()||title.isEmpty())continue;
   String label=title;title="";
   if(label.length()>240||line.length()>2048||REJECT.matcher(label).find())continue;
   URI uri;
   try{uri=URI.create(line);}catch(IllegalArgumentException bad){continue;}
   if(uri.getHost()==null||!hosts.contains(uri.getHost().toLowerCase(Locale.ROOT))||
      NetworkPolicy.media(line).isEmpty())continue;
   try{if(!Feeds.normalPort(uri.toURL()))continue;}catch(Exception bad){continue;}
   Matcher t=TIME.matcher(label);
   long[] start=t.find()?kickoff(t,now):Kickoff.UNKNOWN;
   if(start.length==0)continue;
   label=label.replaceFirst("^[^\\p{L}\\p{N}\\[]*","").replaceFirst("^(?:\\[[^\\]]+\\]\\s*)+","")
     .split("\\s+\\|",2)[0].replaceFirst("(?i)(?:\\s+\\([^)]*\\))+$","").trim();
   String[] sides=MatchNames.split(label);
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
     do{label="▶ Maç yayını · "+(++n);}while(out.containsKey(label));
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
    do{label="▶ Maç yayını · "+(++n);}while(out.containsKey(label));
    out.put(label,row.url);
   }
  }
 }
}
