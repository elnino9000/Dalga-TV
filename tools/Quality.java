package app.dalgatv.izle;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

// Store only measured heights against existing player keys. Never persist signed media URLs.
public class Quality {
 static byte[] fetch(String url,int limit)throws Exception{
  Process process=new ProcessBuilder("curl","-fsS","--max-time","6","--proto","=https","--",url)
   .redirectError(ProcessBuilder.Redirect.DISCARD).start();
  try(java.io.InputStream stream=process.getInputStream()){
   return stream.readNBytes(limit);
  }finally{process.destroyForcibly();}
 }
 static final Map<String,String> finalPages=new ConcurrentHashMap<>();
 static String followPlayer(String route)throws Exception{
  Process process=new ProcessBuilder("curl","-fsS","--max-time","6","--proto","=https","-o","/dev/null",
      "-w","%{redirect_url}","--",route).redirectError(ProcessBuilder.Redirect.DISCARD).start();
  String redirect;
  try(java.io.InputStream stream=process.getInputStream()){
   redirect=new String(stream.readNBytes(1024),java.nio.charset.StandardCharsets.UTF_8);
  }finally{process.destroyForcibly();}
  return Feeds.playerRedirect(route,redirect)?redirect:route;
 }
 static final Map<String,String> stage=new ConcurrentHashMap<>();
 interface Reader{int height(String variant)throws Exception;}
 static int best(List<String> variants,Reader reader){
  int height=0;
  long start=System.nanoTime();
  for(String variant:variants){
   if(System.nanoTime()-start>TimeUnit.SECONDS.toNanos(16)||Thread.currentThread().isInterrupted())break;
   try{height=Math.max(height,reader.height(variant));}
   catch(InterruptedException stop){Thread.currentThread().interrupt();break;}
   catch(Exception unavailable){continue;}
   if(height>=4320)break;
  }
  return height;
 }
 static final ThreadLocal<String> active=new ThreadLocal<>();
 static int inspect(String link,String route){
  active.set(link);
  try{
   if(!Feeds.supported(link)||!Feeds.playerPage(route))return 0;
   stage.put(link,"player");
   String entry=route;
   String page=new String(fetch(entry,800000),java.nio.charset.StandardCharsets.UTF_8);
   if(route.startsWith("https://aliez.click/")&&!route.contains("/aliez-player.php")){
    String child=org.jsoup.Jsoup.parse(page,route).select("iframe[src^=/aliez-player.php]").attr("abs:src");
    if(Feeds.playerPage(child)){
     entry=child;
     page=new String(fetch(entry,150000),java.nio.charset.StandardCharsets.UTF_8);
    }
   }
   String actual=route;
   if(Feeds.media(page).isEmpty()&&entry.contains("?id=")){
    String target=followPlayer(entry);
    if(!target.equals(entry)){
     stage.put(link,"redirect");
     page=new String(fetch(target,800000),java.nio.charset.StandardCharsets.UTF_8);
     if(entry.equals(route))actual=target;
    }
   }
   String media=Feeds.media(page);
   if(media.isEmpty())return 0;
   stage.put(link,"manifest");
   String manifest=new String(fetch(media,100000),java.nio.charset.StandardCharsets.UTF_8);
   if(!manifest.contains("#EXTM3U"))return 0;
   int height;
   if(manifest.contains("#EXT-X-STREAM-INF")){
    stage.put(link,"variants");
    List<String> variants=Feeds.hdLayers(media,manifest);
    height=best(variants,variant->{
     String child=new String(fetch(variant,131072),java.nio.charset.StandardCharsets.UTF_8);
     return segmentHeight(variant,child);
    });
   }else{
    stage.put(link,"segment");
    height=segmentHeight(media,manifest);
   }
   if(height>=1080&&!actual.equals(route))finalPages.put(link,actual);
   return height;
  }catch(Exception failure){return 0;}finally{active.remove();}
 }
 // The indexer already has ffprobe. No Android runtime or Maven download
 // is needed to read the video size. Restrict input to a bounded TS or fragmented MP4 sample.
 static int sampledHeight(byte[] data) throws Exception {
  boolean mp4=data.length>=12&&data[4]=='f'&&data[5]=='t'&&data[6]=='y'&&data[7]=='p';
  if(!mp4&&!Feeds.videoPackets(data,data.length))return 0;
  Process probe=new ProcessBuilder("timeout","6s","ffprobe","-v","error",
    "-protocol_whitelist","pipe","-f",mp4?"mov":"mpegts","-select_streams","v:0",
    "-show_entries","stream=width,height","-of","csv=p=0","-i","pipe:0")
    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
  try{
   try(java.io.OutputStream stdin=probe.getOutputStream()){stdin.write(data);}
   if(!probe.waitFor(7,TimeUnit.SECONDS)||probe.exitValue()!=0)return 0;
   try(java.io.InputStream out=probe.getInputStream()){
    String line=new String(out.readNBytes(512),java.nio.charset.StandardCharsets.US_ASCII).trim();
    String[] fields=line.split("[,\\s]+");
    if(fields.length<2)return 0;
    int width=Integer.parseInt(fields[0]),height=Integer.parseInt(fields[1]);
    return width>=height&&width<=8192&&height>=120&&height<=4320?height:0;
   }
  }catch(java.io.IOException|NumberFormatException malformed){return 0;}
  finally{probe.destroyForcibly();}
 }
 static int segmentHeight(String media,String manifest)throws Exception{
   if(manifest.contains("#EXT-X-KEY")||manifest.contains("#EXT-X-BYTERANGE"))return 0;
   if(!manifest.startsWith("#EXTM3U")||manifest.contains("#EXT-X-ENDLIST")||
      !manifest.contains("#EXT-X-MEDIA-SEQUENCE")||!manifest.contains("#EXTINF:"))return 0;
   List<String> parts=new ArrayList<>();
   for(String l:manifest.split("\n")){
    String t=l.trim();
    if(!t.isEmpty()&&!t.startsWith("#"))parts.add(t);
   }
   if(parts.size()<2)return 0;
   java.net.URI root=java.net.URI.create(media);
   byte[] init=null;
   if(manifest.contains("#EXT-X-MAP:")){
    java.util.regex.Matcher m=java.util.regex.Pattern.compile("#EXT-X-MAP:.*?URI=\"([^\"]+)\"").matcher(manifest);
    if(!m.find()||manifest.contains("BYTERANGE="))return 0;
    java.net.URI uri=root.resolve(m.group(1));
    if(!"https".equals(root.getScheme())||!Feeds.sameOrigin(root.toURL(),uri.toURL()))return 0;
    init=fetch(uri.toASCIIString(),262144);
    if(init.length<12||init.length==262144)return 0;
   }
   for(int lag:new int[]{2,1,3}){
    if(lag>parts.size()||Thread.currentThread().isInterrupted())break;
    java.net.URI part=root.resolve(parts.get(parts.size()-lag));
    if(!"https".equals(part.getScheme())||!root.getHost().equals(part.getHost())||
      part.getUserInfo()!=null||(part.getPort()!=-1&&part.getPort()!=443))continue;
    byte[] bytes;
    try{bytes=fetch(part.toASCIIString(),188*4096);}catch(java.io.IOException missing){continue;}
    if(init!=null){
     if(bytes.length<1024||!new String(bytes,0,Math.min(4096,bytes.length),java.nio.charset.StandardCharsets.ISO_8859_1).contains("moof"))continue;
     byte[] sample=Arrays.copyOf(init,init.length+bytes.length);
     System.arraycopy(bytes,0,sample,init.length,bytes.length);
     bytes=sample;
    }
    int height=sampledHeight(bytes);
    if(height>0){
     String link=active.get(),folder=System.getenv("MATCH_SAMPLES");
     if(folder!=null&&link!=null)try{
      String key=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(link.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
      Files.write(Path.of(folder,key+"-"+height),bytes);
     }catch(Exception ignored){}
     return height;
    }
   }
   return 0;
 }
 // Enqueue a first attempt for every player before starting retries.
 // A late retry must not erase a result that already arrived.
 static Map<String,Integer> measure(List<String> queue,Map<String,Integer> ranks,ExecutorService pool,
                                    Reader reader,long until)throws InterruptedException{
  CompletionService<String> ready=new ExecutorCompletionService<>(pool);
  Map<String,Integer> heights=new HashMap<>(),attempts=new HashMap<>();
  Map<String,Integer> results=new ConcurrentHashMap<>();
  java.util.function.Consumer<String> submit=key->ready.submit(()->{
   try{results.merge(key,reader.height(key),Math::max);}
   catch(InterruptedException stop){Thread.currentThread().interrupt();}
   catch(Exception bad){results.putIfAbsent(key,0);}
   return key;
  });
  try{
   queue.forEach(submit);
   int remaining=queue.size();
   while(remaining>0){
    Future<String> done=ready.poll(Math.max(0,until-System.nanoTime()),TimeUnit.NANOSECONDS);
    if(done==null)break;
    remaining--;
    String key;
    try{key=done.get();}catch(ExecutionException bad){continue;}
    int n=attempts.merge(key,1,Integer::sum),height=results.getOrDefault(key,0);
    boolean hdHint=ranks.getOrDefault(key,0)<0;
    if(System.nanoTime()<until&&(n==1&&(height==0||height<1080&&hdHint)||n==2&&height==0&&hdHint)){
     submit.accept(key);remaining++;
    }
   }
  }finally{pool.shutdownNow();}
  heights.putAll(results);
  return heights;
 }
 public static void main(String[] args)throws Exception{
  Path file=Paths.get(args.length==0?"live.json":args[0]);
  JSONObject data=new JSONObject(Files.readString(file));
  JSONArray matches=data.getJSONArray("matches");
  Map<String,Integer> ranks=new HashMap<>();
  JSONObject hints=new JSONObject();
  Path hintsFile=Paths.get("out/scan-hints.json");
  if(args.length==0&&Files.isRegularFile(hintsFile))try{hints=new JSONObject(Files.readString(hintsFile));}catch(Exception ignored){}
  List<Deque<String>> queues=new ArrayList<>();
  for(int i=0;i<matches.length();i++){
   JSONObject routes=matches.getJSONObject(i).getJSONObject("routes");
   List<String> links=new ArrayList<>(routes.keySet());
   links.removeIf(link->!Feeds.supported(link)||!Feeds.playerPage(routes.optString(link)));
   JSONObject labels=matches.getJSONObject(i).getJSONObject("players");
   Map<String,Integer> rates=new HashMap<>();
   for(String label:labels.keySet()){
    String key=labels.optString(label);
    ranks.merge(key,Scout.scanRank(Math.max(hints.optInt(key),Scout.hint(label))),Math::min);
    rates.merge(key,Scout.rate(label),Math::max);
   }
   links.sort(Comparator.<String>comparingInt(k->ranks.getOrDefault(k,0)).thenComparingInt(k->-rates.getOrDefault(k,0))
     .thenComparingInt(k->k.contains("t=alieztv&")?0:1).thenComparing(k->k));
   queues.add(new ArrayDeque<>(links));
  }
  ExecutorService pool=Executors.newFixedThreadPool(8,r->{Thread t=new Thread(r);t.setDaemon(true);return t;});
  Map<String,String> routes=new LinkedHashMap<>();
  for(boolean more=true;more;){
   more=false;
   for(int i=0;i<queues.size();i++){
    String link=queues.get(i).poll();
    if(link==null)continue;
    more=true;
    routes.putIfAbsent(link,matches.getJSONObject(i).getJSONObject("routes").getString(link));
   }
  }
  List<String> queue=new ArrayList<>(routes.keySet());
  queue.sort(Comparator.comparingInt(k->ranks.getOrDefault(k,0)));
  long seconds=Math.max(100,Math.min(200,queue.size()/2));
  Map<String,Integer> results=measure(queue,ranks,pool,k->inspect(k,routes.get(k)),
    System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds));
  System.out.println("Player queue: "+queue.size()+" completed "+results.size());
  Map<String,Integer> losses=new TreeMap<>();
  for(String url:queue){
   int height=results.getOrDefault(url,0);
   String status=height>0?height+"p":!results.containsKey(url)?"timeout":stage.getOrDefault(url,"unverified");
   if(height==0)losses.merge(status,1,Integer::sum);
   String key=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
     .digest(url.getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0,12);
   System.out.println("Player source "+key+" "+status);
  }
  System.out.println("Unmeasured players by stage "+losses);
  int measured=0,hd=0;
  for(int i=0;i<matches.length();i++){
   JSONObject row=matches.getJSONObject(i),sizes=new JSONObject();
   for(String link:row.getJSONObject("routes").keySet()){
    int h=results.getOrDefault(link,0);
    if(h>0){sizes.put(link,h);measured++;if(h>=1080)hd++;}
   }
   row.remove("videoHeights");row.remove("alternatePages");
   if(sizes.length()>0)row.put("videoHeights",sizes);
   JSONObject alternates=new JSONObject();
   for(String link:sizes.keySet())if(finalPages.containsKey(link))alternates.put(link,finalPages.get(link));
   if(alternates.length()>0)row.put("alternatePages",alternates);
  }
  System.out.println("Video samples "+measured+" of "+queue.size()+", 1080p+ "+hd);
  Files.writeString(file,data.toString());
 }
}
