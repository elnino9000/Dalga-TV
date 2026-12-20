package app.dalgatv.izle;

import java.util.*;
import org.json.*;

// Store variants only on the current fixture, never in a global dictionary.
final class TeamIndex {
 static boolean overlap(String a,Set<String> aa,String b,Set<String> bb){
  if(Feeds.same(a,b))return true;
  String x=Feeds.norm(a),y=Feeds.norm(b);
  if(x.length()>=3&&bb.contains(x)||y.length()>=3&&aa.contains(y))return true;
  for(String alias:aa)if(alias.length()>=5&&bb.contains(alias))return true;
  return false;
 }
 static void include(JSONArray values,Set<String> out){
  if(values==null)return;
  for(int i=0;i<Math.min(32,values.length());i++){
   String value=values.optString(i,"");
   if(value.length()>100)continue;
   String key=Feeds.norm(value);
   if(key.length()>=2&&!key.matches("[0-9]+"))out.add(key);
  }
 }
 static String code(JSONObject team){
  String code=Feeds.norm(team.optString("Abr",""));
  return code.matches("[a-z]{2,5}")&&!code.equals("null")?code:"";
 }
 static void alternates(JSONObject team,Set<String> out){
  String primary=team.optString("Nm");
  for(String field:new String[]{"Nm","NmS","NmL","NmAlt","Name","ShortName","Abr","Abbr","Abbreviation","ShrtNm","DisplayName","NmEn"}){
   String value=team.optString(field,"");
   if(value.length()<(field.equals("Abr")?2:3)||value.length()>100||value.equalsIgnoreCase("null"))continue;
   if(!TeamNames.squad(primary).equals(TeamNames.squad(value)))continue;
   String k=Feeds.norm(value);
   if(k.length()>=(field.equals("Abr")?2:3)&&!k.matches("[0-9]+"))out.add(k);
  }
 }
}
