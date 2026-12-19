package app.dalgatv.izle;

import static org.junit.Assert.*;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class ScoreTest {
 static ScoreBoard sample(int from,int to,int minute){
  ScoreBoard b=new ScoreBoard();b.success=true;
  for(int i=from;i<=to;i++){
   Feeds.Match m=new Feeds.Match();m.home="Home "+i;m.away="Away "+i;
   m.league="Test league";m.time=""+minute;m.score=minute<40?"0 : 0":"1 : 0";
   m.evidence.add("LiveScore");b.rows.add(m);
  }
  return b;
 }
 static void layout(Main a){
  int spec=View.MeasureSpec.EXACTLY;
  a.list.measure(View.MeasureSpec.makeMeasureSpec(800,spec),View.MeasureSpec.makeMeasureSpec(1200,spec));
  a.list.layout(0,0,800,1200);
 }
 @Test public void automaticFallbackRefresh()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.quiet();
   java.util.concurrent.atomic.AtomicInteger clock=new java.util.concurrent.atomic.AtomicInteger(30);
   a.scoreReader=url->{
    if(!Scout.FLASH.equals(url))throw new java.io.IOException();
    int t=clock.incrementAndGet();
    return "<div id='score-data'><h4>League</h4><span class='live'>"+t+"'</span>North - South <a class='live' href='/match/10/'>"+(t-31)+"-0</a></div>";
   };
   org.robolectric.shadows.ShadowLooper loop=org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
   a.startScores();a.scoreTask.get(5,java.util.concurrent.TimeUnit.SECONDS);loop.idle();
   assertEquals(1,a.shown.size());assertEquals("0 : 0",a.fixtures.get(0).score);
   assertTrue(a.notice.getText().toString().contains("LiveScore"));
   loop.idleFor(45,java.util.concurrent.TimeUnit.SECONDS);
   a.scoreTask.get(5,java.util.concurrent.TimeUnit.SECONDS);loop.idle();
   assertEquals("1 : 0",a.fixtures.get(0).score);assertEquals("32'",a.fixtures.get(0).time);
  }
 }
 @Test public void noStreamScrollAndQuality(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();
   assertNotNull(a.cast);assertNotNull(a.engine);
   assertFalse(a.onlyStreams());
   a.applyScores(sample(0,39,39));assertEquals(40,a.shown.size());
   layout(a);a.list.setSelectionFromTop(13,-25);layout(a);
   int pos=a.list.getFirstVisiblePosition();
   assertTrue(pos>0);
   View first=a.list.getChildAt(0);int top=first.getTop();
   Main.MatchCard card=(Main.MatchCard)first.getTag();
   assertEquals("Yayın bulunamadı",card.status.getText().toString());
   a.applyScores(sample(0,39,40));layout(a);
   assertSame(first,a.list.getChildAt(0));
   assertEquals("1 : 0",card.score.getText().toString());
   assertEquals("40′",card.clock.getText().toString());
   assertEquals(top,first.getTop());
   a.applyScores(sample(1,40,41));layout(a);
   assertEquals(pos-1,a.list.getFirstVisiblePosition());
   assertEquals(top,a.list.getChildAt(0).getTop());
   assertEquals("Home 40",a.fixtures.get(39).home);
   a.prefs.edit().putBoolean("onlyStreams",true).apply();a.refresh();
   assertTrue(a.shown.isEmpty());
   Feeds.Match game=a.fixtures.get(3);
   for(int h:new int[]{720,1080}){
    String url="https://example.org/"+h+".m3u8";
    game.checked.put("▶ "+h+"p",url);
    a.heights.put(url,h);a.gate.sampled(url,h);a.cachedStreams.clear();a.refresh();
    assertEquals(1,a.shown.size());
    assertEquals(url,a.direct(game).values().iterator().next());
   }
   assertEquals(0,a.minHeight());
   a.applyScores(sample(1,0,42));
   assertEquals("Şu an canlı maç yok",a.emptyMatches.getText().toString());
  }
 }
}
