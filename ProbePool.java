package app.dalgatv.izle;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Handler;
import android.net.ConnectivityManager;
import android.os.PowerManager;

final class ProbePool {
 private final FrameVerifier first,second;
 private boolean limited;
 ProbePool(Handler h){
  first=new FrameVerifier(h);second=new FrameVerifier(h);
  first.shortage=second.shortage=()->{
   if(limited||active()<2)return false;
   limited=true;
   return true;
  };
 }
 static int slots(boolean restricted,int memory,int cores){
  return restricted||memory<192||cores<4?1:2;
 }
 int capacity(Context context){
  ActivityManager am=context.getSystemService(ActivityManager.class);
  PowerManager power=context.getSystemService(PowerManager.class);
  ConnectivityManager net=context.getSystemService(ConnectivityManager.class);
  if(am==null||limited)return 1;
  try{
   return slots(am.isLowRamDevice()||power!=null&&power.isPowerSaveMode()||
    net==null||net.isActiveNetworkMetered(),am.getMemoryClass(),Runtime.getRuntime().availableProcessors());
  }catch(SecurityException unavailable){return 1;}
 }
 boolean contains(String url){return url.equals(first.address)||url.equals(second.address);}
 boolean sharesHost(String url){
  String host=SignalCheck.origin(url);
  return first.busy()&&host.equals(SignalCheck.origin(first.address))||
   second.busy()&&host.equals(SignalCheck.origin(second.address));
 }
 int active(){return (first.busy()?1:0)+(second.busy()?1:0);}
 boolean busy(){return active()>0;}
 int passed(){return first.passed+second.passed;}
 int missed(){return first.missed+second.missed;}
 void cancel(){first.cancel();second.cancel();}
 boolean start(Context context,SignalCheck check,String url){
  if(contains(url)||active()>=capacity(context))return false;
  FrameVerifier next=first.busy()?second:first;
  next.start(context,check,url);
  return next.busy();
 }
}
