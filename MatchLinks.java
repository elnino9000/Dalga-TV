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
 private Feeds.Match lastGame;
 private Map<String,String> lastOptions=Collections.emptyMap();
 private long lastSelection;
 MatchLinks(Main host){this.host=host;}

 void remember(Feeds.Match game,Map<String,String> options){
  lastGame=game;lastSelection=SystemClock.elapsedRealtime();
  lastOptions=new LinkedHashMap<>(options);
 }
 void playbackFailed(Feeds.Match game,String label,String link){
  if(game!=lastGame||link==null||label==null||!LiveGate.fullHd(Scout.height(label)))return;
  lastSelection=SystemClock.elapsedRealtime();
  lastOptions.put(label,link);
 }
 void clear(){lastGame=null;lastOptions=Collections.emptyMap();}
 void release(){cancel();clear();worker.shutdownNow();}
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
  Map<String,String> result=new LinkedHashMap<>();
  if(!current(game))return result;
  add(game,result,host.watchOptions(game));
  // A decoder error may have removed the source from the automatic queue.
  // It is only a candidate until a new probe succeeds.
  if(game==lastGame&&SystemClock.elapsedRealtime()-lastSelection<90000)
   add(game,result,lastOptions);
  return result;
 }
 private void add(Feeds.Match game,Map<String,String> result,Map<String,String> entries){
  for(Map.Entry<String,String> entry:entries.entrySet()){
   String media=entry.getValue(),url=host.playbackLink(game,media);
   if(!LiveGate.fullHd(Scout.height(entry.getKey()))||host.gate.conflicts.contains(url)||
      host.gate.conflicts.contains(media)||NetworkPolicy.expired(url,System.currentTimeMillis()))continue;
   result.putIfAbsent(url,entry.getKey().replaceFirst("^▶ *",""));
  }
 }
 static final class Result {
  final String url;
  final int height;
  final long at=SystemClock.elapsedRealtime();
  Result(String media,int size){url=media;height=size;}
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
 static Result sample(String media)throws Exception{
  if(!transferable(media,System.currentTimeMillis()))return null;
  Feeds.Sample sample=Feeds.liveSample(media,VideoHeight::read);
  return sample==null?null:new Result(media,VideoHeight.read(sample.data));
 }
 void check(Feeds.Match game,String link,boolean external){
  cancel();
  if(!options(game).containsKey(link)){message("Yayın değişti, yeniden seçin");return;}
  int ticket=generation;
  String route=game.routes.getOrDefault(link,""),alternate=game.alternatePages.getOrDefault(link,"");
  active=host.dialog().setTitle(game.name()).setMessage("Bu cihazda canlı video ve çözünürlük kontrol ediliyor…")
   .setNegativeButton("İptal",(d,i)->cancel()).setOnCancelListener(d->cancel()).show();
  job=worker.submit(()->{
   Result result=null;
   try{result=verifier.run(link,alternate,route);}catch(Exception ignored){}
   Result verified=result;
   host.timer.post(()->finish(ticket,game,link,external,verified));
  });
  host.timer.postDelayed(()->finish(ticket,game,link,external,null),30000);
 }
 void finish(int ticket,Feeds.Match game,String link,boolean external,Result result){
  if(ticket!=generation)return;
  cancel();
  if(host.isDestroyed()||host.isFinishing()||!host.foreground||!current(game))return;
  if(result==null||!result.valid()||host.gate.conflicts.contains(result.url)||host.gate.conflicts.contains(link)){
   String reason=result!=null&&result.height>0&&!LiveGate.fullHd(result.height)?
    "Ölçülen görüntü "+result.height+"p. En az 1080p gerekiyor.":
    "Bu cihazda doğrudan açılabilen bir 1080p HLS bağlantısı doğrulanamadı. Kaynak özel erişim bilgisi gerektirebilir.";
   active=host.dialog().setTitle(game.name()).setMessage(reason)
     .setPositiveButton("Yeniden dene",(d,i)->check(game,link,external))
     .setNeutralButton("Kaynaklar",(d,i)->host.sources(game)).setNegativeButton("Kapat",null).show();
   return;
  }
  deliver(game,link,result,external);
 }
 void deliver(Feeds.Match game,String link,Result result,boolean external){
  if(!current(game)||host.gate.conflicts.contains(link)||host.gate.conflicts.contains(result.url)){
   message("Maç veya kaynak değişti");return;
  }
  if(!result.valid()){message("Bağlantı yeniden kontrol ediliyor");check(game,link,external);return;}
  try{
   if(external){
    Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(result.url),"video/*");
    try{
     host.startActivity(intent.setPackage("org.videolan.vlc"));
     if(!host.stopped)host.engine.pause();
    }catch(ActivityNotFoundException missing){
     active=host.dialog().setTitle("VLC bulunamadı").setMessage("Bağlantıyı başka bir oynatıcıda kullanabilirsiniz.")
      .setPositiveButton("Kopyala",(d,i)->deliver(game,link,result,false))
      .setNegativeButton("Kaynaklar",(d,i)->host.sources(game)).show();
    }
   }else{
    ClipData clip=ClipData.newPlainText("Lydia Live",result.url);
    PersistableBundle extras=new PersistableBundle();
    extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
    clip.getDescription().setExtras(extras);
    host.getSystemService(ClipboardManager.class).setPrimaryClip(clip);
    message("Yayın bağlantısı kopyalandı");
   }
  }catch(RuntimeException error){message(external?"Oynatıcı açılamadı":"Panoya kopyalanamadı");}
 }
 private void message(String text){Toast.makeText(host,text,Toast.LENGTH_SHORT).show();}
}
