package app.dalgatv.izle;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import java.lang.ref.WeakReference;

// Only the existing scan can be continued. Never launch a second worker,
// restart after process death, or retain the screen after the task is gone.
public final class MatchScanService extends Service {
 static final String CHANNEL="lydia_match_scan",STOP="app.dalgatv.izle.STOP_SCAN";
 static final int ID=72;
 private static WeakReference<Main> owner=new WeakReference<>(null);
 private static int generation;
 private int session=-1;

 static boolean begin(Main activity){
  owner=new WeakReference<>(activity);
  int token=++generation;
  try{
   Intent intent=new Intent(activity,MatchScanService.class).putExtra("session",token);
   if(activity.startForegroundService(intent)!=null)return true;
  }catch(RuntimeException denied){
   android.util.Log.w("LydiaScan","Arka plan taraması başlatılamadı",denied);
  }
  owner.clear();
  return false;
 }
 static void end(Main activity){
  if(owner.get()!=activity)return;
  owner.clear();generation++;
  activity.stopService(new Intent(activity,MatchScanService.class));
 }
 @Override public IBinder onBind(Intent intent){return null;}
 @Override public int onStartCommand(Intent intent,int flags,int id){
  if(intent==null){stopSelf(id);return START_NOT_STICKY;}
  int token=intent.getIntExtra("session",-1);
  if(STOP.equals(intent.getAction())){
   if(token==generation)cancel();
   else if(owner.get()==null)stopSelf(id);
   return START_NOT_STICKY;
  }
  if(token!=generation||owner.get()==null){stopSelf(id);return START_NOT_STICKY;}
  session=token;
  try{
   NotificationManager manager=getSystemService(NotificationManager.class);
   manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Maç taraması",NotificationManager.IMPORTANCE_LOW));
   int options=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
   PendingIntent open=PendingIntent.getActivity(this,ID,new Intent(this,Main.class)
     .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),options);
   PendingIntent stop=PendingIntent.getService(this,ID,new Intent(this,MatchScanService.class)
     .setAction(STOP).putExtra("session",session),options);
   Notification notification=new Notification.Builder(this,CHANNEL)
    .setSmallIcon(android.R.drawable.ic_popup_sync).setContentTitle("Lydia Live")
    .setContentText("Canlı maçlar ve yayınlar taranıyor")
    .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
    .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"Taramayı durdur",stop).build())
    .build();
   startForeground(ID,notification);
  }catch(RuntimeException denied){cancel();}
  return START_NOT_STICKY;
 }
 private void release(){
  if(session!=generation)return;
  Main screen=owner.get();
  owner.clear();generation++;
  if(screen!=null)screen.stopBackgroundScan();
 }
 private void cancel(){
  release();
  stopForeground(STOP_FOREGROUND_REMOVE);
  stopSelf();
 }
 @Override public void onTaskRemoved(Intent root){cancel();super.onTaskRemoved(root);}
 @Override public void onTimeout(int startId,int type){cancel();}
 @Override public void onDestroy(){release();super.onDestroy();}
}
