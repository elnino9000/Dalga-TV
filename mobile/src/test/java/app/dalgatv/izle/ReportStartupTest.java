package app.dalgatv.izle;

import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.json.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class ReportStartupTest {
 @Test public void mobile()throws Exception{check(false);}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi")
 public void tvMirror()throws Exception{check(true);}
 void check(boolean mirror)throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.get();a.reportReader=url->"";a.scoreReader=url->"";
   activity.setup();a.stopScores();a.quiet();
   a.prefs.edit().putBoolean("onlyStreams",true).apply();
   a.browsing=true;
   String stream="https://video.example/high.m3u8";
   JSONObject row=new JSONObject().put("home","Northvale").put("away","Southshore").put("id","101")
     .put("stations",new JSONArray()).put("players",new JSONObject()).put("evidence",new JSONArray().put("Guide"))
     .put("checked",new JSONArray().put(new JSONObject().put("name","HD").put("url",stream).put("height",1080)));
   String report=new JSONObject().put("updated",System.currentTimeMillis()+1000)
     .put("matches",new JSONArray().put(row)).toString();
   List<String> calls=new CopyOnWriteArrayList<>();
   a.reportReader=url->{
    calls.add(url);
    if(mirror&&url.equals(Feeds.WORLD))throw new java.net.SocketTimeoutException();
    return report;
   };
   a.loadReport(a.seq);a.loadReport(a.seq);
   a.reportPool.submit(()->{}).get(5,TimeUnit.SECONDS);
   org.robolectric.shadows.ShadowLooper loop=Shadows.shadowOf(android.os.Looper.getMainLooper());
   loop.idle();
   assertEquals(mirror?2:1,calls.size());assertEquals(Feeds.WORLD,calls.get(0));
   if(mirror)assertEquals(NetworkPolicy.mirror(Feeds.WORLD),calls.get(1));
   assertTrue(a.fixtures.isEmpty());assertTrue(a.shown.isEmpty());
   ScoreBoard b=ScoreBoard.load(url->{
    if(Scout.FLASH.equals(url))return "<div id='score-data'><h4>League</h4><span class='live'>31'</span>Northvale - Southshore <a class='live' href='/match/10/'>0-0</a></div>";
    throw new java.io.IOException();
   },List.of());
   assertTrue(b.errors.containsAll(Arrays.asList("LiveScore","365Scores","SportyTrader")));
   a.applyScores(b);loop.idleFor(150,TimeUnit.MILLISECONDS);
   a.linksPool.submit(()->{}).get(5,TimeUnit.SECONDS);loop.idle();
   a.refreshList();assertEquals(1,a.shown.size());
   assertTrue(a.watchOptions(a.fixtures.get(0)).containsValue(stream));
   a.quiet();
  }
 }
}
