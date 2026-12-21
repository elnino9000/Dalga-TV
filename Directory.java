package app.dalgatv.izle;
import java.util.*;
import java.util.regex.*;
import java.io.*;
import java.net.*;

final class Directory {
 static final String[] URLS={"https://iptv-org.github.io/iptv/categories/sports.m3u","https://iptv-org.github.io/iptv/categories/general.m3u","https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8",
 "https://iptv-org.github.io/iptv/categories/undefined.m3u","https://iptv-org.github.io/iptv/categories/entertainment.m3u",
 "https://iptv-org.github.io/iptv/categories/news.m3u"};
 static final Pattern TVG=Pattern.compile("(?i)\\btvg-id\\s*=\\s*[\"\']([a-z0-9._@+-]{3,120})[\"\']");
 static String channelId(String line){
  Matcher found=TVG.matcher(line);
  return found.find()?found.group(1).toLowerCase(Locale.ROOT):"";
 }
 final Map<String,List<Entry>> channels=new HashMap<>();
 static final Pattern ID=Pattern.compile("^(.+?)\\.([a-z]{2})(?:@.*)?$");
 static final Pattern SCAN_HEIGHT=Pattern.compile(" scan-height=\"(1080|1440|2160|4320)\"");
 static final Pattern COUNTRY=Pattern.compile("(?i)\\btvg-country\\s*=\\s*[\"']([a-z]{2})[\"']");
 static final Pattern PAREN=Pattern.compile("\\s*(?:\\[.*?\\]|\\([0-9]+[pi]\\))");
 static final Map<String,String> countries=new HashMap<>();
 static {
  for(String code:Locale.getISOCountries())countries.put(Feeds.norm(new Locale("",code).getDisplayCountry(Locale.ENGLISH)),code.toLowerCase(Locale.ROOT));
  countries.put("turkey","tr");countries.put("turkiye","tr");countries.put("greatbritain","gb");countries.put("usa","us");countries.put("unitedstates","us");countries.put("england","gb");countries.put("scotland","gb");countries.put("uk","gb");
 }
 static String key(String name){
  // A dedicated UHD service has its own schedule. Keep its tier in the key.
  String raw=Feeds.norm(name);
  if(raw.matches("bein(?:sports?)?(?:4k|uhd|2160p)(?:arabia|arabic|qa|qatar)?"))return "beinsports4k";
  // Treat 4K, Ultra HD and UHD as the same dedicated channel edition.
  String uhd=raw.replaceFirst("(?:ultrahd|uhd|4k|2160p)(?:hdr)?([0-9]?)$","uhd$1");
  if(uhd.matches(".{3,}uhd[0-9]?"))return uhd;
  StationId numbered=StationId.parse(name);
  if(numbered!=null)return numbered.key;
  String n=Feeds.norm(name.replaceFirst("(?i)^(EN|AR|FR):\\s*(?=beIN)","")).replaceFirst("(fullhd|uhd|hd|sd|4k|1080p|720p)$","");
  n=n.replaceFirst("^beinsportshd([0-9]+)$","beinsports$1").replaceFirst("^beinsports([0-9]+)(turkey|turk|france)$","beinsports$1");
  if(n.equals("beinsportsxtraespanol"))return "beinsportsxtraenespanol";
  if(n.equals("iribbaran"))return "barantv";
  if(n.equals("iribvarzesh"))return "varzeshtv";
  if(n.equals("trtsporyildiz"))return "trtspor2";
  return n;
 }
 static class Entry {
  String label,iso,url;int height;MatchNames fixture;
  Entry(String n,String c,String u){label=n;iso=c;url=u;}
 }
 final List<Entry> events=new ArrayList<>();
 static final Pattern VERSUS=MatchNames.SEP;
 static boolean matches(Feeds.Match game,String title){
  String[] sides=MatchNames.split(title);
  return sides!=null&&game.names().direction(new MatchNames(sides[0],sides[1]),true)!=0;
 }
 final Map<String,List<Entry>> map=new HashMap<>();
 final Map<String,Integer> heights=new HashMap<>();
 final Set<String> urls=new HashSet<>();
 void add(String label,String iso,String id,String url){
  try{
   URI u=URI.create(url);String host=u.getHost();
   if((!"https".equals(u.getScheme())&&!"http".equals(u.getScheme()))||host==null||u.getUserInfo()!=null||u.getPort()>65535||u.getPort()==0||!host.matches("(?i)[a-z0-9.-]+\\.[a-z]{2,}")||host.endsWith(".local")||!u.getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8"))return;
   urls.add(url);
   Entry row=new Entry(label,iso,url);row.height=heights.getOrDefault(url,0);
   String[] sides=VERSUS.matcher(label).find()?MatchNames.split(label):null;
   if(sides==null)sides=MatchNames.slug(url);
   if(sides!=null&&events.stream().noneMatch(e->url.equals(e.url)&&label.equals(e.label))){
    row.fixture=new MatchNames(sides[0],sides[1]);events.add(row);
   }
   if(iso.isEmpty())return;
   for(String s:new HashSet<>(Arrays.asList(key(label),key(id))))if(s.length()>=3){
    List<Entry> entries=map.computeIfAbsent(s,x->new ArrayList<>());
    if(entries.stream().noneMatch(e->url.equals(e.url)&&iso.equals(e.iso)))entries.add(row);
   }
  }catch(Exception ignored){}
 }
 void parse(String text){
  String name="",code="",id="",channel="";int h=0;boolean spanish=text.startsWith("#EXTM3U @LaQuay");
  for(String l:text.split("\\r?\\n")){
   l=l.trim();
   if(l.startsWith("#EXTINF:")){
    name="";channel=channelId(l);h=Scout.hint(l.substring(l.lastIndexOf(',')+1));Matcher m=ID.matcher(channel);
    Matcher quality=SCAN_HEIGHT.matcher(l);
    if(quality.find())h=Math.max(h,Integer.parseInt(quality.group(1)));
    if(!l.contains(","))continue;
    id="";code="";
    if(m.matches()&&countries.containsValue(m.group(2))){id=m.group(1);code=m.group(2);}
    else{
     Matcher country=COUNTRY.matcher(l);
     if(country.find())code=country.group(1).toLowerCase(Locale.ROOT);
     else if(channel.endsWith(".uk"))code="gb";
    }
    if(code.equals("uk"))code="gb";
    name=PAREN.matcher(l.substring(l.lastIndexOf(',')+1)).replaceAll("").trim();
    if(spanish)code="es";
    StationId station=StationId.parse(name);
    if(station!=null&&!station.region.isEmpty()){
     if(station.region.equals("invalid")||!code.isEmpty()&&!code.equals(station.region)){name="";continue;}
     code=station.region;
    }

    if(l.contains("@France"))code="fr";
   }else if(l.startsWith("#EXTVLCOPT")||l.startsWith("#KODIPROP"))name="";
   else if(!l.isEmpty()&&!l.startsWith("#")){
    l=l.split("#",2)[0];
    if(!name.isEmpty()&&(!code.isEmpty()||!channel.isEmpty()||VERSUS.matcher(name).find()||MatchNames.slug(l)!=null)){if(h>0)heights.merge(l,h,Math::max);add(name,code,id,l);
     if(!channel.isEmpty()&&urls.contains(l)){
      Entry e=new Entry(name,code,l);e.height=h;
      channels.computeIfAbsent(channel,k->new ArrayList<>()).add(e);
     }}
    name="";
   }
  }
 }
 Map<String,Entry> programme(Feeds.Match game){
  Map<String,Entry> result=new LinkedHashMap<>();
  long now=System.currentTimeMillis();
  for(Map.Entry<String,Long> slot:game.airIds.entrySet())if(slot.getValue()>now)
   for(Entry e:channels.getOrDefault(slot.getKey(),Collections.emptyList()))result.put(e.url,e);
  for(Entry entry:events)if(game.names().broadcast(entry.fixture))result.put(entry.url,entry);
  return result;
 }
 Map<String,Entry> find(Feeds.Match game){
  Map<String,Entry> result=programme(game);
  Map<String,Set<String>> regions=new HashMap<>();
  for(String station:game.stations.keySet()){
   String[] fields=station.split(" · ",2);String name=key(fields[0]);
   StationId edition=StationId.parse(station);
   if(edition!=null&&edition.region.equals("invalid"))continue;
   Set<String> codes=regions.computeIfAbsent(name,k->new HashSet<>());
   if(edition!=null&&!edition.region.isEmpty()){codes.add(edition.region);continue;}
   if(fields.length>1){
    String cc=countries.get(Feeds.norm(fields[1]));
    if(cc!=null)codes.add(cc);
    if(name.equals("beinsports4k")&&Feeds.norm(fields[0]).endsWith("arabia"))codes.add("qa");
    if(name.startsWith("beinsports")&&Arrays.asList("qa","sa","eg","ma","tn","kw","bh","dz","ae","jo","om","lb","iq").contains(cc))codes.add("qa");
   }else if(Feeds.norm(fields[0]).endsWith("turkey"))codes.add("tr");
   else if(Feeds.norm(fields[0]).endsWith("france"))codes.add("fr");
  }
  for(String n:regions.keySet()){
   List<Entry> rows=map.get(n);if(rows==null)continue;
   Set<String> codes=regions.get(n);Set<String> possible=new HashSet<>();
   for(Entry e:rows)possible.add(e.iso);
   if(codes.isEmpty()){
    String cc=countries.get(Feeds.norm(game.country));if(cc!=null&&possible.contains(cc))codes.add(cc);
    else if(!n.startsWith("beinsports")&&possible.size()==1&&n.length()>=5&&!n.matches("(sport|sports|tv|canal)[0-9]+"))codes.addAll(possible);
   }
   if(n.startsWith("beinsports")&&codes.isEmpty())continue;
   for(Entry e:rows)if(codes.contains(e.iso))result.put(e.url,e);
  }
  return result;
 }
 Map<String,Entry> league(Feeds.Match m){
  String station="",code="";
  switch(m.competition){
   case "Jordan. Cup":case "Jordan. Premier League":station="Jordan Sport";code="jo";break;
   case "Kuwait. Premier League":case "Kuwait. Cup":station="KTV Sport";code="kw";break;
   case "Iraq. Cup":case "Iraq. Premier League":station="Al Iraqia Sport";code="iq";break;
  }
  Map<String,Entry> entries=new LinkedHashMap<>();
  for(Entry e:map.getOrDefault(key(station),Collections.emptyList()))if(e.iso.equals(code))entries.put(e.url,e);
  return entries;
 }
 static Directory build(List<String> files){
  Directory d=new Directory();
  for(String s:files)d.parse(s);
  return d;
 }
 static int[] frame(int x,int y,int w,int h,int mode){
  if(mode==0)return new int[]{x,y};
  return fit(x,y,w,h,mode==2);
 }
 static int[] fit(int x,int y,int w,int h,boolean crop){
  double scale=crop?Math.max((double)x/w,(double)y/h):Math.min((double)x/w,(double)y/h);
  return new int[]{(int)Math.round(w*scale),(int)Math.round(h*scale)};
 }
}
