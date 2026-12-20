package app.dalgatv.izle;

import static org.junit.Assert.*;
import android.view.WindowManager;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class PlaybackLifecycleTest {
 private static boolean awake(Main a){
  return (a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)!=0;
 }
 private static void playback(Main a){
  a.stopScores();a.quiet();
  assertFalse(awake(a));
  a.engine.setMediaItem(MediaItem.fromUri("https://example.org/channel.m3u8"));
  PlaybackService.active=true;
  a.stopped=false;a.full=a.tv;a.resize();
  a.updateScreen(Player.STATE_READY,true);assertTrue(awake(a));
  a.updateScreen(Player.STATE_READY,false);assertFalse(awake(a));
  a.updateScreen(Player.STATE_BUFFERING,true);assertTrue(awake(a));
  a.updateScreen(Player.STATE_ENDED,true);assertFalse(awake(a));
  a.updateScreen(Player.STATE_READY,true);
 }
 @Test @Config(qualifiers="land-television") public void homeStopsTvAndInvalidatesRetries(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();assertTrue(a.tv);playback(a);
   int id=a.playId;
   a.onUserLeaveHint();
   assertTrue(a.stopped);assertFalse(PlaybackService.active);assertFalse(awake(a));
   assertFalse(a.full);assertTrue(a.playId>id);assertEquals(0,a.engine.getMediaItemCount());
   activity.pause().stop().restart().start().resume();
   assertTrue(a.stopped);assertFalse(awake(a));
  }
 }
 @Test @Config(qualifiers="land-television") public void tvStopsEvenWithoutHint(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.tab(false);playback(a);
   activity.pause().stop();
   assertTrue(a.stopped);assertFalse(PlaybackService.active);assertFalse(awake(a));
   assertEquals(0,a.engine.getMediaItemCount());
  }
 }
 @Test public void phoneKeepsBackgroundAudioButNotScreen(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();assertFalse(a.tv);playback(a);
   a.onUserLeaveHint();activity.pause().stop();
   assertTrue(PlaybackService.active);assertFalse(a.stopped);
   a.updateScreen(Player.STATE_READY,true);assertFalse(awake(a));
   assertEquals(1,a.engine.getMediaItemCount());a.halt();
  }
 }
}
