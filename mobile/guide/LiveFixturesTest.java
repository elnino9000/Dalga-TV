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
 @Test public void decoderAndAdaptiveFloor(){
  assertEquals(Arrays.asList(1,2,3),MatchTracks.adaptive(MatchTracksTest.ladder(0,true)).trackIndices);
  assertEquals(Arrays.asList(1,2),MatchTracks.adaptive(MatchTracksTest.ladder(0,false)).trackIndices);
  assertFalse(FrameVerifier.acceptable(false,true,3840,2160));
  assertFalse(FrameVerifier.acceptable(true,false,1920,1080));
  assertFalse(FrameVerifier.acceptable(true,true,1280,720));
  assertTrue(FrameVerifier.acceptable(true,true,1920,1080));
  String manifest="#EXTM3U\n#EXT-X-BYTERANGE:256@0\n#EXTINF:6,\nv.ts";
  assertEquals(0,Feeds.playerProbe(manifest).data.length);
  assertNull(Feeds.playerProbe(manifest+"\n#EXT-X-ENDLIST"));
  assertNull(Feeds.playerProbe(manifest+"\n#EXT-X-KEY:METHOD=AES-128"));
 }
 @Test public void compressedEpgNeedsRegionalLogo()throws Exception{
  String xml="<tv><channel id='Beinsports.tr'><icon src='https://media-cf.tr.beinsports.com/media/bein_sports1.png'/></channel>"+
   "<programme start='20261222220000 +0300' stop='20261222235500 +0300' channel='beinsports.TR'><title>Northvale - Parktown</title></programme></tv>";
  long now=Instant.parse("2026-12-22T20:00:00Z").toEpochMilli();
  ByteArrayOutputStream compressed=new ByteArrayOutputStream();
  try(java.util.zip.GZIPOutputStream gzip=new java.util.zip.GZIPOutputStream(compressed)){gzip.write(xml.getBytes("UTF-8"));}
  try(InputStream stream=LiveFixtures.xmlStream(new ByteArrayInputStream(compressed.toByteArray()))){
   assertEquals(FIRST,LiveFixtures.parse(stream,ids(),now).get(0).station);
  }
  String other=xml.replace("bein_sports1","bein_sports2");
  assertTrue(LiveFixtures.parse(new ByteArrayInputStream(other.getBytes("UTF-8")),ids(),now).isEmpty());
 }
 @Test public void slowFirstSourceCannotBlockReadyMatch()throws Exception{
  java.util.concurrent.CountDownLatch released=new java.util.concurrent.CountDownLatch(1);
  GuideStore store=new GuideStore(org.robolectric.RuntimeEnvironment.getApplication()){
   @Override Update source(int index,long now)throws Exception{
    if(index==0){released.await();return g->{};}
    if(index!=1)throw new IOException();
    return g->add(g,"Northvale","Parktown").add("Goal Network","gb","A");
   }
  };
  try{
   store.identities=ids();
   assertTrue(store.collectLive(new BroadcastGuide(),System.currentTimeMillis(),snapshot->{
    assertFalse(snapshot.broadcasts.isEmpty());released.countDown();
   },3000));
   assertEquals(0L,released.getCount());
   assertTrue(store.guideHealth.get("OddAlerts").startsWith("Alındı"));
   assertEquals("Veri alınamadı",store.guideHealth.get("Flashscore"));
  }finally{released.countDown();store.close();}
 }
 @Test public void unavailableGuidesHaveBoundedWait()throws Exception{
  GuideStore store=new GuideStore(org.robolectric.RuntimeEnvironment.getApplication()){
   @Override Update source(int index,long now)throws Exception{Thread.sleep(30000);return g->{};}
  };
  try{
   assertFalse(store.collectLive(new BroadcastGuide(),System.currentTimeMillis(),snapshot->fail(),100));
   assertEquals(5,Collections.frequency(store.guideHealth.values(),"Zaman aşımı"));
  }finally{store.close();}
 }
 @Test public void remeasureWithoutHidingPreviousSuccess(){
  SignalCheck check=new SignalCheck(()->{});
  try{
   String u="https://example.org/video.m3u8";
   check.record(u,2160,7000);assertFalse(check.stale(u));
   org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(181));
   assertTrue(check.stale(u));assertEquals(2160,check.height(u));
   assertFalse(check.deferTransient(u,new SignalCheck.Signal(0,0,"","Erişim reddedildi")));
   SignalCheck.Signal failure=new SignalCheck.Signal(0,0,"","Zaman aşımı");
   assertTrue(check.deferTransient(u,failure));
   assertFalse(check.stale(u));
   org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(6));
   assertTrue(check.stale(u));assertFalse(check.deferTransient(u,failure));
  }finally{check.close();}
 }
 @Test public void listUpdatesPreserveIdentityAndRowSnapshot(){
  Main.Row row=new Main.Row("id","country","Sport","1080p",Main.GREEN,()->{});
  Main.Entry old=new Main.Entry(row,1);
  row.tag="2160p";
  Main.Entry next=new Main.Entry(row,2);
  assertTrue(Main.DIFF.areItemsTheSame(old,next));assertFalse(Main.DIFF.areContentsTheSame(old,next));
  assertEquals("1080p",old.tag);
 }
}
