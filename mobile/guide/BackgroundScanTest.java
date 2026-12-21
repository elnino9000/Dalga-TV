package app.dalgatv.izle;

import android.content.Intent;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class BackgroundScanTest {
 @Test public void phone(){check();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void television(){check();}
 void check(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   GuideStore store=a.store;SignalCheck probes=a.check;
   a.foreground=true;a.loading=true;
   a.handler.postDelayed(a.cycle,35000);
   probes.pending.add("test");
   a.screenState.onReceive(a,new Intent(Intent.ACTION_SCREEN_OFF));
   assertFalse(a.foreground);assertFalse(a.loading);
   assertFalse(a.handler.hasCallbacks(a.cycle));
   assertTrue(probes.pending.isEmpty());assertTrue(probes.threads.isShutdown());
   assertTrue(store.closed);assertTrue(store.catalogIO.isShutdown());
   assertTrue(store.worker.isShutdown());assertTrue(store.io.isShutdown());assertTrue(store.scores.isShutdown());
   a.screenState.onReceive(a,new Intent(Intent.ACTION_SCREEN_ON));
   assertFalse(a.foreground);assertSame(store,a.store);
   a.load(true);assertFalse(a.loading);
  }
 }
 @Test public void cancelsOpenConnectionAndRejectsNext()throws Exception{
  Feeds.ScanScope scope=new Feeds.ScanScope();
  CountDownLatch disconnected=new CountDownLatch(1);
  URL url=new URL(null,"https://media.example/live",new URLStreamHandler(){
   protected URLConnection openConnection(URL target){
    return new HttpURLConnection(target){
     public void connect(){}
     public boolean usingProxy(){return false;}
     public void disconnect(){disconnected.countDown();}
    };
   }
  });
  ExecutorService pool=Executors.newSingleThreadExecutor(scope);
  try{
   pool.submit(()->Feeds.ScanScope.open(url)).get(3,TimeUnit.SECONDS);
   scope.cancel();
   assertTrue(disconnected.await(3,TimeUnit.SECONDS));
   assertTrue(pool.submit(()->{
    try{Feeds.ScanScope.open(url);return false;}
    catch(InterruptedIOException expected){return true;}
   }).get(3,TimeUnit.SECONDS));
  }finally{pool.shutdownNow();}
 }
}
