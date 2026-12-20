package app.dalgatv.izle;
import static org.junit.Assert.*;
import androidx.media3.common.*;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class MatchTracksTest {
 static Format video(int h,int fps,int bitrate){
  return new Format.Builder().setSampleMimeType("video/avc").setWidth(h*16/9).setHeight(h)
   .setFrameRate(fps).setAverageBitrate(bitrate).build();
 }
 static Tracks ladder(int selected,boolean uhd){
  TrackGroup group=new TrackGroup(video(720,60,9000000),video(1080,25,6000000),
    video(1080,50,5000000),video(2160,25,4500000));
  boolean[] enabled=new boolean[4];enabled[selected]=true;
  int ok=C.FORMAT_HANDLED;
  return new Tracks(Collections.singletonList(new Tracks.Group(group,true,
    new int[]{ok,ok,ok,uhd?ok:C.FORMAT_EXCEEDS_CAPABILITIES},enabled)));
 }
 @Test public void codecGroupsAndFloor(){
  TrackGroup low=new TrackGroup(video(720,50,9500000));
  TrackGroup high=new TrackGroup(video(2160,50,9000000));
  Tracks split=new Tracks(java.util.Arrays.asList(
    new Tracks.Group(low,false,new int[]{C.FORMAT_HANDLED},new boolean[]{true}),
    new Tracks.Group(high,false,new int[]{C.FORMAT_HANDLED},new boolean[]{false})));
  assertEquals(high,MatchTracks.highest(split).mediaTrackGroup);
  assertEquals(high,MatchTracks.choose(split,false).mediaTrackGroup);
  assertNull(MatchTracks.choose(ladder(1,true),false));
 }
 @Test public void fragmentedVideo(){
  java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(2048);
  int[] path={0x6d6f6f76,0x7472616b,0x6d646961,0x6d696e66,0x7374626c};
  for(int tag:path)b.putInt(92-b.position()).putInt(tag);
  b.putInt(52).putInt(0x73747364).putInt(0).putInt(1).putInt(36).putInt(0x68766331);
  b.position(88);b.putShort((short)3840).putShort((short)2160);
  assertEquals(0,VideoHeight.read(b.array()));
  b.putInt(16).putInt(0x6d6f6f66).putLong(0).putInt(900000).putInt(0x6d646174);
  assertEquals(2160,VideoHeight.read(b.array()));
  b.putInt(8,Integer.MAX_VALUE);assertEquals(0,VideoHeight.read(b.array()));
 }
 @Test public void resolutionBeforeRate(){
  assertEquals(Integer.valueOf(3),MatchTracks.highest(ladder(0,true)).trackIndices.get(0));
  assertEquals(Integer.valueOf(2),MatchTracks.highest(ladder(0,false)).trackIndices.get(0));
  assertNull(MatchTracks.highest(ladder(2,false)));
  assertNull(MatchTracks.highest(Tracks.EMPTY));
 }

 static Tracks splitHd(Format alternative){
  return new Tracks(java.util.Arrays.asList(
    new Tracks.Group(new TrackGroup(video(1080,50,7000000)),false,new int[]{C.FORMAT_HANDLED},new boolean[]{true}),
    new Tracks.Group(new TrackGroup(alternative),false,new int[]{C.FORMAT_HANDLED},new boolean[]{false})));
 }
 @Test public void supportedUhdAcrossCodecs(){
  Format higher=video(2160,50,12000000).buildUpon().setSampleMimeType("video/hevc").build();
  assertEquals(higher,MatchTracks.highest(splitHd(higher)).mediaTrackGroup.getFormat(0));
  assertNull(MatchTracks.choose(splitHd(higher),false));
  assertNull(MatchTracks.highest(splitHd(higher.buildUpon().setLabel("Camera 2").build())));
  assertNull(MatchTracks.highest(splitHd(higher.buildUpon().setRoleFlags(C.ROLE_FLAG_TRICK_PLAY).build())));
 }
 @Test public void adaptiveSelectionIsNotAQualityLock(){
  Tracks.Group ladder=ladder(0,true).getGroups().get(0);
  int ok=C.FORMAT_HANDLED;
  Tracks adaptive=new Tracks(Collections.singletonList(new Tracks.Group(ladder.getMediaTrackGroup(),true,
    new int[]{ok,ok,ok,ok},new boolean[]{false,true,true,true})));
  assertEquals(Integer.valueOf(3),MatchTracks.highest(adaptive).trackIndices.get(0));
  assertNull(MatchTracks.choose(adaptive,false));
 }

 @Test public void upgradeNeedsDistinctVideoSamples(){
  byte[] a={1},b={2};
  assertEquals(0,Main.sampleDecision(2160,2160,null,a,1));
  assertEquals(0,Main.sampleDecision(2160,2160,a,a.clone(),1));
  assertEquals(-1,Main.sampleDecision(2160,2160,a,a.clone(),0));
  assertEquals(-1,Main.sampleDecision(2160,1080,a,b,1));
  assertEquals(-1,Main.sampleDecision(720,720,a,b,1));
  assertEquals(1,Main.sampleDecision(2160,2160,a,b,0));
 }
}
