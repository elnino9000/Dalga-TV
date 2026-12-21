package app.dalgatv.izle;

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
 MatchLinks(Main host){this.host=host;}
 private final ExecutorService worker=Executors.newFixedThreadPool(2);
 // Only an actual decoder/playback failure starts a VLC verification.
 static final class Failure {
  final String media;
  final long until=SystemClock.elapsedRealtime()+120000;
  Result verified;
  boolean pending=true;
  Failure(String media){this.media=media;}
 }
 final Map<Feeds.Match,Map<String,Failure>> failures=new IdentityHashMap<>();
 void retain(Set<Feeds.Match> live){failures.keySet().retainAll(live);}
 void clear(){failures.clear();}
 void release(){clear();worker.shutdownNow();}
 boolean current(Feeds.Match game){
  return host.sports&&host.fixtures.contains(game)&&game.live(System.currentTimeMillis());
 }
 boolean blocked(Feeds.Match game,String route,String media){
  return host.stationGuess(game,route)||!host.gate.allowed(game,route)||!host.gate.allowed(game,media)
      ||host.gate.unavailable.contains(route)||host.gate.unavailable.contains(media)
      ||"ambiguous".equals(host.shared.audit.get(route))||"ambiguous".equals(host.shared.audit.get(media));
 }
 boolean pending(Feeds.Match game){
  for(Failure f:failures.getOrDefault(game,Collections.emptyMap()).values())
   if(f.pending&&f.until>SystemClock.elapsedRealtime())return true;
  return false;
 }
 boolean failed(Feeds.Match game,String route,String media){
  Map<String,Failure> row=failures.get(game);
  if(row==null)return false;
  long elapsed=SystemClock.elapsedRealtime();
  for(Map.Entry<String,Failure> e:row.entrySet()){
   Failure f=e.getValue();
   if(f.until<=elapsed)continue;
   // A player page can issue a fresh URL while its old failure is still cached.
   if(e.getKey().equals(route)&&(media.isEmpty()||media.equals(route))
      ||!f.media.isEmpty()&&f.media.equals(media))return true;
  }
  return false;
 }
 void recovered(Feeds.Match game,String route,String media){
  Map<String,Failure> row=failures.get(game);
  if(row!=null)row.entrySet().removeIf(e->e.getKey().equals(route)||!media.isEmpty()&&media.equals(e.getValue().media));
 }
 void rejected(Feeds.Match game,String route,String media){
  if(route==null||route.isEmpty()||!current(game)||blocked(game,route,media)||worker.isShutdown())return;
  if(!Feeds.supported(route)&&!transferable(route,System.currentTimeMillis()))return;
  Map<String,Failure> row=failures.computeIfAbsent(game,k->new LinkedHashMap<>());
  long elapsed=SystemClock.elapsedRealtime();
  row.values().removeIf(f->f.until<=elapsed);
  if(row.containsKey(route)&&row.get(route).media.equals(media))return;
  Failure f=new Failure(media);
  row.put(route,f);
  String page=game.routes.getOrDefault(route,""),alternate=game.alternatePages.getOrDefault(route,"");
  host.debounce();
  worker.submit(()->{
   Result result=null;
   for(String link:new LinkedHashSet<>(Arrays.asList(media,route))){
    if(Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>=f.until)return;
    if(!link.equals(route)&&!transferable(link,System.currentTimeMillis()))continue;
    try{
     Result probe=verifier.run(link,alternate,page);
     if(probe!=null&&probe.valid()){result=probe;break;}
    }catch(InterruptedException stop){Thread.currentThread().interrupt();return;}
     catch(Exception ignored){}
   }
   Result checked=result;
   host.timer.post(()->{
    if(host.isDestroyed()||!current(game)||failures.get(game)!=row||row.get(route)!=f)return;
    f.pending=false;
    if(checked!=null&&checked.valid()&&!blocked(game,route,checked.url)){
     f.verified=checked;
     host.timer.postDelayed(()->{
      if(host.isDestroyed()||failures.get(game)!=row||row.get(route)!=f)return;
      if(host.foreground&&current(game)){
       row.remove(route);
       rejected(game,route,media);
      }
     },60000);
    }
    host.debounce();
   });
  });
  host.timer.postDelayed(()->{
   if(!host.isDestroyed()&&failures.get(game)==row&&row.remove(route,f)){if(row.isEmpty())failures.remove(game);host.debounce();}
  },120000);
 }
 void identities(Set<String> seen,String route,String media){
  seen.add(route);if(!media.isEmpty())seen.add(media);
  String hash=host.shared.samples.getOrDefault(route,host.shared.samples.get(media));
  if(hash!=null)seen.add(hash);
 }
 Map<String,String> options(Feeds.Match game){return options(game,host.watchOptions(game));}
 Map<String,String> options(Feeds.Match game,Map<String,String> internal){
  Map<String,String> result=new LinkedHashMap<>();
  Map<String,Failure> row=failures.get(game);
  if(row==null||!current(game))return result;
  Set<String> used=new HashSet<>();
  for(String url:internal.values()){
   String route=host.playbackLink(game,url);
   identities(used,route,host.resolved.getOrDefault(route,url));
  }
  List<String> routes=new ArrayList<>(row.keySet());
  routes.removeIf(key->row.get(key).verified==null);
  routes.sort(Comparator.comparingInt(key->-row.get(key).verified.height));
  for(String route:routes){
   Failure f=row.get(route);
   Result check=f.verified;
   if(f.until<=SystemClock.elapsedRealtime()||!check.valid()||blocked(game,route,check.url)||blocked(game,route,f.media))continue;
   Set<String> ids=new HashSet<>();
   identities(ids,route,check.url);
   if(!f.media.isEmpty())ids.add(f.media);
   if(!Collections.disjoint(ids,used))continue;
   used.addAll(ids);
   result.put(route,check.height+"p · VLC");
  }
  return result;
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
  if(!host.foreground||host.isDestroyed()||!options(game).containsKey(link)){
   message("Bağlantı güncellendi");host.refreshList();return;
  }
  Result result=failures.get(game).get(link).verified;
  try{
   Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(result.url),"video/*");
   host.startActivity(intent.setPackage("org.videolan.vlc"));
   if(!host.stopped)host.engine.pause();
  }catch(ActivityNotFoundException missing){
   host.dialog().setTitle("VLC bulunamadı").setMessage("Bu düğmeyi kullanmak için VLC for Android uygulamasını yükleyin.")
    .setPositiveButton("Tamam",null).setNegativeButton("Kaynaklar",(d,i)->host.sources(game)).show();
  }catch(RuntimeException error){message("VLC açılamadı");}
 }
 private void message(String text){Toast.makeText(host,text,Toast.LENGTH_SHORT).show();}
}
