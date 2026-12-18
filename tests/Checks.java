package app.dalgatv.izle;
import java.nio.file.*;
import java.util.*;
class Checks {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Catalog c=new Catalog(new String(Files.readAllBytes(Paths.get("channels.json")),"UTF-8"));
  check(c.rows.size()>=120);
  for(String[] row:c.rows){
   List<String> links=c.backups.get(row[2]);check(links.size()<=4&&links.get(0).equals(row[2]));
  }
  check(Feeds.same("KASIMPAŞA","Kasımpaşa")&&Feeds.same("Iğdır FK","Igdir FK"));
  check(Feeds.same("H. Petach-Tikva","Хапоэль Петах-Тиква")&&Feeds.same("الخليج","Al-Khaleej"));
  check(!Feeds.same("Al Hilal","Al Hilal U21"));
  Feeds.Match m=new Feeds.Match();m.home="Kasımpaşa";m.away="Fenerbahçe";
  check(Feeds.listed(m,"Касымпаша – Фенербахче HD")&&!Feeds.listed(m,"Kasimpasa vs Amed"));
  String body="<title>Football</title><table width='90%'><tr><td><a class='live' href='/enx/eventinfo/1234_game/'>Kasimpasa – Fenerbahce</a><img src='/live.gif'></td></tr></table>";
  List<Feeds.Match> rows=new ArrayList<>();rows.add(m);
  Feeds.events(rows,body);Feeds.events(rows,body.replace("Kasimpasa","Касымпаша"));
  check(rows.size()==1&&m.eventId.equals("1234"));
  Feeds.players(m,"<a href='/webplayer.php?t=ifr&eid=1234&lid=1&si=1'></a><a href='/webplayer.php?t=ifr&eid=6&lid=3&si=1'></a>");
  check(m.web.size()==1);
  m.web.put("Turkish","https://livetv.sx/webplayer.php?eid=1234&lid=7");
  check(m.turkish()&&m.ranked().keySet().iterator().next().equals("Turkish"));
  check(Feeds.same("Галатасарай","Galatasaray SK")&&Feeds.same("بشكتاش","BEŞİKTAŞ"));
  List<Feeds.Match> tr=new ArrayList<>();
  Feeds.events(tr,body.replace("Football","Futbol").replace("/enx/","/tr/"));
  check(tr.size()==1&&tr.get(0).turkish());
  String page="https://aliez.click/aliez-player.php?id=456";
  String link=Feeds.LIVE+"/webplayer.php?t=ifr&c=4&eid=1234&lid=4&si=1";
  m.web.put("test",link);
  Feeds.correct(m,new org.json.JSONObject("{1234:{4:'"+page+"'}}"));
  check(page.equals(m.routes.get(link)));
  Feeds.correct(m,new org.json.JSONObject("{1234:{4:'exclude'}}"));
  check(!m.web.containsValue(link));
  check(Feeds.embed("<iframe src='//ads.example'></iframe><iframe allowfullscreen src='"+page+"'></iframe>").equals(page));
  check(!Feeds.playerPage("https://aliez.click.example/aliez-player.php?id=4"));
  check(Feeds.media("pl.init('//a1.azplay99.me/hls/streama1/index.m3u8?x=1',").endsWith("m3u8?x=1"));
  check(Feeds.media("pl.init('//example.com/other.m3u8')").isEmpty());
  org.json.JSONObject sports=new org.json.JSONObject(new String(Files.readAllBytes(Paths.get("events.json")),"UTF-8"));
  Feeds.Match testMatch=new Feeds.Match();testMatch.home="Amed";testMatch.away="Göztepe";testMatch.country="turkey";
  testMatch.stations.put("beIN Sports 2 Turkey · Turkey","");
  check(Feeds.sportOptions(testMatch,sports).size()==1);
  check(Feeds.sportOptions(testMatch,sports).keySet().iterator().next().contains("1080p · beIN Sports 2"));
  testMatch.stations.clear();testMatch.stations.put("beIN Sports 2 · France","");
  check(Feeds.sportOptions(testMatch,sports).isEmpty());
  check(!Feeds.validSport("http://edge01.cdn.omxx.net.example/a.m3u8"));
  testMatch.eventId="749001559";
  check(Feeds.sportOptions(testMatch,sports).size()==1);
  String playlist="#EXTINF:-1 tvg-id=\"TV1.tr@HD\",TV1\nhttps://sample.example/a.m3u8\n";
  check(new Catalog(Catalog.fallback(playlist)).rows.size()==1);
  check(Feeds.playlist("#EXTINF:-1,DASH\nhttps://sample.example/b.mpd").size()==1);
  Directory d=Directory.build(Arrays.asList(playlist));m.stations.put("TV1 · Turkey","");
  check(d.find(m).size()==1);
  check(Arrays.equals(Directory.frame(1280,591,1920,1080,0),new int[]{1280,591}));
  String feed="{updated:10000000,matches:[{home:'Nice',away:'Toulouse',league:'France',id:'123',stations:['Sports TV'],players:{video:'https://livetv.sx/webplayer.php?eid=123&lid=1',bad:'https://bad.example/video'}}]}";
  List<Feeds.Match> remote=new ArrayList<>();
  check(Feeds.world(remote,feed,10000000)==1&&remote.get(0).web.size()==1);
  check(Feeds.world(remote,feed,10000010)==1&&remote.size()==1);
  check(Feeds.world(remote,feed,12000000)==0);
  System.out.println("Catalog, aliases, event IDs, guides, playlists and layout OK");
 }
}
