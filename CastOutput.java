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
 private final java.util.concurrent.ExecutorService castPool=java.util.concurrent.Executors.newFixedThreadPool(2);
 private SessionManager manager;
 private boolean closed;
 private int requested=-1;
 private MediaRouteButton button;
 CastOutput(Main activity){
  host=activity;
  try{
   CastContext.getSharedInstance(activity,castPool)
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
  closed=true;stopRelay();castPool.shutdownNow();
  if(manager!=null)manager.removeSessionManagerListener(this,CastSession.class);
 }
 private void message(String text){
  if(!closed)Toast.makeText(host,text,Toast.LENGTH_LONG).show();
 }
 boolean connected(){
  CastSession session=manager==null?null:manager.getCurrentCastSession();
  return session!=null&&session.isConnected();
 }
 private CastRelay relay;
 private int generation;
 private void stopRelay(){
  generation++;
  if(relay!=null){relay.close();relay=null;}
 }
 void send(){send(false);}
 void send(boolean forceRelay){
  CastSession session=manager==null?null:manager.getCurrentCastSession();
  if(session==null||!session.isConnected())return;
  String url=host.preparedStream;
  if(!host.ready||host.stopped||url==null||!url.matches("https?://.+")){
   message("Önce telefonda bir yayın açın.");return;
  }
  stopRelay();
  int ticket=generation,id=host.playId;
  if(forceRelay||!StreamOptions.forUrl(url).isEmpty())relay(session,url,id,ticket);
  else load(session,url,id,ticket,false);
 }
 private boolean valid(int id,int ticket){
  return !closed&&id==host.playId&&ticket==generation&&!host.stopped&&connected();
 }
 private void relay(CastSession session,String url,int id,int ticket){
  CastDevice receiver=session.getCastDevice();
  if(receiver==null||receiver.getIpAddress()==null){fallback();return;}
  java.net.InetAddress peer=receiver.getIpAddress();
  castPool.execute(()->{
   try{
    CastRelay next=new CastRelay(peer,url);
    host.runOnUiThread(()->{
     if(!valid(id,ticket)){next.close();return;}
     relay=next;
     load(session,next.endpoint,id,ticket,true);
    });
   }catch(Exception unsupported){host.runOnUiThread(()->{if(valid(id,ticket))fallback();});}
  });
 }
 private void fallback(){
  stopRelay();
  if(host.isFinishing()||!host.foreground)return;
  host.dialog().setTitle("TV yayını açamadı")
    .setMessage("Telefon ve TV aynı Wi-Fi ağında olmalı. Ekran yansıtmayı seçerseniz bildirimler dahil ekranın tamamı TV’de görünebilir.")
    .setPositiveButton("Yansıtma ayarları",(d,i)->{
     try{host.startActivity(new android.content.Intent(android.provider.Settings.ACTION_CAST_SETTINGS));}
     catch(RuntimeException missing){message("Telefonun ekran yansıtma menüsünü kullanın.");}
    }).setNegativeButton("Kapat",null).show();
 }
 private void load(CastSession session,String url,int id,int ticket,boolean usingRelay){
  RemoteMediaClient client=session.getRemoteMediaClient();
  if(client==null){fallback();return;}
  String path=android.net.Uri.parse(url).getPath();
  String type=path!=null&&path.toLowerCase(Locale.ROOT).endsWith(".mpd")?
      "application/dash+xml":"application/x-mpegURL";
  MediaMetadata metadata=new MediaMetadata(MediaMetadata.MEDIA_TYPE_GENERIC);
  metadata.putString(MediaMetadata.KEY_TITLE,host.label==null?"Lydia Live":host.label);
  MediaInfo item=new MediaInfo.Builder(url).setContentType(type)
    .setStreamType(MediaInfo.STREAM_TYPE_LIVE).setMetadata(metadata).build();
  try{
   client.load(new MediaLoadRequestData.Builder().setMediaInfo(item).setAutoplay(true).build())
     .setResultCallback(result->{
      if(!valid(id,ticket))return;
      if(result.getStatus().isSuccess()){
       host.engine.pause();
       message(usingRelay?"TV’ye aktarılıyor. Telefonu Wi-Fi ağında tutun.":"TV’ye gönderildi.");
      }else if(!usingRelay)relay(session,url,id,ticket);
      else fallback();
     });
  }catch(RuntimeException failed){
   if(!usingRelay)relay(session,url,id,ticket);else fallback();
  }
 }
 public void onSessionStarted(CastSession session,String id){
  if(!closed&&requested==host.playId)send();
  requested=-1;
 }
 public void onSessionStarting(CastSession s){}
 public void onSessionResuming(CastSession s,String id){}
 public void onSessionResumed(CastSession s,boolean suspended){}
 public void onSessionEnding(CastSession s){}
 public void onSessionEnded(CastSession s,int reason){requested=-1;stopRelay();}
 public void onSessionSuspended(CastSession s,int reason){}
 public void onSessionResumeFailed(CastSession s,int reason){requested=-1;}
 public void onSessionStartFailed(CastSession s,int reason){requested=-1;message("TV bağlantısı kurulamadı.");}
}
