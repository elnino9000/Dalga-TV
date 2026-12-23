package app.dalgatv.izle;
import static org.junit.Assert.*;
import static app.dalgatv.izle.BroadcastGuide.*;
import java.net.URL;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class NationalTest {
 @Test public void providerBoundaries()throws Exception{
  for(String tenant:new String[]{"demiroren","ciner","tv8","dogus"}){
   URL master=new URL("https://"+tenant+".daioncdn.net/live.m3u8");
   String segment="https://"+tenant+"-live.daioncdn.net/video.ts";
   assertTrue(Feeds.delivery(master,new URL(segment)));
   assertFalse(Feeds.delivery(master,new URL(segment.replace(".net/",".net.other.example/"))));
   assertFalse(Feeds.delivery(master,new URL(segment.replace("https","http"))));
   assertFalse(Feeds.delivery(master,new URL("https://other-live.daioncdn.net/video.ts")));
  }
 }
 @Test public void atvRequiresKnownRenditionAndVideoSample()throws Exception{
  String master="https://raw.githubusercontent.com/kadirsener1/livetv/refs/heads/main/vavoo/atv.m3u8";
  String layer="http://31.43.191.202:8008/sunshine/rotating_1-2/hls/index.m3u8";
  String header="#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=8000000\n";
  assertEquals(java.util.Collections.singletonList(layer),Feeds.hdLayers(master,header+layer));
  assertFalse(Feeds.delivery(new URL(master),new URL(layer)));
  assertTrue(Feeds.hdLayers(master.replace("atv.","other."),header+layer).isEmpty());
  for(String other:new String[]{layer.replace("202:","203:"),layer.replace("8008","80"),layer+"?x",layer.replace("rotating_1-2","..")})
   assertTrue(Feeds.hdLayers(master,header+other).isEmpty());
  java.util.Map<String,Channel> pool=new java.util.HashMap<>();
  domestic(pool,"[{\"name\":\"ATV\",\"category\":\"Genel\",\"urls\":[\""+master+"\"],\"heights\":[1080]}]");
  assertTrue(pool.get(key("ATV","tr")).urls.containsKey(master));
 }
 @Test public void stationAliases(){
  assertEquals(key("S Sport","tr"),key("S Sport 1 HD","tr"));
  assertNotEquals(key("S Sport","tr"),key("S Sport 2","tr"));
  assertNotEquals(key("S Sport","tr"),key("S Sport +","tr"));
  assertEquals(key("NOW","tr"),key("NOW TV","tr"));
  assertNotEquals(key("NOW","gb"),key("NOW TV","gb"));
 }
 @Test public void phone(){checkMenu();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void television(){checkMenu();}
 void checkMenu(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();a.nationalServices();a.nationalTab.performClick();
   assertEquals(25,a.visibleChannels.size());
   String sport=key("S Sport","tr"),d=key("Kanal D","tr");
   assertTrue(a.visibleChannels.containsKey(key("S Sport 2","tr")));
   assertTrue(a.items.stream().anyMatch(r->r.id.equals(sport)&&r.tag.contains("S Sport Plus")&&r.color!=Main.GREEN));
   String url="https://media.example/kanald.m3u8";
   channel(a.data.pool,"Kanal D","tr").offer(url,1080);a.check.record(url,720,0);a.render(false);
   assertTrue(a.items.stream().anyMatch(r->r.id.equals(d)&&r.tag.contains("Yayıncı")));
   a.check.record(url,1080,4700,25);a.render(false);
   assertEquals(1,a.items.stream().filter(r->r.id.equals(d)&&r.tag.contains("1080p")).count());
   assertEquals(25,a.visibleChannels.size());
   a.searchField.setText("ssport");assertEquals(2,a.items.size());
   a.heading.performClick();assertTrue(a.visibleChannels.isEmpty());
  }
 }
}
