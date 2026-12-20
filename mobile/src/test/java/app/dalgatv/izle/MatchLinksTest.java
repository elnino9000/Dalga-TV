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
 @Test public void independentRowsSurvivePlayerFailures(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,2,30));
   a.prefs.edit().putBoolean("onlyStreams",true).apply();
   for(Feeds.Match m:a.fixtures){
    for(int i=0;i<3;i++){
     String u="https://media.example/"+a.fixtures.indexOf(m)+"-"+i+".m3u8";
     a.candidates(m).put("source"+i,u);
     a.recordMedia(u,i==0?720:1080);
     a.gate.finish(u,u,false,false);
    }
   }
   a.resetProbe();a.refreshList();assertEquals(3,a.shown.size());
   for(Feeds.Match m:a.fixtures){
    assertTrue(a.watchOptions(m).isEmpty());
    assertEquals(2,a.matchLinks.options(m).size());
   }
   Feeds.Match m=a.fixtures.get(1);
   a.gate.conflicts.add("https://media.example/1-1.m3u8");
   assertEquals(1,a.matchLinks.options(m).size());
   org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(LiveGate.EXPIRE_MS+1));
   a.refreshList();assertTrue(a.shown.isEmpty());
  }
 }
 @Test public void newVerifiedLinkAppearsInOpenList(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match m=a.fixtures.get(0);
   a.matchLinks.measured(m,url,url,1080,SystemClock.elapsedRealtime());
   a.sources(m);
   ListView list=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
   assertEquals(1,list.getCount());
   android.view.View root=a.sourceDialog.getWindow().getDecorView();
   assertNull(list.getAdapter().getView(0,null,list).findViewWithTag("copy"));
   a.gate.sampling.add(url);a.candidates(m).put("sample",url);a.refreshList();
   for(String tag:Arrays.asList("lydiaScan","vlcScan"))assertEquals(0,root.findViewWithTag(tag).getVisibility());
   a.gate.sampling.clear();a.refreshList();
   for(String tag:Arrays.asList("lydiaScan","vlcScan"))assertEquals(8,root.findViewWithTag(tag).getVisibility());
   String more="https://media.example/extra.m3u8";
   a.matchLinks.measured(m,more,more,2160,SystemClock.elapsedRealtime());
   a.refreshList();a.refreshList();
   assertEquals(2,list.getCount());
   list.getAdapter().getView(1,null,list).findViewWithTag("vlc").performClick();
   Intent view=Shadows.shadowOf(a).getNextStartedActivity();
   assertEquals("org.videolan.vlc",view.getPackage());assertEquals(more,view.getDataString());
  }
 }
 @Test public void noLowResolutionHandoff()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match game=a.fixtures.get(0);
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   a.shared.rows.put(game,Collections.singletonMap("▶ 1080p",url));
   a.matchLinks.verifier=(link,alt,route)->new MatchLinks.Result(link,720);
   click(a,game,"vlc");
   AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
   assertNotNull(dialog.getWindow().getDecorView().findViewWithTag("vlcCheck"));
   for(int i=0;i<100&&dialog.isShowing();i++){
    Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(10);
   }
   assertFalse(dialog.isShowing());
   assertNull(Shadows.shadowOf(a).getNextStartedActivity());
  }
 }
 @Test public void phone()throws Exception{exercise();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tv()throws Exception{exercise();}
 static void click(Main a,Feeds.Match game,String action){
  a.sources(game);
  ListView list=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
  assertEquals(1,list.getCount());
  list.getAdapter().getView(0,null,list).findViewWithTag(action).performClick();
 }
 void exercise()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,1,30));
   Feeds.Match game=a.fixtures.get(0);
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   a.shared.rows.put(game,Collections.singletonMap("▶ 1080p",url));
   a.shared.rows.put(a.fixtures.get(1),Collections.singletonMap("▶ 720p","https://media.example/low.m3u8"));
   a.heights.put(url,720);a.verifiedAt.put(url,SystemClock.elapsedRealtime());
   assertTrue(a.watchOptions(game).isEmpty());
   a.prefs.edit().putBoolean("onlyStreams",true).apply();
   a.refreshList();assertEquals(1,a.shown.size());
   a.launchRow(0,false);assertNotNull(a.sourceDialog);a.sourceDialog.dismiss();
   assertTrue(a.matchLinks.options(game).containsKey(url));
   a.matchLinks.verifier=(link,alt,route)->new MatchLinks.Result(link,1080);
   click(a,game,"vlc");
   Intent view=null;
   for(int n=0;n<100&&view==null;n++){
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    view=Shadows.shadowOf(a).getNextStartedActivity();
    Thread.sleep(10);
   }
   assertNotNull(view);
   assertEquals(Intent.ACTION_VIEW,view.getAction());
   assertEquals("org.videolan.vlc",view.getPackage());
   assertEquals(url,view.getDataString());
   a.shared.rows.remove(game);
   a.matchLinks.verifier=(link,alt,route)->{throw new AssertionError("Redundant network check");};
   click(a,game,"vlc");
   assertEquals(url,Shadows.shadowOf(a).getNextStartedActivity().getDataString());
   game.time="FT";assertTrue(a.matchLinks.options(game).isEmpty());
  }
 }
}
