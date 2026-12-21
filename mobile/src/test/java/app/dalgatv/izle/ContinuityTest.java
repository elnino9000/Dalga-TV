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
public class ContinuityTest {
 static final String A="https://alpha.example/live.m3u8",B="https://bravo.example/next.m3u8",C="https://c.example/live.m3u8";
 public static class Recorder extends Main {
  @Override void playSource(String name,String url){label=name;playing=preparedStream=url;stopped=false;}
  @Override boolean disconnected(){return false;}
 }
 @Test public void phone(){switching();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void television(){switching();}
 void switching(){
  try(org.robolectric.android.controller.ActivityController<Recorder> ctrl=Robolectric.buildActivity(Recorder.class)){
   Recorder a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match m=a.fixtures.get(0);
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   Map<String,String> options=new LinkedHashMap<>();a.shared.rows.put(m,options);
   options.put("▶ 2160p",A);
   options.put("▶ 1080p",B);
   options.put("▶ 720p",C+"?low");
   a.playMatch(m,"▶ 2160p",a.watchOptions(m));
   assertTrue(a.automatic);assertEquals(A,a.playing);
   options.put("▶ 1440p",C);
   a.rejectMedia(A,A);a.nextMatchSource();
   assertEquals(C,a.playing);assertFalse(a.watchOptions(m).containsValue(A));
   assertFalse(a.canSwitch(B+"?exp=1000000000","▶ 2160p"));
   assertFalse(a.canSwitch(B,"▶ 720p"));
   a.rejectMedia(C,C);a.nextMatchSource();
   assertEquals(B,a.playing);
   a.recovering=true;
   a.awaitAlternative(a.playId-1,SystemClock.elapsedRealtime());
   assertEquals(B,a.playing);a.stopped=true;
  }
 }
 @Test public void localMeasurementSupersedesAdvertisedQuality(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match m=a.fixtures.get(0);
   a.shared=new LiveGate.Shared(System.currentTimeMillis());
   Map<String,String> options=new LinkedHashMap<>();a.shared.rows.put(m,options);
   options.put("▶ 2160p",A);options.put("▶ 1440p",B);options.put("▶ 1080p · 60fps",C);
   a.candidates(m).put("A",A);a.gate.sampled(A,1080);a.heights.put(A,1080);
   a.verifiedAt.put(A,SystemClock.elapsedRealtime());
   assertEquals(Arrays.asList(B,A,C),new ArrayList<>(a.watchOptions(m).values()));
   a.heights.put(A,720);assertFalse(a.watchOptions(m).containsValue(A));
  }
 }
 @Test public void onlyUseNewMatchingProviderAddresses(){
  long now=1800000000000L;
  String[] old={"Live",A+"?exp=1800000010","id",""};
  String[] fresh={"Live",A+"?exp=1800000800","id",""};
  String[] other={"Live",B+"?exp=1800000900","id",""};
  List<String[]> input=Collections.singletonList(old);
  assertSame(fresh,PersonalRefresh.renewed(input,Arrays.asList(other,fresh),now).get(0));
  assertSame(old,PersonalRefresh.renewed(input,Collections.singletonList(other),now).get(0));
  assertSame(old,PersonalRefresh.renewed(input,Arrays.asList(fresh,new String[]{"Live",A+"?exp=1800000900","id",""}),now).get(0));
  assertSame(old,PersonalRefresh.renewed(input,Collections.singletonList(fresh),now-90000).get(0));
 }
}
