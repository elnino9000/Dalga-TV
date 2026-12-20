package app.dalgatv.izle;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class MatchMonitorTest {
 @Test public void qualityFloorHistoryAndStaleCallbacks(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,1,30));
   Feeds.Match m=a.fixtures.get(0);
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   Map<String,String> row=new LinkedHashMap<>();a.shared.rows.put(m,row);
   String u="https://video.example/channel.m3u8",v="https://video.example/second.m3u8";
   row.put("▶ 1080p · 60fps",u);row.put("▶ 1080p · 50fps",v);
   assertEquals(u,a.watchOptions(m).values().iterator().next());
   a.monitor.observe(u,-24);
   assertEquals(v,a.watchOptions(m).values().iterator().next());
   MatchMonitor other=new MatchMonitor();other.load(a.getSharedPreferences("matchHealth",0));
   assertTrue(other.score(u)<other.score(v));
   assertTrue(other.score(v)<0);
   assertEquals(0,other.score("https://other.example/path"));
   a.shared.samples.put(u,"same");a.shared.samples.put(v,"same");
   assertEquals(1,a.distinctVideos(m,a.watchOptions(m)));
   a.sources(m);
   android.widget.ListView choices=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
   assertEquals(2,choices.getCount());
   a.sourceDialog.dismiss();
   assertEquals(2,a.watchOptions(m).size());
   assertFalse(a.getSharedPreferences("matchHealth",0).getAll().toString().contains("video.example"));
   row.put("▶ 4320p","https://video.example/8k.m3u8");
   assertEquals("▶ 4320p",a.betterSource(m,2160)[0]);
   assertFalse(a.upgradeCurrent(a.playId-1,v,1080));
   row.clear();row.put("▶ 720p",v);assertTrue(a.watchOptions(m).isEmpty());
  }
 }
}
