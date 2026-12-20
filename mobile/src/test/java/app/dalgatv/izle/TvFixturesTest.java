package app.dalgatv.izle;
import static org.junit.Assert.*;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w960dp-h540dp-land-television-mdpi")
public class TvFixturesTest {
 private void layout(Main a){
  int spec=View.MeasureSpec.EXACTLY;
  a.root.measure(View.MeasureSpec.makeMeasureSpec(960,spec),View.MeasureSpec.makeMeasureSpec(540,spec));
  a.root.layout(0,0,960,540);
 }
 private void verify(Main a){
  String url="https://test.example/live.m3u8";
  a.candidates(a.fixtures.get(1)).put("HD",url);
  a.gate.finish(url,url,true,true);a.heights.put(url,1080);
  a.refreshList();layout(a);
  assertEquals(1,a.shown.size());assertEquals("1",a.shown.get(0)[3]);
  assertTrue(a.list.getChildCount()>0);
  assertTrue(((Main.MatchCard)a.list.getChildAt(0).getTag()).status.getText().toString().contains("1080p"));
 }
 @Test public void visibleBeforeVerificationThenPlayable(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();assertTrue(a.tv);
   a.applyScores(ScoreTest.sample(0,11,20));layout(a);
   assertEquals(12,a.fixtures.size());assertEquals(12,a.shown.size());
   assertTrue(a.list.getChildCount()>0);
   assertTrue(a.direct(a.fixtures.get(0)).isEmpty());
   verify(a);
  }
 }
 @Test @Config(qualifiers="w420dp-h900dp-port-mdpi") public void mobileStillFilters(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();assertFalse(a.tv);
   a.applyScores(ScoreTest.sample(0,11,20));
   assertEquals(12,a.fixtures.size());assertTrue(a.shown.isEmpty());verify(a);
  }
 }
 @Test public void initiallyLowRenditionCanUpgrade(){lateFormat(720);}
 @Test public void explicitFilterAndLateTvFormat(){lateFormat(0);}
 void lateFormat(int initial){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();
   a.prefs.edit().putBoolean("onlyStreams",true).apply();
   a.applyScores(ScoreTest.sample(0,11,20));layout(a);
   assertTrue(a.shown.isEmpty());assertTrue(a.emptyMatches.getText().toString().contains("12 canlı maç"));
   String url="https://test.example/tv.m3u8";
   a.candidates(a.fixtures.get(1)).put("HD",url);
   if(initial>0){
    a.gate.sampled(url,initial,1080);a.heights.put(url,initial);
    assertEquals(url,a.gate.next(java.util.Collections.singletonList(a.candidates(a.fixtures.get(1))),a.heights));
   }
   Main.Probe probe=a.new Probe(url);
   a.probe=probe;probe.stream=url;
   java.util.concurrent.atomic.AtomicBoolean late=new java.util.concurrent.atomic.AtomicBoolean();
   Class<androidx.media3.exoplayer.ExoPlayer> type=androidx.media3.exoplayer.ExoPlayer.class;
   probe.check=(androidx.media3.exoplayer.ExoPlayer)java.lang.reflect.Proxy.newProxyInstance(
     type.getClassLoader(),new Class<?>[]{type},(obj,method,args)->{
      switch(method.getName()){
       case "getVideoSize":return androidx.media3.common.VideoSize.UNKNOWN;
       case "isCurrentMediaItemLive":case "isCurrentMediaItemDynamic":return true;
       case "getVideoFormat":return late.get()?new androidx.media3.common.Format.Builder().setHeight(1080).build():initial==0?null:new androidx.media3.common.Format.Builder().setHeight(initial).build();
       case "removeListener":case "release":return null;
       default:throw new AssertionError(method.getName());
      }
     });
   probe.onRenderedFirstFrame();assertSame(probe,a.probe);assertTrue(a.direct(a.fixtures.get(1)).isEmpty());
   late.set(true);probe.onEvents(probe.check,null);
   a.refreshList();layout(a);
   assertNull(a.probe);assertEquals(1,a.shown.size());assertEquals("1",a.shown.get(0)[3]);
   a.prefs.edit().putBoolean("onlyStreams",false).apply();a.refreshList();
   assertEquals(12,a.shown.size());
  }
 }
}
