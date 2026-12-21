package app.dalgatv.izle;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="land-television")
public class FrameSyncTest {
 @Test public void stableAndFractional(){
  for(double fps:new double[]{24000/1001d,24,25,30000/1001d,30,50,60000/1001d,60}){
   TvFrameSync.Cadence c=new TvFrameSync.Cadence();
   int votes=0;
   for(int i=0;i<fps*5;i++){
    float vote=c.sample(1,Math.round(i*1000000d/fps));
    if(vote>0){assertTrue(i>fps);assertEquals(fps,vote,0.001);votes++;}
   }
   assertEquals(1,votes);
  }
 }
 @Test public void resetAfterSeekAndReattach(){
  TvFrameSync.Cadence c=new TvFrameSync.Cadence();
  for(int i=0;i<66;i++)assertEquals(0,c.sample(1,i*20000L),0);
  for(int i=0;i<90;i++)assertEquals(0,c.sample(1,9000000+i*20000L),0);
  assertEquals(50,c.sample(1,10800000),0);
  for(int i=0;i<90;i++)assertEquals(0,c.sample(2,i*20000L),0);
  assertEquals(50,c.sample(2,1800000),0);
 }
 @Test public void togglePersists(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();
   assertNotNull(a.frameSync);assertTrue(a.matchFps());
   a.toggleFps();assertFalse(a.matchFps());
   activity.recreate();
   assertFalse(activity.get().matchFps());
   activity.get().toggleFps();assertTrue(activity.get().matchFps());
  }
 }
}
