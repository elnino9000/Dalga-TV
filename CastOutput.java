package app.dalgatv.izle;

import android.view.View;
import android.widget.Toast;
import androidx.mediarouter.app.MediaRouteButton;
import com.google.android.gms.cast.*;
import com.google.android.gms.cast.framework.*;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import java.util.Locale;

final class CastOutput implements SessionManagerListener<CastSession> {
 private final Main host;
 private SessionManager manager;
 private boolean closed;
 private int requested=-1;
 private MediaRouteButton button;
 CastOutput(Main activity){
  host=activity;
  try{
   CastContext.getSharedInstance(activity,activity.catalogPool)
     .addOnSuccessListener(ctx->{
      if(closed)return;
      try{
       manager=ctx.getSessionManager();
       button=new MediaRouteButton(host);
       button.setContentDescription("TV’ye gönder");
       CastButtonFactory.setUpMediaRouteButton(host,button);
       button.setOnClickListener(v->requested=host.playId);
       host.outputs.addView(button,host.dp(48),host.dp(48));
       manager.addSessionManagerListener(this,CastSession.class);
      }catch(RuntimeException unavailable){close();}
     });
  }catch(RuntimeException unavailable){close();}
 }
 void close(){
  closed=true;
  if(manager!=null)manager.removeSessionManagerListener(this,CastSession.class);
 }
 private void message(String text){
  if(!closed)Toast.makeText(host,text,Toast.LENGTH_LONG).show();
 }
 boolean connected(){
  CastSession session=manager==null?null:manager.getCurrentCastSession();
  return session!=null&&session.isConnected();
 }
 void send(){
  CastSession session=manager==null?null:manager.getCurrentCastSession();
  if(session==null||!session.isConnected())return;
  String url=host.preparedStream;
  if(!host.ready||host.stopped||url==null||!url.startsWith("https://")){
   message("TV’ye göndermek için oynayan bir HTTPS yayını seçin.");return;
  }
  RemoteMediaClient client=session.getRemoteMediaClient();
  if(client==null){message("TV oynatıcısı hazır değil.");return;}
  String path=android.net.Uri.parse(url).getPath();
  String type=path!=null&&path.toLowerCase(Locale.ROOT).endsWith(".mpd")?
      "application/dash+xml":"application/x-mpegURL";
  MediaMetadata metadata=new MediaMetadata(MediaMetadata.MEDIA_TYPE_GENERIC);
  metadata.putString(MediaMetadata.KEY_TITLE,host.label==null?"Lydia Live":host.label);
  MediaInfo item=new MediaInfo.Builder(url).setContentType(type)
    .setStreamType(MediaInfo.STREAM_TYPE_LIVE).setMetadata(metadata).build();
  int id=host.playId;
  try{
   client.load(new MediaLoadRequestData.Builder().setMediaInfo(item).setAutoplay(true).build())
     .setResultCallback(result->{
      if(closed||id!=host.playId||host.stopped)return;
      if(result.getStatus().isSuccess()&&connected()){
       host.engine.pause();
       message("TV’ye gönderildi. Telefonda devam etmek için oynat’a dokunun.");
      }else message("TV yayını açamadı. Telefonda oynatma korunuyor.");
     });
  }catch(RuntimeException failed){message("TV’ye gönderilemedi.");}
 }
 public void onSessionStarted(CastSession session,String id){
  if(!closed&&requested==host.playId)send();
  requested=-1;
 }
 public void onSessionStarting(CastSession s){}
 public void onSessionResuming(CastSession s,String id){}
 public void onSessionResumed(CastSession s,boolean suspended){}
 public void onSessionEnding(CastSession s){}
 public void onSessionEnded(CastSession s,int reason){requested=-1;}
 public void onSessionSuspended(CastSession s,int reason){}
 public void onSessionResumeFailed(CastSession s,int reason){requested=-1;}
 public void onSessionStartFailed(CastSession s,int reason){requested=-1;message("TV bağlantısı kurulamadı.");}
}
