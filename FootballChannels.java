package app.dalgatv.izle;

import java.util.*;
import java.util.regex.Pattern;
import org.json.*;
import static app.dalgatv.izle.BroadcastGuide.*;

// Programme evidence is regional and temporary. Historical guide entries alone
// do not prove a football broadcast (some guides also cover other sports).
final class FootballChannels {
 static final int LIVE=0,SOON=1,DEDICATED=2,LISTED=3,REGULAR=4,HIDDEN=5;
 static final Pattern OTHER=Pattern.compile("basket|voley|volley|baloncesto|pallacanestro|pallavolo|nba|wnba|nfl|nhl|mlb|americanfootball|rugby|hockey|handball|tennis|tenis|golf|cricket|baseball|motogp|formula1|formulaone|motorsport|darts|boxing|fight|combat|racing|esportschannel|motori|motorvision|cycling|billiard|snooker|poker|pickleball|kabaddi|lacrosse|wrestling|(?:^|sports?)mma|^f1channel|^khl|баскетбол|волейбол|хоккей|(?:skysports?|dazn|canalplus)f1");
 static final Pattern FOOT=Pattern.compile("football|soccer|futbol|futebol|fussball|fußball|calcio|fotboll|fotball|voetbal|футбол|bundesliga|laliga|premierleague|championsleague|ligadecampeones|ligue1plus|canalplusfoot|daznproleague|uefatv|fifaplus|كرةالقدم");
 static final Pattern REPLAY=Pattern.compile("highlights|replay|news|radio|classic|archive");
 final Set<String> known=new HashSet<>();
 final Map<String,Integer> cache=new HashMap<>();
 void read(String raw)throws JSONException{
  JSONArray rows=new JSONArray(raw);
  for(int i=0;i<rows.length();i++){
   JSONArray row=rows.getJSONArray(i);
   for(int j=0;j<row.length();j++){
    if(j==1)continue;
    String name=row.getString(j);
    for(String region:row.getString(1).split(" "))known.add(key(name,region));
    known.add(key(name,"int"));
   }
  }
  known.remove("");cache.clear();
 }
 int base(Channel c){
  return cache.computeIfAbsent(c.id,id->{
   String label=Feeds.norm(c.name.replace("+"," Plus "));
   if(OTHER.matcher(label).find()||REPLAY.matcher(label).find())return HIDDEN;
   if(FOOT.matcher(label).find())return DEDICATED;
   return known.contains(id)?REGULAR:HIDDEN;
  });
 }
 static final class Schedule {
  // Exact regional IDs from football schedules, independent of current kickoff times.
  final Set<String> previous=new HashSet<>();
  final Map<String,Long> liveUntil=new HashMap<>();
  final Map<String,Long> next=new HashMap<>();
  void index(BroadcastGuide guide,long now){
   liveUntil.clear();next.clear();previous.clear();
   for(Game g:guide.games){
    Feeds.Match m=g.match;
    if(!"Futbol".equals(m.sport)||OTHER.matcher(Feeds.norm(m.league==null?"":m.league)).find())continue;
    for(Channel c:g.channels.values()){
     if(c==g.backup||c.region.isEmpty()||c.id.isEmpty())continue;
     previous.add(c.id);
     if(m.live(now))liveUntil.put(c.id,now+15*60000L);
     else if(m.scheduled&&m.start>=now&&m.start-now<=86400000L)
      next.merge(c.id,m.start,Math::min);
    }
   }
  }
 }
 int rank(Channel c,Schedule schedule,long now){
  if(c.national())return REGULAR;
  int fallback=base(c);
  Long until=schedule.liveUntil.get(c.id),start=schedule.next.get(c.id);
  if(until==null&&start==null&&!schedule.previous.contains(c.id))return fallback;
  if(fallback==HIDDEN){
   String label=Feeds.norm(c.name);
   if(OTHER.matcher(label).find()||REPLAY.matcher(label).find())return HIDDEN;
  }
  if(until!=null&&until>now)return LIVE;
  if(start!=null&&start>=now-10*60000L){
   if(start<=now+90*60000L)return SOON;
   return Math.min(fallback,LISTED);
  }
  // Keep previously established football stations in the session after promotion expires.
  return Math.min(fallback,REGULAR);
 }
}
