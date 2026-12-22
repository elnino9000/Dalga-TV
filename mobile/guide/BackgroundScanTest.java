package app.dalgatv.izle;

import android.content.Intent;
import java.io.*;
import java.util.*;
import static app.dalgatv.izle.BroadcastGuide.Channel;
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
   probes.pending.add("test");
   a.screenState.onReceive(a,new Intent(Intent.ACTION_SCREEN_OFF));
   assertFalse(a.foreground);assertFalse(a.loading);
   assertTrue(probes.pending.isEmpty());assertTrue(probes.threads.isShutdown());assertTrue(probes.libraryThreads.isShutdown());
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
   a.nationalTab.performClick();assertEquals(1,a.items.size());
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

 @Test public void internationalProgressWithPinnedBacklog(){
  SignalCheck check=new SignalCheck(()->{});
  try{
   FootballChannels football=new FootballChannels();
   FootballChannels.Schedule schedule=new FootballChannels.Schedule();
   Channel first=new Channel("beIN SPORTS 1 TR","tr");
   for(int i=0;i<22;i++){
    String u="https://a.example/"+i+".m3u8";
    first.offer(u,1080);check.pending.add(u);
   }
   Channel domestic=new Channel("Test TV","tr");
   domestic.offer("https://d.example/top.m3u8",2160);
   List<Channel> stations=new ArrayList<>(Arrays.asList(first,domestic));
   for(int i=0;i<36;i++){
    Channel c=new Channel("Football "+i,"gb");
    c.offer("https://b.example/"+i+".m3u8",1080);
    c.offer("https://c.example/"+i+".m3u8",2160);
    stations.add(c);
   }
   Set<String> firstChoices=new HashSet<>();
   for(int round=0;round<4;round++){
    List<Channel> batch=check.nextStations(stations,football,schedule,false,System.currentTimeMillis());
    assertFalse(batch.isEmpty());
    if(round==1)assertEquals(1,batch.stream().filter(c->c.urls.keySet().iterator().next().startsWith("https://b.example/")).count());
    for(Channel c:batch){
     if(c.national())continue;
     String u=c.urls.keySet().iterator().next();
     // A single early mirror may run alongside first choices.
     if(u.startsWith("https://c.example/")){
      assertTrue(firstChoices.add(u));
      check.record(u,2160,5000);
     }else{
      assertTrue(firstChoices.contains(u.replace("://b.","://c.")));
      assertTrue(u.startsWith("https://b.example/"));
      check.record(u,1080,2500);
     }
    }
   }
   assertEquals(36,firstChoices.size());
   assertTrue(check.results.size()>36);
   assertEquals(22,check.pending.size());
   List<Channel> backups=check.nextStations(stations,football,schedule,false,System.currentTimeMillis());
   assertTrue(backups.stream().anyMatch(c->c.urls.keySet().iterator().next().startsWith("https://b.example/")));
  }finally{check.close();}
 }
 @Test public void fastCatalogDoesNotWaitForSlowOne()throws Exception{
  GuideStore store=new GuideStore(RuntimeEnvironment.getApplication());
  CountDownLatch release=new CountDownLatch(1);
  try{
   GuideStore.Catalogs catalogs=store.new Catalogs(Collections.emptyList());
   catalogs.submit(()->{release.await();return "";});
   catalogs.submit(()->"#EXTM3U\n#EXTINF:-1 tvg-country=\"TR\",beIN Sports 1 TR\nhttps://media.example/test.m3u8");

   GuideStore.Result r=new GuideStore.Result();
   SportsDirectory directory=new SportsDirectory("[]");
   List<GuideStore.Result> received=new ArrayList<>();
   long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
   while(received.isEmpty()&&System.nanoTime()<until){
    catalogs.preview(directory,received::add);
    Thread.sleep(5);
   }
   catalogs.preview(directory,received::add);
   assertEquals(1,received.size());assertEquals(2,catalogs.running);
   assertTrue(received.get(0).hasAddresses());
   catalogs.collect(r,directory,received::add,false);
   assertEquals(1,catalogs.running);
   assertTrue(r.hasAddresses());
   release.countDown();catalogs.collect(r,directory,received::add,true);
   assertEquals(1,r.failed);
  }finally{release.countDown();store.close();}
 }

 @Test public void deadlineReleasesSlotAndPublishesOnce()throws Exception{
  ScanDeadlines timers=new ScanDeadlines();
  ExecutorService workers=Executors.newSingleThreadExecutor();
  BlockingQueue<Future<String>> completed=new LinkedBlockingQueue<>();
  CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
  try{
   timers.submit(workers,500,()->{started.countDown();release.await();return "late";},completed::add);
   assertTrue(started.await(3,TimeUnit.SECONDS));
   timers.submit(workers,2000,()->"next",completed::add);
   Future<String> timedOut=completed.poll(4,TimeUnit.SECONDS);
   assertNotNull(timedOut);assertTrue(timedOut.isCancelled());
   Future<String> next=completed.poll(3,TimeUnit.SECONDS);
   assertNotNull(next);assertEquals("next",next.get());
   assertTrue(completed.isEmpty());
  }finally{release.countDown();timers.close();workers.shutdownNow();}
 }
 @Test public void slowVariantCannotEraseConfirmedQuality(){
  SignalCheck.Probe probe=new SignalCheck.Probe();
  Feeds.Sample sample=new Feeds.Sample(new byte[0],0,0);
  SignalCheck.Signal timeout=new SignalCheck.Signal(0,0,"","Zaman aşımı");
  probe.accept(sample,720);assertSame(timeout,probe.finish(timeout));
  probe.accept(sample,1080);probe.accept(sample,2160);probe.accept(sample,1080);
  assertEquals(2160,probe.finish(timeout).height);
 }
 @Test public void progressAtSixtyNineAndSlowBackup(){
  SignalCheck scans=new SignalCheck(()->{});
  try{
   FootballChannels rules=new FootballChannels();
   FootballChannels.Schedule schedule=new FootballChannels.Schedule();
   List<Channel> stations=new ArrayList<>();
   long now=System.currentTimeMillis();
   for(int i=0;i<69;i++){
    Channel c=new Channel("Football "+i,"gb");
    String url="https://media.example/"+i+".m3u8";
    c.offer(url,1080);scans.record(url,1080,3000);stations.add(c);
   }
   Channel next=new Channel("Football 70","gb");
   String slow="https://slow.example/live.m3u8",fast="https://fast.example/live.m3u8";
   next.offer(slow,2160);next.offer(fast,1080);stations.add(next);
   scans.pending.add(slow);
   assertEquals("Yeni kanal · 69/71 adres",scans.progress(stations,rules,schedule,false,false,now));
   assertTrue(scans.nextStations(stations,rules,schedule,false,now).get(0).urls.containsKey(fast));
   scans.record(fast,1080,3000);
   assertEquals("Yedekler · 70/71 adres",scans.progress(stations,rules,schedule,false,false,now));
   scans.pending.remove(slow);scans.record(slow,0,0);
   assertEquals("Tamamlandı · 71/71 adres",scans.progress(stations,rules,schedule,false,false,now));
   scans.pending.add("https://other.example/tr.m3u8");
   assertEquals("TR ULUSAL taranıyor…",scans.progress(stations,rules,schedule,false,false,now));
  }finally{scans.close();}
 }
}
