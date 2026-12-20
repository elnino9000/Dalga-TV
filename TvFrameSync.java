package app.dalgatv.izle;

import android.hardware.display.DisplayManager;
import android.os.Build;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.video.VideoFrameMetadataListener;

/** A surface-local frame rate vote. Android chooses the actual display mode. */
final class TvFrameSync implements SurfaceHolder.Callback, Player.Listener {
 private final SurfaceView view;
 private final ExoPlayer engine;
 private final Cadence cadence=new Cadence();
 private final VideoFrameMetadataListener listener;
 private boolean enabled, visible, closed;
 private volatile int generation;
 private float requested;

 TvFrameSync(SurfaceView view,ExoPlayer engine,boolean enabled){
  this.view=view;this.engine=engine;this.enabled=enabled;
  // Avoid competing votes from Media3's seamless-only strategy.
  engine.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF);
  listener=(pts,release,format,mediaFormat)->{
   int id=generation;
   float fps=cadence.sample(id,pts);
   if(fps>0)view.post(()->{
    if(id==generation&&!closed&&visible&&this.enabled&&engine.isPlaying())vote(fps);
   });
  };
  engine.setVideoFrameMetadataListener(listener);
  engine.addListener(this);
  view.getHolder().addCallback(this);
 }

 // Renderer thread only. Measure presentation time, not network arrival or playback
 // speed. Ignore short bursts, dropped frames and discontinuities during live seeks.
 static final class Cadence {
  private int epoch=-1,frames;
  private long start,last;
  private float lastSent,previous;
  static float standard(double hz){
   double best=0,error=0.12;
   for(double rate:new double[]{24000/1001d,24,25,30000/1001d,30,48,50,60000/1001d,60,100,120}){
    double delta=Math.abs(hz-rate);
    if(delta<error){error=delta;best=rate;}
   }
   return (float)best;
  }
  float sample(int id,long pts){
   if(epoch!=id||pts<=last||pts-last>150000){
    if(epoch!=id)lastSent=0;
    epoch=id;start=last=pts;frames=0;previous=0;return 0;
   }
   last=pts;frames++;
   if(pts-start<900000)return 0;
   float rate=standard(frames*1000000d/(pts-start));
   frames=0;start=pts;
   boolean stable=rate>0&&rate==previous&&rate!=lastSent;
   previous=rate;
   if(!stable)return 0;
   lastSent=rate;return rate;
  }
 }

 private void vote(float fps){
  if(requested==fps)return;
  Surface s=view.getHolder().getSurface();
  if(s==null||!s.isValid()){requested=0;return;}
  try{
   int compatibility=fps==0?Surface.FRAME_RATE_COMPATIBILITY_DEFAULT:Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE;
   if(Build.VERSION.SDK_INT>=31){
    DisplayManager dm=view.getContext().getSystemService(DisplayManager.class);
    boolean allow=fps>0&&dm!=null&&dm.getMatchContentFrameRateUserPreference()==DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS;
    s.setFrameRate(fps,compatibility,allow?Surface.CHANGE_FRAME_RATE_ALWAYS:Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS);
   }else if(Build.VERSION.SDK_INT>=30)s.setFrameRate(fps,compatibility);
   requested=fps;
  }catch(RuntimeException unsupported){requested=0;}
 }
 private void reset(){generation++;vote(0);}
 void enable(boolean value){enabled=value;reset();}
 void visible(boolean value){visible=value;reset();}
 @Override public void onPlaybackStateChanged(int state){
  if(state==Player.STATE_IDLE||state==Player.STATE_ENDED)reset();
 }
 @Override public void onPlayWhenReadyChanged(boolean ready,int reason){if(!ready)reset();else generation++;}
 @Override public void surfaceCreated(SurfaceHolder holder){generation++;}
 @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){}
 @Override public void surfaceDestroyed(SurfaceHolder holder){reset();}
 void close(){
  closed=true;reset();view.getHolder().removeCallback(this);
  engine.removeListener(this);engine.clearVideoFrameMetadataListener(listener);
 }
}
