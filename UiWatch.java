package app.dalgatv.izle;

import android.os.Handler;
import android.os.SystemClock;

// Local, foreground-only heartbeat. No stack traces, URLs or device IDs leave the app.
final class UiWatch implements Runnable {
 private final Handler handler;
 private long due;
 private int stalls;
 private long worst;
 UiWatch(Handler handler){this.handler=handler;}
 void start(){stop();due=SystemClock.uptimeMillis()+1000;handler.postDelayed(this,1000);}
 void stop(){handler.removeCallbacks(this);due=0;}
 public void run(){
  if(due==0)return;
  long lag=SystemClock.uptimeMillis()-due;
  if(lag>=500){stalls++;worst=Math.max(worst,lag);}
  start();
 }
 String summary(){return "\nArayüz gecikmesi (≥500 ms) · "+stalls+(stalls>0?" · En uzun "+worst+" ms":"");}
}
