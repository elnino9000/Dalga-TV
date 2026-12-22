package app.dalgatv.izle;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.view.Surface;
import androidx.media3.common.*;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.io.IOException;
import java.net.URL;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;

// All lifecycle operations run on the main looper. Media3 owns decoding and I/O.
final class FrameVerifier {
 private static final OkHttpClient HTTP=new OkHttpClient.Builder().followRedirects(false)
  .followSslRedirects(false).connectTimeout(4,TimeUnit.SECONDS).readTimeout(5,TimeUnit.SECONDS)
  .callTimeout(9,TimeUnit.SECONDS).build();
 private final Handler handler;
 private ExoPlayer player;
 private SurfaceTexture texture;
 private Surface surface;
 java.util.function.BooleanSupplier shortage=()->false;
 String address;
 private Runnable timeout;
 private int epoch;
 int passed,missed;
 FrameVerifier(Handler h){handler=h;}
 boolean busy(){return timeout!=null;}
 static boolean acceptable(boolean frame,boolean live,int w,int h){
  return frame&&live&&h>=1080&&h<=4320&&w>=h;
 }
 void cancel(){
  epoch++;
  if(timeout!=null)handler.removeCallbacks(timeout);
  address=null;timeout=null;
  if(player!=null){player.release();player=null;}
  if(surface!=null){surface.release();surface=null;}
  if(texture!=null){texture.release();texture=null;}
 }
 void start(Context context,SignalCheck check,String url){
  if(busy()||!check.canMeasure(url))return;
  SignalCheck.Signal candidate=check.results.get(url);
  address=url;int ticket=++epoch;
  String approved=check.origins.get(url);
  class Watch implements Player.Listener {
   boolean frame,requeue;
   String failure="Kare doğrulanamadı";
   void finish(int h,Format format){
    handler.post(()->{
     if(ticket!=epoch)return;
     cancel();
     if(check.closed)return;
     if(!requeue&&check.results.get(url)==candidate&&!check.pending.contains(url)){
      candidate.decoderTried=true;
      if(h>=1080){
       passed++;
       check.record(url,h,format==null?0:format.bitrate/1000,format==null?0:format.frameRate);
      }else {missed++;candidate.decoderReason=failure;}
     }
     check.notifySoon();
    });
   }
   @Override public void onRenderedFirstFrame(){frame=true;}
   @Override public void onEvents(Player source,Player.Events events){
    if(ticket!=epoch)return;
    VideoSize size=source.getVideoSize();
    if(acceptable(frame,source.isCurrentMediaItemLive(),size.width,size.height))
     finish(size.height,player.getVideoFormat());
    else if(source.getPlaybackState()==Player.STATE_ENDED)finish(0,null);
   }
   @Override public void onPlayerError(PlaybackException e){failure=e.getErrorCodeName();
    if(ticket==epoch&&e.errorCode==PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)requeue=shortage.getAsBoolean();
    finish(0,null);}
  }
  Watch watcher=new Watch();
  timeout=()->{watcher.failure="Kare zaman aşımı";watcher.finish(0,null);};
  handler.postDelayed(timeout,10000);
  try{
   URL root=new URL(url);
   OkHttpDataSource.Factory http=new OkHttpDataSource.Factory(HTTP).setUserAgent(NetworkPolicy.AGENT);
   ResolvingDataSource.Factory guarded=new ResolvingDataSource.Factory(http,spec->{
    URL child=new URL(spec.uri.toString());
    if(!Feeds.delivery(root,child)&&!Feeds.pairedLayer(root,child,approved))throw new IOException("Origin");
    return spec;
   });
   texture=new SurfaceTexture(false);surface=new Surface(texture);
   player=new ExoPlayer.Builder(context.getApplicationContext())
    .setMediaSourceFactory(new DefaultMediaSourceFactory(guarded)).build();
   player.setVideoSurface(surface);player.setVolume(0);
   player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO,true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true)
    .setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true).setMinVideoSize(0,1080)
    .setForceHighestSupportedBitrate(true).build());
   player.addListener(watcher);
   player.setMediaItem(StreamFormat.item(url));
   player.prepare();player.play();
  }catch(Exception e){watcher.finish(0,null);}
 }
}
