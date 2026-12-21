package app.dalgatv.izle;

import java.util.*;
import java.util.regex.Pattern;

// Resolve country and competition together. A team name alone is never a league.
final class Competitions {
 private static final List<Competitions> rules=new ArrayList<>();
 private final Pattern full,local,countries;
 private Competitions(String region,String names,String cups){
  this(region,names+"|cup|supercup|kupa|kupasi|superkupa|кубок|суперкубок|"+cups);
 }
 private Competitions(String region,String names){
  countries=Pattern.compile(region);
  String title="(?:"+names+")(?:(?:[1-9](?:st|nd|rd|th)?round|round[0-9]+|[0-9]+tur|son[0-9]+|ceyrekfinal|yarifinal)|regularseason|leaguephase|leaguestage|mainround|groupstage|group[a-h]|qualifying.*|qualification.*|knockout.*|playoffs.*|roundof.*|quarterfinals?|semifinals?|final|20[0-9]{2,6})?";
  full=Pattern.compile("(?:"+region+")"+title);
  local=Pattern.compile(title);
  rules.add(this);
 }
 static {
  new Competitions("turkey|turkiye|турция|tur","(?:trendyol|sportoto|tff|misli|nesine)?(?:superlig|superleague|суперлига|(?:1st|2nd|3rd|[123])(?:lig|league|ялига)(?:(?:white|red|beyaz|kirmizi)?(?:group|grup)?[1-4]?)?)","(?:ziraat)?turkiyekupasi|turkishcup|turkishsupercup|tffsuperkupa|кубоктурции");
  new Competitions("england|ingiltere|англия|eng","premierleague|premierlig|премьерлига|epl|(?:efl)?championship|чемпионшип","(?:emirates)?facup|(?:football|efl)?leaguecup|eflcup|carabaocup|(?:fa)?communityshield|кубоканглии");
  new Competitions("spain|ispanya|espana|испания|esp","laliga(?:ea(?:sports)?)?|primera(?:division)?|примера|лалига|segunda(?:division)?|laliga2|laligahypermotion|сегунда","copadelrey|supercopadeespana|spanishsupercup|spanishcup|кубокиспании");
  new Competitions("germany|almanya|deutschland|германия|ger","[12]?bundesliga|[12]?бундеслига","dfbpokal|germancup|dflsupercup|germansupercup|кубокгермании");
  new Competitions("italy|italya|italia|италия|ita","seriea(?:enilive|tim)?|серияа|serieb(?:bkt)?|серияб","coppaitalia|supercoppaitaliana|italiancup|italiansupercup|кубокиталии");
  new Competitions("france|fransa|франция|fra","ligue1(?:mcdonalds|ubereats)?|лига1|ligue2(?:bkt)?|лига2","coupedefrance|tropheedeschampions|frenchcup|кубокфранции");
  new Competitions("netherlands|holland|hollanda|нидерланды|ned","eredivisie|эредивизи|eerstedivisie|keukenkampioendivisie","knvbbeker|knvbcup|dutchcup|johancruijffschaal");
  new Competitions("portugal|portekiz|португалия|por","primeiraliga|ligaportugal(?:betclic)?|ligasagres|liganos|премьерлига|segundaliga|segundadivisao|liga(?:portugal)?2(?:meusuper|sabseg)?|ligadehonra","tacadeportugal|tacadaliga(?:portugal)?|leaguecup|supertaca(?:portugal|candidodeoliveira)?|portuguesecup");
  new Competitions("belgium|belcika|бельгия|bel","(?:jupiler)?proleague|firstdivisiona|division1a|jupilerleague|challengerproleague|firstdivisionb|division1b|seconddivision","belgiancup|crokycup|bekervanbelgie");
  new Competitions("argentina|arjantin|аргентина|arg","(?:liga(?:profesional(?:defutbol)?)?|primera(?:division)?|torneo)(?:apertura|clausura)?|primera(?:b)?nacional(?:zone[ab]|group[ab])?|bnacional|примера","copaargentina|copadelaliga(?:profesional)?|supercopa(?:argentina)?|trofeodecampeones(?:delasuperliga)?");
  new Competitions("brazil|brasil|brezilya|бразилия|bra","(?:brasileirao|campeonatobrasileiro)?serie[ab](?:brasileirao)?|brasileirao|серия[аб]","copadobrasil|braziliancup|supercopadobrasil|supercoparei");
  new Competitions("russia|rusya|россия|rus","(?:russian)?premierleague|premierlig|rpl|mirrpl|премьерлига|рпл|firstleague|1division|firstdivision|fnl|перваялига|фнл","russiancup|russiansupercup|кубокроссии|суперкубокроссии|фонбеткубокроссии");
  new Competitions("europe|avrupa|европа|international|uefa","(?:uefa)?(?:championsleague|europaleague|(?:europa)?conferenceleague|sampiyonlarligi|avrupaligi|(?:avrupa)?konferansligi|ucl|лигачемпионов|лигаевропы|лигаконференций)");
 }
 static boolean accepts(String region,String name){
  if(name==null||name.isEmpty())return false;
  String label=Feeds.norm(name),country=Feeds.norm(region==null?"":region);
  for(Competitions rule:rules){
   if(rule.full.matcher(label).matches()||rule.countries.matcher(country).matches()&&rule.local.matcher(label).matches())return true;
  }
  return country.isEmpty()&&label.matches("facup|eflcup|carabaocup|dfbpokal|copadelrey|coppaitalia|coupedefrance|knvbbeker|tacadeportugal|belgiancup|(?:ziraat)?turkiyekupasi|copaargentina|copadobrasil|russiancup|кубокроссии|championsleague|europaleague|(?:europa)?conferenceleague|sampiyonlarligi|avrupaligi|konferansligi|ucl|лигачемпионов|лигаевропы|лигаконференций");
 }
 static boolean path(String url){
  if(url==null||!url.startsWith("/competitions/"))return false;
  String[] parts=url.split("/");
  return parts.length==4&&accepts(parts[2],parts[3]);
 }
 static boolean includes(Feeds.Match game){
  return "Futbol".equals(game.sport)&&game.home!=null&&!game.home.trim().isEmpty()
    &&game.away!=null&&!game.away.trim().isEmpty();
 }
 // Preference affects display order, never eligibility for source discovery.
 static boolean preferred(Feeds.Match game){
  return accepts(game.country,game.league)||accepts(game.country,game.competition)||path(game.path);
 }
 static int priority(Feeds.Match game){
  if(game.turkish()||"turkey".equals(Scout.countryKey(game.country)))return 0;
  if(!preferred(game))return 3;
  String key=Feeds.norm(game.league+" "+game.competition+" "+game.path);
  if(key.contains("championsleague")||key.contains("sampiyonlarligi")||key.contains("лигачемпионов")||key.contains("ucl"))return 1;
  return 2;
 }
 // Sources sometimes split the event, guide and stream links across rows.
 static String region(Feeds.Match m){
  for(Competitions rule:rules){
   if(rule.countries.matcher(Feeds.norm(m.country)).matches()||
      rule.full.matcher(Feeds.norm(m.league==null?"":m.league)).matches()||
      rule.full.matcher(Feeds.norm(m.competition)).matches())return rule.countries.pattern().split("[|]")[0];
  }
  return Scout.countryKey(m.country);
 }
 static void append(Map<String,String> into,Map<String,String> extra){
  extra.forEach((name,url)->{
   if(into.containsValue(url))return;
   String key=name;
   for(int n=2;into.containsKey(key);n++)key=name+" · "+n;
   into.put(key,url);
  });
 }
 static void combine(Feeds.Match a,Feeds.Match b){
  a.alias(b.home,b.away);a.left.addAll(b.left);a.right.addAll(b.right);
  a.airIds.putAll(b.airIds);a.evidence.addAll(b.evidence);a.stations.putAll(b.stations);
  b.checkedSizes.forEach((k,v)->a.checkedSizes.merge(k,v,Math::max));b.checkedFps.forEach((k,v)->a.checkedFps.merge(k,v,Math::max));
  for(String link:b.checked.values()){
   if(b.stationOnly.contains(link))a.stationOnly.add(link);else a.stationOnly.remove(link);
  }
  append(a.web,b.web);append(a.checked,b.checked);a.routes.putAll(b.routes);b.videoHeights.forEach((k,v)->a.videoHeights.merge(k,v,Math::max));a.alternatePages.putAll(b.alternatePages);
  if(a.start==0)a.start=b.start;
  if(a.eventId.isEmpty())a.eventId=b.eventId;
  if(a.event.isEmpty())a.event=b.event;
  if(a.url.isEmpty()){a.url=b.url;a.guideReversed=b.guideReversed;}
  if(a.path.isEmpty())a.path=b.path;
  if(a.competition.isEmpty())a.competition=b.competition;
  if(a.country.isEmpty())a.country=b.country;
  a.multi|=b.multi;
 }
 // Some feeds append the initials to a full name or show only the first word.
 static boolean echoed(String a,String b){
  String[] x=TeamNames.tokens(a),y=TeamNames.tokens(b);
  if(x.length>y.length){String[] t=x;x=y;y=t;}
  if(x.length<2||x.length>4||y.length!=x.length+1)return false;
  StringBuilder initials=new StringBuilder();
  for(int i=0;i<x.length;i++){
   if(x[i].isEmpty()||!x[i].equals(y[i]))return false;
   initials.append(x[i].charAt(0));
  }
  return initials.toString().equals(y[x.length]);
 }
 static boolean shortened(String a,String b,boolean allow){
  if(TeamNames.abbreviated(a,b,allow))return true;
  if(!allow||!TeamNames.squad(a).equals(TeamNames.squad(b)))return false;
  String[] x=TeamNames.tokens(a),y=TeamNames.tokens(b);
  if(x.length>y.length){String[] t=x;x=y;y=t;}
  return x.length==1&&y.length>=3&&y.length<=4&&x[0].length()>=6&&x[0].equals(y[0])
    &&y[y.length-1].matches("\\p{L}{3,}");
 }
 static void filter(List<Feeds.Match> rows){
  rows.removeIf(game->!includes(game));
  Map<String,List<Feeds.Match>> byRegion=new HashMap<>();
  for(Iterator<Feeds.Match> it=rows.iterator();it.hasNext();){
   Feeds.Match b=it.next();
   if(b.scheduled||b.evidence.isEmpty())continue;
   String country=region(b);
   if(country.isEmpty())continue;
   List<Feeds.Match> prior=byRegion.computeIfAbsent(country,key->new ArrayList<>());
   Feeds.Match hit=null;
   for(Feeds.Match a:prior){
    if(a.start>0&&b.start>0&&Math.abs(a.start-b.start)>600000)continue;
    if(!a.eventId.isEmpty()&&!b.eventId.isEmpty()&&!a.eventId.equals(b.eventId))continue;
    boolean home=TeamIndex.overlap(a.home,a.left,b.home,b.left),away=TeamIndex.overlap(a.away,a.right,b.away,b.right);
    if(!home)home=echoed(a.home,b.home);
    if(!away)away=echoed(a.away,b.away);
    boolean learned=a.names().score(b.names(),false,true)>0;
    if(!home&&!away&&!learned)continue;
    if(!a.names().home.category.equals(b.names().home.category)||
       !a.names().away.category.equals(b.names().away.category))continue;
    boolean shorten=a.start>0&&b.start>0||!a.eventId.isEmpty()||!b.eventId.isEmpty();
    if(!learned&&(!home&&!shortened(a.home,b.home,shorten)
      ||!away&&!shortened(a.away,b.away,shorten)))continue;
    if(hit!=null){hit=null;break;}
    hit=a;
   }
   if(hit==null)prior.add(b);
   else{combine(hit,b);it.remove();}
  }
 }
}
