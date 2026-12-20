package app.dalgatv.izle;

import static org.junit.Assert.*;
import android.os.SystemClock;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class StreamRefreshTest {
 @Test public void catalogAloneCanEnrichButNotInventFixtures()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();
   ScoreBoard b=ScoreTest.sample(0,0,30);
   Feeds.Match m=b.rows.get(0);m.country="Turkey";m.home="Greenfield 96";m.away="Serinspor";
   a.applyScores(b);a.browsing=true;
   a.currentCatalog="{updated:"+System.currentTimeMillis()+",matches:["
     +"{league:'New Cup',country:'Turkey',home:'Grenfield 96',away:'FK Serin SK',id:'1111',stations:[],evidence:['Footlive'],players:{}},"
     +"{league:'New Cup',country:'Turkey',home:'Other',away:'Unrelated',id:'2222',stations:[],evidence:['Footlive'],players:{}}]}";
   a.joinStreams();
   a.linksPool.submit(()->{}).get(4,java.util.concurrent.TimeUnit.SECONDS);
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   assertEquals(1,a.fixtures.size());
   assertEquals("1111",a.fixtures.get(0).eventId);
   assertFalse(a.hasStream(a.fixtures.get(0)));
   a.quiet();
  }
 }
 @Test public void transientFailureCanRecoverWithoutRestart(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();
   a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match game=a.fixtures.get(0);
   String url="https://test.example/transient.m3u8";
   a.candidates(game).put("Full HD",url);a.dirty.clear();
   a.gate.attempted.add(url);a.gate.sampled.add(url);
   a.browsing=true;a.foreground=true;
   a.retryProbe(url,a.seq);
   org.robolectric.shadows.ShadowLooper loop=org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
   loop.idleFor(5,java.util.concurrent.TimeUnit.SECONDS);
   assertFalse(a.gate.attempted.contains(url));
   assertFalse(a.gate.sampled.contains(url));
   a.gate.sampled(url,1080);a.heights.put(url,1080);
   a.refreshList();assertEquals(1,a.shown.size());
   a.quiet();
  }
 }
 @Test public void refreshRetainsOnlyRecentLiveStreams(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();
   a.applyScores(ScoreTest.sample(0,11,30));
   long now=SystemClock.elapsedRealtime();
   for(int i=0;i<12;i++){
    Feeds.Match m=a.fixtures.get(i);
    String url="https://test.example/"+i+".m3u8";
    a.candidates(m).put("▶ HD",url);
    a.heights.put(url,1080);a.gate.finish(url,url,true,true);
    a.verifiedAt.put(url,i==11?now-LiveGate.EXPIRE_MS:now);
   }
   a.fixtures.get(10).time="FT";
   a.resetProbe(true);a.refreshList();
   assertEquals(10,a.shown.size());assertEquals(10,a.gate.passed.size());
   String media="https://test.example/0.m3u8";
   LinkedHashMap<String,String> rebuilding=new LinkedHashMap<>();
   rebuilding.put("▶ HD","https://test.example/new.m3u8");
   a.retainVerified(a.fixtures.get(0),rebuilding,now,System.currentTimeMillis());
   assertEquals(2,rebuilding.size());assertTrue(rebuilding.containsValue(media));
   rebuilding.clear();a.gate.conflicts.add(media);
   a.retainVerified(a.fixtures.get(0),rebuilding,now,System.currentTimeMillis());
   assertTrue(rebuilding.isEmpty());a.gate.conflicts.clear();
   a.retainVerified(a.fixtures.get(0),rebuilding,now+LiveGate.EXPIRE_MS,System.currentTimeMillis());
   assertTrue(rebuilding.isEmpty());
   a.verifiedAt.put(media,now-LiveGate.RECHECK_MS);
   a.maintainChecks();
   assertFalse(a.gate.attempted.contains(media));
   assertTrue(a.hasStream(a.fixtures.get(0)));
   a.verifiedAt.put(media,now-LiveGate.EXPIRE_MS);
   a.maintainChecks();a.refreshList();assertEquals(9,a.shown.size());
   a.resetProbe();assertTrue(a.gate.passed.isEmpty());
  }
 }
}
