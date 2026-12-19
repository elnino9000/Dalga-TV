package app.dalgatv.izle;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;

// Session-local media references. The receiver can request only opaque handles
// derived from this playlist, never a destination URL of its own choosing.
final class CastRelay implements Closeable {
 private final InetAddress peer;
 private final ServerSocket server;
 private final Map<String,String> headers;
 private final ExecutorService pool=new ThreadPoolExecutor(1,6,10,TimeUnit.SECONDS,
     new SynchronousQueue<Runnable>());
 private final String prefix="/"+UUID.randomUUID()+"/";
 private final String origin;
 private final LinkedHashMap<String,String> routes=new LinkedHashMap<>();
 private volatile long last=System.nanoTime();
 final String endpoint;
 private static final Pattern URI_ATTR=Pattern.compile("URI=\"([^\"]+)\"");
 private static final Pattern VARIABLE=Pattern.compile("[$](?:Number|Time|RepresentationID|Bandwidth)(?:%0[0-9]+d)?[$]");

 CastRelay(InetAddress receiver,String media)throws IOException{
  if(!(receiver instanceof Inet4Address)||!receiver.isSiteLocalAddress())throw new IOException();
  peer=receiver;
  headers=StreamOptions.forUrl(media);
  InetAddress local;
  try(DatagramSocket socket=new DatagramSocket()){
   socket.connect(peer,8009);
   local=socket.getLocalAddress();
  }
  if(!local.isSiteLocalAddress())throw new IOException();
  server=new ServerSocket(0,6,local);
  server.setSoTimeout(5000);
  origin="http://"+local.getHostAddress()+":"+server.getLocalPort();
  String key=prefix+(URI.create(media).getPath().toLowerCase(Locale.ROOT).endsWith(".mpd")?"live.mpd":"live.m3u8");
  routes.put(key,media);
  endpoint=origin+key;
  new Thread(this::listen,"Lydia Cast").start();
 }
 private void listen(){
  try{
   while(!server.isClosed()&&System.nanoTime()-last<180000000000L){
    try{
     Socket client=server.accept();
     if(!peer.equals(client.getInetAddress())){client.close();continue;}
     try{pool.execute(()->serve(client));}catch(RejectedExecutionException busy){client.close();}
    }catch(SocketTimeoutException tick){}
   }
  }catch(IOException stopped){}finally{close();}
 }
 public void close(){
  try{server.close();}catch(IOException ignored){}
  pool.shutdownNow();
 }
 private synchronized String register(String url){
  String id=prefix+UUID.randomUUID();
  if(routes.size()>=1200){
   Iterator<String> keys=routes.keySet().iterator();keys.next();keys.next();keys.remove();
  }
  routes.put(id,url);
  StringBuilder path=new StringBuilder(origin+id);
  Matcher m=VARIABLE.matcher(url);
  while(m.find())path.append('/').append(m.group());
  return path.toString();
 }
 static String expand(String target,String[] args)throws IOException{
  Matcher m=VARIABLE.matcher(target);
  StringBuffer out=new StringBuffer();
  int i=0;
  while(m.find()){
   if(i==args.length||!args[i].matches("[a-zA-Z0-9_-]{1,80}"))throw new IOException();
   m.appendReplacement(out,args[i++]);
  }
  if(i!=args.length)throw new IOException();
  return m.appendTail(out).toString();
 }
 private synchronized String lookup(String path)throws IOException{
  if(!path.startsWith(prefix))throw new IOException();
  String[] parts=path.substring(prefix.length()).split("/",-1);
  String target=routes.get(prefix+parts[0]);
  if(target==null)throw new IOException();
  last=System.nanoTime();
  return expand(target,Arrays.copyOfRange(parts,1,parts.length));
 }
 static String rewrite(String text,String root,java.util.function.Function<String,String> route)throws IOException{
  if(text.trim().startsWith("#EXTM3U")){
   StringBuilder out=new StringBuilder();
   for(String source:text.split("\\r?\\n")){
    String line=source.trim();
    if(line.startsWith("#")){
     Matcher m=URI_ATTR.matcher(line);
     StringBuffer b=new StringBuffer();
     while(m.find()){
      String ref=new URL(new URL(root),m.group(1)).toString();
      m.appendReplacement(b,Matcher.quoteReplacement("URI=\""+route.apply(ref)+"\""));
     }
     line=m.appendTail(b).toString();
    }else if(!line.isEmpty())line=route.apply(new URL(new URL(root),line).toString());
    out.append(line).append('\n');
   }
   return out.toString();
  }
  Document doc=Jsoup.parse(text,root,Parser.xmlParser());
  doc.outputSettings().prettyPrint(false);
  Element mpd=doc.selectFirst("MPD");
  if(mpd==null)throw new IOException();
  dash(mpd,new URL(root),route);
  return doc.outerHtml();
 }
 private static void dash(Element node,URL base,java.util.function.Function<String,String> route)throws IOException{
  for(Element el:node.children())if(el.tagName().equals("BaseURL")){
   base=new URL(base,el.text());break;
  }
  for(String attr:new String[]{"media","initialization","sourceURL","index"})
   if(node.hasAttr(attr))node.attr(attr,route.apply(new URL(base,node.attr(attr)).toString()));
  for(Element el:node.children()){
   if(el.tagName().equals("BaseURL"))el.text(route.apply(base.toString()));
   else dash(el,base,route);
  }
 }
 private HttpURLConnection fetch(String target,String range)throws IOException{
  URL url=new URL(target);
  for(int i=0;i<5;i++){
   if(!url.getProtocol().matches("https?")||url.getUserInfo()!=null||url.getHost().isEmpty())throw new IOException();
   for(InetAddress a:InetAddress.getAllByName(url.getHost())){
    if(a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress()||
       a.isMulticastAddress()||(a instanceof Inet6Address&&(a.getAddress()[0]&254)==252))throw new IOException();
   }
   HttpURLConnection c=(HttpURLConnection)url.openConnection();
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(5500);c.setReadTimeout(12000);
   c.setRequestProperty("User-Agent",NetworkPolicy.AGENT);
   for(Map.Entry<String,String> h:headers.entrySet())c.setRequestProperty(h.getKey(),h.getValue());
   c.setRequestProperty("Accept-Encoding","identity");
   if(!range.isEmpty())c.setRequestProperty("Range",range);
   int status=c.getResponseCode();
   if(status==200||status==206)return c;
   String next=c.getHeaderField("Location");c.disconnect();
   if(status<300||status>=400||next==null)throw new IOException();
   url=new URL(url,next);
  }
  throw new IOException();
 }
 private static void write(OutputStream out,String text)throws IOException{out.write(text.getBytes(StandardCharsets.US_ASCII));}
 private void serve(Socket socket){
  HttpURLConnection c=null;
  try(Socket client=socket){
   client.setSoTimeout(5000);
   InputStream req=client.getInputStream();
   OutputStream out=client.getOutputStream();
   StringBuilder block=new StringBuilder();
   while(block.length()<16384){
    int b=req.read();if(b<0)return;block.append((char)b);
    if(b==10&&block.length()>=4&&block.substring(block.length()-4).equals("\r\n\r\n"))break;
   }
   String[] lines=block.toString().split("\r\n"),request=lines[0].split(" ");
   if(request.length!=3||!request[0].matches("GET|HEAD|OPTIONS"))return;
   String target=lookup(request[1].split("[?]",2)[0]);
   String cors="Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: Range, Content-Type\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\nAccess-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\nCache-Control: no-store\r\nConnection: close\r\n";
   if(request[0].equals("OPTIONS")){write(out,"HTTP/1.1 204 No Content\r\n"+cors+"\r\n");return;}
   String range="";
   for(String l:lines)if(l.matches("(?i)Range: *bytes=[0-9]*-[0-9]*"))range=l.substring(6).trim();
   c=fetch(target,range);
   String type=c.getContentType()==null?"application/octet-stream":c.getContentType().split(";")[0];
   String path=c.getURL().getPath().toLowerCase(Locale.ROOT);
   InputStream in=new BufferedInputStream(c.getInputStream());
   in.mark(16);byte[] first=new byte[8];int n=in.read(first);in.reset();
   boolean hls=path.endsWith(".m3u8")||type.toLowerCase(Locale.ROOT).contains("mpegurl")||
     (n>=7&&new String(first,StandardCharsets.US_ASCII).startsWith("#EXTM3U"));
   byte[] buf=new byte[32768];
   if(hls||path.endsWith(".mpd")||type.contains("dash+xml")){
    ByteArrayOutputStream data=new ByteArrayOutputStream();
    while((n=in.read(buf))!=-1){if(data.size()+n>2000000)throw new IOException();data.write(buf,0,n);}
    byte[] body=rewrite(data.toString("UTF-8"),c.getURL().toString(),this::register).getBytes(StandardCharsets.UTF_8);
    type=hls?"application/vnd.apple.mpegurl":"application/dash+xml";
    write(out,"HTTP/1.1 200 OK\r\n"+cors+"Content-Type: "+type+"\r\nContent-Length: "+body.length+"\r\n\r\n");
    if(request[0].equals("GET"))out.write(body);
   }else{
    if(path.endsWith(".ts"))type="video/mp2t";
    write(out,(c.getResponseCode()==206?"HTTP/1.1 206 Partial Content":"HTTP/1.1 200 OK")+"\r\n"+cors+"Content-Type: "+type+"\r\n");
    for(String key:new String[]{"Content-Length","Content-Range","Accept-Ranges"}){
     String value=c.getHeaderField(key);
     if(value!=null&&value.matches("[0-9a-zA-Z */-]+"))write(out,key+": "+value+"\r\n");
    }
    write(out,"\r\n");
    if(request[0].equals("GET"))while((n=in.read(buf))!=-1)out.write(buf,0,n);
   }
  }catch(Exception failure){/* Receiver retries or returns a load error. */}
  finally{if(c!=null)c.disconnect();}
 }
}
