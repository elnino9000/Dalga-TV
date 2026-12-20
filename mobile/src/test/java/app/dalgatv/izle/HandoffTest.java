package app.dalgatv.izle;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.json.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class HandoffTest {
 static void select(Recorder a,int row,int choice){
  a.played=null;
  a.launchRow(row,false);
  assertNull(a.played);
  assertNotNull(a.sourceDialog);
  assertEquals(android.view.Gravity.BOTTOM,a.sourceDialog.getWindow().getAttributes().gravity&android.view.Gravity.VERTICAL_GRAVITY_MASK);
  android.widget.ListView choices=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
  assertNotNull(choices);
  assertTrue(choice<choices.getCount());
  choices.performItemClick(null,choice,choice);
 }
 public static class Recorder extends Main {
  String played,sampled;
  boolean watching;
  int advances;
  @Override void nextMatchSource(){advances++;}
  @Override boolean watchScan(){return watching;}
  @Override void sampleDirect(String url,int owner){sampled=url;}
  @Override void playSource(String label,String url){played=url;}
 }
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void television()throws Exception{check();}
 @Test @Config(qualifiers="w420dp-h900dp-port-mdpi") public void phone()throws Exception{check();}
 void check()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Recorder> activity=Robolectric.buildActivity(Recorder.class)){
   Recorder a=activity.setup().get();a.stopScores();a.quiet();
   ScoreBoard b=ScoreTest.sample(0,0,20);
   Feeds.Match m=b.rows.get(0);m.home="Şimşek FK";m.away="Güneşspor";
   a.applyScores(b);
   String full="https://test.example/high.m3u8";
   JSONArray links=new JSONArray().put(new JSONObject().put("url","https://test.example/low.m3u8").put("name","A").put("height",720))
    .put(new JSONObject().put("url",full).put("name","B").put("height",1080));
   JSONObject guide=new JSONObject().put("home","Lightning").put("away","Sunshine").put("id","123")
    .put("homeNames",new JSONArray().put("simsekfk")).put("awayNames",new JSONArray().put("gunesspor"))
    .put("stations",new JSONArray()).put("players",new JSONObject()).put("checked",links);
   a.currentCatalog=new JSONObject().put("updated",System.currentTimeMillis()).put("matches",new JSONArray().put(guide)).toString();
   a.browsing=true;a.joinStreams();
   a.linksPool.submit(()->{}).get(6,java.util.concurrent.TimeUnit.SECONDS);
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   a.browsing=false;a.refreshList();
   assertEquals(1,a.shown.size());select(a,0,0);assertEquals(full,a.played);
   Feeds.Match original=a.selectedGame;
   a.shared.picture.put(full,"uncertain");
   a.shared.picture.put("https://test.example/low.m3u8","pitch");
   select(a,0,0);assertEquals(full,a.played);assertTrue(a.matchQueue.isEmpty());
   assertEquals(1,a.watchOptions(original).size());
   a.shared.picture.put(full,"teams");select(a,0,0);assertEquals(full,a.played);
   a.shared.picture.clear();
   a.unstable.put(full,android.os.SystemClock.elapsedRealtime()+120000);
   select(a,0,0);assertEquals(full,a.played);assertTrue(a.matchQueue.isEmpty());
   a.unstable.put(full,0L);select(a,0,0);assertEquals(full,a.played);
   a.stopped=false;a.paused=false;a.ready=false;
   a.firstFrameTimeout(a.playId-1);assertEquals(0,a.advances);
   a.firstFrameTimeout(a.playId);assertEquals(1,a.advances);
   a.ready=true;a.firstFrameTimeout(a.playId);assertEquals(1,a.advances);
   a.stopped=true;a.ready=false;
   a.candidates(original).put("▶ Test",full);a.gate.finish(full,full,true,true);
   a.heights.put(full,720);
   a.verifiedAt.put(full,android.os.SystemClock.elapsedRealtime());
   assertTrue(a.watchOptions(original).isEmpty());
   a.verifiedAt.remove(full);
   assertEquals(1,a.watchOptions(original).size());
   assertEquals(1080,Scout.height(a.watchOptions(original).keySet().iterator().next()));
   select(a,0,0);assertEquals(full,a.played);
   m.home="Simsek";m.league="Another league name";m.score="2 : 1";
   a.applyScores(b);assertSame(original,a.fixtures.get(0));assertEquals("2 : 1",original.score);
   a.applyScores(new ScoreBoard());assertEquals(1,a.shown.size());
   a.played=null;select(a,0,0);assertEquals(full,a.played);
   String player=Feeds.LIVE+"/webplayer.php?t=ifr&eid=123&lid=1&si=1";
   original.web.put("HD",player);original.eventId="123";original.videoHeights.put(player,1080);
   a.resolved.put(player,full);
   Feeds.Match partial=new Feeds.Match();partial.eventId="123";
   partial.web.put("Other",player.replace("lid=1","lid=2"));
   a.mergeEvent(original,partial);
   assertTrue(original.web.containsValue(player));
   assertEquals(1080,(int)original.videoHeights.get(player));
   original.web.clear();a.resolved.clear();
   a.watching=true;a.vh=720;a.preparedStream=full;
   String ultra="https://test.example/ultra.m3u8";
   a.candidates(original).put("720p","https://test.example/another.m3u8");
   a.candidates(original).put("2160p",ultra);
   a.pump();assertEquals(ultra,a.sampled);assertNull(a.probe);
   a.quiet();assertFalse(a.gate.attempted.contains(ultra));
   a.pump();assertTrue(a.gate.sampling.contains(ultra));
   a.gate.sampled(ultra,2160);a.heights.put(ultra,2160);
   a.refreshList();select(a,0,1);assertEquals(full,a.played);select(a,0,0);assertEquals(ultra,a.played);
   a.pump();assertEquals("https://test.example/another.m3u8",a.sampled);
   a.gate.sampled(a.sampled,720);a.heights.put(a.sampled,720);
   a.verifiedAt.put(a.sampled,android.os.SystemClock.elapsedRealtime()-LiveGate.RECHECK_MS);
   a.retryMatchChecks(original);assertFalse(a.gate.attempted.contains(a.sampled));
   assertTrue(a.gate.passed.containsKey(a.sampled));
   a.watching=false;b.rows.clear();a.applyScores(b);assertTrue(a.shown.isEmpty());
  }
 }
}
