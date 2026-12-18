package app.dalgatv.izle;

import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import java.util.*;
import java.time.*;
import java.util.regex.*;

final class Scout {
 static final String CONFIG=Feeds.WORLD.replace("live.json","assets/sources.json");
 static final String FOOT="https://www.footlive.com/";
 static final String RULE="https://[A-Za-z0-9.-]+[.][a-zA-Z]{2,}/[a-zA-Z0-9._/-]*";
 final Map<String,String[]> guides=new LinkedHashMap<>();
 final List<String> catalogs=new ArrayList<>();
 String scores=FOOT;
 Scout(String text)throws Exception{
  JSONObject obj=new JSONObject(text);
  String url=obj.optString("scores");
  if(url.matches(RULE))scores=url;
  JSONArray g=obj.getJSONArray("guides"),c=obj.getJSONArray("catalogs");
  for(int i=0;i<Math.min(24,g.length());i++){
   JSONArray fields=g.getJSONArray(i);
   if(fields.getString(2).matches(RULE))guides.put(fields.getString(2),new String[]{fields.getString(0),fields.getString(1)});
  }
  for(int i=0;i<Math.min(12,c.length());i++)if(c.getString(i).matches(RULE))catalogs.add(c.getString(i));
  if(catalogs.isEmpty())throw new IllegalArgumentException();
 }
 static String dated(long now,int offset){
  return Feeds.TV+"/schedules/"+Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate().plusDays(offset)+"/";
 }
 static void foot(List<Feeds.Match> games,String html,long now){
  String country="",league="Futbol";
  for(Element e:Jsoup.parse(html).select(".compTitle a.compLink, .feedGame[data-date][data-team1][data-team2]")){
   if(e.hasClass("compLink")){
    String[] path=e.attr("href").split("/");
    country=path.length>=3?path[2]:"";league=e.text();continue;
   }
   if(!e.attr("data-status").matches("1T|2T|HT|ET|1ET|2ET|LIVE|1H|2H"))continue;
   if(!e.attr("data-date").matches("[0-9]{10}"))continue;
   long start=Long.parseLong(e.attr("data-date"))*1000;
   if(start>now+60000||now-start>11400000)continue;
   String a=e.attr("data-team1"),b=e.attr("data-team2");
   if(a.isEmpty()||b.isEmpty())continue;
   Feeds.Match old=Feeds.lookup(games,a,b,"",start);
   if(old!=null){old.alias(a,b);continue;}
   Feeds.Match m=new Feeds.Match();m.home=a;m.away=b;m.league=league;m.country=country;m.start=start;
   m.time=e.attr("data-minute").isEmpty()?e.attr("data-status"):e.attr("data-minute")+"′";
   m.score=e.attr("data-score1")+" : "+e.attr("data-score2");games.add(m);
  }
 }
 static int guide(List<Feeds.Match> games,String[] spec,String html){
  if(games.isEmpty()||html.isEmpty())return 0;
  String mode=spec[0],region=spec[1],selector;
  switch(mode){
   case "es":selector="tr:has(td.local)";break;
   case "nordic":selector=".event-rt";break;
   case "uk":selector="tr:has(td.fixture-details)";break;
   case "fixtures":selector=".fixture-group .fixture";break;
   default:return 0;
  }
  Map<String,List<Feeds.Match>> byHome=new HashMap<>();
  for(Feeds.Match game:games){
   byHome.computeIfAbsent(Feeds.team(game.home),x->new ArrayList<>()).add(game);
   for(String key:game.left)byHome.computeIfAbsent(Feeds.team(key),x->new ArrayList<>()).add(game);
  }
  int n=0;
  for(Element row:Jsoup.parse(html).select(selector)){
   String[] teams;String field;String attr="";long kickoff=0;
   switch(mode){
    case "es":
     teams=new String[]{row.select("td.local").text(),row.select("td.visitante").text()};
     field=".listaCanales li";attr="title";
     try{
      String zone=region.equals("Mexico")?"America/Mexico_City":region.equals("Chile")?"America/Santiago":
        region.equals("Colombia")?"America/Bogota":region.equals("Peru")?"America/Lima":"Europe/Madrid";
      String date=row.select("[itemprop=startDate]").attr("content").substring(0,10);
      kickoff=LocalDateTime.parse(date+"T"+row.select(".hora").text()).atZone(ZoneId.of(zone)).toInstant().toEpochMilli();
     }catch(Exception ignored){}
     break;
    case "nordic":
     teams=row.select(".rt-teams__line").text().split(" [–-] ",2);field=".match-details-channel-rt";attr="alt";break;
    case "uk":
     teams=row.select(".fixture-details .fixture").text().split(" v ",2);field=".channel-details .sr-only";
     try{kickoff=Instant.parse(row.select("time[datetime]").attr("datetime")).toEpochMilli();}catch(Exception ignored){}
     break;
    default:
     teams=row.select(".fixture__teams").text().split(" v ",2);field=".channel-pill";
     try{
      String date=row.closest(".fixture-group").select(".anchor a[id]").attr("id");
      kickoff=LocalDateTime.parse(date+" "+row.select(".fixture__time").text(),java.time.format.DateTimeFormatter.ofPattern("yyyyMMMdd HH:mm",Locale.ENGLISH)).atZone(ZoneId.of("Europe/London")).toInstant().toEpochMilli();
     }catch(Exception ignored){}
   }
   if(teams.length!=2)continue;
   List<Feeds.Match> subset=byHome.get(Feeds.team(teams[0]));
   if(subset==null)continue;
   Feeds.Match m=Feeds.lookup(subset,teams[0],teams[1],"",kickoff);
   if(m==null)continue;
   for(Element channel:row.select(field)){
    String label=(attr.isEmpty()?channel.text():channel.attr(attr)).replaceFirst("[:(].*$","").trim();
    if(label.isEmpty()||label.length()>65||Feeds.norm(label).matches(".*(youtube|stake|bet365|espn).*"))continue;
    if(m.stations.putIfAbsent(label+" · "+region,"")==null)n++;
   }
  }
  return n;
 }
 static final Pattern SIZE=Pattern.compile("(?i)(2160|1440|1080|720|576|540|480|360)p\\b");
 static int height(String label){
  Matcher m=SIZE.matcher(label);return m.find()?Integer.parseInt(m.group(1)):0;
 }
 static final Pattern RATE=Pattern.compile("([0-9]{3,5})kbps");
 static int rate(String label){
  Matcher m=RATE.matcher(label);return m.find()?Integer.parseInt(m.group(1)):0;
 }
 static boolean local(String label){
  return label.contains(" · TR · ")||label.contains(" · TR ")||Feeds.norm(label).matches(".*(turkce|turkish|турецкий).*");
 }
 static LinkedHashMap<String,String> order(Map<String,String> opts,Set<String> domestic){
  List<String> labels=new ArrayList<>(opts.keySet());
  labels.sort(Comparator.<String>comparingInt(k->local(k)||domestic.contains(opts.get(k))?0:1)
    .thenComparingInt(k->-height(k)).thenComparingInt(k->-rate(k)).thenComparingInt(k->k.startsWith("▶ Listem")?0:1));
  LinkedHashMap<String,String> ordered=new LinkedHashMap<>();
  Set<String> seen=new HashSet<>();
  for(String k:labels)if(seen.add(opts.get(k)))ordered.put(k,opts.get(k));
  return ordered;
 }
}
