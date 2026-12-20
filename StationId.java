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
 // Allow one spelling error only in the brand or sport, never in the edition or number.
 static boolean near(String a,String b){
  if(Math.abs(a.length()-b.length())>1)return false;
  if(a.length()<b.length())return near(b,a);
  int i=0;
  while(i<b.length()&&a.charAt(i)==b.charAt(i))i++;
  if(i==b.length())return true;
  if(a.length()>b.length())return a.substring(i+1).equals(b.substring(i));
  return a.substring(i+1).equals(b.substring(i+1))||
   i+1<a.length()&&a.charAt(i)==b.charAt(i+1)&&a.charAt(i+1)==b.charAt(i)&&a.substring(i+2).equals(b.substring(i+2));
 }
 private static final String TR="(?:turkiye|turkey|turkce|turk|tur|tr)";
 private static final Pattern TR_ONE=Pattern.compile("^("+TR+")?([a-z]{3,12})0?1("+TR+")?$");
 static boolean trOne(String title,boolean turkey){
  String n=Feeds.norm(java.text.Normalizer.normalize(title,java.text.Normalizer.Form.NFKC))
    .replaceAll("ultrahd|fullhd|uhd|fhd|hd|sd|4k|(?:720|1080|1440|2160)[pi](?:25|30|50|60)?|(?:25|30|50|60)fps","")
    .replaceFirst("(?:macyayini|724)$","");
  Matcher m=TR_ONE.matcher(n);
  if(!m.matches()||!(turkey||title.contains("🇹🇷")||m.group(1)!=null||m.group(3)!=null))return false;
  String core=m.group(2);
  return core.equals("bein")||near(core,"beinsport")||near(core,"beinsports")||core.equals("beinspor");
 }
 static boolean compatible(String a,String b){
  StationId x=parse(a),y=parse(b);
  if(x==null||y==null)return x==null&&y==null;
  return !x.key.equals("conflict")&&x.key.equals(y.key)&&
    (x.region.isEmpty()||y.region.isEmpty()||x.region.equals(y.region));
 }
}
