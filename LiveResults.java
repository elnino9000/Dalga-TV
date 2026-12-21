package app.dalgatv.izle;

import java.time.*;
import java.util.*;
import java.io.IOException;
import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.select.Elements;

// Independent snapshots. Only explicit in-play states reach the fixture index.
final class LiveResults {
 static final String[] URLS={
  "https://webws.365scores.com/web/games/current/?appTypeId=5&langId=1&timezoneName=UTC&sports=1",
  "https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard?limit=500",
  "https://www.bbc.com/sport/football/scores-fixtures",
  "https://www.theguardian.com/football/live",
  "https://www.goal.com/en/live-scores",
  "https://www.skysports.com/football-scores-fixtures",
  "https://www.mynet.com/spor/canli-skor/",
  "https://www.sportytrader.com/en/results-live/football/"};
 static final String[] NAMES={"365Scores","ESPN","BBC Sport","The Guardian","Goal","Sky Sports","Mynet","SportyTrader"};
 final List<Feeds.Match> rows=new ArrayList<>();
 int expected;
 static String phaseOr(String state,String fallback){
  String phase=Feeds.phase(state);
  return phase.isEmpty()?fallback:phase;
 }
 final long now;
 final int provider;
 LiveResults(int provider,long now){this.provider=provider;this.now=now;}
 static List<JSONObject> objects(JSONArray array){
  List<JSONObject> out=new ArrayList<>();
  if(array!=null)for(int i=0;i<array.length();i++)if(array.optJSONObject(i)!=null)out.add(array.optJSONObject(i));
  return out;
 }
 static long start(String date){
  try{return OffsetDateTime.parse(date).toInstant().toEpochMilli();}
  catch(DateTimeException bad){return -1;}
 }
 static String score(JSONObject h,JSONObject a){
  int x=h.optInt("score",-1),y=a.optInt("score",-1);
  return x>=0&&y>=0?x+" : "+y:"";
 }
 void add(String home,String away,String country,String league,long kickoff,String minute,String score,String left,String right){
  if(home.trim().isEmpty()||away.trim().isEmpty()||home.equalsIgnoreCase(away)||home.length()>100||away.length()>100)return;
  if(kickoff<0||kickoff>0&&(kickoff>now+120000||now-kickoff>14400000))return;
  Feeds.Match m=new Feeds.Match();m.home=home.trim();m.away=away.trim();m.country=country;
  m.league=league.isEmpty()?"Futbol":league;m.start=kickoff;m.time=minute.trim();m.score=score;
  m.time=phaseOr(m.time,m.time);
  if(m.time.isEmpty()||m.time.matches("1st|2nd|1H|2H"))m.time="CANLI";
  m.evidence.add(provider<NAMES.length?NAMES[provider]:EXTRA_NAMES[provider-NAMES.length]);
  if(left.length()>=3&&!left.equalsIgnoreCase(right))m.left.add(Feeds.norm(left));
  if(right.length()>=3&&!left.equalsIgnoreCase(right))m.right.add(Feeds.norm(right));
  if(m.live(now))rows.add(m);
 }
 void scores(JSONObject root)throws Exception{
  Map<Integer,String> countries=new HashMap<>(),regions=new HashMap<>();
  for(JSONObject c:objects(root.optJSONArray("countries")))countries.put(c.optInt("id"),c.optString("name"));
  for(JSONObject c:objects(root.optJSONArray("competitions")))regions.put(c.optInt("id"),countries.getOrDefault(c.optInt("countryId"),""));
  JSONArray games=root.getJSONArray("games");
  if(games.length()>0&&objects(games).stream().noneMatch(g->g.has("sportId")&&g.has("statusGroup")))throw new IOException();
  for(JSONObject match:objects(games)){
   if(match.optInt("sportId")!=1||match.optInt("statusGroup")!=3)continue;
   String state=match.optString("statusText");
   if(Feeds.inactive(state))continue;
   expected++;
   if(Feeds.phase(state).isEmpty()&&!state.matches("(?i)1st Half|2nd Half|Halftime|Extra Time.*|Penalties|Live|1st Extra Time|2nd Extra Time"))continue;
   JSONObject h=match.optJSONObject("homeCompetitor"),a=match.optJSONObject("awayCompetitor");
   if(h==null||a==null)continue;
   add(h.optString("name"),a.optString("name"),regions.getOrDefault(match.optInt("competitionId"),""),match.optString("competitionDisplayName"),
    start(match.optString("startTime")),phaseOr(state,match.optString("gameTimeDisplay")),score(h,a),h.optString("symbolicName"),a.optString("symbolicName"));
  }
 }
 void espn(JSONObject root)throws Exception{
  JSONArray events=root.getJSONArray("events");
  if(events.length()>0&&objects(events).stream().noneMatch(e->e.optJSONObject("status")!=null&&e.optJSONObject("status").optJSONObject("type")!=null&&e.optJSONObject("status").optJSONObject("type").has("state")))throw new IOException();
  for(JSONObject event:objects(events))try{
   JSONObject status=event.getJSONObject("status"),type=status.getJSONObject("type");
   if(!"in".equals(type.optString("state"))||type.optBoolean("completed"))continue;
   if(Feeds.phase(type.optString("name")).isEmpty()&&type.optString("name").matches(".*(SUSPEND|DELAY|ABANDON|POSTPON).*"))continue;
   expected++;
   JSONObject h=null,a=null;
   for(JSONObject c:objects(event.getJSONArray("competitions").getJSONObject(0).getJSONArray("competitors"))){
    if(c.optString("homeAway").equals("home"))h=c;
    if(c.optString("homeAway").equals("away"))a=c;
   }
   if(h==null||a==null)continue;
   JSONObject x=h.getJSONObject("team"),y=a.getJSONObject("team");
   String league=event.getJSONObject("season").optString("slug").replaceFirst("^[0-9-]+","").replace('-',' ');
   add(x.optString("displayName"),y.optString("displayName"),"",league,start(event.optString("date")),
    phaseOr(type.optString("name"),status.optString("displayClock")),score(h,a),x.optString("shortDisplayName"),y.optString("shortDisplayName"));
  }catch(JSONException malformed){}
 }
 void bbc(String page)throws Exception{
  String marker="__INITIAL_DATA__=";int at=page.indexOf(marker);
  if(at<0)throw new IOException();
  JSONObject data=new JSONObject((String)new JSONTokener(page.substring(at+marker.length())).nextValue()).getJSONObject("data");
  for(Iterator<String> it=data.keys();it.hasNext();){
   String key=it.next();if(!key.startsWith("sport-data-scores-fixtures?"))continue;
   for(JSONObject group:objects(data.getJSONObject(key).getJSONObject("data").getJSONArray("eventGroups")))
    for(JSONObject block:objects(group.getJSONArray("secondaryGroups")))
     for(JSONObject m:objects(block.getJSONArray("events")))try{
      if(!"MidEvent".equals(m.optString("status")))continue;
      expected++;
      JSONObject h=m.getJSONObject("home"),a=m.getJSONObject("away");
      String[] league=m.optString("eventGroupingLabel").split(" - ",2);
      add(h.optString("fullName"),a.optString("fullName"),league.length==2?league[0]:"",league[league.length-1],
       start(m.optString("startDateTime")),m.getJSONObject("periodLabel").optString("value"),score(h,a),h.optString("shortName"),a.optString("shortName"));
     }catch(JSONException malformed){}
   return;
  }
  throw new IOException();
 }
 void guardian(Document doc)throws Exception{
  JSONObject root=new JSONObject(doc.select("gu-island[name=FootballMatchesPageWrapper]").attr("props"));
  for(JSONObject day:objects(root.getJSONArray("initialDays")))for(JSONObject league:objects(day.getJSONArray("competitions")))
   for(JSONObject m:objects(league.getJSONArray("matches"))){
    if(!"Live".equals(m.optString("kind")))continue;
    expected++;
    JSONObject h=m.optJSONObject("homeTeam"),a=m.optJSONObject("awayTeam");
    if(h==null||a==null)continue;
    add(h.optString("name"),a.optString("name"),"",league.optString("name"),start(m.optString("dateTimeISOString")),m.optString("status"),score(h,a),"","");
   }
 }
 void goal(Document doc)throws Exception{
  JSONObject content=new JSONObject(doc.select("script#__NEXT_DATA__").first().data()).getJSONObject("props").getJSONObject("pageProps").getJSONObject("content");
  for(JSONObject group:objects(content.getJSONArray("liveScores")))for(JSONObject m:objects(group.getJSONArray("matches")))try{
   if(!"LIVE".equals(m.optString("status")))continue;
   expected++;
   JSONObject h=m.getJSONObject("teamA"),a=m.getJSONObject("teamB"),p=m.getJSONObject("period"),league=group.getJSONObject("competition"),s=m.getJSONObject("score");
   add(h.optString("name"),a.optString("name"),league.getJSONObject("area").optString("name"),league.optString("name"),
    start(m.optString("startDate")),phaseOr(p.optString("type"),p.optString("minute")),s.optString("teamA")+" : "+s.optString("teamB"),h.optString("full"),a.optString("full"));
  }catch(JSONException malformed){}
 }
 void sky(Document doc)throws Exception{
  if(doc.select("[data-match-state]").isEmpty())throw new IOException();
  for(Element node:doc.select("[data-match-state]"))try{
   if(!"live".equalsIgnoreCase(node.attr("data-match-state"))&&Feeds.phase(node.attr("data-match-state")).isEmpty())continue;
   expected++;
   JSONObject m=new JSONObject(node.attr("data-state"));
   if(m.optBoolean("isAbandoned")||m.optBoolean("isResult")||m.optBoolean("isSuspended")){expected--;continue;}
   String state=m.optString("status",node.attr("data-match-state"));
   if(!m.optBoolean("currentlyPlaying")&&Feeds.phase(state).isEmpty())continue;
   JSONObject teams=m.getJSONObject("teams"),home=teams.getJSONObject("home"),away=teams.getJSONObject("away");
   JSONObject h=home.getJSONObject("name"),a=away.getJSONObject("name");
   add(h.optString("full"),a.optString("full"),"",m.getJSONObject("competition").getJSONObject("name").optString("full"),0,state,
    home.getJSONObject("score").optString("current")+" : "+away.getJSONObject("score").optString("current"),h.optString("short"),a.optString("short"));
  }catch(JSONException malformed){}
 }
 void html(Document doc,boolean tr)throws Exception{
  String selector=tr?"a.score-item":"div[data-navigation-url-value^=/en/results-live/]";
  if(doc.select(selector).isEmpty())throw new IOException();
  for(Element node:doc.select(selector+".live")){
   if(tr&&node.select("img[src*=/soccer/]").isEmpty())continue;
   expected++;
   Elements teams=node.select(tr?".live-match-team-name span":"a.clickandstop div.col-span-9");
   if(teams.size()!=2)continue;
   String minute=node.select(tr?".live-minute":"span.text-primary-red").text();
   if(Feeds.phase(minute).isEmpty()&&!minute.matches("(?iu)[0-9]{1,3}['’]?(?:[+] ?[0-9]+['’]?)?|HT|İY|half time|devre arası"))continue;
   String score=node.select(tr?".live-match-score strong":"div.tabular-nums span").text().replaceFirst(" *- *| +"," : ");
   add(teams.get(0).text(),teams.get(1).text(),"","",0,minute,score,"","");
  }
 }
 // Supplementary live tickers supply alternate spellings to existing matches only.
 static final String[] EXTRA={
  "https://www.fotomac.com.tr/canli-skor","https://www.footmercato.net/live",
  "https://www.kicker.de/live","https://www.sportsmole.co.uk/football/live-scores/",
  "https://www.sport1.de/live-ticker","https://www.sportinglife.com/football/live",
  "https://www.sports.ru/football/match/","https://www.fussballdaten.de/live/"};
 static final String[] EXTRA_NAMES={"Fotomaç","Foot Mercato","kicker","Sports Mole","Sport1","Sporting Life","Sports.ru","Fussballdaten"};
 void tickers(Document doc,String selector,String names,String scores,String timer){
  for(Element node:doc.select(selector)){
   Elements teams=node.select(names);
   if(teams.size()!=2)continue;
   String minute=node.select(timer).text();
   if(provider==11&&!"LIVE".equalsIgnoreCase(minute))continue;
   if(provider==8&&"DA".equals(minute))minute="HT";
   if(!minute.matches("[0-9]{1,3}['’]?|HT|LIVE"))minute="CANLI";
   long kickoff=provider==11?start(node.select("meta[itemprop=startDate]").attr("content")):0;
   Elements points=node.select(scores);
   String score=points.size()==2?points.get(0).text()+" : "+points.get(1).text():"";
   add(teams.get(0).text(),teams.get(1).text(),"","",kickoff,minute,score,"","");
  }
 }
 void german(String body)throws Exception{
  int i=body.indexOf("{\"matches\":[{\"id\":\"opta_");
  if(i<0)throw new IOException();
  JSONObject root=(JSONObject)new JSONTokener(body.substring(i)).nextValue();
  for(JSONObject m:objects(root.getJSONArray("matches")))try{
   if(!m.optBoolean("isLive")||!"soccer".equals(m.getJSONObject("sport").optString("sportIdentifier")))continue;
   JSONObject h=m.getJSONObject("homeTeam"),a=m.getJSONObject("awayTeam");
   add(h.optString("name"),a.optString("name"),"",m.getJSONObject("competition").optString("name"),
    start(m.optString("scheduledStartTime")),"CANLI",m.optString("homeScore")+" : "+m.optString("awayScore"),h.optString("shortName"),a.optString("shortName"));
  }catch(JSONException ignored){}
 }
 void sporting(Document doc)throws Exception{
  JSONObject data=new JSONObject(doc.select("script#__NEXT_DATA__").first().data()).getJSONObject("props").getJSONObject("pageProps");
  for(JSONObject m:objects(data.getJSONArray("matches")))try{
   if(!m.optString("state").matches("FIRSTHALF|SECONDHALF|HALFTIME|EXTRATIME|PENALTIES"))continue;
   JSONObject h=m.getJSONObject("team_score_a").getJSONObject("team"),a=m.getJSONObject("team_score_b").getJSONObject("team");
   add(h.optString("name"),a.optString("name"),"",m.optString("homeComp"),start(m.optString("match_date")),m.optString("clock"),"",h.optString("short_name"),a.optString("short_name"));
  }catch(JSONException ignored){}
 }
 void russian(String body)throws Exception{
  for(Element script:Jsoup.parse(body).select("script[type=application/ld+json]"))try{
   for(JSONObject item:objects(new JSONObject(script.data()).optJSONArray("itemListElement"))){
    JSONObject m=item.optJSONObject("item");
    if(m==null||!m.optString("@type").equals("SportsEvent"))continue;
    for(JSONObject prop:objects(m.optJSONArray("additionalProperty"))){
     if(!"matchStatus".equals(prop.optString("name"))||!prop.optString("value").matches("Перерыв|[12]-й тайм|[0-9]{1,3}['’]"))continue;
     JSONObject h=m.getJSONObject("homeTeam"),a=m.getJSONObject("awayTeam");
     add(h.optString("name"),a.optString("name"),"","",start(m.optString("startDate")),"CANLI","",
      h.optString("url").replaceFirst(".*/club/",""),a.optString("url").replaceFirst(".*/club/",""));
    }
   }
  }catch(JSONException ignored){}
 }
 List<Feeds.Match> parse(String data)throws Exception{
  switch(provider){
   case 0:scores(new JSONObject(data));break;
   case 1:espn(new JSONObject(data));break;
   case 2:bbc(data);break;
   case 3:guardian(Jsoup.parse(data));break;
   case 4:goal(Jsoup.parse(data));break;
   case 5:sky(Jsoup.parse(data));break;
   case 6:case 7:html(Jsoup.parse(data),provider==6);break;
   case 8:tickers(Jsoup.parse(data),"tr.match-list-row[data-status=2]","[data-area=home-team-name], [data-area=away-team-name]",".match-list-score [data-area*=score]",".match-minute");break;
   case 9:tickers(Jsoup.parse(data),".matchFull[data-live-value^=playing]",".matchTeam__name",".matchFull__score",".matchFull__time");break;
   case 10:tickers(Jsoup.parse(data),".kick__v100-gameCell:has(.kick__v100-scoreBoard__scoreHolder--live)",".kick__v100-gameCell__team__name",".kick__v100-scoreBoard__scoreHolder--live .kick__v100-scoreBoard__scoreHolder__score","time");break;
   case 11:tickers(Jsoup.parse(data),"a.matchEventContainer[href^=/football/]",".matchEvent-l-teams-team-name","[itemprop=score]","[itemprop=duration]");break;
   case 12:german(data);break;
   case 13:sporting(Jsoup.parse(data));break;
   case 14:russian(data);break;
   case 15:tickers(Jsoup.parse(data),".spiel-row-v2:has(.srv2-ergebnis.is-live)",".srv2-team-name",".srv2-score",".srv2-datum-live-minute");break;
   default:throw new IOException();
  }
  if(expected>0&&rows.isEmpty())throw new IOException("schema");
  return rows;
 }
}
