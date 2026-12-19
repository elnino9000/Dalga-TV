package app.dalgatv.izle;
import java.util.*;
import java.net.*;
import java.io.*;
import java.text.*;
import org.jsoup.*;
import org.jsoup.nodes.*;
import org.json.*;

class Feeds {
 static final String TV="https://www.livesoccertv.com", IL="https://sport1.maariv.co.il/broadcast-schedule/";
 static class Match {
  String home,away,league,time,score="",path="",country="",url="";
  Map<String,String> stations=new LinkedHashMap<>(),checked=new LinkedHashMap<>();
  final Set<String> evidence=new LinkedHashSet<>();
  String report(){return evidence.isEmpty()?"Canlı etkinlik":String.join(" · ",evidence);}
  boolean live(long now){
   if(scheduled||evidence.isEmpty()||evidence.contains("Son kontrol"))return false;
   if(start>0&&(start>now+300000L||now-start>14400000L))return false;
   return time==null||!time.trim().matches("(?i)FT|NS|AET|AP|Finished|Ended|Final|Full Time|Postp.*|Canc.*|Aban.*|Susp.*|Delay.*");
  }
  boolean scheduled;
  long start;
  String eventId="",competition="",sport="Futbol";
  boolean multi;
  Set<String> left=new LinkedHashSet<>(),right=new LinkedHashSet<>();
  void alias(String a,String b){left.add(norm(a));right.add(norm(b));}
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
   Match m=new Match();m.multi=multi;m.sport=sport;m.home=home;m.away=away;m.league=league;m.time=time;m.score=score;m.path=path;m.country=country;m.url=url;m.event=event;m.eventId=eventId;m.competition=competition;m.scheduled=scheduled;m.start=start;
   m.airIds.putAll(airIds);m.evidence.addAll(evidence);m.routes.putAll(routes);m.videoHeights.putAll(videoHeights);m.alternatePages.putAll(alternatePages);m.checked.putAll(checked);m.left.addAll(left);m.right.addAll(right);m.stations.putAll(stations);m.web.putAll(web);return m;
  }
  final Map<String,Long> airIds=new LinkedHashMap<>();
  Map<String,String> alternatePages=new HashMap<>();
  Map<String,Integer> videoHeights=new HashMap<>();
  Map<String,String> routes=new LinkedHashMap<>();
  String event=""; Map<String,String> web=new LinkedHashMap<>();
  boolean turkish(){
   if("turkey".equals(country)||"turkiye".equals(country)||norm(competition+" "+league).matches("^(turkey|turkiye|турция|superlig|tff).*"))return true;
   for(String club:Arrays.asList(home,away))if(TR_TEAMS.contains(team(club)))return true;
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
 static final Set<String> TR_TEAMS=new HashSet<>(Arrays.asList(("turkiye turkey fenerbahce galatasaray besiktas trabzonspor basaksehir samsunspor goztepe kasimpasa amedsportif bursaspor umraniyespor alanyaspor antalyaspor kayserispor konyaspor rizespor gaziantep eyupspor kocaelispor genclerbirligi sivasspor bodrumspor fatihkaragumruk istanbulspor").split(" ")));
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
   if(m==null&&row.optString("sport","Futbol").equals("Futbol"))m=lookup(games,home,away,"",start);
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
   if(!m.pair(away,home))m.alias(home,away);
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
    if(!label.isEmpty()&&u.matches("https://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}/[^?# ]+[.]m3u8")&&!m.checked.containsValue(u))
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
      m.videoHeights.put(link,measured);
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
 static String getWorld(){
  String raw="";long updated=0;
  try{
   raw=quick(WORLD);JSONObject root=new JSONObject(raw);
   root.getJSONArray("matches");updated=root.getLong("updated");
   long age=System.currentTimeMillis()-updated;
   if(age>=-120000&&age<=600000)return raw;
   if(age< -120000)updated=0;
  }catch(Exception ignored){}
  try{
   JSONObject content=new JSONObject(quick("https://api.github.com/repos/elnino9000/Dalga-TV/contents/live.json?ref=main"));
   String alternate=new String(java.util.Base64.getMimeDecoder().decode(content.getString("content")),"UTF-8");
   JSONObject root=new JSONObject(alternate);
   if(root.getLong("updated")>updated&&root.has("matches"))return alternate;
  }catch(Exception ignored){}
  return raw;
 }
 static String get(String url)throws Exception{return readPage(url,6500,9000);}
 static String quick(String url)throws Exception{return readPage(url,4000,5500);}
 static String readPage(String url,int connect,int read)throws Exception{
  URLConnection c=new URL(url).openConnection();
  boolean list=url.endsWith(".m3u")||url.endsWith("/playlist.m3u8");
  c.setUseCaches(list);c.setRequestProperty("Cache-Control",list?"max-age=0":"no-cache");
  c.setConnectTimeout(connect);c.setReadTimeout(read);c.setRequestProperty("User-Agent","Mozilla/5.0");
  try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
   StringBuilder b=new StringBuilder();char[] v=new char[8192];int n;
   while((n=r.read(v))!=-1&&b.length()<5000000)b.append(v,0,n);return b.toString();
  }
 }
 static String norm(String s){return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD).replaceAll("[^\\p{L}0-9]","").replace("hapoelkatamon","hapoeljerusalem");}
 static final Map<String,Set<String>> aliases=new HashMap<>();
 static void group(String... names){
  Set<String> set=new LinkedHashSet<>();
  for(String name:names){String k=norm(name);set.add(k);aliases.put(k,set);}
 }
 static {
  group("Bayer Leverkusen","Bayer 04 Leverkusen","Leverkusen","Байер Леверкузен");
  group("Parma","Parma Calcio","Parma Calcio 1913");
  group("Eintracht Frankfurt","Eintracht","E. Frankfurt","Eintracht Francoforte","Айнтрахт Франкфурт");
  group("Mainz 05","1. FSV Mainz 05","FSV Mainz","Mainz","Mainz 05 FSV");
  group("FC Cologne","1. FC Köln","FC Köln","Cologne","Köln","Koeln");
  group("Augsburg","FC Augsburg","FC Augsbourg");
  group("Paderborn","SC Paderborn","SC Paderborn 07","Paderborn 07");
  group("Excelsior","Excelsior SBV","SBV Excelsior");
  group("Elversberg","SV Elversberg","SV 07 Elversberg");
  group("Hamburger SV","Hamburg","Hamburger","HSV");
  group("La Tamponnaise","Tamponnaise","Stade Tamponnaise");
  group("St-Pryve St-Hilaire","Saint-Pryve","Saint-Pryvé Saint-Hilaire");
  group("Quevilly","Quevilly Rouen","US Quevilly Rouen");
  group("Padova","Calcio Padova");
  group("Vicenza","Vicenza Virtus","L.R. Vicenza","Vicenza Calcio");
  group("Südtirol","Suedtirol","FC Südtirol");
  group("Avellino","AS Avellino","US Avellino");
  group("Mantova","Mantova 1911");
  group("Konyaspor","Konyaspor SK","Коньяспор");
  group("Eyupspor","Eyüpspor","Эюпспор");
  group("Batman Petrolspor","Batman Petrol","Batman P.","Batman","Batman Petrol Spor");
  group("Antalyaspor","Antalya Spor","Антальяспор");
  group("Saint-Ouen-l’Aumône","Saint Ouen I Aumone","St Ouen l'Aumone","St Ouen");
  group("Rudes","NK Rudeš");
  group("HNK Gorica","Gorica");
  group("St. Pauli","FC St Pauli");
  group("Hertha Berlin","Hertha BSC","Hertha BSC Berlin","Hertha");
  group("Karlsruhe","Karlsruher SC","Karlsruher");
  group("Dynamo Dresden","SG Dynamo Dresden","Dresden");
  group("Wolfsburg","VfL Wolfsburg","VfL Wolfsbourg");
  group("Arminia Bielefeld","DSC Arminia Bielefeld","Arminia","Bielefeld");
  group("Sepsi OSK","Sepsi","Sepsi Sf. Gheorghe");
  group("Miercurea Ciuc","FK Csikszereda Miercurea Ciuc","Csikszereda M. Ciuc","Csikszereda");
  group("Western Sydney W","Western Sydney Wanderers FC W","Western Sydney Wanderers W");
  group("La Horquetta Rangers","La Hopquetta Rangers","La Horquetta Rangers FC","La Horquetta");
  group("Bayern Munich","Bayern Münih","Bayern München","FC Bayern München","Bayern","FC Bayern","Бавария","بايرن ميونخ");
  group("Inter","Inter Milan","Internazionale","Inter Milano","Интер","إنتر ميلان");
  group("Paris Saint Germain","Paris SG","PSG","ПСЖ","باريس سان جيرمان");
  group("Newcastle United","Newcastle Utd","Newcastle","Ньюкасл Юнайтед");
  group("West Ham United","West Ham","West Ham Utd");
  group("Birmingham City","Birmingham");
  group("Swansea City","Swansea");
  group("Preston North End","Preston","Preston NE");
  group("Bolton Wanderers","Bolton");
  group("Cardiff City","Cardiff");
  group("Charlton Athletic","Charlton");
  group("West Bromwich Albion","West Bromwich","West Brom","WBA");
  group("Sheffield Utd","Sheffield United");
  group("Leeds United","Leeds Utd","Leeds","Лидс Юнайтед","Лидс");
  group("Wolverhampton Wanderers","Wolverhampton","Wolves");
  group("Queens Park Rangers","QPR");
  group("Blackburn Rovers","Blackburn");
  group("Coventry City","Coventry");
  group("Hull City","Hull");
  group("AFC Bournemouth","Bournemouth");
  group("Sheffield Wednesday","Sheff Wed","Sheffield Wed");
  group("Nottingham Forest","Nottm Forest","Notts Forest");
  group("Manchester City","Man City","Манчестер Сити","مانشستر سيتي");
  group("Atlético Madrid","Atletico de Madrid","Atlético de Madrid","Atleti");
  group("Athletic Bilbao","Athletic Club");
  group("AC Milan","Milan","Milan AC","Милан","ميلان");
  group("Clermont","Clermont Foot 63","Clermont Foot");
  group("Saint-Etienne","St Etienne","AS Saint Etienne");
  group("Hapoel Jerusalem","Hapoel Katamon Jerusalem","Hapoel Yerushalayim","H. Jerusalem","Хапоэль Иерусалим","Хапоэль Катамон","הפועל ירושלים","هابوعيل القدس","هبوعيل القدس","هابويل القدس","هابوعيل اورشليم");
  group("Hapoel Petah Tikva","Hapoel Petach Tikva","H. Petach-Tikva","H. Petah Tikva","Hapoel Petah Tikwa","Хапоэль Петах-Тиква","הפועל פתח תקווה","הפועל פתח תקוה","הפועל פ״ת","هابوعيل بيتح تكفا","هبوعيل بتاح تكفا","هابويل بيتاح تكفا");
  group("Al Khaleej","Al Khaleej Club","Al Khaleej Saihat","الخليج","نادي الخليج","Аль-Халидж","Аль-Халидж Сайхат");
  group("Diriyah","Al Diriyah","Al Diriah","Al Diraiyah","Al Diriyah FC","الدرعية","الدرعيه","الدرعيّة","Аль-Дирия","Аль-Диръия");
  group("Amed Sportif","Amed SF","Amed","Amed SK","Amedspor","Amed Sportif Faaliyetler");
  group("NK Istra 1961","Istra","Istra 1961");
  group("Pyramids FC","Pyramids","بيراميدز");
  group("CR Temouchent","Temouchent");
  group("Fenerbahce","Fenerbahçe SK","Fenerbahce Istanbul","Фенербахче","فنربخشة","فنربهتشه");
  group("Galatasaray","Galatasaray SK","Galatasaray Istanbul","Галатасарай","غلطة سراي","جالاتا سراي");
  group("Besiktas","Besiktas JK","Besiktas Istanbul","Бешикташ","بشكتاش");
  group("Trabzonspor","Трабзонспор","طرابزون سبور");
  group("BB Erzurumspor","Erzurumspor FK","Erzurumspor","Büyükşehir Belediye Erzurumspor");
  group("Esenler Erokspor","Erokspor");
  group("CE Sabadell","Sabadell");
  group("Basaksehir","Istanbul Basaksehir","İstanbul Başakşehir FK","Башакшехир","باشاك شهير");
  group("Goztepe","Goztepe SK","Гёзтепе","Гезтепе","غوزتبه");
  group("Fatih Karagümrük","Karagümrük","Fatih Karagümrük SK","Karagümrük SK");
  group("Bodrumspor","Bodrum FK","Bodrumspor FK","Bodrum Futbol Kulübü","Bodrum Belediyesi Bodrumspor");
  group("Bursaspor","Бурсаспор","بورصة سبور");
  group("Umraniyespor","Умраниеспор","Умраниеспор Истанбул");
  group("Rizespor","Caykur Rizespor","Ризеспор");
  group("Turkiye","Turkey","Турция","تركيا");
  group("Manchester United","Man United","Man Utd","Manchester Utd","Манчестер Юнайтед","مانشستر يونايتد");
  group("1. FC Nuremberg","Nuremberg","Nürnberg","1 FC Nürnberg");
  group("VfL Osnabrück","Osnabrück","Osnabrueck");
  group("Kasimpasa","Касымпаша","قاسم باشا");
  group("Al Hilal","الهلال","Аль-Хиляль","Аль-Хилаль");
  group("Al Nassr","النصر","Аль-Наср");
  group("Al Ittihad","الاتحاد","Аль-Иттихад");
  group("Al Ahli","الأهلي","Аль-Ахли");
 }
 static String keys(Set<String> set,String name){
  Set<String> a=aliases.get(norm(name));return String.join(" ",set)+(a==null?"":" "+String.join(" ",a));
 }
 static boolean mentions(Set<String> set,String name,String text){
  for(String k:set)if(k.length()>=3&&text.contains(k))return true;
  Set<String> a=aliases.get(norm(name));if(a!=null)for(String k:a)if(text.contains(k))return true;return false;
 }
 static String slug(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-");}
 static List<Match> live(String raw,List<String> leagues)throws Exception{
  List<Match> out=new ArrayList<>();JSONObject root=new JSONObject(raw);
  if(Math.abs(System.currentTimeMillis()/1000-root.getLong("Ts"))>600)throw new IOException();
  JSONArray l=root.getJSONArray("Stages");
  for(int i=0;i<l.length();i++){
   JSONObject stage=l.getJSONObject(i);JSONArray es=stage.getJSONArray("Events");
   String country=stage.optString("Ccd"),path="/competitions/"+slug(country)+"/"+slug(stage.optString("Scd"))+"/";
   if(country.equals("saudi-arabia")&&stage.optString("Scd").matches("saudi-professional-league|saudi-pro-league|pro-league"))path=SAUDI;
   if(country.equals("africa")&&stage.optString("Scd").startsWith("champions-league"))path="/competitions/international/caf-champions-league/";
   if(path.equals("/competitions/croatia/1st-league/"))path="/competitions/croatia/1-hnl/";
   if(path.equals("/competitions/turkey/1st-lig/"))path="/competitions/turkey/1-lig/";
   if(!leagues.contains(path))path=path.replaceFirst("-[0-9]{4}/$","/");
   if(path.equals("/competitions/iran/persian-gulf-pro-league/"))path="/competitions/iran/pro-league/";
   if(path.equals("/competitions/indonesia/super-league/"))path="/competitions/indonesia/liga-super-indonesia/";
   for(int j=0;j<es.length();j++){
    JSONObject e=es.getJSONObject(j);
    if(e.optString("Eps").matches("(?i)NS|FT|AET|AP|Canc.*|Postp.*|Aban.*|Susp.*|Int.*|Delay.*"))continue;
    try{
     Match m=new Match();m.home=e.getJSONArray("T1").getJSONObject(0).getString("Nm");m.away=e.getJSONArray("T2").getJSONObject(0).getString("Nm");
     m.country=country;m.league=stage.optString("Cnm")+" · "+stage.optString("Snm");m.path=leagues.contains(path)?path:"";
     try{m.start=java.time.LocalDateTime.parse(e.optString("Esd"),java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss",Locale.US)).toInstant(java.time.ZoneOffset.UTC).toEpochMilli();}catch(Exception ignored){}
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
  return out;
 }
 static final String ISRAEL="/competitions/israel/premier-league/";
 static Match lookup(List<Match> games,String home,String away,String path,long start){
  Match candidate=null;int hits=0;
  for(Match m:games){
   if(!m.sport.equals("Futbol")&&path!=null)continue;
   boolean timed=start>0&&m.start>0;
   if(timed&&Math.abs(m.start-start)>600000)continue;
   if(m.pair(home,away)||Scout.equivalent(m.home,home,m.country)&&Scout.equivalent(m.away,away,m.country))return m;
   if(!timed)continue;
   if(m.pair(away,home)||same(m.home,home)&&Scout.typo(m.away,away)||same(m.away,away)&&Scout.typo(m.home,home)){
    candidate=m;hits++;
   }
  }
  return hits==1?candidate:null;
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
 static void detect(List<Match> games,String html,String path){
  detect(games,html,path,System.currentTimeMillis());
 }
 static void detect(List<Match> games,String html,String path,long now){
  for(Element a:Jsoup.parse(html).select("tr[data-ko] .match-name-col a[title],tr.matchrow .match-name-col a[title]")){
   String[] sides=a.attr("title").split(" vs ");
   if(sides.length!=2||!a.attr("href").startsWith("/match/"))continue;
   Element row=a.closest("tr");
   if(row.attr("data-timer").matches("(?i)FT|AET|AP|postp.*|cancel.*|abandon.*"))continue;
   String raw=row.select(".ts[dv]").attr("dv");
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
      Scout.equivalent(game.home,sides[1],region)&&Scout.equivalent(game.away,sides[0],region))reversed.add(game);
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
   if(Scout.equivalent(m.home,sides[1],m.country)&&Scout.equivalent(m.away,sides[0],m.country))m.alias(sides[1],sides[0]);
   else m.alias(sides[0],sides[1]);
   if(path.equals(ISRAEL)){m.path=path;m.country="israel";m.league="İsrail · Premier Lig";}
   if(path.equals(SAUDI)){
    m.path=path;m.country="saudi-arabia";m.league="Suudi Arabistan · Pro Lig";
    if(same(m.away,"Al Diriyah"))m.away="Al Diriyah";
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
  if(aliases.containsKey(n))return aliases.get(n).iterator().next();
  // Strip standalone suffixes before collapsing spaces (Sevilla FC vs AFC).
  String base=norm(s.trim().replaceFirst("(?iu) +(?:afc|fc|fk|cf)$",""));
  if(base.length()>=5)n=base;
  if(aliases.containsKey(n))return aliases.get(n).iterator().next();
  if(n.equals("persitatangerang"))return "persita";
  if(n.equals("fooladkhuzestan"))return "foolad";
  if(n.equals("chadormaluyazd")||n.equals("chadormalusc"))return "chadormalu";
  return n;
 }
 static boolean same(String a,String b){
  String x=team(a),y=team(b);
  if(x.isEmpty()||y.isEmpty())return false;
  if(x.equals(y))return true;
  x=x.replaceFirst("^(fc|afc|fk|cf)(?=.{5})","").replaceFirst("(?<=.{5})(fc|afc|fk|cf)$","");
  y=y.replaceFirst("^(fc|afc|fk|cf)(?=.{5})","").replaceFirst("(?<=.{5})(fc|afc|fk|cf)$","");
  return x.equals(y);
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
   String[] names=a.attr("title").split(" vs ");
   if(names.length!=2||!m.pair(names[0],names[1]))continue;
   Element row=a.closest("tr");if(!row.hasClass("livematch")&&row.select(".inprogress").text().isEmpty())continue;
   String ko=row.select(".ts[dv]").attr("dv");
   if(m.start>0&&ko.matches("[0-9]{13}")&&Math.abs(m.start-Long.parseLong(ko))>600000)continue;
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
   if(!url.matches("https://[A-Za-z0-9.-]+[.][A-Za-z]{2,}/[^?# ]+[.](m3u8|mpd)")||m.checked.containsValue(url))continue;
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
  if(!manifest.startsWith("#EXTM3U")||(!sampleOnly&&manifest.contains("TYPE=AUDIO"))||manifest.contains("#EXT-X-DEFINE"))return out;
  String[] lines=manifest.split("\\r?\\n");
  for(int i=0;i+1<lines.length;i++){
   if(!lines[i].startsWith("#EXT-X-STREAM-INF:"))continue;
   java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:,|:)BANDWIDTH=(\\d+)").matcher(lines[i]);
   java.util.regex.Matcher r=java.util.regex.Pattern.compile("RESOLUTION=(\\d+)x(\\d+)").matcher(lines[i]);
   String path=lines[i+1].trim();
   if(!m.find()||path.startsWith("#")||path.isEmpty())continue;
   String u=new URL(new URL(base),path).toString();
   boolean size=r.find();
   if(u.startsWith("https://"))out.add(new Level(u,size?Integer.parseInt(r.group(1)):0,size?Integer.parseInt(r.group(2)):0,Long.parseLong(m.group(1))));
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
 // Only the dedicated sports host is allowed to serve cleartext, without credentials.
 static boolean validSport(String u){
  return u.matches("http://edge01[.]cdn[.]omxx[.]net/[A-Za-z0-9_/-]+[.]m3u8")||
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
    if(parts.length>1){
     if(!region.equals(Directory.countries.get(norm(parts[1]))))continue;
    }else if(!region.equals("tr")||(!game.turkish()&&!norm(parts[0]).endsWith("turkey")))continue;
    if(Directory.key(parts[0]).equals(Directory.key(name)))matches=true;
   }
   int h=row.optInt("height");
   if(matches&&h>=1080&&h<=4320){
    String title="▶ "+h+"p · "+region.toUpperCase(Locale.ROOT)+" · "+name+" · "+(url.startsWith("http:")?"HTTP":"HTTPS");
    String label=title;
    for(int n=2;result.containsKey(label);n++)label=title+" · "+n;
    result.put(label,url);
   }
  }
  return result;
 }
 static boolean supported(String link){
  return link.matches("https://livetv[.]sx/webplayer[0-9]*[.]php[?]t=(ifr|alieztv|tvope)&[A-Za-z0-9_=&.-]+");
 }
 static boolean playerRedirect(String original,String redirect){
  if(!original.startsWith("https://emb.apl")||!playerPage(original))return false;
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
  Sample(byte[] bytes,long length,double seconds){
   data=bytes;
   double rate=seconds>0?length*0.008/seconds:0;
   kbps=rate>=100&&rate<100000?(int)Math.round(rate):0;
  }
 }
 static Sample videoSample(String media)throws Exception{
  if(!media.matches("https://[A-Za-z0-9-]+[.]azplay[0-9]+[.]me/hls/[^ ]+"))return null;
  return liveSample(media);
 }
 // For direct HLS, probe only same-origin unencrypted media playlists.
 // Keep the master URL for playback, including external audio renditions.
 static boolean normalPort(URL url){return url.getPort()==-1||url.getPort()==443;}
 static List<String> hdLayers(String base,String manifest)throws Exception{
  URL root=new URL(base);
  Set<String> choices=new LinkedHashSet<>();
  if("https".equals(root.getProtocol())&&root.getUserInfo()==null&&normalPort(root)){
   for(Level layer:variants(base,manifest,true)){
    URL child=new URL(layer.url);
    if(layer.h>=1080&&layer.h<=4320&&child.getHost().equalsIgnoreCase(root.getHost())&&
       child.getUserInfo()==null&&normalPort(child)&&!layer.url.equals(base))choices.add(layer.url);
   }
  }
  return new ArrayList<>(choices);
 }
 static String bestLayer(String base,String manifest)throws Exception{
  List<String> layers=hdLayers(base,manifest);
  return layers.isEmpty()?"":layers.get(0);
 }
 static final class Denied extends IOException{}
 static Sample liveSample(String media)throws Exception{return liveSample(media,true);}
 private static Sample liveSample(String media,boolean master)throws Exception{
  URL root=new URL(media);
  if(!"https".equals(root.getProtocol())||root.getUserInfo()!=null||!normalPort(root)||
     !root.getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8"))return null;
  HttpURLConnection manifest=(HttpURLConnection)root.openConnection();
  manifest.setConnectTimeout(3500);manifest.setReadTimeout(4500);
  manifest.setInstanceFollowRedirects(false);manifest.setUseCaches(false);
  manifest.setRequestProperty("User-Agent","Mozilla/5.0");
  String body;
  try{
   int status=manifest.getResponseCode();
   if(status==401||status==403||status==410)throw new Denied();
   if(status!=200)return null;
   try(InputStream input=manifest.getInputStream()){
    byte[] bytes=new byte[131072];int used=0;
    while(used<bytes.length){
     int count=input.read(bytes,used,bytes.length-used);if(count<0)break;used+=count;
    }
    if(used==bytes.length)return null;
    body=new String(bytes,0,used,"UTF-8");
   }
  }finally{manifest.disconnect();}
  if(body.contains("#EXT-X-KEY")||body.contains("#EXT-X-SESSION-KEY")||body.contains("#EXT-X-BYTERANGE"))return null;
  if(body.contains("#EXT-X-STREAM-INF")){
   if(!master)return null;
   int tries=0;
   for(String layer:hdLayers(media,body)){
    if(++tries>3)break;
    try{
     Sample measured=liveSample(layer,false);
     if(measured!=null){measured.fromMaster=true;return measured;}
    }catch(IOException unavailable){/* Another rendition may still be live. */}
   }
   return null;
  }
  if(!body.startsWith("#EXTM3U")||body.contains("#EXT-X-ENDLIST")||!body.contains("#EXT-X-MEDIA-SEQUENCE")||!body.contains("#EXTINF:"))return null;
  List<String> segments=new ArrayList<>();
  double seconds=0,previous=0,pending=0;
  for(String raw:body.split("\r?\n")){
   String line=raw.trim();
   if(line.startsWith("#EXTINF:")){
    try{pending=Double.parseDouble(line.substring(8).split(",",2)[0]);}catch(NumberFormatException invalid){pending=0;}
   }else if(!line.isEmpty()&&!line.startsWith("#")){
    segments.add(line);previous=seconds;seconds=pending;pending=0;
   }
  }
  if(segments.size()<2)return null;
  for(int lag:new int[]{2,1}){
   try{
    Sample sample=readPart(root,new URL(root,segments.get(segments.size()-lag)),lag==2?previous:seconds);
    if(sample!=null)return sample;
   }catch(Denied denied){throw denied;}catch(IOException unavailable){}
  }
  return null;
 }
 private static Sample readPart(URL root,URL part,double previous)throws Exception{
  if(!part.getProtocol().equals("https")||!root.getHost().equals(part.getHost())||part.getUserInfo()!=null||!normalPort(part))return null;
  HttpURLConnection c=(HttpURLConnection)part.openConnection();
  c.setConnectTimeout(5500);c.setReadTimeout(6500);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
  c.setRequestProperty("User-Agent","Mozilla/5.0");c.setRequestProperty("Accept-Encoding","identity");
  try{
   int status=c.getResponseCode();
   if(status==403||status==401)throw new Denied();
   if(status!=200)return null;
   try(InputStream in=c.getInputStream()){
   byte[] buf=new byte[188*1024];int n=0;
   while(n<buf.length){
    int r=in.read(buf,n,buf.length-n);if(r<0)break;n+=r;
   }
   return videoPackets(buf,n)?new Sample(Arrays.copyOf(buf,n),c.getContentLengthLong(),previous):null;
   }
  }finally{c.disconnect();}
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
   String[] teams=a.text().split(" +[–—-] +");
   if(teams.length!=2||!ids.add(href.split("_")[0]))continue;
   Match m=null;
   String id=href.substring(href.lastIndexOf("/eventinfo/")+11).split("_")[0];
   for(Match g:out)if(id.equals(g.eventId)){m=g;break;}
   if(m==null)for(Match g:out)if(g.sport.equals("Futbol")&&g.eventId.isEmpty()&&(g.pair(teams[0],teams[1])||Scout.equivalent(g.home,teams[0],g.country)&&Scout.equivalent(g.away,teams[1],g.country))){m=g;break;}
   if(m==null){
    m=new Match();m.home=teams[0];m.away=teams[1];m.time="CANLI";m.league=td.select(".evdesc").text().replaceFirst("^.*?\\(","").replaceFirst("\\)$","");
    out.add(m);
   }
   if(href.startsWith("/enx/")||m.competition.isEmpty())m.competition=td.select(".evdesc").text().replaceFirst("^.*?[(]","").replaceFirst("[)]$","");
   m.evidence.add("LiveTV");m.alias(teams[0],teams[1]);m.eventId=id;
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
  for(String line:raw.split("\\r?\\n")){
   line=line.trim();
   if(line.startsWith("#EXTINF:")){
    name="";id=Directory.channelId(line);boolean quoted=false;
    for(int i=8;i<line.length();i++){
     char ch=line.charAt(i);
     if(ch=='"')quoted=!quoted;
     if(!quoted&&ch==','){name=line.substring(i+1).trim();break;}
    }
   }
   else if(!line.isEmpty()&&!line.startsWith("#")){
    try{
     URI u=URI.create(line);
     if(!name.isEmpty()&&"https".equals(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&u.getPath().matches("(?i).*\\.(m3u8|mpd)"))
      links.add(new String[]{name,line,id});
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
  if(m.inTitle(norm(name)))return true;
  String key=stationKey(name);
  for(String s:m.stations.keySet()){
   String ch=stationKey(s.split(" · ")[0]);
   if(ch.length()>=3&&(key.equals(ch)||key.equals(ch+norm(m.country))))return true;
  }
  return false;
 }
}
