package app.dalgatv.izle;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import androidx.media3.common.MimeTypes;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class Release12Test {
 static final String DASH="https://video.example/live.MPD?private=secret";
 static final String HLS="https://video.example/live.m3u";
 static byte[] manifest(String type,int h){
  return ("<MPD xmlns='urn:mpeg:dash:schema:mpd:2011' type='"+type+"' mediaPresentationDuration='PT1H' minBufferTime='PT1S'>"+
   "<Period start='PT0S'><AdaptationSet mimeType='video/mp4'><Representation id='hd' bandwidth='4200000' codecs='avc1.640028' width='3840' height='"+h+"'>"+
   "<SegmentTemplate media='part-$Number$.m4s' initialization='init.mp4' duration='3'/></Representation></AdaptationSet></Period></MPD>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
 }
 @Test public void liveDashNeedsRealFrame()throws Exception{
  Feeds.Sample sample=StreamFormat.parse(DASH,manifest("dynamic",2160));
  assertEquals(2160,sample.decoderTarget);assertEquals(0,sample.data.length);
  assertFalse(FrameVerifier.acceptable(false,true,3840,2160));
  assertNull(StreamFormat.parse(DASH,manifest("dynamic",720)));
  assertNull(StreamFormat.parse(DASH,manifest("static",1080)));
 }
 @Test public void correctPlayerFormats(){
  assertEquals(MimeTypes.APPLICATION_MPD,StreamFormat.item(DASH).localConfiguration.mimeType);
  assertEquals(MimeTypes.APPLICATION_M3U8,StreamFormat.item(HLS).localConfiguration.mimeType);
  assertEquals("",NetworkPolicy.media("https://video.example/page.html"));
 }
 @Test public void catalogKeepsDashAndHls()throws Exception{
  GuideStore store=new GuideStore(RuntimeEnvironment.getApplication());
  try{
   GuideStore.Catalogs catalogs=store.new Catalogs(Collections.emptyList());
   String line="#EXTINF:-1 tvg-country=\"TR\",beIN Sports 1 TR\n";
   GuideStore.Result r=catalogs.parse(new BroadcastGuide(),line+DASH+"\n"+line+HLS+"\n"+line+"https://video.example/live/user/pass/3.mpd",new SportsDirectory("[]"));
   assertEquals(new HashSet<>(Arrays.asList(DASH,HLS)),r.pool.get(BroadcastGuide.FIRST).urls.keySet());
  }finally{store.close();}
 }
 @Test public void boundedSlots(){
  assertEquals(1,ProbePool.slots(true,512,8));assertEquals(1,ProbePool.slots(false,128,4));
  assertEquals(2,ProbePool.slots(false,256,8));
 }
 @Test public void diagnosticsExcludeUrls(){
  SignalCheck check=new SignalCheck(()->{});
  try{
   check.results.put(DASH,new SignalCheck.Signal(0,0,"","",2160));
   assertEquals("Kare bekleniyor",check.stage(DASH));assertEquals(0,check.height(DASH));
   check.record(DASH,1080,4500,50);
   String detail=check.audit(Arrays.asList(DASH,HLS))+check.stage(DASH);
   assertTrue(detail.contains("DASH · 1/1"));assertFalse(detail.contains("secret"));
   assertTrue(detail.contains("50 fps"));
  }finally{check.close();}
 }
 @Test public void countryNumberAndCollision()throws Exception{
  LiveFixtures.Ids ids=new LiveFixtures.Ids("[['a.gb','ExampleFootball 2']]","[]");
  String typo="gb/examplefootbalx2";
  assertEquals("gb/examplefootball2",ids.regional(typo));
  assertEquals("gb/examplefootbalx3",ids.regional("gb/examplefootbalx3"));
  assertEquals("tr/examplefootbalx2",ids.regional("tr/examplefootbalx2"));
  ids=new LiveFixtures.Ids("[['a.gb','ExampleFootball 2'],['b.gb','ExampleFootbaly 2']]","[]");
  assertEquals(typo,ids.regional(typo));
 }
 @Test public void reorderedNamesRequireOpponent(){
  MatchNames match=new MatchNames("Northvale Westbridge","Parktown");
  assertTrue(match.direction(new MatchNames("Westbridge Northvlae","Parktown"),false)>0);
  assertEquals(0,match.direction(new MatchNames("Westbridge Northvlae","Riverside"),false));
  assertEquals(0,match.direction(new MatchNames("Westbridge Northvlae U19","Parktown"),false));
 }
}
