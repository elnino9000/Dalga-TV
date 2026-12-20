package app.dalgatv.izle;
import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.widget.ListView;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class MatchLinksTest {
 static final String url="https://media.example/live.m3u8";
 @Test public void rejectsInvalidLinks(){
  long now=System.currentTimeMillis();
  assertFalse(MatchLinks.transferable(url+"?exp=1234567890",now));
  assertFalse(MatchLinks.transferable("https://media.example/player.php",now));
  assertFalse(MatchLinks.transferable("https://user:secret@media.example/live.m3u8",now));
  assertFalse(new MatchLinks.Result(url,720).valid());
  assertTrue(new MatchLinks.Result(url,1080).valid());
  try{
   StreamOptions.install(Collections.singletonList(new String[]{"Demo",url,"","{\"Origin\":\"https://media.example\"}"}));
   assertFalse(MatchLinks.transferable(url,now));
  }finally{StreamOptions.install(Collections.emptyList());}
 }
 static void await(Main a,Feeds.Match game)throws Exception{
  for(int n=0;n<200&&a.matchLinks.pending(game);n++){
   Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(5);
  }
  assertFalse(a.matchLinks.pending(game));a.refreshList();
 }
 @Test public void refreshDoesNotResetPendingScan(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   a.browsing=true;a.indexBusy=true;
   a.gate.sampling.add(url);
   int seq=a.seq;
   a.schedule();a.schedule();
   assertEquals(seq,a.seq);assertTrue(a.gate.sampling.contains(url));
  }
 }
 @Test public void phone()throws Exception{exercise();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tv()throws Exception{exercise();}
 void exercise()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,1,30));
   Feeds.Match game=a.fixtures.get(0);
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   String other="https://video.example/other.m3u8";
   Map<String,String> links=new LinkedHashMap<>();
   links.put("▶ 1080p",url);links.put("▶ 2160p",other);a.shared.rows.put(game,links);
   a.prefs.edit().putBoolean("onlyStreams",true).apply();
   int seq=a.seq;
   a.matchTab(true);assertTrue(a.shown.isEmpty());
   a.matchTab(false);assertEquals(1,a.shown.size());assertEquals(seq,a.seq);
   a.sources(game);
   ListView list=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
   assertEquals(2,list.getCount());assertNull(list.getAdapter().getView(0,null,list).findViewWithTag("vlc"));
   a.sourceDialog.dismiss();
   a.matchLinks.verifier=(link,alt,route)->new MatchLinks.Result(link,1080);
   a.matchLinks.rejected(game,url,url);await(a,game);
   assertEquals(1,a.watchOptions(game).size());assertFalse(a.watchOptions(game).containsValue(url));
   a.shared.samples.put(url,"same");a.shared.samples.put(other,"same");
   assertTrue(a.matchLinks.options(game).isEmpty());a.shared.samples.clear();
   a.matchTab(true);assertEquals(seq,a.seq);assertEquals(1,a.shown.size());
   a.launchRow(0,false);
   list=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
   assertEquals(1,list.getCount());
   list.getAdapter().getView(0,null,list).findViewWithTag("vlc").performClick();
   Intent view=Shadows.shadowOf(a).getNextStartedActivity();
   assertEquals("org.videolan.vlc",view.getPackage());assertEquals(url,view.getDataString());
   a.matchLinks.recovered(game,url,url);a.refreshList();
   assertTrue(a.shown.isEmpty());assertEquals(2,a.watchOptions(game).size());
   a.matchLinks.rejected(game,url,url);await(a,game);
   game.time="FT";assertTrue(a.matchLinks.options(game).isEmpty());
  }
 }
 @Test public void skipInvalidLowDuplicateAndExpired()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match m=a.fixtures.get(0);
   a.matchLinks.verifier=(link,alt,page)->link.contains("dead")?null:new MatchLinks.Result(url,link.contains("low")?720:1080);
   for(String name:Arrays.asList("low","dead"))a.matchLinks.rejected(m,url.replace("live",name),"");
   await(a,m);assertTrue(a.matchLinks.options(m).isEmpty());
   for(String name:Arrays.asList("one","two"))a.matchLinks.rejected(m,url.replace("live",name),"");
   await(a,m);assertEquals(1,a.matchLinks.options(m).size());
   a.gate.conflicts.add(url);assertTrue(a.matchLinks.options(m).isEmpty());a.gate.conflicts.clear();
   org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(60001));
   assertTrue(a.matchLinks.options(m).isEmpty());
  }
 }
}
