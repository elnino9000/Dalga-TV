package app.dalgatv.izle;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;

// Independent of the playback queue. Never persist or log resolved media URLs.
final class MatchLinks {
 private final Main host;
 private final ExecutorService worker=Executors.newFixedThreadPool(2);
 private AlertDialog active;
 private Future<?> job;
 private int generation;
 // Separate, short-lived evidence for manual transfer. Never feed a retry
 // back into the automatic player queue or renew it just because it was listed.
 static final class Evidence {
  final int height;
  final long at;
  final String media;
  Evidence(int h,long elapsed,String url){height=h;at=elapsed;media=url;}
 }
 final Map<Feeds.Match,Map<String,Evidence>> archive=new IdentityHashMap<>();
 MatchLinks(Main host){this.host=host;}

 void retain(Set<Feeds.Match> live){archive.keySet().retainAll(live);}
 void clear(){cancel();archive.clear();}
 void measured(Feeds.Match game,String route,String media,int height,long at){
  if(!LiveGate.fullHd(height)||!current(game)||blocked(route,media))return;
  if(!Feeds.supported(route)&&!transferable(route,System.currentTimeMillis()))return;
  Map<String,Evidence> row=archive.computeIfAbsent(game,k->new LinkedHashMap<>());
  Evidence prior=row.get(route);
  // An internal playback observation must not replace a freshly pinned layer.
  if(prior!=null&&!prior.media.equals(media)&&at-prior.at<60000&&prior.height>=height
     &&transferable(prior.media,System.currentTimeMillis())&&media.equals(host.resolved.getOrDefault(route,route)))return;
  if(prior==null||at>prior.at||at==prior.at&&height>prior.height)
   row.put(route,new Evidence(height,at,media));
 }
 boolean blocked(String route,String media){
  return host.gate.conflicts.contains(route)||host.gate.conflicts.contains(media)
      ||host.gate.unavailable.contains(route)||host.gate.unavailable.contains(media)
      ||"ambiguous".equals(host.shared.audit.get(route))||"ambiguous".equals(host.shared.audit.get(media));
 }
 void remember(Feeds.Match game,Map<String,String> options){
  for(Map.Entry<String,String> entry:options.entrySet()){
   String route=host.playbackLink(game,entry.getValue());
   String media=host.resolved.getOrDefault(route,entry.getValue());
   Long at=host.verifiedAt.get(media);
   if(at!=null&&LiveGate.fullHd(host.heights.getOrDefault(media,0)))
    measured(game,route,media,host.heights.get(media),at);
  }
 }
 void release(){clear();worker.shutdownNow();}
 private void cancel(){
  generation++;
  if(job!=null)job.cancel(true);
  job=null;
  if(active!=null)active.dismiss();
  active=null;
 }
 boolean current(Feeds.Match game){
  return host.sports&&host.fixtures.contains(game)&&game.live(System.currentTimeMillis());
 }
 Map<String,String> options(Feeds.Match game){
  return options(game,host.watchOptions(game));
 }
 Map<String,String> options(Feeds.Match game,Map<String,String> internal){
  Map<String,String> result=new LinkedHashMap<>();
  if(!current(game))return result;
  long now=System.currentTimeMillis(),elapsed=SystemClock.elapsedRealtime();
  add(game,result,internal,now);
  // A low decoded rendition does not disprove the master playlist's HD layer.
  // Server measurements can be retried even if Media3 rejected the source.
  add(game,result,host.shared.options(game,now),now);
  Map<String,Evidence> row=archive.get(game);
  if(row!=null){
   row.entrySet().removeIf(e->{
    Evidence v=e.getValue();
    return elapsed<v.at||elapsed-v.at>=LiveGate.EXPIRE_MS||blocked(e.getKey(),v.media)
      ||NetworkPolicy.expired(e.getKey(),now);
   });
   row.forEach((route,v)->result.putIfAbsent(route,v.height+"p · Cihaz"));
  }
  return result;
 }
 private void add(Feeds.Match game,Map<String,String> result,Map<String,String> entries,long now){
  for(Map.Entry<String,String> entry:entries.entrySet()){
   String media=entry.getValue(),url=host.playbackLink(game,media);
   if(!LiveGate.fullHd(Scout.height(entry.getKey()))||blocked(url,media)
       ||blocked(url,host.resolved.getOrDefault(url,url))||NetworkPolicy.expired(url,now))continue;
   if(Feeds.supported(url)||transferable(url,now))
    result.putIfAbsent(url,entry.getKey().replaceFirst("^▶ *",""));
  }
 }
 static final class Result {
  final String url;
  final int height;
  final long at;
  Result(String media,int size){this(media,size,SystemClock.elapsedRealtime());}
  Result(String media,int size,long stamp){url=media;height=size;at=stamp;}
  boolean valid(){
   return LiveGate.fullHd(height)&&SystemClock.elapsedRealtime()-at<60000&&
    transferable(url,System.currentTimeMillis());
  }
 }
 static boolean transferable(String media,long now){
  try{
   return media!=null&&!NetworkPolicy.media(media).isEmpty()&&
    URI.create(media).getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8")&&
    !NetworkPolicy.expired(media,now)&&StreamOptions.forUrl(media).isEmpty();
  }catch(IllegalArgumentException malformed){return false;}
 }
 interface Verifier {Result run(String link,String alternate,String route)throws Exception;}
 Verifier verifier=MatchLinks::probe;
 static Result probe(String link,String alternate,String route)throws Exception{
  if(!Feeds.supported(link))return sample(link);
  Set<String> paths=new LinkedHashSet<>(Arrays.asList(alternate,route));
  paths.remove("");paths.add("");
  Set<String> seen=new HashSet<>();
  Result best=null;
  for(String path:paths){
   if(Thread.currentThread().isInterrupted())throw new InterruptedException();
   if(!path.isEmpty()&&!Feeds.playerPage(path))continue;
   try{
    String media=Feeds.resolve(link,path,true);
    if(!seen.add(media))continue;
    Result value=sample(media);
    if(value!=null&&(best==null||value.height>best.height))best=value;
    if(best!=null&&best.valid())break;
   }catch(InterruptedException cancelled){throw cancelled;}
    catch(Exception unavailable){continue;}
  }
  return best;
 }
 static String output(String media,Feeds.Sample sample){
  if(sample!=null&&!sample.standalone.isEmpty()&&transferable(sample.standalone,System.currentTimeMillis()))
   return sample.standalone;
  return media;
 }
 static Result sample(String media)throws Exception{
  if(!transferable(media,System.currentTimeMillis()))return null;
  Feeds.Sample sample=Feeds.liveSample(media,VideoHeight::read);
  return sample==null?null:new Result(output(media,sample),VideoHeight.read(sample.data));
 }
 void check(Feeds.Match game,String link){
  cancel();
  if(!options(game).containsKey(link)){message("Yayın değişti, yeniden seçin");return;}
  Evidence saved=archive.getOrDefault(game,Collections.emptyMap()).get(link);
  if(saved!=null){
   Result recent=new Result(saved.media,saved.height,saved.at);
   if(recent.valid()){deliver(game,link,recent);return;}
  }
  int ticket=generation;
  String route=game.routes.getOrDefault(link,""),alternate=game.alternatePages.getOrDefault(link,"");
  android.widget.LinearLayout progress=host.scanTitle("VLC · Yayın kontrol ediliyor",host.amber,"vlcCheck");
  progress.setPadding(host.dp(22),host.dp(18),host.dp(22),host.dp(12));
  progress.findViewWithTag("vlcCheck").setVisibility(android.view.View.VISIBLE);
  active=host.dialog().setTitle(game.name()).setView(progress)
   .setNegativeButton("İptal",(d,i)->cancel()).setOnCancelListener(d->cancel()).show();
  String cached=host.resolved.getOrDefault(link,"");
  String prior=saved==null?"":saved.media;
  job=worker.submit(()->{
   Result result=null;
   for(String candidate:new LinkedHashSet<>(Arrays.asList(cached,prior,link))){
    if(Thread.currentThread().isInterrupted())return;
    if(!candidate.equals(link)&&!transferable(candidate,System.currentTimeMillis()))continue;
    try{
     Result sampled=verifier.run(candidate,alternate,route);
     if(sampled!=null&&(result==null||sampled.height>result.height))result=sampled;
     if(result!=null&&result.valid())break;
    }catch(Exception ignored){}
   }
   Result verified=result;
   host.timer.post(()->finish(ticket,game,link,verified));
  });
  host.timer.postDelayed(()->finish(ticket,game,link,null),30000);
 }
 void finish(int ticket,Feeds.Match game,String link,Result result){
  if(ticket!=generation)return;
  cancel();
  if(host.isDestroyed()||host.isFinishing()||!host.foreground||!current(game))return;
  if(result==null||!result.valid()||blocked(link,result.url)){
   String reason=result!=null&&result.height>0&&!LiveGate.fullHd(result.height)?
    "Ölçülen görüntü "+result.height+"p. En az 1080p gerekiyor.":
    "Bu cihazda doğrudan açılabilen bir 1080p HLS bağlantısı doğrulanamadı. Kaynak özel erişim bilgisi gerektirebilir.";
   active=host.dialog().setTitle(game.name()).setMessage(reason)
     .setPositiveButton("Yeniden dene",(d,i)->check(game,link))
     .setNeutralButton("Kaynaklar",(d,i)->host.sources(game)).setNegativeButton("Kapat",null).show();
   return;
  }
  measured(game,link,result.url,result.height,result.at);
  deliver(game,link,result);
 }
 void deliver(Feeds.Match game,String link,Result result){
  if(!current(game)||blocked(link,result.url)){
   message("Maç veya kaynak değişti");return;
  }
  if(!result.valid()){message("Bağlantı yeniden kontrol ediliyor");check(game,link);return;}
  try{
   Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(result.url),"video/*");
   host.startActivity(intent.setPackage("org.videolan.vlc"));
   if(!host.stopped)host.engine.pause();
  }catch(ActivityNotFoundException missing){
   active=host.dialog().setTitle("VLC bulunamadı").setMessage("Bu düğmeyi kullanmak için VLC for Android uygulamasını yükleyin.")
    .setPositiveButton("Tamam",null).setNegativeButton("Kaynaklar",(d,i)->host.sources(game)).show();
  }catch(RuntimeException error){message("VLC açılamadı");}
 }
 private void message(String text){Toast.makeText(host,text,Toast.LENGTH_SHORT).show();}
}
