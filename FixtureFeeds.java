package app.dalgatv.izle;

import java.net.URI;
import java.time.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

// Match-specific playlists are short-lived. Never persist or log their URLs.
final class FixtureFeeds {
 static final Pattern TIME=Pattern.compile("\\[(\\d{1,2})/(\\d{1,2}) (\\d{1,2}):(\\d{2}) (WIB|UTC|GMT)\\]");
 static final Pattern REJECT=Pattern.compile("(?iu)\\b(?:replay|highlights|tekrar|özet|basketball|hockey|efootball|futsal|women|ladies|feminina|sub[ -]?\\d{2}|u[ -]?\\d{2})\\b");
 static final Pattern SPLIT=Pattern.compile("(?iu)\\s+(?:versus|vs?\\.?|x|[-–—])\\s+");
 static final class Item {
  final String home,away,url;
  final long start;
  Item(String a,String b,String link,long time){home=a;away=b;url=link;start=time;}
  boolean matches(Feeds.Match m){
   if(start>0&&m.start>0&&Math.abs(start-m.start)>600000)return false;
   if(pair(m,home,away)||pair(m,away,home))return true;
   return start>0&&m.start>0&&(Feeds.same(m.home,home)&&TeamNames.similar(m.away,away)
     ||Feeds.same(m.away,away)&&TeamNames.similar(m.home,home));
  }
  static boolean pair(Feeds.Match m,String a,String b){
   return m.pair(a,b)||Scout.equivalent(a,m.home,m.country)&&Scout.equivalent(b,m.away,m.country);
  }
 }
 static long kickoff(Matcher t,long now){
  ZoneId zone=ZoneId.of(t.group(5).equals("WIB")?"Asia/Jakarta":"UTC");
  int year=Instant.ofEpochMilli(now).atZone(zone).getYear();
  for(int y=year-1;y<=year+1;y++)try{
   long stamp=ZonedDateTime.of(y,Integer.parseInt(t.group(2)),Integer.parseInt(t.group(1)),
     Integer.parseInt(t.group(3)),Integer.parseInt(t.group(4)),0,0,zone).toInstant().toEpochMilli();
   if(now-stamp>=-300000&&now-stamp<=14400000)return stamp;
  }catch(DateTimeException bad){}
  return -1;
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
   long start=t.find()?kickoff(t,now):0;
   if(start<0)continue;
   label=label.replaceFirst("^[^\\p{L}\\p{N}\\[]*","").replaceFirst("^(?:\\[[^\\]]+\\]\\s*)+","")
     .split("\\s+\\|",2)[0].replaceFirst("(?i)(?:\\s+\\([^)]*\\))+$","").trim();
   String[] sides=SPLIT.split(label);
   if(sides.length!=2)continue;
   String away=sides[1].replaceFirst(" +[1-9]$","").trim();
   if(Feeds.norm(sides[0]).length()<2||Feeds.norm(away).length()<2)continue;
   rows.add(new Item(sides[0],away,line,start));
   if(rows.size()>=600)break;
  }
  return rows;
 }
 static Map<String,List<Item>> index(List<Item> rows){
  Map<String,List<Item>> result=new HashMap<>();
  for(Item row:rows)for(String team:new String[]{row.home,row.away}){
   for(String key:new HashSet<>(Arrays.asList(Feeds.team(team),TeamNames.key(team),TeamNames.simplified(team),Feeds.norm(team))))
    if(key.length()>=2)result.computeIfAbsent(key,k->new ArrayList<>()).add(row);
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
  for(Map<String,List<Item>> catalog:catalogs){
   for(String key:keys){
    for(Item row:catalog.getOrDefault(key,Collections.emptyList())){
     if(found.contains(row.url)||!row.matches(game))continue;
     found.add(row.url);out.put("▶ Maç yayını · "+(++n),row.url);
     if(n>=18)return;
    }
   }
  }
 }
}
