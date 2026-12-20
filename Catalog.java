package app.dalgatv.izle;
import org.json.*;
import java.util.*;
import java.net.URI;
final class Catalog {
 static final String URL="https://raw.githubusercontent.com/elnino9000/Dalga-TV/main/channels.json";
 final ArrayList<String[]> rows=new ArrayList<>();
 final Map<String,Integer> bestHeight=new HashMap<>();
 final Map<String,Integer> legacyIndex=new HashMap<>();
 final List<String> international=new ArrayList<>();
 final Map<String,List<String>> backups=new HashMap<>();
 Catalog(String raw)throws Exception{
  JSONArray data=new JSONArray(raw);
  Map<String,Integer> order=new HashMap<>();
  int original=0;
  for(int i=0;i<data.length();i++){
   JSONObject item=data.getJSONObject(i);
   String name=item.getString("name"),cat=item.getString("category");
   JSONArray urls=item.getJSONArray("urls");List<String> links=new ArrayList<>();
   JSONArray measured=item.optJSONArray("heights");
   boolean tv=!cat.equals("International");
   if(tv)legacyIndex.put(name,original++);
   order.put(name,item.optInt("order",Integer.MAX_VALUE));
   Map<String,Integer> sizes=new HashMap<>();
   for(int j=0;j<urls.length();j++){
    String u;
    try{u=NetworkPolicy.media(urls.getString(j));}catch(IllegalArgumentException invalid){continue;}
    if(u.isEmpty())continue;
    if(tv&&measured!=null){
     int h=measured.optInt(j,0);
     if(h<720||h>4320){international.add(name+"\t"+u);continue;}
     sizes.put(u,Math.max(h,sizes.getOrDefault(u,0)));
    }
    if(!links.contains(u))links.add(u);
   }
   if(links.isEmpty())continue;
   if(cat.equals("International")){for(String u:links)international.add(name+"\t"+u);continue;}
   if(measured!=null){
    links.sort((a,b)->Integer.compare(sizes.get(b),sizes.get(a)));
    bestHeight.put(links.get(0),sizes.get(links.get(0)));
   }
   rows.add(new String[]{name,cat,links.get(0),""+rows.size()});
   backups.put(links.get(0),links);
  }
  if(rows.isEmpty())throw new IllegalArgumentException();
  rows.sort(Comparator.comparingInt(row->order.get(row[0])));
  for(int i=0;i<rows.size();i++)rows.get(i)[3]=String.valueOf(i);
 }
 static final String TR1="beIN Sports 1 TR";
 static final class Source {
  final List<String> urls=new ArrayList<>();
  final boolean event;
  final String key,format;
  final int height;
  String quality(){
   if(height==2160)return "4K UHD · 2160p";
   if(height==1080)return "Full HD · 1080p";
   return height+"p";
  }
  Source(String key,boolean event,String format,int height){this.height=height;this.key=key;this.event=event;this.format=format;}
  String title(){return TR1+(event?" (Maç yayını)":" (7/24)");}
 }
 static boolean personalTR(String label){
   StationId id=StationId.parse(label);
   return id!=null&&id.key.equals("beinsports1")&&id.region.equals("tr");
 }
 static List<Source> sources(JSONObject rules,List<String[]> local){
  Map<String,Source> groups=new LinkedHashMap<>();
  Set<String> paths=new HashSet<>();
  JSONArray items=rules.optJSONArray("sports");
  if(items!=null)for(int i=0;i<items.length();i++){
   JSONObject r=items.optJSONObject(i);
   if(r==null||!r.optBoolean("fixedTV")||!r.optString("region","tr").equals("tr")||
      !r.optString("name").equalsIgnoreCase("beIN Sports 1")||r.optInt("height")<1080)continue;
   String url=r.optString("url");
   if(!Feeds.validSport(url))continue;
   // For hosted playlists the catalog identifies the video origin, not the file host.
   String key=r.optString("tvSource","");
   if(!key.matches("[a-z0-9-]{1,40}"))key=domain(url);
   add(groups,paths,key,url,r.optInt("height"),r.optBoolean("matchOnly"),r.optString("transport",url.startsWith("https:")?"HTTPS":"HTTP"));
  }
  for(String[] row:local){
   if(!NetworkPolicy.media(row[1]).isEmpty()&&personalTR(row[0]))add(groups,paths,domain(row[1]),row[1],1080,false,row[1].startsWith("https:")?"HTTPS":"HTTP");
  }
  return new ArrayList<>(groups.values());
 }
 static void add(Map<String,Source> groups,Set<String> paths,String key,String url,int height,boolean event,String format){
  if(key.isEmpty()||!paths.add(url.split("[?#]",2)[0]))return;
  key+=":"+height+(event?":event":":channel");
  if(!groups.containsKey(key)&&groups.size()>=64)return;
  Source src=groups.computeIfAbsent(key,k->new Source(k,event,format,height));
  if(src.urls.size()<5)src.urls.add(url);
 }
 static String domain(String url){
  String host=URI.create(url).getHost();
  if(host==null)return "";
  String[] labels=host.toLowerCase(Locale.ROOT).split("[.]");
  if(labels.length<2)return "";
  int i=labels.length-2;
  if(i>0&&labels[i+1].length()==2&&labels[i].matches("com|org|net|co|gov|edu"))i--;
  return String.join(".",Arrays.copyOfRange(labels,i,labels.length));
 }
 static String fallback(String playlist)throws Exception{
  Map<String,JSONArray> names=new LinkedHashMap<>();
  for(String[] row:Feeds.playlist(playlist)){
   String n=Directory.PAREN.matcher(row[0]).replaceAll("").trim();
   names.computeIfAbsent(n,k->new JSONArray()).put(row[1]);
  }
  JSONArray ar=new JSONArray();
  for(String n:names.keySet())ar.put(new JSONObject().put("name",n).put("category","Türkiye").put("urls",names.get(n)));
  return ar.toString();
 }
}
