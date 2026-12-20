package app.dalgatv.izle;

import android.os.SystemClock;
import android.view.Surface;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;

final class TRProbe implements Player.Listener {
  final String url;
  final int minimum;
  final long started=SystemClock.elapsedRealtime();
  ExoPlayer test;
  Surface output;
  volatile long first=-1,last=-1;
  boolean rendered;
  private final long[] intervals=new long[48];
  private int count;
  synchronized void frame(long time){
   if(first<0||time<=last||time-last>250000){first=time;count=0;}
   else if(count<intervals.length)intervals[count++]=time-last;
   last=time;
  }
  synchronized int cadence(){
   if(count<12)return 0;
   long[] copy=java.util.Arrays.copyOf(intervals,count);
   java.util.Arrays.sort(copy);
   long step=copy[count/2];
   if(step<4100||step>85000||copy[3*count/4]-copy[count/4]>step/5)return 0;
   return Math.round(1000000f/step);
  }
  final Runnable poll=this::inspect;
  final Main host;
  TRProbe(Main activity,String u,int h){host=activity;url=u;minimum=h;}
  void open(){
   try{
    output=androidx.media3.exoplayer.video.PlaceholderSurface.newInstance(host,false);
    test=new ExoPlayer.Builder(host.getApplicationContext())
      .setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
       MediaInput.http(url)
        .setConnectTimeoutMs(4000).setReadTimeoutMs(5500)))
      .setLoadControl(new androidx.media3.exoplayer.DefaultLoadControl.Builder()
        .setBufferDurationsMs(1500,3500,650,1000).build()).build();
    test.setVolume(0);
    test.setVideoSurface(output);
    test.setTrackSelectionParameters(test.getTrackSelectionParameters().buildUpon()
     .setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true).setMinVideoSize(1920,minimum)
     .setForceHighestSupportedBitrate(true).build());
    test.setVideoFrameMetadataListener((time,release,format,metadata)->{
     frame(time);
    });
    test.addListener(this);
    test.setMediaItem(MediaItem.fromUri(url));test.prepare();test.play();
    host.timer.postDelayed(poll,300);
   }catch(RuntimeException failure){finish(false,false);}
  }
  public void onTracksChanged(Tracks tracks){
   if(host.trProbe!=this||test==null)return;
   TrackSelectionOverride top=MatchTracks.choose(tracks,true,minimum);
   if(top==null)return;
   TrackSelectionParameters params=test.getTrackSelectionParameters();
   if(top.equals(params.overrides.get(top.mediaTrackGroup)))return;
   rendered=false;synchronized(this){first=last=-1;count=0;}
   test.setTrackSelectionParameters(params.buildUpon().setOverrideForType(top).build());
  }
  public void onRenderedFirstFrame(){rendered=true;}
  public void onPlayerError(PlaybackException error){host.timer.post(()->finish(false,false));}
  void inspect(){
   if(host.trProbe!=this)return;
   VideoSize size=test.getVideoSize();
   long ms=SystemClock.elapsedRealtime()-started;
   boolean moving=rendered&&first>=0&&last-first>=700000;
   boolean live=test.isCurrentMediaItemLive()&&test.isCurrentMediaItemDynamic();
   boolean audio=test.getAudioFormat()!=null;
   if(BeinHealth.acceptable(size.width,size.height,minimum,audio,live,moving))finish(true,false);
   else if(ms>=6000&&moving&&size.width>0&&(size.width<1920||size.height<minimum))finish(false,true);
   else if(ms>=14000)finish(false,false);
   else host.timer.postDelayed(poll,250);
  }
  void finish(boolean ok,boolean low){
   if(host.trProbe!=this)return;
   int score=100-(int)Math.min(42,(SystemClock.elapsedRealtime()-started)/300);
   int height=ok?test.getVideoSize().height:0;
   Format format=ok?test.getVideoFormat():null;
   if(ok&&(format==null||!(format.frameRate>0))){
    int fps=cadence();
    if(fps>0)format=(format==null?new Format.Builder():format.buildUpon()).setFrameRate(fps).build();
   }
   close();
   host.rememberTR(url,ok,score,low,height,format);
   host.rebuildFixed();host.refresh();host.queueTR(ok||low||host.verifiedNetwork()?400:30000);
  }
  void close(){
   host.trProbe=null;host.timer.removeCallbacks(poll);
   if(test!=null){test.removeListener(this);test.release();}
   if(output!=null)output.release();
  }
 }
