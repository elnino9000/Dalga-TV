package app.dalgatv.izle;

import java.util.*;
import org.json.*;

// Build a snapshot before switching readers on the UI and scanner threads.
final class TeamIndex {
 static volatile TeamIndex current=new TeamIndex();
 final Set<String> turkish=new HashSet<>();
 final Map<String,String> local=new HashMap<>();
 final Map<String,Set<String>> names=new HashMap<>();

 static synchronized boolean install(String raw){
  try{
   JSONObject data=new JSONObject(raw);
   TeamIndex next=new TeamIndex();
   JSONArray groups=data.getJSONArray("groups"),tr=data.getJSONArray("turkish");
   if(groups.length()<10||groups.length()>10000||tr.length()==0)return false;
   for(int i=0;i<groups.length();i++){
    Set<String> variants=new LinkedHashSet<>();
    include(groups.getJSONArray(i),variants);
    for(String key:variants)next.names.put(key,variants);
   }
   for(int i=0;i<tr.length();i++)next.turkish.add(Feeds.norm(tr.getString(i)));
   JSONObject regional=data.getJSONObject("local");
   for(Iterator<String> it=regional.keys();it.hasNext();){
    String k=it.next();next.local.put(k,regional.getString(k));
   }
   if(next.names.isEmpty()||next.local.isEmpty())return false;
   current=next;return true;
  }catch(Exception malformed){return false;}
 }
 static void include(JSONArray values,Set<String> out){
  if(values==null)return;
  for(int i=0;i<Math.min(32,values.length());i++){
   String value=values.optString(i,"");
   if(value.length()>100)continue;
   String key=Feeds.norm(value);
   if(key.length()>=3&&!key.matches("[0-9]+"))out.add(key);
  }
 }
 static void alternates(JSONObject team,Set<String> out){
  String primary=team.optString("Nm");
  for(String field:new String[]{"Nm","NmS","NmL","NmAlt","Name","ShortName"}){
   String value=team.optString(field,"");
   if(value.length()<4||value.length()>100||value.equalsIgnoreCase("null"))continue;
   if(!TeamNames.squad(primary).equals(TeamNames.squad(value)))continue;
   String k=Feeds.norm(value);
   if(k.length()>=4)out.add(k);
  }
 }
}
