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
 @Test public void phone()throws Exception{exercise();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tv()throws Exception{exercise();}
 static void click(Main a){
  ListView list=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
  assertEquals(1,list.getCount());
  list.performItemClick(null,0,0);
 }
 void exercise()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,1,30));
   Feeds.Match game=a.fixtures.get(0);
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   a.shared.rows.put(game,Collections.singletonMap("▶ 1080p",url));
   a.shared.rows.put(a.fixtures.get(1),Collections.singletonMap("▶ 720p","https://media.example/low.m3u8"));
   a.matchLinks.remember(game,a.watchOptions(game));a.shared.rows.remove(game);
   assertTrue(a.matchLinks.options(game).containsKey(url));
   a.matchLinks.verifier=(link,alt,route)->new MatchLinks.Result(link,1080);
   a.chooseList();AlertDialog settings=ShadowAlertDialog.getLatestAlertDialog();
   settings.getListView().performItemClick(null,0,0);
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   click(a);click(a);
   AlertDialog result=null;
   for(int n=0;n<100;n++){
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    result=ShadowAlertDialog.getLatestAlertDialog();
    if(result.getButton(-1)!=null&&"Kopyala".contentEquals(result.getButton(-1).getText()))break;
    Thread.sleep(10);
   }
   assertEquals("Kopyala",result.getButton(-1).getText().toString());
   result.getButton(-1).performClick();
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   ClipData clip=a.getSystemService(ClipboardManager.class).getPrimaryClip();
   assertEquals(url,clip.getItemAt(0).getText().toString());
   assertTrue(clip.getDescription().getExtras().getBoolean("android.content.extra.IS_SENSITIVE"));
   a.matchLinks.deliver(game,url,new MatchLinks.Result(url,1080),true);
   Intent chooser=Shadows.shadowOf(a).getNextStartedActivity();
   assertEquals(Intent.ACTION_CHOOSER,chooser.getAction());
   Intent view=chooser.getParcelableExtra(Intent.EXTRA_INTENT);
   assertEquals(url,view.getDataString());
   game.time="FT";assertTrue(a.matchLinks.options(game).isEmpty());
  }
 }
}
