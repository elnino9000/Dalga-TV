package app.dalgatv.izle;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class RouteTrackingTest {
 static final String route=Feeds.LIVE+"/webplayer.php?t=ifr&eid=123&lid=1&si=1";
 @Test public void linkedStagesAreBoundedAndAnonymous(){
  MatchMonitor monitor=new MatchMonitor();
  String media="https://media.example/file?token=private";
  monitor.mark(route,"resolve_start");monitor.bind(route,media);monitor.mark(media,"decoder_start");
  assertTrue(monitor.path(route).get(2).endsWith("decoder_start"));
  for(int i=0;i<60;i++)monitor.mark(media,"sample_"+i);
  assertEquals(32,monitor.path(route).size());
  assertFalse(monitor.path(route).toString().contains("private"));
 }
 @Test public void delayedResultSurvivesPartialEventRefresh(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match game=a.fixtures.get(0);game.eventId="123";game.web.put("HD",route);
   Feeds.Match next=new Feeds.Match();next.eventId="123";next.web.put("HD",route.replace("lid=1","lid=2"));
   a.resolving.add(route);a.mergeEvent(game,next);
   assertTrue(game.web.containsValue(route));
   assertTrue(game.web.containsValue(next.web.get("HD")));
   a.resolving.remove(route);
   String media="https://media.example/final.m3u8";
   a.resolved.put(route,media);a.gate.sampled(media,1080);a.heights.put(media,1080);
   a.cachedStreams.put(game,a.new Inputs().build(game));a.refreshList();
   assertEquals(1,a.shown.size());assertTrue(a.watchOptions(game).containsValue(media));
  }
 }
 @Test public void freshMediaDoesNotInheritPreviousAddressFailure(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();a.applyScores(ScoreTest.sample(0,0,30));
   Feeds.Match game=a.fixtures.get(0);game.eventId="123";game.web.put("HD",route);
   String media="https://media.example/new.m3u8";
   Map<String,MatchLinks.Failure> row=new HashMap<>();
   row.put(route,new MatchLinks.Failure("https://media.example/expired.m3u8"));a.matchLinks.failures.put(game,row);
   a.resolved.put(route,media);a.gate.sampled(media,1080);a.heights.put(media,1080);
   a.cachedStreams.put(game,a.new Inputs().build(game));
   assertTrue(a.watchOptions(game).containsValue(media));
   assertTrue(a.matchLinks.failed(game,route,row.get(route).media));
   row.get(route).verified=new MatchLinks.Result(media,1080);
   assertTrue(a.watchOptions(game).containsValue(media));
   assertTrue(a.matchLinks.options(game).isEmpty());
   row.put(route,new MatchLinks.Failure(""));
   assertTrue(a.watchOptions(game).containsValue(media));
  }
 }
}
