package app.dalgatv.izle;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class MatchQualityTest {
 @Test public void sharedRefreshDuringPlayback()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();
   ScoreBoard b=ScoreTest.sample(0,0,28);
   b.rows.get(0).home="Westford";b.rows.get(0).away="Highfield";
   a.applyScores(b);a.selectedGame=a.fixtures.get(0);
   a.automatic=true;a.ready=true;a.stopped=false;a.paused=false;
   a.playing="https://test.example/local.m3u8";
   a.currentCatalog="{updated:"+System.currentTimeMillis()+",matches:[{home:'Westford',away:'Highfield',id:'100',stations:[],evidence:['Footlive'],players:{},checked:["
    +"{name:'Standard',height:1080,fps:25,url:'https://test.example/one.m3u8'},"
    +"{name:'Fast',height:1080,fps:50,url:'https://test.example/two.m3u8'}]}]}";
   a.joinStreams();
   a.linksPool.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   assertFalse(a.browsing);
   assertEquals("https://test.example/two.m3u8",a.betterSource(a.selectedGame,720)[1]);
   a.paused=true;assertFalse(a.followingMatch());
   a.stopped=true;
  }
 }
 @Test public void phone(){exercise();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tv(){exercise();}
 void exercise(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,1,22));
   Feeds.Match m=a.fixtures.get(0);
   a.selectedGame=m;a.automatic=true;a.ready=true;a.stopped=false;a.paused=false;
   a.configure(0);
   assertTrue(a.engine.getTrackSelectionParameters().forceHighestSupportedBitrate);
   assertEquals(1080,a.engine.getTrackSelectionParameters().minVideoHeight);
   assertEquals(1080,a.minHeight());
   assertFalse(a.browsing);assertTrue(a.followingMatch());
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   Map<String,String> links=new LinkedHashMap<>();
   a.shared.rows.put(m,links);
   a.playing="https://test.example/a.m3u8";
   links.put("▶ 720p · A",a.playing);
   assertNull(a.betterSource(m,720));
   links.put("▶ 1080p · B","https://test.example/b.m3u8");
   links.put("▶ 1440p · C","https://test.example/c.m3u8");
   a.shared.picture.put("https://test.example/c.m3u8","uncertain");
   assertEquals("▶ 1440p · C",a.betterSource(m,720)[0]);
   a.triedUpgrades.add("https://test.example/c.m3u8");
   assertEquals("▶ 1080p · B",a.betterSource(m,720)[0]);
   links.put("▶ 1440p · D","https://test.example/d.m3u8");
   assertEquals("▶ 1440p · D",a.betterSource(m,720)[0]);
   a.failedSources.add("https://test.example/d.m3u8");
   a.failedSources.add("https://test.example/c.m3u8");
   assertEquals("▶ 1080p · B",a.betterSource(m,720)[0]);
   assertNull(a.betterSource(m,1080));
   a.automatic=false;assertFalse(a.followingMatch());
   a.automatic=true;a.prefs.edit().putBoolean("matchHd",false).apply();a.configure(0);
   assertFalse(a.followingMatch());assertFalse(a.engine.getTrackSelectionParameters().forceHighestSupportedBitrate);
   assertEquals(1080,a.engine.getTrackSelectionParameters().minVideoHeight);
   a.stopped=true;
  }
 }
}
