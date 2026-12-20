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
 @Test public void resolutionBeforeRate(){
  assertEquals(Integer.valueOf(3),MatchTracks.highest(ladder(0,true)).trackIndices.get(0));
  assertEquals(Integer.valueOf(2),MatchTracks.highest(ladder(0,false)).trackIndices.get(0));
  assertNull(MatchTracks.highest(ladder(2,false)));
  assertNull(MatchTracks.highest(Tracks.EMPTY));
 }
}
