package app.dalgatv.izle;

import android.net.Uri;
import androidx.media3.datasource.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

// Share only complete segments in RAM. On error Media3 can load the original URI.
final class Ahead implements DataSource.Factory {
 final DataSource.Factory upstream;
 final ExecutorService workers=Executors.newFixedThreadPool(LiveWindow.AHEAD);
 final Map<String,Future<byte[]>> next=new LinkedHashMap<>();
 List<String> parts=Collections.emptyList();
 String current="";
 int generation;
 boolean enabled;
 Ahead(DataSource.Factory source){upstream=source;}
 synchronized void reset(boolean active){
  generation++;enabled=active;current="";parts=Collections.emptyList();
  for(Future<?> f:next.values())f.cancel(true);
  next.clear();
 }
 synchronized void release(){reset(false);workers.shutdownNow();}
 synchronized void playlist(int ticket,String uri,String body){
  if(!enabled||ticket!=generation)return;
  if(body.contains("#EXT-X-STREAM-INF")){
   if(body.indexOf("#EXT-X-STREAM-INF")!=body.lastIndexOf("#EXT-X-STREAM-INF"))reset(false);
   return;
  }
  parts=LiveWindow.parse(uri,body);
  if(parts.contains(current))fill();
 }
 synchronized Future<byte[]> take(int ticket,String uri){
  if(!enabled||ticket!=generation)return null;
  Future<byte[]> hit=next.remove(uri);
  if(parts.contains(uri)){current=uri;fill();}
  return hit;
 }
 private void fill(){
  List<String> wanted=LiveWindow.after(parts,current);
  next.entrySet().removeIf(e->{
   if(wanted.contains(e.getKey()))return false;
   e.getValue().cancel(true);return true;
  });
  for(String uri:wanted)if(!next.containsKey(uri))
   next.put(uri,workers.submit(()->download(uri)));
 }
 byte[] download(String uri)throws IOException{
  DataSource source=upstream.createDataSource();
  try{
   long size=source.open(new DataSpec(Uri.parse(uri)));
   if(size<1024||size>6*1024*1024)return null;
   byte[] bytes=new byte[(int)size];int n=0;
   while(n<size&&!Thread.currentThread().isInterrupted()){
    int read=source.read(bytes,n,bytes.length-n);
    if(read<=0)return null;
    n+=read;
   }
   return n==size?bytes:null;
  }finally{source.close();}
 }
 public synchronized DataSource createDataSource(){return new Reader(generation);}
 final class Reader implements DataSource {
  final int ticket;
  final List<TransferListener> listeners=new ArrayList<>();
  DataSource active;
  String uri;
  ByteArrayOutputStream manifest;
  Reader(int ticket){this.ticket=ticket;}
  public void addTransferListener(TransferListener t){listeners.add(t);if(active!=null)active.addTransferListener(t);}
  public Uri getUri(){return active==null?null:active.getUri();}
  public Map<String,List<String>> getResponseHeaders(){return active==null?Collections.emptyMap():active.getResponseHeaders();}
  public long open(DataSpec spec)throws IOException{
   uri=spec.uri.toString();
   Future<byte[]> hit=take(ticket,uri);
   byte[] bytes=null;
   if(hit!=null)try{bytes=hit.get(15,TimeUnit.SECONDS);}
   catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
   catch(ExecutionException|CancellationException|TimeoutException e){hit.cancel(true);}
   active=bytes==null?upstream.createDataSource():new ByteArrayDataSource(bytes);
   for(TransferListener t:listeners)active.addTransferListener(t);
   if(uri.startsWith("http://")&&Feeds.validSport(uri.replace(".fmp4.m3u8",".m3u8"))&&spec.position==0)manifest=new ByteArrayOutputStream();
   return active.open(spec);
  }
  public int read(byte[] b,int offset,int length)throws IOException{
   int n=active.read(b,offset,length);
   if(manifest!=null&&n>0){
    if(manifest.size()+n>131072)manifest=null;
    else manifest.write(b,offset,n);
   }
   return n;
  }
  public void close()throws IOException{
   try{
    if(manifest!=null)playlist(ticket,uri,manifest.toString("UTF-8"));
   }finally{
    manifest=null;
    DataSource closing=active;active=null;
    if(closing!=null)closing.close();
   }
  }
 }
}
