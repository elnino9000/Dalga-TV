package app.dalgatv.izle;

import java.util.*;
import java.io.*;
import java.time.Instant;
import static app.dalgatv.izle.BroadcastGuide.*;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class LiveFixturesTest {
 LiveFixtures.Ids ids()throws Exception{
  return new LiveFixtures.Ids("[['GoalTV.uk','Goal TV'],['Cup.tr','Cup Sport']]","[['GoalTV.uk','Goal Network']]");
 }
 Game add(BroadcastGuide guide,String home,String away){
  Feeds.Match m=new Feeds.Match();m.home=home;m.away=away;m.time="25";m.evidence.add("guide");
  guide.add(m);return guide.lookup.get(m);
 }
 @Test public void regionalAliasesAndConflicts()throws Exception{
  BroadcastGuide guide=new BroadcastGuide();
  add(guide,"Northvale","Parktown").add("Goal Network","gb","A");
  long now=System.currentTimeMillis();
  LiveFixtures board=new LiveFixtures(guide,ids(),Collections.emptyList(),now);
  Set<String> stations=board.games.get(0).stations;
  assertTrue(stations.contains(key("Goal TV","gb")));
  assertFalse(stations.contains(key("Goal TV","tr")));
  add(guide,"Southvale","Riverside").add("Goal TV","UK","B");
  board=new LiveFixtures(guide,ids(),Collections.emptyList(),now);
  for(LiveFixtures.Fixture f:board.games)assertTrue(f.stations.isEmpty());
 }
 @Test public void xmlTimeZoneAndTieBreak()throws Exception{
  long now=Instant.parse("2026-12-22T19:15:00Z").toEpochMilli();
  String xml="<tv><programme start='20261222220000 +0300' stop='20261222235500 +0300' channel='GoalTV.uk@HD'><title>Northvale - Parktown</title></programme></tv>";
  BroadcastGuide guide=new BroadcastGuide();
  add(guide,"Northvale","Parktown").add("Goal Network","gb","A");
  add(guide,"Southvale","Riverside").add("Goal TV","UK","B");
  List<LiveFixtures.Programme> epg=LiveFixtures.parse(new ByteArrayInputStream(xml.getBytes("UTF-8")),ids(),now);
  assertEquals(1,epg.size());
  LiveFixtures board=new LiveFixtures(guide,ids(),epg,now);
  assertTrue(board.games.get(0).confirmed.contains(key("Goal TV","gb")));
  assertTrue(board.games.get(1).stations.isEmpty());
  assertTrue(new LiveFixtures(guide,ids(),epg,now+7200000).games.get(0).stations.isEmpty());
 }
 @Test public void scoreActivatesScheduledStationAndRetainsEdition()throws Exception{
  BroadcastGuide guide=new BroadcastGuide();
  long now=System.currentTimeMillis();
  Game planned=add(guide,"Northvale","Parktown");
  planned.match.scheduled=true;planned.match.start=now-120000;
  planned.add("Goal TV","gb","A");
  assertTrue(new LiveFixtures(guide,ids(),Collections.emptyList(),now).games.isEmpty());
  Feeds.Match live=new Feeds.Match();
  live.home="Northvale";live.away="Parktown";live.time="2";live.start=planned.match.start;live.evidence.add("Footlive");
  guide.liveRow(live);
  LiveFixtures board=new LiveFixtures(guide,ids(),Collections.emptyList(),now);
  assertEquals(1,board.games.size());assertTrue(board.broadcasts.contains(key("Goal TV","gb")));
 }
 @Test public void sameUrlForSeparateGamesIsSuppressed()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   BroadcastGuide guide=new BroadcastGuide();
   add(guide,"Northvale","Parktown").add("Goal TV","gb","A");
   add(guide,"Southvale","Riverside").add("Cup Sport","tr","B");
   String url="https://a.example/shared.m3u8";
   channel(a.data.pool,"Goal TV","gb").offer(url,1080);
   channel(a.data.pool,"Cup Sport","tr").offer(url,1080);
   a.check.record(url,1080,4000);
   a.board=new LiveFixtures(guide,ids(),Collections.emptyList(),System.currentTimeMillis());
   a.matchTab.performClick();
   assertTrue(a.conflicts.contains(url));assertTrue(a.items.isEmpty());
  }
 }
 @Test public void phoneMatchList()throws Exception{matchList();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tvMatchList()throws Exception{matchList();}
 void matchList()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   BroadcastGuide guide=new BroadcastGuide();
   Game game=add(guide,"Northvale","Parktown");
   game.add("Goal Network","gb","A");game.add("Cup Sport","tr","B");
   String url="https://a.example/main.m3u8",backup="https://b.example/main.m3u8";
   channel(a.data.pool,"Goal TV","gb").offer(url,2160);
   channel(a.data.pool,"Cup Sport","tr").offer(backup,1080);
   a.check.record(url,2160,4000);a.check.record(backup,720,1500);
   a.board=new LiveFixtures(guide,ids(),Collections.emptyList(),System.currentTimeMillis());
   a.matchTab.performClick();
   assertEquals(1,a.items.size());assertTrue(a.items.get(0).tag.contains("2160p"));
   a.check.record(backup,1080,3500);a.render(false);
   assertTrue(a.items.get(0).tag.contains("1080p"));
   assertTrue(a.items.get(0).tag.contains("2 kanal"));
   a.searchField.setText("Parktown");assertEquals(1,a.items.size());
   a.nationalTab.performClick();assertTrue(a.national);assertFalse(a.matchesTab);
  }
 }
}
