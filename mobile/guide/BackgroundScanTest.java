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
   assertTrue(store.worker.isShutdown());assertTrue(store.io.isShutdown());
   a.screenState.onReceive(a,new Intent(Intent.ACTION_SCREEN_ON));
   assertFalse(a.foreground);assertSame(store,a.store);
   a.load(true);assertFalse(a.loading);
  }
 }
 @Test public void guideVisitPhone(){guideVisit();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void guideVisitTv(){guideVisit();}
 void guideVisit(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   a.foreground=true;a.loading=true;a.freshEntry=false;
   ctrl.start().resume();
   GuideStore store=a.store;SignalCheck probes=a.check;
   BroadcastGuide.Channel station=BroadcastGuide.channel(a.data.guide.broadcasters,"Test TV","tr");
   String url="https://video.example/live.m3u8";
   station.offer(url,1080);probes.record(url,1080,0);
   a.render(false);assertEquals(1,a.items.size());
   for(int i=0;i<3;i++){
    a.sites.getChildAt(i).performClick();
    assertTrue(a.visitingGuide);
    ctrl.pause().stop();
    assertTrue(a.foreground);assertTrue(a.loading);
    assertFalse(store.closed);assertFalse(probes.closed);
    probes.record(url,2160,0);
    ctrl.restart().start().resume();
    assertFalse(a.visitingGuide);assertSame(store,a.store);assertSame(probes,a.check);
    assertEquals(1,a.items.size());assertTrue(a.items.get(0).tag.contains("2160p"));
   }
   ctrl.pause().stop();
   assertTrue(store.closed);assertTrue(probes.closed);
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
