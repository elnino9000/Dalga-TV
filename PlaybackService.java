package app.dalgatv.izle;

import android.app.*;
import android.content.*;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.IBinder;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

// Service and activity share one player on the main looper. The player only
// holds the application context and can outlive a detached video surface.
public final class PlaybackService extends Service implements Player.Listener {
 static final String CHANNEL="lydia_playback";
 static final int ID=71;
 static ExoPlayer player;
 static Ahead ahead;
 static String title="Lydia Live",channelKey;
 static boolean active,attached,tvChannel;
 static PlaybackService running;
 MediaSession session;
 static ExoPlayer acquire(Context context){
  attached=true;
  if(player==null){
   Context app=context.getApplicationContext();
   androidx.media3.datasource.DefaultHttpDataSource.Factory http=new androidx.media3.datasource.DefaultHttpDataSource.Factory()
     .setUserAgent(NetworkPolicy.AGENT).setConnectTimeoutMs(6500).setReadTimeoutMs(17000);
   ahead=new Ahead(new androidx.media3.datasource.DefaultDataSource.Factory(app,http));
   player=new ExoPlayer.Builder(app)
     .setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(ahead))
     .setLoadControl(new androidx.media3.exoplayer.DefaultLoadControl.Builder()
       .setBufferDurationsMs(12000,30000,3000,4500).setPrioritizeTimeOverSizeThresholds(true).build())
     .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true)
     .setHandleAudioBecomingNoisy(true)
     .setWakeMode(androidx.media3.common.C.WAKE_MODE_NETWORK).build();
  }
  return player;
 }
 static void begin(Context context,String text,boolean preload){
  title=text==null?"Lydia Live":text;
  ahead.reset(preload);
  active=true;
  if(running!=null)running.update();
  try{context.startForegroundService(new Intent(context,PlaybackService.class));}
  catch(RuntimeException denied){active=false;}
 }
 static void end(Context context){
  active=false;
  if(ahead!=null)ahead.reset(false);
  context.stopService(new Intent(context,PlaybackService.class));
  disposeIfIdle();
 }
 static void disposeIfIdle(){
  if(!attached&&!active&&running==null&&player!=null){
   channelKey=null;player.release();player=null;ahead.release();ahead=null;
  }
 }
 static void detach(){attached=false;disposeIfIdle();}
 @Override public IBinder onBind(Intent intent){return null;}
 @Override public void onCreate(){
  super.onCreate();running=this;
  getSystemService(NotificationManager.class).createNotificationChannel(
    new NotificationChannel(CHANNEL,"Canlı yayın",NotificationManager.IMPORTANCE_LOW));
  session=new MediaSession(this,"Lydia Live");
  session.setCallback(new MediaSession.Callback(){
   public void onPlay(){control("play");}
   public void onPause(){control("pause");}
   public void onCustomAction(String action,android.os.Bundle extras){if("stop".equals(action))control(action);}
   public void onStop(){control("stop");}
  });
  session.setActive(true);
  if(player!=null)player.addListener(this);
 }
 @Override public int onStartCommand(Intent intent,int flags,int id){
  if(player==null||!active){stopSelf();return START_NOT_STICKY;}
  update();
  if(intent!=null&&intent.getAction()!=null)control(intent.getAction());
  return START_NOT_STICKY;
 }
 void control(String action){
  if(player==null||!active)return;
  if("stop".equals(action)){
   active=false;player.stop();player.clearMediaItems();ahead.reset(false);stopSelf();
  }else if("pause".equals(action))player.pause();
  else if("play".equals(action))player.play();
 }
 PendingIntent command(String action){
  return PendingIntent.getService(this,0,new Intent(this,PlaybackService.class).setAction(action),PendingIntent.FLAG_IMMUTABLE);
 }
 void update(){
  if(!active||player==null||session==null)return;
  boolean play=player.getPlayWhenReady();
  int state=!play?PlaybackState.STATE_PAUSED:player.isPlaying()?PlaybackState.STATE_PLAYING:PlaybackState.STATE_BUFFERING;
  session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title)
    .putString(MediaMetadata.METADATA_KEY_ARTIST,"Lydia Live").build());
  session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY|
   PlaybackState.ACTION_STOP|PlaybackState.ACTION_PLAY_PAUSE).addCustomAction("stop","Durdur",android.R.drawable.ic_delete).setState(state,PlaybackState.PLAYBACK_POSITION_UNKNOWN,play?1f:0f).build());
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class)
    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
  session.setSessionActivity(open);
  Notification note=new Notification.Builder(this,CHANNEL)
    .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText("Lydia Live")
    .setContentIntent(open).setOngoing(play).setOnlyAlertOnce(true).setDeleteIntent(command("stop"))
    .addAction(play?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,play?"Duraklat":"Oynat",command(play?"pause":"play"))
    .addAction(android.R.drawable.ic_delete,"Durdur",command("stop"))
    .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1)).build();
  startForeground(ID,note);
 }
 public void onEvents(Player p,Player.Events events){
  if(!attached&&(p.getPlaybackState()==Player.STATE_ENDED||p.getPlayerError()!=null)){control("stop");return;}
  if(events.containsAny(Player.EVENT_PLAY_WHEN_READY_CHANGED,Player.EVENT_IS_PLAYING_CHANGED,Player.EVENT_PLAYBACK_STATE_CHANGED))update();
 }
 public void onTaskRemoved(Intent root){control("stop");super.onTaskRemoved(root);}
 public void onDestroy(){
  if(player!=null)player.removeListener(this);
  session.release();session=null;running=null;
  stopForeground(STOP_FOREGROUND_REMOVE);
  disposeIfIdle();super.onDestroy();
 }
}
