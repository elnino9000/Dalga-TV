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
  if(!"Futbol".equals(game.sport)||game.away==null||game.away.isEmpty())return false;
  return accepts(game.country,game.league)||accepts(game.country,game.competition)||path(game.path);
 }
 static int priority(Feeds.Match game){
  if(game.turkish())return 0;
  String key=Feeds.norm(game.league+" "+game.competition+" "+game.path);
  if(key.contains("championsleague")||key.contains("sampiyonlarligi")||key.contains("лигачемпионов")||key.contains("ucl"))return 1;
  return 2;
 }
 static void filter(List<Feeds.Match> rows){rows.removeIf(game->!includes(game));}
}
