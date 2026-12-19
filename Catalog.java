package app.dalgatv.izle;
import org.json.*;
import java.util.*;
import java.net.URI;
final class Catalog {
 static final String URL="https://raw.githubusercontent.com/elnino9000/Dalga-TV/main/channels.json";
 final ArrayList<String[]> rows=new ArrayList<>();
 final List<String> international=new ArrayList<>();
 final Map<String,List<String>> backups=new HashMap<>();
 Catalog(String raw)throws Exception{
  JSONArray data=new JSONArray(raw);
  for(int i=0;i<data.length();i++){
   JSONObject item=data.getJSONObject(i);
   String name=item.getString("name"),cat=item.getString("category");
   JSONArray urls=item.getJSONArray("urls");List<String> links=new ArrayList<>();
   for(int j=0;j<urls.length();j++){
    String u=urls.getString(j);URI uri=URI.create(u);
    if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||!uri.getPath().matches("(?i).*\\.(m3u8|mpd)"))continue;
    if(!links.contains(u))links.add(u);
   }
   if(links.isEmpty())continue;
   if(cat.equals("International")){for(String u:links)international.add(name+"\t"+u);continue;}
   rows.add(new String[]{name,cat,links.get(0),""+rows.size()});
   backups.put(links.get(0),links);
  }
  if(rows.isEmpty())throw new IllegalArgumentException();
 }
 static final String TR1="beIN Sports 1 TR";
 static List<String> fixed(JSONObject rules,List<String[]> local){
  Map<String,String> unique=new LinkedHashMap<>();
  JSONArray items=rules.optJSONArray("sports");
  if(items!=null)for(int i=0;i<items.length();i++){
   JSONObject r=items.optJSONObject(i);
   if(r==null||!r.optBoolean("fixedTV")||!r.optString("region","tr").equals("tr")||
      !r.optString("name").equalsIgnoreCase("beIN Sports 1")||r.optInt("height")<1080)continue;
   String url=r.optString("url");
   if(Feeds.validSport(url))addFixed(unique,url);
  }
  for(String[] row:local){
   String name=Feeds.norm(row[0]).replaceFirst("(?:fullhd|uhd|fhd|hd|1080p|1440p|2160p|4k)+$","");
   if(row[1].startsWith("https://")&&name.matches("(?:(?:tr|turkey|turkiye)beinsports1|beinsports1(?:tr|turkey|turkiye))"))addFixed(unique,row[1]);
  }
  return new ArrayList<>(unique.values());
 }
 private static void addFixed(Map<String,String> urls,String url){
  if(urls.size()>=5)return;
  String host=URI.create(url).getHost();
  if(host==null)return;
  // Treat mirrors on the same domain as one source, even with different paths.
  String[] labels=host.toLowerCase(Locale.ROOT).split("[.]");
  if(labels.length<2)return;
  int i=labels.length-2;
  if(i>0&&labels[i+1].length()==2&&labels[i].matches("com|org|net|co|gov|edu"))i--;
  urls.putIfAbsent(String.join(".",Arrays.copyOfRange(labels,i,labels.length)),url);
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
