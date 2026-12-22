package app.dalgatv.izle;

import androidx.media3.common.*;
import androidx.media3.exoplayer.dash.manifest.*;
import android.net.Uri;
import java.io.*;
import java.net.*;
import java.util.Locale;

final class StreamFormat {
 static boolean dash(String url){
  return URI.create(url).getPath().toLowerCase(Locale.ROOT).endsWith(".mpd");
 }
 static String name(String url){return dash(url)?"DASH":"HLS";}
 static MediaItem item(String url){
  return new MediaItem.Builder().setUri(url).setMimeType(dash(url)?MimeTypes.APPLICATION_MPD:MimeTypes.APPLICATION_M3U8).build();
 }
 // Only the decoder may promote a DASH representation to a verified source.
 static Feeds.Sample inspect(String url)throws Exception{
  URL root=new URL(url);
  if(!Feeds.normalPort(root)||root.getUserInfo()!=null)return null;
  HttpURLConnection c=Feeds.ScanScope.open(root);
  try{
   c.setConnectTimeout(3500);c.setReadTimeout(4500);c.setInstanceFollowRedirects(false);
   c.setRequestProperty("User-Agent",NetworkPolicy.AGENT);
   int status=c.getResponseCode();
   if(status==401||status==403||status==410)throw new Feeds.Denied();
   if(status!=200)throw new IOException();
   try(InputStream in=c.getInputStream()){
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    byte[] block=new byte[8192];int n;
    while((n=in.read(block))!=-1){
     if(bytes.size()+n>2097152||Thread.currentThread().isInterrupted())throw new IOException();
     bytes.write(block,0,n);
    }
    return parse(url,bytes.toByteArray());
   }
  }finally{Feeds.ScanScope.release(c);}
 }
 static Feeds.Sample parse(String url,byte[] body)throws IOException{
  String xml=new String(body,java.nio.charset.StandardCharsets.UTF_8);
  if(xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY")||xml.indexOf(0)>=0)return null;
  DashManifest manifest=new DashManifestParser().parse(Uri.parse(url),new ByteArrayInputStream(body));
  if(!manifest.dynamic||manifest.getPeriodCount()==0)return null;
  int peak=0;
  for(AdaptationSet set:manifest.getPeriod(manifest.getPeriodCount()-1).adaptationSets){
   if(set.type!=C.TRACK_TYPE_VIDEO)continue;
   for(Representation rep:set.representations){
    Format f=rep.format;
    if(f.drmInitData!=null||(f.roleFlags&C.ROLE_FLAG_TRICK_PLAY)!=0)continue;
    if(f.height<=0)peak=Math.max(peak,1080);
    else if(f.height<=4320&&(f.width<=0||f.width>=f.height))peak=Math.max(peak,f.height);
   }
  }
  if(peak<1080)return null;
  Feeds.Sample sample=new Feeds.Sample(new byte[0],0,0);
  sample.decoderTarget=peak;
  return sample;
 }
}
