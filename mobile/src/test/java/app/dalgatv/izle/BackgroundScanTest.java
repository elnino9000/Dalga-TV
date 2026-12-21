package app.dalgatv.izle;

import static org.junit.Assert.*;
import java.util.concurrent.*;
import android.content.Intent;
import android.os.Looper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class BackgroundScanTest {
 @Test public void phone()throws Exception{check();}
 @Test @Config(qualifiers="land-television") public void television()throws Exception{check();}
 void check()throws Exception{
  CountDownLatch release=new CountDownLatch(1);
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.get();
   a.scoreReader=url->{
    if(!Scout.FLASH.equals(url))throw new java.io.IOException();
    release.await(8,TimeUnit.SECONDS);
    return "<div id='score-data'><h4>League</h4><span class='live'>33'</span>North - South <a class='live' href='/match/10/'>1-0</a></div>";
   };
   a.trReader=url->"";a.reportReader=url->"";
   activity.setup();a.prefs.edit().putBoolean("onlyStreams",false).apply();
   int scan=a.seq,generation=a.scoreGeneration;
   assertTrue(a.browsing);
   activity.pause().stop();
   assertTrue(a.backgroundScan);assertTrue(a.browsing);
   assertEquals(scan,a.seq);assertEquals(generation,a.scoreGeneration);
   Intent start=Shadows.shadowOf(a).getNextStartedService();
   assertNotNull(start);
   assertEquals(MatchScanService.class.getName(),start.getComponent().getClassName());
   MatchScanService service=Robolectric.buildService(MatchScanService.class).create().get();
   service.onStartCommand(start,0,1);
   release.countDown();
   a.scoreTask.get(8,TimeUnit.SECONDS);
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   assertEquals(1,a.fixtures.size());
   assertEquals("1 : 0",a.fixtures.get(0).score);
   activity.restart().start().resume();
   assertFalse(a.backgroundScan);assertEquals(scan,a.seq);
   assertEquals(generation,a.scoreGeneration);assertEquals(1,a.shown.size());
   service.onDestroy();
   assertTrue(a.browsing);
   activity.pause().stop();
   Intent again=Shadows.shadowOf(a).getNextStartedService();
   assertNotNull(again);
   MatchScanService second=Robolectric.buildService(MatchScanService.class).create().get();
   second.onStartCommand(again,0,2);
   second.onTaskRemoved(new Intent());
   assertFalse(a.backgroundScan);assertFalse(a.browsing);assertFalse(a.scanActive());
   assertTrue(a.seq>scan);assertTrue(a.scoreGeneration>generation);
   second.onDestroy();
  }finally{release.countDown();}
 }
}
