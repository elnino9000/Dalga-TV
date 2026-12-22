package app.dalgatv.izle;

import java.util.*;
import java.io.*;
import java.net.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.zip.GZIPInputStream;
import org.json.JSONArray;
import org.xmlpull.v1.XmlPullParser;
import static app.dalgatv.izle.BroadcastGuide.*;

// A snapshot contains station identities only. Resolve live measurements on each render.
final class LiveFixtures {
 static final class Fixture {
  final String id,title,league;
  final MatchNames names;
  final Set<String> stations=new LinkedHashSet<>(),confirmed=new HashSet<>();
  Fixture(Feeds.Match m){
   id="match/"+Feeds.norm(m.home)+"/"+Feeds.norm(m.away);
   title=m.home+"\n"+m.away;
   league=m.league==null?"":m.league;
   names=m.names();
  }
 }
 static final class Ids {
  final Map<String,String> names=new HashMap<>(),canonical=new HashMap<>();
  final Map<String,Set<String>> variants=new HashMap<>();
  final Map<String,List<String>> regionalIndex=new HashMap<>();
  void alias(String name,String region,String main){
   String id=key(name,region);
   if(id.isEmpty()||main.isEmpty())return;
   canonical.merge(id,main,(a,b)->a.equals(b)?a:"");
  }
  Ids(String stations,String aliases)throws Exception{
   JSONArray rows=new JSONArray(stations);
   for(int i=0;i<rows.length();i++){
    JSONArray row=rows.getJSONArray(i);
    String tvg=row.getString(0).toLowerCase(Locale.ROOT),region=iso(tvg.substring(tvg.lastIndexOf('.')+1));
    if(region.length()!=2)continue;
    String id=key(row.getString(1),region);
    names.put(tvg,id);
    alias(row.getString(1),region,id);
   }
   rows=new JSONArray(aliases);
   for(int i=0;i<rows.length();i++){
    JSONArray row=rows.getJSONArray(i);
    String tvg=row.getString(0).toLowerCase(Locale.ROOT),main=names.get(tvg);
    if(main==null||main.isEmpty())continue;
    for(int j=1;j<row.length();j++)alias(row.getString(j),main.substring(0,2),main);
   }
   canonical.forEach((id,main)->{
    if(id.length()>=13)regionalIndex.computeIfAbsent(id.substring(0,4)+id.length(),k->new ArrayList<>()).add(id);
    if(!main.isEmpty())variants.computeIfAbsent(main,k->new LinkedHashSet<>()).add(id);
   });
  }
  // Only a single unambiguous edit in a long channel stem. The country,
  // channel number and edition must agree. Never learn fuzzy links globally.
  String regional(String id){
   if(canonical.containsKey(id)||id.length()<13||id.charAt(2)!='/')return resolve(id);
   String region=id.substring(0,3),name=id.substring(3);
   String stem=name.replaceFirst("[0-9]+$","");
   if(stem.length()<10||!stem.matches("[a-z]+")||stem.matches(".*(plus|premium|uhd|extra|max)$"))return id;
   String number=name.substring(stem.length()),match=null;
   for(String key:regionalIndex.getOrDefault(id.substring(0,4)+id.length(),Collections.emptyList())){
    String owner=canonical.get(key);
    if(!key.startsWith(region)||key.length()!=id.length())continue;
    String candidate=key.substring(3);
    if(!candidate.endsWith(number))continue;
    String part=candidate.substring(0,stem.length());
    if(!part.matches("[a-z]+")||part.matches(".*(plus|premium|uhd|extra|max)$")||part.charAt(0)!=stem.charAt(0))continue;
    int diff=0;
    for(int i=0;i<stem.length()&&diff<=1;i++)if(part.charAt(i)!=stem.charAt(i))diff++;
    if(diff!=1)continue;
    if(owner.isEmpty()||match!=null&&!match.equals(owner))return id;
    match=owner;
   }
   return match==null?id:match;
  }
  String resolve(String id){
   String result=canonical.get(id);
   return result==null||result.isEmpty()?id:result;
  }
  String xml(String raw){
   String tvg=raw.toLowerCase(Locale.ROOT);
   int at=tvg.indexOf('@');
   if(at>=0){
    if(!tvg.substring(at+1).matches("hd|sd|fhd|main|default"))return "";
    tvg=tvg.substring(0,at);
   }
   if(names.containsKey(tvg))return names.get(tvg);
   int dot=tvg.lastIndexOf('.');
   if(dot<=0||dot!=tvg.length()-3)return "";
   String region=iso(tvg.substring(dot+1));
   if(region.length()!=2)return "";
   String id=key(tvg.substring(0,dot).replace('.',' '),region);
   return canonical.getOrDefault(id,"");
  }
 }
 static final class Programme {
  final long start,end;
  final String station;
  final MatchNames teams;
  Programme(String id,long from,long until,String[] pair){
   start=from;end=until;station=id;teams=pair==null?null:new MatchNames(pair[0],pair[1]);
  }
 }
 static long time(String raw){
  if(raw==null)return 0;
  String value=raw.trim().replace(" ","");
  if(value.matches("[0-9]{14}"))value+="+0000";
  try{return OffsetDateTime.parse(value,STAMP).toInstant().toEpochMilli();}
  catch(DateTimeException bad){return 0;}
 }
 static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("uuuuMMddHHmmssXX",Locale.ROOT);
 static InputStream xmlStream(InputStream input)throws IOException{
  if(input==null)throw new IOException();
  BufferedInputStream in=new BufferedInputStream(input);
  try{
   in.mark(2);
   boolean gzip=in.read()==31&&in.read()==139;
   in.reset();
   return gzip?new GZIPInputStream(in):in;
  }catch(IOException bad){in.close();throw bad;}
 }
 // The unnumbered feed is ambiguous. Require a first-channel logo from the broadcaster.
 static boolean firstLogo(String src){
  if(src==null)return false;
  for(String part:src.split("[|]"))try{
   URL u=new URL(part);
   if("https".equals(u.getProtocol())&&u.getUserInfo()==null&&
     "media-cf.tr.beinsports.com".equalsIgnoreCase(u.getHost())&&u.getPath().endsWith("/bein_sports1.png"))return true;
  }catch(MalformedURLException ignored){}
  return false;
 }
 static List<Programme> parse(InputStream stream,Ids ids,long now)throws Exception{
  List<Programme> result=new ArrayList<>();
  XmlPullParser xml=android.util.Xml.newPullParser();
  xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
  xml.setInput(new FilterInputStream(stream){
   int left=40000000;
   void count(int n)throws IOException{
    if(Thread.currentThread().isInterrupted()||(left-=Math.max(0,n))<0)throw new IOException();
   }
   public int read()throws IOException{int n=super.read();count(n<0?0:1);return n;}
   public int read(byte[] b,int i,int n)throws IOException{int got=super.read(b,i,n);count(got);return got;}
  },"UTF-8");
  String station=null,channelId=null;
  Map<String,String> known=new HashMap<>();
  long from=0,until=0;
  String[] pair=null;boolean replay=false;
  for(int type=xml.nextToken();type!=XmlPullParser.END_DOCUMENT;type=xml.nextToken()){
   if(type==XmlPullParser.DOCDECL||xml.getDepth()>32)throw new IOException();
   String tag=xml.getName();
   if(type==XmlPullParser.START_TAG&&"channel".equals(tag))channelId=xml.getAttributeValue(null,"id");
   if(type==XmlPullParser.END_TAG&&"channel".equals(tag))channelId=null;
   if(type==XmlPullParser.START_TAG&&"icon".equals(tag)&&"beinsports.tr".equalsIgnoreCase(channelId)
       &&firstLogo(xml.getAttributeValue(null,"src")))known.put(channelId.toLowerCase(Locale.ROOT),FIRST);
   if(type==XmlPullParser.START_TAG&&"programme".equals(tag)){
    String id=xml.getAttributeValue(null,"channel");
    station=id==null?"":known.computeIfAbsent(id.toLowerCase(Locale.ROOT),ids::xml);
    if(station.isEmpty()){station=null;continue;}
    from=time(xml.getAttributeValue(null,"start"));until=time(xml.getAttributeValue(null,"stop"));
    if(from<=0||until<=now||from>now+3600000||until<=from){station=null;continue;}
    pair=null;replay=false;
   }else if(station!=null&&type==XmlPullParser.START_TAG){
    if("previously-shown".equals(tag))replay=true;
    if("title".equals(tag)||"sub-title".equals(tag)||"category".equals(tag)){
     String label=xml.nextText();
     if(label.matches("(?isu).*\\b(replay|repeat|highlights|tekrar|özet|basketball|volleyball|tennis)\\b.*"))replay=true;
     if(pair==null&&!"category".equals(tag))pair=MatchNames.split(label);
    }
   }else if(station!=null&&type==XmlPullParser.END_TAG&&"programme".equals(tag)){
    if(replay||pair!=null)result.add(new Programme(station,from,until,replay?null:pair));
    station=null;
   }
  }
  return result;
 }
 static List<Programme> download(String country,Ids ids,long now)throws Exception{
  HttpURLConnection c=Feeds.ScanScope.open(new URL("https://epgshare01.online/epgshare01/epg_ripper_"+country+"1.xml.gz"));
  try{
   c.setConnectTimeout(4000);c.setReadTimeout(5500);c.setInstanceFollowRedirects(false);
   if(c.getResponseCode()!=200)throw new IOException();
   try(InputStream in=xmlStream(c.getInputStream())){return parse(in,ids,now);}
  }finally{Feeds.ScanScope.release(c);}
 }
 final Set<String> broadcasts=new HashSet<>();
 final List<Fixture> games=new ArrayList<>();
 final long updated;
 LiveFixtures(BroadcastGuide guide,Ids ids,List<Programme> epg,long now){
  updated=now;
  Map<String,Fixture> unique=new LinkedHashMap<>();
  Map<String,Set<Fixture>> links=new LinkedHashMap<>();
  for(Game game:guide.games){
   Feeds.Match m=game.match;
   if(!"Futbol".equals(m.sport)||!m.live(now))continue;
   Fixture f=new Fixture(m);
   Fixture existing=unique.putIfAbsent(f.id,f);
   if(existing!=null)f=existing;
   for(Channel c:game.channels.values())if(c!=game.backup&&c.region.length()==2&&!FootballChannels.OTHER.matcher(Feeds.norm(c.name)).find()&&!FootballChannels.REPLAY.matcher(Feeds.norm(c.name)).find())
    links.computeIfAbsent(ids.regional(c.id),k->new LinkedHashSet<>()).add(f);
  }
  games.addAll(unique.values());
  Set<String> confirmed=new HashSet<>(),blocked=new HashSet<>();
  for(Programme p:epg){
   if(now<p.start||now>=p.end)continue;
   Fixture hit=null;
   for(Fixture f:games)if(p.teams!=null&&f.names.direction(p.teams,false)!=0){
    if(hit!=null){hit=null;break;}
    hit=f;
   }
   if(hit==null){blocked.add(p.station);continue;}
   if(confirmed.add(p.station))links.put(p.station,new LinkedHashSet<>());
   links.get(p.station).add(hit);
  }
  links.forEach((id,set)->{
   if(set.size()!=1||blocked.contains(id))return;
   Fixture f=set.iterator().next();
   Set<String> keys=ids.variants.getOrDefault(id,Collections.singleton(id));
   f.stations.addAll(keys);broadcasts.addAll(keys);
   if(confirmed.contains(id))f.confirmed.addAll(keys);
  });
 }
}
