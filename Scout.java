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
 final Map<String,Set<String>> fixtures=new LinkedHashMap<>();
 final List<String> catalogs=new ArrayList<>();
 String scores=FOOT;
 Scout(String text)throws Exception{
  JSONObject obj=new JSONObject(text);
  JSONObject live=obj.optJSONObject("fixtures");
  if(live!=null)for(Iterator<String> it=live.keys();it.hasNext()&&fixtures.size()<12;){
   String feed=it.next();
   if(!feed.matches(RULE)||!feed.startsWith("https://raw.githubusercontent.com/"))continue;
   JSONArray names=live.optJSONArray(feed);if(names==null)continue;
   Set<String> domains=new HashSet<>();
   for(int i=0;i<Math.min(60,names.length());i++){
    String host=names.optString(i);
    if(host.matches("[a-z0-9.-]+[.][a-z]{2,}")&&!host.endsWith(".local"))domains.add(host);
   }
   if(!domains.isEmpty())fixtures.put(feed,domains);
  }
  String url=obj.optString("scores");
  if(url.matches(RULE))scores=url;
  JSONArray g=obj.getJSONArray("guides"),c=obj.getJSONArray("catalogs");
  for(int i=0;i<Math.min(24,g.length());i++){
   JSONArray fields=g.getJSONArray(i);
   if(fields.getString(2).matches(RULE))guides.put(fields.getString(2),new String[]{fields.getString(0),fields.getString(1),fields.optString(3,"")});
  }
  for(int i=0;i<Math.min(32,c.length());i++)if(c.getString(i).matches(RULE))catalogs.add(c.getString(i));
  if(catalogs.isEmpty())throw new IllegalArgumentException();
 }
 static String dated(long now,int offset){
  return Feeds.TV+"/schedules/"+Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate().plusDays(offset)+"/";
 }
 static final String SCORES="https://prod-public-api.livescore.com/v1/api/app/live/soccer/0";
 static final String FLASH="https://www.flashscore.mobi/?d=0&s=2";
 static final String STATS="https://www.soccerstats247.com/";
 static String countryKey(String s){
  String n=Feeds.norm(s);
  if(n.matches("trinidad(and)?(tobago|togabo)"))return "trinidadandtobago";
  if(n.equals("holland"))return "netherlands";
  if(n.matches("turkiye|turkey"))return "turkey";
  return n;
 }
 static String teamKey(String team,String country){
  String k=Feeds.team(team);
  String region=countryKey(country);
  if(region.equals("turkey")){
   if(k.matches("aliaga(bldspor|futbol)?"))return "aliaga";
   if(k.matches("corluspor(1947)?"))return "corluspor";
   if(k.matches("altay(izmir)?"))return "altay";
   if(k.matches("etimesgut(belediyespor)?"))return "etimesgut";
   if(k.matches("adana(1954|01)?(fk)?"))return "adana01";
  }
  // Scope local club abbreviations by country. Keep reserve teams separate.
  if(region.equals("england")){
   if(k.matches("(norwich|stoke|lincoln)(city)?"))return k.replaceFirst("city$","");
   if(k.matches("derby(county)?"))return "derby";
  }
  if(region.equals("belgium")){
   if(k.matches("(fcv)?dender(eh)?"))return "dender";
   if(k.matches("(kas)?eupen"))return "eupen";
   if(k.matches("(sk)?beveren"))return "beveren";
   if(k.matches("(kv)?(mechelen|malines)"))return "mechelen";
   if(k.matches("jonggent|gent(ii|u23)"))return "gentu23";
   if(k.matches("(r?fc)?liege"))return "rfcliege";
  }
  if(region.equals("netherlands")){
   if(k.matches("(vvv)?venlo"))return "vvvvenlo";
   if(k.matches("jong(fc)?utrecht|utrechtii"))return "jongutrecht";
   if(k.matches("az(alkmaar)?"))return "azalkmaar";
  }
  if(region.equals("spain")){
   if(k.matches("(ad)?ceuta(fc)?"))return "ceuta";
   if(k.matches("(sd)?eibar"))return "eibar";
   if(k.matches("(rcd)?espanyol"))return "espanyol";
  }
  if(region.equals("spain")&&k.matches("racing(santander)?"))return "racingsantander";
  if(region.equals("trinidadandtobago")){
   if(k.matches("(fc)?phoenix(1976)?|1976phoenix(fc)?"))return "1976phoenixfc";
   if(k.matches("lah(o|u)[pr]quetta(rangers)?(fc)?|stannsrangers(fc)?"))return "lahorquettarangers";
   if(k.matches("(trinidadtobago)?police(fc)?"))return "police";
   if(k.matches("qpcc(fc)?|queensparkcricketclub(fc)?"))return "qpcc";
   if(k.matches("cunupia(fc)?|eagles(cunupia)?(fc)?"))return "eaglesfc";
  }
  return k;
 }
 static boolean equivalent(String a,String b,String country){
  return Feeds.same(a,b)||teamKey(a,country).equals(teamKey(b,country));
 }
 // A single misspelling is considered only with an exact opponent and a second signal.
 static boolean typo(String a,String b){
  String x=Feeds.team(a),y=Feeds.team(b);
  if(Math.min(x.length(),y.length())<7||Math.abs(x.length()-y.length())>1)return false;
  if(!x.replaceAll("[^0-9]","").equals(y.replaceAll("[^0-9]","")))return false;
  if(x.matches(".*(women|ladies|reserves|ii|w|b)$")||y.matches(".*(women|ladies|reserves|ii|w|b)$"))return false;
  if(x.length()<y.length()){String t=x;x=y;y=t;}
  int i=0;while(i<y.length()&&x.charAt(i)==y.charAt(i))i++;
  if(i==y.length())return x.length()==y.length();
  if(x.length()==y.length()&&i+1<x.length()&&x.charAt(i)==y.charAt(i+1)&&x.charAt(i+1)==y.charAt(i)&&x.substring(i+2).equals(y.substring(i+2)))return true;
  return x.substring(i+1).equals(y.substring(i+(x.length()==y.length()?1:0)));
 }
 static void record(List<Feeds.Match> games,Feeds.Match fresh,String source){
  String country=countryKey(fresh.country);
  Feeds.Match found=null;boolean reverse=false;int best=0;boolean ambiguous=false;
  for(Feeds.Match old:games){
   boolean timed=old.start>0&&fresh.start>0;
   if(timed&&Math.abs(old.start-fresh.start)>600000)continue;
   boolean region=!country.isEmpty()&&country.equals(countryKey(old.country));
   boolean left=equivalent(old.home,fresh.home,country),right=equivalent(old.away,fresh.away,country);
   int rank=0;
   if(left&&right||old.pair(fresh.home,fresh.away))rank=3;
   else if((timed||region)&&equivalent(old.home,fresh.away,country)&&equivalent(old.away,fresh.home,country))rank=2;
   else if((timed||region)&&(left&&typo(old.away,fresh.away)||right&&typo(old.home,fresh.home)))rank=1;
   if(rank>best){found=old;best=rank;reverse=rank==2;ambiguous=false;}
   else if(rank==best&&rank>0)ambiguous=true;
  }
  if(found==null||ambiguous){
   fresh.evidence.add(source);games.add(fresh);return;
  }
  if(!Competitions.includes(found)&&Competitions.includes(fresh)){
   found.league=fresh.league;found.country=fresh.country;
  }
  found.evidence.add(source);
  found.alias(reverse?fresh.away:fresh.home,reverse?fresh.home:fresh.away);
  if(found.start==0)found.start=fresh.start;
  if(found.country.isEmpty())found.country=fresh.country;
  if(found.score.isEmpty()&&!reverse)found.score=fresh.score;
 }
 static void flash(List<Feeds.Match> games,String html){flash(games,html,false);}
 static void flash(List<Feeds.Match> games,String html,boolean scoped){
  String league="",country="";
  for(Element node:Jsoup.parse(html).select("#score-data h4, #score-data span.live")){
   if(node.tagName().equals("h4")){
    league=node.ownText();country=league.split(":",2)[0];continue;
   }
   if(!(node.nextSibling() instanceof TextNode))continue;
   Element score=node.nextElementSibling();
   if(score==null||!score.is("a.live[href^=/match/]"))continue;
   String[] pair=((TextNode)node.nextSibling()).text().trim().split(" [–—-] ",2);
   if(pair.length!=2||pair[0].isEmpty()||pair[1].isEmpty())continue;
   Feeds.Match m=new Feeds.Match();m.home=pair[0];m.away=pair[1];m.league=league;m.country=country;
   m.time=node.text();m.score=score.text().replace("-", " : ");
   if(!scoped||Competitions.includes(m))record(games,m,"Flashscore");
  }
 }
 static void stats(List<Feeds.Match> games,String html){stats(games,html,false);}
 static void stats(List<Feeds.Match> games,String html,boolean scoped){
  String country="",league="";
  for(Element node:Jsoup.parse(html).select(".league-header__country, .match-row--live")){
   if(node.hasClass("league-header__country")){
    country=node.text();league=country+" · "+node.parent().select(".team-name").text();continue;
   }
   org.jsoup.select.Elements names=node.select(".match-teams .team-name"),scores=node.select(".match-teams .match-score");
   if(names.size()!=2||scores.size()!=2||node.select(".status-badge--live").isEmpty())continue;
   Feeds.Match m=new Feeds.Match();m.home=names.get(0).text();m.away=names.get(1).text();
   m.country=country;m.league=league;m.time=node.select(".status-badge--live").text();
   m.score=scores.get(0).text()+" : "+scores.get(1).text();
   if(!scoped||Competitions.includes(m))record(games,m,"SoccerStats247");
  }
 }
 static List<Feeds.Match> detect(String scores,String foot,String flash,String stats,List<String> leagues,long now){
  return detect(scores,foot,flash,stats,leagues,now,false);
 }
 static List<Feeds.Match> detect(String scores,String foot,String flash,String stats,List<String> leagues,long now,boolean scoped){
  List<Feeds.Match> games=new ArrayList<>();
  try{games=Feeds.live(scores,leagues);if(scoped)Competitions.filter(games);}catch(Exception ignored){}
  try{foot(games,foot,now,scoped);}catch(Exception ignored){}
  try{flash(games,flash,scoped);}catch(Exception ignored){}
  try{stats(games,stats,scoped);}catch(Exception ignored){}
  return games;
 }
 static void foot(List<Feeds.Match> games,String html,long now){foot(games,html,now,false);}
 static void foot(List<Feeds.Match> games,String html,long now,boolean scoped){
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
   Feeds.Match m=new Feeds.Match();m.home=a;m.away=b;m.league=league;m.country=country;m.start=start;
   m.time=e.attr("data-minute").isEmpty()?e.attr("data-status"):e.attr("data-minute")+"′";
   m.score=e.attr("data-score1")+" : "+e.attr("data-score2");if(!scoped||Competitions.includes(m))record(games,m,"Footlive");
  }
 }
 // Score feeds often have no competition URL. Use the local directory as well
 // as competition links on the current and adjacent calendar pages.
 static Set<String> competitionPaths(List<Feeds.Match> games,List<String> catalog,String... calendars){
  Set<String> paths=new LinkedHashSet<>(),active=new LinkedHashSet<>();
  for(String html:calendars){
   if(html==null||html.isEmpty())continue;
   for(Element a:Jsoup.parse(html).select("a.r_complink[href^=/competitions/]"))active.add(a.attr("href"));
  }
  Set<String> directory=new LinkedHashSet<>(active);directory.addAll(catalog);
  for(Feeds.Match m:games){
   if(!m.url.isEmpty())continue;
   if(!m.path.isEmpty())paths.add(m.path);
   String country=countryKey(m.country);
   if(country.isEmpty())continue;
   String league=Feeds.norm(m.league==null?"":m.league);
   List<String> options=new ArrayList<>();
   for(String path:directory){
    if(!path.matches("/competitions/[a-zA-Z0-9-]+/[a-zA-Z0-9-]+/"))continue;
    String[] parts=path.split("/");
    if(!country.equals(countryKey(parts[2])))continue;
    options.add(path);
    if(league.endsWith(Feeds.norm(parts[3])))paths.add(path);
   }
   if(options.size()<=3)paths.addAll(options);
   else for(String path:options)if(active.contains(path))paths.add(path);
  }
  return paths;
 }
 static int air(List<Feeds.Match> games,JSONArray listings,long now)throws Exception{
  int count=0;
  for(int i=0;i<listings.length();i++){
   JSONArray slot=listings.getJSONArray(i);
   long start=slot.getLong(0);
   if(start>now||slot.getLong(1)<=now)continue;
   String title=slot.getString(4).replaceFirst("^.*?: +","").replaceFirst("(?i) +[(](live|canlı)[)]$","");
   title=title.replaceFirst("(?iu)^(?:bundesliga|premier league|serie [ab]|la liga|ligue [12])(?: [0-9/]+)? +[-–] +","")
    .replaceFirst("(?iu), +[0-9]+[.] +(spieltag|jornada|round).*$","")
    .replaceFirst("(?iu) +[(](direto|live|ao vivo|direct|kick-off [^)]*)[)]$","");
   String[] pair=Directory.VERSUS.split(title,2);
   if(pair.length!=2)continue;
   Feeds.Match match=null;
   for(Feeds.Match game:games){
    if(!game.live(now))continue;
    // Broadcasts can start before kick-off. Require both teams, reject ambiguity.
    if(game.start>0&&(game.start-start>2700000L||start-game.start>900000L))continue;
    if(!((equivalent(game.home,pair[0],game.country)&&equivalent(game.away,pair[1],game.country))
      ||(equivalent(game.home,pair[1],game.country)&&equivalent(game.away,pair[0],game.country))
      ||game.pair(pair[0],pair[1])||game.pair(pair[1],pair[0])))continue;
    if(match!=null){match=null;break;}
    match=game;
   }
   if(match==null)continue;
   String id=slot.optString(5,"").toLowerCase(Locale.ROOT);
   if(id.matches("[a-z0-9._@+-]{3,120}"))match.airIds.put(id,slot.getLong(1));
   String label=slot.getString(2)+" · "+slot.getString(3);
   if(match.stations.putIfAbsent(label,"")==null)count++;
  }
  return count;
 }
 static String guideKey(String name){
  return Feeds.team(name).replaceFirst("^(fc|afc|fk|cf)(?=.{5})","").replaceFirst("(?<=.{5})(fc|afc|fk|cf)$","");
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
  Map<String,Set<Feeds.Match>> index=new HashMap<>();
  for(Feeds.Match game:games){
   Set<String> keys=new HashSet<>(game.left);keys.addAll(game.right);
   keys.add(game.home);keys.add(game.away);
   for(String key:keys)index.computeIfAbsent(guideKey(key),x->new LinkedHashSet<>()).add(game);
  }
  int n=0;
  for(Element row:Jsoup.parse(html).select(selector)){
   String[] teams;String field;String attr="";long kickoff=0;
   switch(mode){
    case "es":
     teams=new String[]{row.select("td.local").text(),row.select("td.visitante").text()};
     field=".listaCanales li";attr="title";
     try{
      String zone=spec.length>2&&!spec[2].isEmpty()?spec[2]:region.equals("Mexico")?"America/Mexico_City":region.equals("Chile")?"America/Santiago":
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
   if(teams.length!=2||teams[0].isEmpty()||teams[1].isEmpty())continue;
   Set<Feeds.Match> subset=new LinkedHashSet<>();
   for(String side:teams)subset.addAll(index.getOrDefault(guideKey(side),Collections.emptySet()));
   if(subset.isEmpty())continue;
   Feeds.Match m=Feeds.lookup(new ArrayList<>(subset),teams[0],teams[1],"",kickoff);
   if(m==null||m.start==0&&kickoff>0&&Math.abs(kickoff-System.currentTimeMillis())>14400000L)continue;
   for(Element channel:row.select(field)){
    String label=(attr.isEmpty()?channel.text():channel.attr(attr)).replaceFirst("[:(].*$","").trim();
    if(label.isEmpty()||label.length()>65||Feeds.norm(label).matches(".*(youtube|stake|bet365|espn).*"))continue;
    if(m.stations.putIfAbsent(label+" · "+region,"")==null)n++;
   }
  }
  return n;
 }
 static final Pattern SIZE=Pattern.compile("(?i)(?<![0-9])([1-9][0-9]{2,3})p\\b");
 static int height(String label){
  Matcher m=SIZE.matcher(label);return m.find()?Integer.parseInt(m.group(1)):0;
 }
 static final Pattern RATE=Pattern.compile("([0-9]{3,5})kbps");
 static int rate(String label){
  Matcher m=RATE.matcher(label);return m.find()?Integer.parseInt(m.group(1)):0;
 }
 static final Pattern FPS=Pattern.compile("([0-9]{2,3})fps");
 static int fps(String label){
  Matcher m=FPS.matcher(label);return m.find()?Integer.parseInt(m.group(1)):0;
 }
 static boolean local(String label){
  return label.contains(" · TR · ")||label.contains(" · TR ")||Feeds.norm(label).matches(".*(turkce|turkish|турецкий).*");
 }
 static LinkedHashMap<String,String> order(Map<String,String> opts,Set<String> domestic){
  return order(opts,domestic,true);
 }
 static LinkedHashMap<String,String> order(Map<String,String> opts,Set<String> domestic,boolean turkishFirst){
  List<String> labels=new ArrayList<>(opts.keySet());
  Comparator<String> quality=Comparator.comparingInt(k->-height(k));
  Comparator<String> language=Comparator.comparingInt(k->local(k)||domestic.contains(opts.get(k))?0:1);
  labels.sort((turkishFirst?language.thenComparing(quality):quality.thenComparing(language))
    .thenComparingInt(k->-fps(k)).thenComparingInt(k->-rate(k)).thenComparingInt(k->k.startsWith("▶ Listem")?0:1));
  LinkedHashMap<String,String> ordered=new LinkedHashMap<>();
  Set<String> seen=new HashSet<>();
  for(String k:labels)if(seen.add(opts.get(k)))ordered.put(k,opts.get(k));
  return ordered;
 }
}
