package app.dalgatv.izle;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import static app.dalgatv.izle.BroadcastGuide.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class GuideTest {
 static String sample="<div data-row class='tvg-row tvg-row--live'><div class=tvg-team><a class=tvg-row__link><span>North City</span><span class=tvg-sr> vs South United</span></a></div><div class=tvg-team><span aria-hidden=true>South United</span></div><div class=tvg-channels><span class=tvg-chip title='Sport 1: Turkey, Spain'><span>Sport 1</span><small>TR</small></span><span class=tvg-chip hidden title='Sport 2: Turkey'><span>Sport 2</span></span></div></div>";
 @Test public void regions(){
  BroadcastGuide guide=new BroadcastGuide();guide.odd(sample+sample.replace("--live","--finished"),0);
  assertEquals(1,guide.games.size());Game g=guide.games.get(0);
  Map<String,Channel> pool=new LinkedHashMap<>();
  playlist(pool,"#EXTM3U\n#EXTINF:-1 tvg-id=\"sport1.tr\",Sport 1\nhttps://media.example/1.m3u8\n");
  guide.connect(pool);assertEquals(3,g.channels.size());
  assertEquals(1,g.channels.get("tr/sport1").urls.size());
  assertTrue(g.channels.get("es/sport1").urls.isEmpty());
  assertTrue(g.channels.get("tr/sport2").urls.isEmpty());
 }
 @Test public void editions(){
  assertEquals(key("Sport 2 Serbia","rs"),key("Sport 2","rs"));
  assertNotEquals(key("Sport 2","rs"),key("Sport 1","rs"));
  assertNotEquals(key("Sport+","rs"),key("Sport","rs"));
  assertNotEquals(key("Sport UHD","rs"),key("Sport","rs"));
  BroadcastGuide guide=new BroadcastGuide();guide.odd(sample,0);
  Map<String,Channel> pool=new HashMap<>();
  guide.extend(pool,"#EXTINF:-1 tvg-id=\"sport1.es\",Sport 1 (1080p)\nhttps://media.example/live.m3u8\n");
  assertEquals(1,pool.size());assertTrue(pool.containsKey("es/sport1"));
 }
 @Test public void collision(){
  BroadcastGuide guide=new BroadcastGuide();
  guide.odd(sample+sample.replace("North City","East Football").replace("South United","Western Town"),0);
  assertEquals(2,guide.games.size());
  Map<String,Channel> pool=new HashMap<>();
  channel(pool,"Sport 1","tr").offer("https://media.example/hd.m3u8",2160);
  guide.connect(pool);
  for(Game g:guide.games)assertTrue(g.channels.get("tr/sport1").urls.isEmpty());
  assertEquals(1,pool.get("tr/sport1").urls.size());
  assertEquals(1,guide.liveStations.size());
  assertEquals(1,guide.liveChannels().size());
 }
 @Test public void networkBoundary()throws Exception{
  assertTrue(Feeds.normalPort(new java.net.URL("http://video.example:8001/live.m3u8")));
  assertFalse(Feeds.normalPort(new java.net.URL("http://video.example:22/live.m3u8")));
  java.net.URL url=new java.net.URL("https://trt.daioncdn.net/a.m3u8");
  assertTrue(Feeds.delivery(url,new java.net.URL("https://tv.medya.trt.com.tr/a.ts")));
  assertFalse(Feeds.delivery(url,new java.net.URL("https://tv.medya.trt.com.tr.other.org/a.ts")));
  assertFalse(Feeds.delivery(url,new java.net.URL("http://tv.medya.trt.com.tr/a.ts")));
  assertFalse(Feeds.delivery(url,new java.net.URL("https://127.0.0.1/a.ts")));
 }
 @Test public void countryScopedAlias()throws Exception{
  BroadcastGuide g=new BroadcastGuide();g.odd(sample,0);
  Map<String,Channel> pool=new LinkedHashMap<>();
  String body="#EXTINF:-1 tvg-id=\"Alpha.tr@HD\",Other Title\nhttps://media.example/a.m3u8";
  g.editions(pool,body,"[[\"Alpha.tr\",\"Sport 1\"]]");
  assertEquals(1,pool.get("tr/sport1").urls.size());assertNull(pool.get("es/sport1"));
  pool.clear();
  g.editions(pool,body,"[[\"Alpha.tr\",\"Sport 1\"],[\"Beta.tr\",\"Sport 1\"]]");
  assertTrue(pool.isEmpty());
 }
 @Test public void archiveSurvivesEmptyGuide(){
  android.content.SharedPreferences prefs=RuntimeEnvironment.getApplication().getSharedPreferences("testMemory",0);
  BroadcastGuide a=new BroadcastGuide();a.odd(sample,0);GuideStore.learn(prefs,a);
  BroadcastGuide b=new BroadcastGuide();GuideStore.learn(prefs,b);
  assertEquals(3,b.learned.size());
  Map<String,Channel> pool=new HashMap<>();
  b.extend(pool,"#EXTINF:-1 tvg-country=\"TR\",Sport 1\nhttps://video.example/new.m3u8");
  b.connect(pool);
  assertTrue(b.games.isEmpty());assertTrue(b.liveStations.isEmpty());
  assertEquals(1,b.broadcasters.get("tr/sport1").urls.size());
  assertTrue(b.broadcasters.get("es/sport1").urls.isEmpty());
  b.odd(sample.replace("Sport 2","Sport 3"),0);GuideStore.learn(prefs,b);
  assertEquals(new HashSet<>(Arrays.asList("tr/sport1","es/sport1","tr/sport2","tr/sport3",FIRST)),b.learned.keySet());
  assertFalse(prefs.getAll().toString().contains("m3u8"));
 }
 @Test public void guideSeedAndRegionalNames()throws Exception{
  BroadcastGuide g=new BroadcastGuide();
  g.seed(new org.json.JSONArray("[[\"Sport 5 HD\",\"il\"],[\"5Sport\",\"il\"]]"));
  assertEquals(1,g.learned.size());
  assertNotEquals(key("Sport 5","il"),key("Sport 5","fr"));
  Map<String,Channel> pool=new HashMap<>();
  SportsDirectory d=new SportsDirectory("[[\"Network.uk\",\"Network\"]]");
  d.add(pool,"Network.uk","Spain","Network 1 Spain","http://video.example/play.m3u8","1080p");
  assertTrue(pool.containsKey(key("Network 1","es")));
  assertFalse(pool.containsKey(key("Network 1","gb")));
  assertTrue(Feeds.normalPort(new java.net.URL("http://video.example:8808/main.m3u8")));
 }
 @Test public void discoverUnmatchedChannel(){
  BroadcastGuide g=new BroadcastGuide();
  g.regional(new String[]{"es","Spain","Europe/Madrid","demo.example"},
    "<table><tr><td class=local>A</td><td class=visitante>B</td><td><ul class=listaCanales><li title='Demo Sport 4 (HD)'>Demo</li></ul></td></tr></table>");
  assertTrue(g.games.isEmpty());assertTrue(g.learned.containsKey("es/demosport4"));
 }
 @Test public void primarySources()throws Exception{
  Map<String,Channel> pool=new HashMap<>();
  BroadcastGuide.primary(pool,"{\"sources\":[{\"url\":\"https://media.example/live.m3u8\"},{\"url\":\"https://media.example/programme.html\"}]}");
  assertEquals(1,pool.get(FIRST).urls.size());
  assertEquals(FIRST,key("beIN Sports 1 Turk","tr"));
  assertNotEquals(FIRST,key("beIN Sports 1","fr"));
 }
 @Test public void hourlyWindow(){
  long now=504000;
  long entry=(now<<24)|1L;
  assertEquals(1L,Availability.roll(entry,now));
  assertEquals(1L<<23,Availability.roll(entry,now+23));
  assertEquals(0L,Availability.roll(entry,now+24));
  assertEquals(0L,Availability.roll(entry,now-1));
 }
 @Test public void hostsAndFreshness(){
  SignalCheck check=new SignalCheck(()->{});
  try{
   Channel c=new Channel("Sport 1","tr");
   String a="https://a.example/top.m3u8",b="https://b.example/second.m3u8",d="https://d.example/other.m3u8";
   for(String u:Arrays.asList(a,b,d))c.offer(u,720);
   check.results.put(a,new SignalCheck.Signal(2160,8000,"one.example"));
   check.results.put(b,new SignalCheck.Signal(1080,5000,"one.example"));
   check.results.put(d,new SignalCheck.Signal(1440,7000,"other.example"));
   assertEquals(Arrays.asList(a,d),check.ready(c));
   assertEquals(Arrays.asList(a,d,b),check.allReady(c,Collections.emptySet()));
   check.record(a,0,0);assertEquals(Arrays.asList(d,b),check.ready(c));
   org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(4));
   assertEquals(Arrays.asList(d,b),check.ready(c));
   check.pending.add("in-flight");
   check.refresh();
   assertEquals(Arrays.asList(d,b),check.ready(c));
   assertTrue(check.pending.contains("in-flight"));assertFalse(check.results.containsKey(a));
   check.restart();assertTrue(check.ready(c).isEmpty());
  }finally{check.close();}
 }
 @Test public void backupAndPlayerProbe(){
  BroadcastGuide g=new BroadcastGuide();g.remember("Sport 1","tr");
  Map<String,Channel> pool=new HashMap<>();
  String a="https://a.example/high.m3u8",b="https://b.example/extra.m3u8";
  g.extend(pool,"#EXTINF:-1 tvg-id=\"Sport1.tr\" tvg-backup=\""+b+"\",Sport 1\n"+a);
  Channel c=pool.get("tr/sport1");
  assertEquals(new LinkedHashSet<>(Arrays.asList(a,b)),c.urls.keySet());
  SignalCheck check=new SignalCheck(()->{});
  try{
   check.results.put(a,new SignalCheck.Signal(0,0,"","",2160));
   check.results.put(b,new SignalCheck.Signal(0,0,"","",720));
   assertTrue(check.canMeasure(a));assertFalse(check.canMeasure(b));
   assertTrue(check.ready(c).isEmpty());
   check.record(a,1080,3000);assertEquals(Collections.singletonList(a),check.ready(c));
  }finally{check.close();}
 }
 @Test public void streamMetadata()throws Exception{
  Map<String,Channel> pool=new HashMap<>();
  SportsDirectory directory=new SportsDirectory("[[\"Goal.uk\",\"Goal TV\"]]");
  String item="{\"channel\":\"Goal.uk\",\"feed\":\"SD\",\"url\":\"https://media.example/top.m3u8\"}";
  directory.read(pool,"["+item+","+item.replace("top","alternate").replace("{","{\"referrer\":\"private\",")+"]");
  assertEquals(1,pool.get("gb/goaltv").urls.size());
 }
 @Test public void partialDirectorySurvivesFailure()throws Exception{
  GuideStore store=new GuideStore(RuntimeEnvironment.getApplication());
  try{
   java.util.concurrent.ExecutorCompletionService<GuideStore.Result> jobs=
     new java.util.concurrent.ExecutorCompletionService<>(Runnable::run);
   GuideStore.Result total=new GuideStore.Result(),piece=new GuideStore.Result();
   Channel archive=channel(total.guide.broadcasters,"Sport 1","tr");
   assertFalse(total.hasAddresses());
   String url="https://one.example/live.m3u8";
   channel(piece.pool,"Sport 1","tr").offer(url,1080);
   jobs.submit(()->{throw new java.io.IOException();});
   jobs.submit(()->piece);
   List<GuideStore.Result> updates=new ArrayList<>();
   store.collectDirectories(jobs,3,System.nanoTime(),total,updates::add);
   assertEquals(2,total.failed);assertEquals(1,updates.size());
   piece.pool.get(archive.id).urls.clear();
   assertTrue(total.hasAddresses());assertTrue(archive.urls.containsKey(url));
   assertTrue(total.pool.get(archive.id).urls.containsKey(url));
  }finally{store.close();}
 }
 @Test public void sportsIdOutsideGuide()throws Exception{
  BroadcastGuide guide=new BroadcastGuide();
  Map<String,Channel> pool=new LinkedHashMap<>();
  SportsDirectory sports=new SportsDirectory("[[\"Goal.de\",\"Goal TV\"]]");
  String entry="#EXTINF:-1 tvg-id=\"Goal.de@HD\",Goal TV\nhttps://video.example/live.m3u8";
  guide.extend(pool,entry,sports);
  assertEquals(1,pool.get(key("Goal TV","de")).urls.size());
  guide.extend(pool,entry.replace("Goal.de","Unknown.de").replace("live","other"),sports);
  assertEquals(1,pool.get(key("Goal TV","de")).urls.size());
 }
 @Test public void nationalCategories()throws Exception{
  GuideStore.Result part=new GuideStore.Result(),total=new GuideStore.Result();
  BroadcastGuide.domestic(part.pool,"[{name:'News TV',category:'Haber',urls:['https://media.example/a.m3u8']},"+
   "{name:'TRT Spor',category:'Spor',urls:['https://media.example/b.m3u8']},"+
   "{name:'A Spor',category:'Spor',urls:['https://media.example/c.m3u8']},"+
   "{name:'ZDF',category:'International',urls:['https://media.example/d.m3u8']}]");
  total.mergeStations(part.pool.values());
  assertTrue(total.pool.get(key("News TV","tr")).national());
  assertFalse(total.pool.get(key("News TV","tr")).inMenu(false));
  for(String name:Arrays.asList("TRT Spor","A Spor")){
   Channel sport=total.pool.get(key(name,"tr"));
   assertFalse(sport.inMenu(false));assertTrue(sport.inMenu(true));
  }
  assertTrue(total.pool.get(key("ZDF","de")).territory().startsWith("🇩🇪"));
  assertFalse(total.pool.containsKey(key("ZDF","tr")));
 }
 @Test public void countryGrouping(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   int i=0;
   for(String region:Arrays.asList("es","de","tr","es","de")){
    Channel station=channel(a.data.pool,"Football "+(++i),region);
    String link="https://media.example/"+i+".m3u8";
    station.offer(link,1080);a.check.record(link,1080,0);a.render(false);
   }
   List<String> regions=new ArrayList<>();
   for(Channel c:a.visibleChannels.values())regions.add(c.region);
   assertEquals(Arrays.asList("de","de","es","es"),regions);
   assertTrue(a.items.get(3).meta.startsWith("🇪🇸"));
   a.nationalTab.performClick();
   assertEquals(1,a.items.size());
   assertTrue(a.items.get(0).meta.startsWith("🇹🇷"));
   assertTrue(new Channel("World","int").territory().startsWith("🌐"));
  }
 }
 @Test public void nationalDirectory()throws Exception{
  SportsDirectory d=new SportsDirectory("[]");
  d.includeNational("[['Demo.tr','Demo',false],['DemoSport.tr','Demo Sport',true]]");
  Map<String,Channel> pool=new LinkedHashMap<>();
  d.add(pool,"Demo.tr","HD","Demo FHD","https://media.example/hd.m3u8","1080p");
  d.add(pool,"DemoSport.tr","HD","Demo Sport","https://media.example/live.m3u8","1080p");
  assertTrue(pool.get(key("Demo","tr")).national());
  assertFalse(pool.get(key("Demo","tr")).inMenu(false));
  assertTrue(pool.get(key("Demo Sport","tr")).inMenu(true));
  assertFalse(pool.get(key("Demo Sport","tr")).inMenu(false));
 }
 @Test public void phone(){navigation();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tv(){navigation();}
 void navigation(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   assertEquals("Spor Uluslararası",a.heading.getText().toString());
   String[] sites={"https://www.sporekrani.com/","https://www.oddalerts.com/tv-guide","https://www.livesoccertv.com/"};
   assertEquals(sites.length,a.sites.getChildCount());
   for(int i=0;i<sites.length;i++){
    a.sites.getChildAt(i).performClick();
    android.content.Intent external=Shadows.shadowOf(a).getNextStartedActivity();
    assertEquals(android.content.Intent.ACTION_VIEW,external.getAction());
    assertEquals(sites[i],external.getDataString());
   }
   Channel c=channel(a.data.guide.broadcasters,"Sport 1","tr");
   for(int h:new int[]{720,1080,2160,1440}){
    String url="https://h"+h+".example/live.m3u8";
    c.offer(url,720);a.check.results.put(url,new SignalCheck.Signal(h,1200));
   }
   a.render(false);assertTrue(a.items.isEmpty());
   a.nationalTab.performClick();
   assertEquals(3,a.check.ready(c).size());assertEquals(2160,a.check.best(c));
   a.render(false);assertEquals("▶ 2160p\n3 bağlantı",a.items.get(0).tag);
   a.items.get(0).action.run();assertTrue(a.picker.isShowing());
   assertEquals("https://h2160.example/live.m3u8",a.choices.getChildAt(2).getTag());
   assertEquals("https://h1440.example/live.m3u8",a.choices.getChildAt(3).getTag());
   assertEquals("https://h1080.example/live.m3u8",a.choices.getChildAt(4).getTag());
   a.closePicker();
   Channel low=channel(a.data.guide.broadcasters,"Low","de");
   String l="https://media.example/sl.m3u8";
   low.offer(l,2160);a.check.record(l,720,0);
   Channel first=channel(a.data.guide.broadcasters,"beIN SPORTS 1 TR","tr");
   a.render(false);assertEquals(1,a.items.size());assertEquals(c.id,a.items.get(0).id);
   a.searchField.setText("low");assertTrue(a.items.isEmpty());
   a.onBackPressed();
   String url="https://media.example/first.m3u8";
   first.offer(url,2160);a.check.pending.add(url);
   a.render(false);assertEquals(1,a.items.size());
   a.searchField.setText("be");
   assertTrue(a.items.isEmpty());
   assertTrue(a.check.pending.contains(url));
   assertEquals(1,a.sessionChannels.size());
   a.check.pending.remove(url);a.check.record(url,1080,0);
   a.render(false);
   assertEquals("be",a.searchField.getText().toString());
   assertEquals(1,a.items.size());assertEquals(FIRST,a.items.get(0).id);
   a.searchField.getText().clear();
   assertEquals(2,a.items.size());
   a.searchField.append("spor");assertEquals(2,a.items.size());
   a.searchField.append("t 1");assertEquals(1,a.items.size());
   a.searchField.getText().delete(4,7);assertEquals(2,a.items.size());
   a.searchField.setText("TR");assertEquals(2,a.items.size());
   a.searchField.setText("");
   a.render(false);assertEquals(2,a.items.size());assertEquals(FIRST,a.items.get(0).id);
   a.check.record(url,0,0);a.render(false);
   assertEquals(2,a.items.size());assertTrue(a.visibleChannels.containsKey(FIRST));
   assertEquals("Tekrar dene",a.items.get(0).tag);
   a.check.record(url,1080,0);a.render(false);
   assertEquals("▶ 1080p",a.items.get(0).tag);
   Channel national=channel(a.data.pool,"Sample TV","tr");
   national.nationalOrder=0;
   String local="https://media.example/national.m3u8";
   national.offer(local,1080);a.check.record(local,1080,0);
   a.render(false);assertEquals(3,a.items.size());
   assertEquals(FIRST,a.items.get(0).id);
   assertEquals(national.id,a.items.get(1).id);
   a.heading.performClick();assertTrue(a.items.isEmpty());
   a.data.pool.clear();a.render(false);a.nationalTab.performClick();
   assertEquals(3,a.items.size());assertTrue(a.visibleChannels.containsKey(national.id));
   assertEquals(3,a.data.guide.broadcasters.size());
  }
 }

 @Test public void sportsWithoutIdentifier()throws Exception{
  BroadcastGuide g=new BroadcastGuide();
  SportsDirectory d=new SportsDirectory("[]");
  Map<String,Channel> pool=new LinkedHashMap<>();
  String body="#EXTINF:-1 tvg-country=\"ES\" group-title=\"Deportes\",Arena Uno\nhttps://media.example/a.m3u8\n"+
   "#EXTINF:-1 tvg-id=\"New.de\",Arena Sport 2\nhttps://media.example/b.m3u8\n"+
   "#EXTINF:-1 group-title=\"News\",Local TV\nhttps://media.example/c.m3u8\n"+
   "#EXTINF:-1 group-title=\"Sports\",Arena 21:30\nhttps://media.example/d.m3u8\n"+
   "#EXTINF:-1 group-title=\"Sports\",Arena Three\n#EXTVLCOPT:http-referrer=x\nhttps://media.example/e.m3u8\n";
  g.extend(pool,body+body,d);
  assertEquals(2,pool.size());
  assertEquals(1,pool.get(key("Arena Uno","es")).urls.size());
  assertTrue(pool.containsKey(key("Arena Sport 2","de")));
 }
 @Test public void squareStopsAndReturns(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   a.stopped=false;a.cinema.setVisibility(0);a.page.setVisibility(8);
   a.engine.setMediaItem(androidx.media3.common.MediaItem.fromUri("https://media.example/t.m3u8"));
   a.engine.play();
   assertTrue(a.outputs.getChildAt(0).performClick());
   assertTrue(a.stopped);assertEquals(8,a.cinema.getVisibility());assertEquals(0,a.page.getVisibility());
   assertEquals(0,a.engine.getMediaItemCount());assertFalse(a.engine.getPlayWhenReady());
  }
 }

 @Test public void guideTargetsUseMetadataWithoutCrossingCountries()throws Exception{
  BroadcastGuide g=new BroadcastGuide();
  SportsDirectory d=new SportsDirectory("[]");
  d.includeTargets("[['Sky Sports Main Event','gb ie'],['Viaplay','dk se'],['Diema Sport 2','bg'],['Canal+ Foot','fr','Canal Plus Foot']]");
  d.rememberTargets(g);
  Map<String,Channel> pool=new LinkedHashMap<>();
  String body="#EXTINF:-1 tvg-name=\"Sky Sports Main Event\" tvg-country=\"UK\" tvg-backup=\"https://media.example/alt.m3u8\",Feed\nhttps://media.example/main.m3u8\n"+
   "#EXTINF:-1,Viaplay\nhttps://media.example/no-region.m3u8\n"+
   "#EXTINF:-1 tvg-id=\"Viaplay.se\",Network\nhttps://media.example/sweden.m3u8\n"+
   "#EXTINF:-1,DIEMA SPORT 2 HD\nhttps://media.example/diema.m3u8\n"+
   "#EXTINF:-1 tvg-name=\"Canal Plus Foot\",\nhttps://media.example/fr.m3u8\n"+
   "#EXTINF:-1 tvg-name=\"Canal Plus Foot\",Channel\n#EXTVLCOPT:http-referrer=private\nhttps://media.example/skip.m3u8\n";
  g.extend(pool,body+body,d);
  assertEquals(5,pool.size());
  assertEquals(2,pool.get(key("Sky Sports Main Event","gb")).urls.size());
  assertFalse(pool.containsKey(key("Sky Sports Main Event","ie")));
  assertTrue(pool.containsKey(key("Viaplay","int")));
  assertFalse(pool.containsKey(key("Viaplay","dk")));
  assertEquals(1,pool.get(key("Viaplay","se")).urls.size());
  assertTrue(pool.containsKey(key("Diema Sport 2","bg")));
  assertEquals(1,pool.get(key("Canal+ Foot","fr")).urls.size());
 }

 @Test public void primarySupplementNeedsVerification()throws Exception{
  Map<String,Channel> pool=new LinkedHashMap<>();
  String one="https://a.example/main.m3u8",two="https://b.example/second.m3u8";
  BroadcastGuide.primaryCandidates(pool,"{candidates:{'"+one+"':false,'"+two+"':true,'https://bad.example/page.html':true}}");
  String text="#EXTINF:-1 tvg-backup=\""+two+"\",beIN Sports 1 TR (7/24)\n"+one+"\n"+
   "#EXTINF:-1,TR beIN Sport 01 HD\nhttps://c.example/ch.m3u8\n"+
   "#EXTINF:-1 tvg-country=\"FR\",beIN Sports 1\nhttps://fr.example/ch.m3u8\n"+
   "#EXTINF:-1,beIN Sports 2 TR\nhttps://tr.example/other.m3u8\n";
  BroadcastGuide guide=new BroadcastGuide();
  guide.remember("beIN Sports 1 TR","tr");
  guide.extend(pool,text);
  Channel c=pool.get(FIRST);
  assertEquals(3,c.urls.size());
  SignalCheck check=new SignalCheck(()->{});
  try{
   assertTrue(check.ready(c).isEmpty());
   check.record(one,720,0);check.record(two,1080,0);
   assertEquals(Collections.singletonList(two),check.ready(c));
  }finally{check.close();}
 }
 @Test public void numberedBackupsSurviveTvgAndLabelMatching()throws Exception{
  SportsDirectory sports=new SportsDirectory("[['CupSport.gb','Cup Sport']]");
  for(String tag:Arrays.asList("tvg-id='cupsport.gb'","tvg-country='GB'")){
   Map<String,Channel> pool=new LinkedHashMap<>();
   String a="https://a.example/main.m3u8",b="https://b.example/live.m3u8",c="https://c.example/live.m3u8";
   String entry="#EXTINF:-1 "+tag+" tvg-backup='"+b+"' tvg-backup-2='"+c+"' tvg-backup3='"+b+"' tvg-backup4='http://127.0.0.1/live.m3u8',Cup Sport\n"+a;
   new BroadcastGuide().extend(pool,entry,sports);
   assertEquals(1,pool.size());
   assertEquals(Arrays.asList(a,b,c),new ArrayList<>(pool.values().iterator().next().urls.keySet()));
   pool.clear();
   new BroadcastGuide().extend(pool,entry.replace("\n","\n#KODIPROP:custom\n"),sports);
   assertTrue(pool.isEmpty());
  }
 }
 @Test public void italianFootballMirrorsStayRegional(){
  assertEquals(key("Solo Calcio Italia","it"),key("Sportitalia Solocalcio","it"));
  assertEquals(key("Solo Calcio","it"),key("Sportitalia Solocalcio","it"));
  assertNotEquals(key("Solo Calcio","it"),key("Solo Calcio","ch"));
 }
 @Test public void activePrimaryReceivesLateBackups(){
  verifyRecovery("beIN Sports 1 TR","beIN Sport 1","tr");
 }
 @Test public void ordinaryChannelReceivesLateBackups(){
  verifyRecovery("Cup Football","Cup Football","gb");
 }
 void verifyRecovery(String name,String alias,String region){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   a.foreground=true;a.stopped=false;a.loading=true;
   a.current=new Channel(name,region);
   String broken="https://a.example/live.m3u8",mirror="https://a.example/mirror.m3u8";
   String other="https://b.example/live.m3u8",low="https://c.example/low.m3u8";
   a.current.offer(broken,1080);a.preparedStream=broken;a.tried.add(broken);
   a.recovering=true;a.resumeRecovery();assertTrue(a.recovering);
   a.recovering=false;
   Channel late=new Channel(alias,region);
   late.offer(mirror,2160);late.offer(other,1080);late.offer(low,720);
   a.check.record(mirror,2160,4000);a.check.record(other,1080,3000);a.check.record(low,720,0);
   a.scanBackups(late);
   assertEquals(Arrays.asList(other,mirror),a.alternatives());
   a.tried.add(other);
   assertEquals(Collections.singletonList(mirror),a.alternatives());
   a.tried.add(mirror);assertTrue(a.alternatives().isEmpty());
  }
 }

 @Test public void untaggedDomesticNamesStayNational()throws Exception{
  SportsDirectory d=new SportsDirectory("[]");
  d.includeNational("[['TRT1.tr','TRT 1'],['ASpor.tr','A Spor'],['TRTSpor.tr','TRT Spor']]");
  Map<String,Channel> pool=new LinkedHashMap<>();
  for(String name:Arrays.asList("TRT 1","A Spor","TRT Spor")){
   d.addLabel(pool,name,"","","https://media.example/live.m3u8",1080);
   assertTrue(pool.get(key(name,"tr")).inMenu(true));
   assertFalse(pool.get(key(name,"tr")).inMenu(false));
  }
  d.addLabel(pool,"A Spor","de","","https://other.example/live.m3u8",1080);
  assertTrue(pool.get(key("A Spor","de")).inMenu(false));
 }
 @Test public void primaryMenuCombinesBothSources(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   Channel guide=channel(a.data.guide.broadcasters,"beIN Sports 1 TR","tr");
   Channel pool=channel(a.data.pool,"beIN Sports 1 TR","tr");
   String one="https://media.example/a.m3u8",two="https://backup.example/b.m3u8";
   guide.offer(one,1080);pool.offer(one,1080);pool.offer(two,1080);
   a.check.record(one,1080,1000);a.check.record(two,1080,1500);
   a.render(false);assertTrue(a.items.isEmpty());
   a.nationalTab.performClick();
   assertEquals(1,a.items.size());assertEquals(FIRST,a.items.get(0).id);
   assertEquals(2,a.check.ready(a.visibleChannels.get(FIRST)).size());
   a.items.get(0).action.run();
   String status=((android.widget.TextView)a.choices.getChildAt(1)).getText().toString();
   assertTrue(status.contains("2 aday"));assertTrue(status.contains("2 doğrulandı"));
   a.closePicker();
  }
 }

 @Test public void nationalAudienceOrder(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();a.nationalTab.performClick();
   int i=0;
   for(String name:Arrays.asList("Yerel","TRT 1","A Spor","NOW","Kanal D","ATV","beIN Sports 1 TR")){
    Channel c=channel(a.data.pool,name,"tr");c.nationalOrder=i++;
    String u="https://media.example/channel"+i+".m3u8";
    c.offer(u,1080);a.check.record(u,1080,0);a.render(false);
   }
   List<String> names=new ArrayList<>();
   for(Channel c:a.visibleChannels.values())names.add(c.name);
   assertEquals(Arrays.asList("beIN Sports 1 TR","ATV","Kanal D","NOW","TRT 1","A Spor","Yerel"),names);
   assertEquals(Integer.valueOf(67),a.audience.get(key("A Spor","tr")));
   a.searchField.setText("TV");assertEquals("ATV",a.items.get(0).title);
   a.heading.performClick();assertTrue(a.items.isEmpty());
  }
 }

 @Test public void internationalFootballPriority(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   int i=0;
   for(String name:Arrays.asList("Sky Sports Cricket","Sky Sports NFL","DAZN F1","Basketball TV","Volley TV","Unknown Sport","TNT Sports 1","Sky Sports Football","Local Network","Sky Sports Main Event")){
    Channel c=channel(a.data.pool,name,"gb");
    String url="https://media.example/"+(++i)+".m3u8";
    c.offer(url,1080);a.check.record(url,1080,0);
   }
   long now=System.currentTimeMillis();
   a.data.schedule.liveUntil.put(key("Local Network","gb"),now+60000);
   a.data.schedule.next.put(key("Sky Sports Main Event","gb"),now+600000);
   a.data.schedule.liveUntil.put(key("Basketball TV","gb"),now+60000);
   a.render(false);
   List<String> visible=new ArrayList<>();
   for(Channel c:a.visibleChannels.values())visible.add(c.name);
   assertEquals(Arrays.asList("Local Network","Sky Sports Main Event","Sky Sports Football","TNT Sports 1"),visible);
   a.searchField.setText("sky");assertEquals(2,a.items.size());
  }
 }
 @Test public void footballEvidenceIsRegionalAndExpires()throws Exception{
  FootballChannels filter=new FootballChannels();
  BroadcastGuide guide=new BroadcastGuide();
  long now=System.currentTimeMillis();
  guide.odd(sample,now);
  FootballChannels.Schedule schedule=new FootballChannels.Schedule();
  schedule.index(guide,now);
  Channel es=new Channel("Sport 1","es");
  assertEquals(FootballChannels.LIVE,filter.rank(es,schedule,now));
  assertEquals(FootballChannels.REGULAR,filter.rank(es,schedule,now+960000));
  assertEquals(FootballChannels.HIDDEN,filter.rank(new Channel("Sport 1","it"),schedule,now));
  guide.games.get(0).match.sport="Basketbol";schedule.index(guide,now);
  assertEquals(FootballChannels.HIDDEN,filter.rank(es,schedule,now));
  assertEquals(FootballChannels.REGULAR,filter.rank(new Channel("TRT Haber","tr"),schedule,now));
 }
 @Test public void namedEuropeanFeeds()throws Exception{
  SportsDirectory d=new SportsDirectory("[['DAZN1.uk','DAZN 1'],['SkySportCalcio.it','Sky Sport Calcio']]");
  d.includeTargets("[['DAZN 1','es de'],['Sky Sport Calcio','it']]");
  Map<String,Channel> pool=new HashMap<>();
  new BroadcastGuide().extend(pool,"#EXTINF:-1 tvg-id=\"DAZN1.uk@Spain\",Feed 1\nhttps://media.example/es.m3u8\n"+
   "#EXTINF:-1 tvg-id=\"SkySportCalcio.it@HD\",Stream\nhttps://media.example/it.m3u8",d);
  assertTrue(pool.containsKey(key("DAZN 1","es")));
  assertFalse(pool.containsKey(key("DAZN 1","gb")));
  assertTrue(pool.containsKey(key("Sky Sport Calcio","it")));
 }

 @Test public void primaryRowsRequireMeasuredFps(){
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.create().get();
   Channel c=channel(a.data.pool,"beIN Sports 1 TR","tr");
   int[] fps={50,25,24,0,30,50,25,25,60};
   for(int i=0;i<fps.length;i++){
    String u="https://"+(i==1?"other":"main")+".example/"+i+".m3u8";
    c.offer(u,1080);c.fpsHints.put(u,60);
    a.check.record(u,i==8?720:1080,4000,fps[i]);
   }
   a.nationalTab.performClick();a.render(false);
   assertEquals(5,a.items.size());
   assertTrue(a.items.get(0).tag.contains("50 fps"));
   assertTrue(a.items.get(1).tag.contains("25 fps"));
   assertTrue(a.items.get(2).meta.contains("Yedek"));
   assertEquals(1,a.visibleChannels.size());
   a.searchField.setText("xyz");assertTrue(a.items.isEmpty());
   a.searchField.setText("");assertEquals(5,a.items.size());
   assertEquals(8,a.check.allReady(c,Collections.emptySet()).size());
  }
 }
 @Test public void onlyPairedPublicVideoOrigin()throws Exception{
  java.net.URL root=new java.net.URL("https://master.example/top.m3u8");
  java.net.URL layer=new java.net.URL("https://8.8.8.8/high.m3u8");
  assertTrue(Feeds.pairedLayer(root,layer,"https://8.8.8.8"));
  assertFalse(Feeds.pairedLayer(root,layer,"https://8.8.8.80"));
  assertFalse(Feeds.pairedLayer(root,new java.net.URL("http://127.0.0.1/x.m3u8"),"http://127.0.0.1"));
  assertFalse(Feeds.delivery(root,layer));
 }
 @Test public void tsFrameCadence(){
  for(int step:new int[]{1800,3600,3750}){
   byte[] data=new byte[188*6];
   for(int i=0;i<6;i++){
    int o=188*i,pts=i*step;
    data[o]=0x47;data[o+1]=0x41;data[o+3]=0x10;
    data[o+6]=1;data[o+7]=(byte)0xe0;data[o+11]=(byte)128;data[o+12]=5;
    data[o+13]=33;data[o+15]=(byte)((pts>>14&254)|1);
    data[o+16]=(byte)(pts>>7);data[o+17]=(byte)((pts<<1)|1);
   }
   assertEquals(90000f/step,VideoHeight.fps(data),0.01f);
   assertEquals(0f,VideoHeight.fps(Arrays.copyOf(data,188*3)),0f);
  }
 }

 @Test public void previousFootballDoesNotRequireTodaysProgramme(){
  FootballChannels rules=new FootballChannels();
  FootballChannels.Schedule schedule=new FootballChannels.Schedule();
  Channel station=new Channel("Local Network","pt");
  schedule.previous.add(station.id);
  Channel other=new Channel("Volley TV","pt");
  schedule.previous.add(other.id);
  long now=System.currentTimeMillis();
  assertEquals(FootballChannels.REGULAR,rules.rank(station,schedule,now));
  assertEquals(FootballChannels.HIDDEN,rules.rank(other,schedule,now));
  assertEquals(FootballChannels.HIDDEN,rules.rank(new Channel("Local Network","it"),schedule,now));
 }
 @Test public void workingSourceGetsFirstProbeButDoesNotCountAsVerified(){
  SignalCheck check=new SignalCheck(()->{});
  try{
   check.history=new Availability(RuntimeEnvironment.getApplication().getSharedPreferences("healthy_order",0));
   Channel c=new Channel("Football Network","pt");
   String a="https://media.example/a.m3u8",b="https://media.example/b.m3u8";
   c.offer(a,1080);c.offer(b,1080);check.history.observe(b,true);
   FootballChannels f=new FootballChannels();
   FootballChannels.Schedule schedule=new FootballChannels.Schedule();
   assertTrue(check.nextStations(Arrays.asList(c),f,schedule,false,System.currentTimeMillis()).get(0).urls.containsKey(b));
   assertTrue(check.ready(c).isEmpty());
   check.retried.add(b);
   assertTrue(check.nextStations(Arrays.asList(c),f,schedule,false,System.currentTimeMillis()).get(0).urls.containsKey(a));
  }finally{check.close();}
 }
}
