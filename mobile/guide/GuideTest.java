package app.dalgatv.izle;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import static app.dalgatv.izle.BroadcastGuide.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class GuideTest {
 static String sample="<div data-row class='tvg-row tvg-row--live'><div class=tvg-team><a class=tvg-row__link><span>North City</span><span class=tvg-sr> vs South United</span></a></div><div class=tvg-team><span aria-hidden=true>South United</span></div><div class=tvg-channels><span class=tvg-chip title='Sport 1: Turkey, Spain'><span>Sport 1</span><small>TR</small></span><span class=tvg-chip hidden title='Sport 2: Turkey'><span>Sport 2</span></span></div></div>";
 @Test public void regions(){
  BroadcastGuide guide=new BroadcastGuide();guide.odd(sample+sample.replace("--live","--finished"),0);
  assertEquals(1,guide.games.size());Game g=guide.games.get(0);
  Map<String,Channel> pool=new LinkedHashMap<>();
  playlist(pool,"#EXTM3U\n#EXTINF:-1 tvg-id=\"sport1.tr\",Sport 1\nhttps://media.example/1.m3u8\n");
  guide.connect(pool);assertEquals(3,g.channels.size());
  assertEquals(1,g.channels.get("tr/sport1").urls.size());
  assertTrue(g.channels.get("es/sport1").urls.isEmpty());
  assertTrue(g.channels.get("tr/sport2").urls.isEmpty());
 }
 @Test public void editions(){
  assertEquals(key("Sport 2 Serbia","rs"),key("Sport 2","rs"));
  assertNotEquals(key("Sport 2","rs"),key("Sport 1","rs"));
  assertNotEquals(key("Sport+","rs"),key("Sport","rs"));
  assertNotEquals(key("Sport UHD","rs"),key("Sport","rs"));
  BroadcastGuide guide=new BroadcastGuide();guide.odd(sample,0);
  Map<String,Channel> pool=new HashMap<>();
  guide.extend(pool,"#EXTINF:-1 tvg-id=\"sport1.es\",Sport 1 (1080p)\nhttps://media.example/live.m3u8\n");
  assertEquals(1,pool.size());assertTrue(pool.containsKey("es/sport1"));
 }
 @Test public void collision(){
  BroadcastGuide guide=new BroadcastGuide();
  guide.odd(sample+sample.replace("North City","East Football").replace("South United","Western Town"),0);
  assertEquals(2,guide.games.size());
  Map<String,Channel> pool=new HashMap<>();
  channel(pool,"Sport 1","tr").offer("https://media.example/hd.m3u8",2160);
  guide.connect(pool);
  for(Game g:guide.games)assertTrue(g.channels.get("tr/sport1").urls.isEmpty());
  assertEquals(1,pool.get("tr/sport1").urls.size());
  assertEquals(1,guide.liveStations.size());
  assertEquals(1,guide.liveChannels().size());
 }
 @Test public void networkBoundary()throws Exception{
  assertTrue(Feeds.normalPort(new java.net.URL("http://video.example:8001/live.m3u8")));
  assertFalse(Feeds.normalPort(new java.net.URL("http://video.example:22/live.m3u8")));
  java.net.URL url=new java.net.URL("https://trt.daioncdn.net/a.m3u8");
  assertTrue(Feeds.delivery(url,new java.net.URL("https://tv.medya.trt.com.tr/a.ts")));
  assertFalse(Feeds.delivery(url,new java.net.URL("https://tv.medya.trt.com.tr.other.org/a.ts")));
  assertFalse(Feeds.delivery(url,new java.net.URL("http://tv.medya.trt.com.tr/a.ts")));
  assertFalse(Feeds.delivery(url,new java.net.URL("https://127.0.0.1/a.ts")));
 }
 @Test public void countryScopedAlias()throws Exception{
  BroadcastGuide g=new BroadcastGuide();g.odd(sample,0);
  Map<String,Channel> pool=new LinkedHashMap<>();
  String body="#EXTINF:-1 tvg-id=\"Alpha.tr@HD\",Other Title\nhttps://media.example/a.m3u8";
  g.editions(pool,body,"[[\"Alpha.tr\",\"Sport 1\"]]");
  assertEquals(1,pool.get("tr/sport1").urls.size());assertNull(pool.get("es/sport1"));
  pool.clear();
  g.editions(pool,body,"[[\"Alpha.tr\",\"Sport 1\"],[\"Beta.tr\",\"Sport 1\"]]");
  assertTrue(pool.isEmpty());
 }
 @Test public void phone(){navigation();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tv(){navigation();}
 void navigation(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();a.data.guide.odd(sample,0);a.render(true);
   assertEquals(1,a.items.size());a.items.get(0).action.run();assertEquals(3,a.items.size());
   Channel c=a.selected.channels.get("tr/sport1");
   for(int h:new int[]{720,1080,2160,1440}){
    String url="https://media.example/"+h+".m3u8";
    c.offer(url,720);a.check.results.put(url,new SignalCheck.Signal(h,1200));
   }
   assertEquals(3,a.check.ready(c).size());assertEquals(2160,a.check.best(c));
   a.render(false);assertEquals("▶ 2160p",a.items.get(0).tag);
   a.stopVideo();a.onBackPressed();assertNull(a.selected);
   a.data.guide.liveStations.put(c.id,c);
   Channel low=new Channel("Low","de");String l="https://media.example/sl.m3u8";
   low.offer(l,2160);a.data.guide.liveStations.put(low.id,low);a.check.record(l,720,0);
   a.render(true);
   assertEquals(1,a.quick.getChildCount());assertEquals(0,a.rail.getVisibility());
   assertTrue(a.items.get(0).tag.contains("2160p"));
   assertTrue(((android.widget.TextView)a.quick.getChildAt(0)).getText().toString().contains("2160p"));
   a.nav.getChildAt(2).performClick();assertEquals(2,a.tab);assertEquals(8,a.rail.getVisibility());
  }
 }
}
