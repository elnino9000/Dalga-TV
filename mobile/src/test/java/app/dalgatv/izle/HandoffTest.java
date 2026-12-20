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
 public static class Recorder extends Main {
  String played;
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
   assertEquals(1,a.shown.size());a.launchRow(0,false);assertEquals(full,a.played);
   Feeds.Match original=a.selectedGame;
   m.home="Simsek";m.league="Another league name";m.score="2 : 1";
   a.applyScores(b);assertSame(original,a.fixtures.get(0));assertEquals("2 : 1",original.score);
   a.applyScores(new ScoreBoard());assertEquals(1,a.shown.size());
   a.played=null;a.launchRow(0,false);assertEquals(full,a.played);
   b.rows.clear();a.applyScores(b);assertTrue(a.shown.isEmpty());
  }
 }
}
