package app.dalgatv.izle;

import java.util.*;
import java.util.regex.*;

// Normalize the channel number and keep the regional edition separate.
final class StationId {
 private static final String REGION="(tr|tur|turkiye|turkey|fr|france|qa|qatar|ar|arabic|es|spain)";
 private static final Pattern NUMBER=Pattern.compile("^"+REGION+"?bein(?:sports?)?(?:hd)?0?([1-9]|1[0-9])"+REGION+"?$");
 private static final Pattern QUALITY=Pattern.compile("(?:fullhd|uhd|fhd|hd|sd|4k|(?:360|480|540|576|720|1080|1440|2160)[pi](?:[0-9]{2})?|[0-9]{2}fps)+$");
 final String key,region;
 StationId(String key,String region){this.key=key;this.region=region;}
 static String country(String label){
  String n=Feeds.norm(label);
  if(n.matches("turkiye|turkey|tur|tr"))return "tr";
  if(n.matches("france|fr"))return "fr";
  if(n.matches("qatar|qa|arabic|ar"))return "qa";
  if(n.matches("es|spain"))return "es";
  return "";
 }
 static StationId parse(String name){
  String[] parts=name.split(" · ",2);
  String n=Feeds.norm(parts[0]);
  if(!n.contains("bein"))return null;
  n=QUALITY.matcher(n).replaceFirst("");
  n=n.replaceFirst("(?:fullhd|uhd|fhd|hd|sd|4k|1080p|2160p)(?="+REGION+"$)","");
  Matcher m=NUMBER.matcher(n);
  if(!m.matches())return null;
  String region="";
  for(String field:new String[]{m.group(1),m.group(3),parts.length>1?parts[1]:null}){
   if(field==null)continue;
   String code=country(field);
   if(code.isEmpty())continue;
   if(!region.isEmpty()&&!region.equals(code))return new StationId("conflict","invalid");
   region=code;
  }
  return new StationId("beinsports"+m.group(2),region);
 }
 static boolean compatible(String a,String b){
  StationId x=parse(a),y=parse(b);
  if(x==null||y==null)return x==null&&y==null;
  return !x.key.equals("conflict")&&x.key.equals(y.key)&&
    (x.region.isEmpty()||y.region.isEmpty()||x.region.equals(y.region));
 }
}
