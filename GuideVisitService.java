package app.dalgatv.izle;

import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import java.lang.ref.WeakReference;

/** Keeps the existing scan alive during an explicit trip to a programme site.
 * Never creates a scanner or starts a session on its own. Main thread only. */
public final class GuideVisitService extends Service {
 private static final String CHANNEL="guide_visit";
 private static WeakReference<Main> owner=new WeakReference<>(null);
 private static GuideVisitService running;

 static void begin(Main activity){
  owner=new WeakReference<>(activity);
  try{
   activity.startForegroundService(new Intent(activity,GuideVisitService.class));
  }catch(IllegalStateException|SecurityException denied){
   owner.clear(); // The existing scan can still run while Android allows it.
  }
 }
 static void end(Main activity){
  if(owner.get()!=activity)return;
  owner.clear();
  if(running!=null)running.stopSelf();
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  Main activity=owner.get();
  if(activity==null||!activity.visitingGuide){
   stopSelf(startId);
   return START_NOT_STICKY;
  }
  running=this;
  try{
   NotificationManager manager=getSystemService(NotificationManager.class);
   manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Rehberde kanal taraması",NotificationManager.IMPORTANCE_LOW));
   Intent back=new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
   PendingIntent open=PendingIntent.getActivity(this,0,back,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   Notification notice=new Notification.Builder(this,CHANNEL)
    .setSmallIcon(android.R.drawable.ic_menu_search).setContentTitle("Lydia Live · Kanallar taranıyor")
    .setContentText("Canlı TV’ye dönmek için dokunun").setContentIntent(open)
    .setOngoing(true).setOnlyAlertOnce(true).build();
   startForeground(1145,notice);
  }catch(IllegalStateException|SecurityException denied){stopSelf(startId);}
  return START_NOT_STICKY;
 }
 private void cancelVisit(){
  Main activity=owner.get();
  if(activity!=null&&activity.visitingGuide)activity.pauseScanning();
  stopSelf();
 }
 @Override public void onTaskRemoved(Intent rootIntent){cancelVisit();}
 @Override public void onTimeout(int startId,int type){cancelVisit();}
 @Override public void onDestroy(){
  if(running==this)running=null;
  super.onDestroy();
 }
 @Override public IBinder onBind(Intent intent){return null;}
}
