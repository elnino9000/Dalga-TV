package app.dalgatv.izle;

import java.util.Locale;
import java.text.Normalizer;

final class TeamNames {
 static String squad(String name){
  String s=name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}0-9]+"," ").trim();
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:^| )(u ?[0-9]{2}|ii|iii|b|reserves|women|w|ladies|kadin|kadın)(?: |$)").matcher(s);
  return m.find()?m.group(1).replace(" ",""):"";
 }
 static String key(String input){
  String s=Normalizer.normalize(input.toLowerCase(Locale.ROOT),Normalizer.Form.NFKC)
     .replace("ß","ss").replace("æ","ae").replace("œ","oe").replace('ø','o').replace('ł','l')
     .replace("ü","ue").replace("ö","oe").replace("ä","ae")
     .replaceAll("[^\\p{L}0-9]+"," ").trim()
     .replaceFirst("^(?:afc|fc|fk|cf|sc|sk|sv) ","")
     .replaceFirst(" (?:afc|fc|fk|cf|sc|sk|sv)$","")
     .replaceAll("\\butd\\b","united").replaceAll("\\bst\\b","saint");
  return Feeds.norm(s);
 }
 static boolean equivalent(String a,String b){
  String x=key(a),y=key(b);
  if(x.length()<5||y.length()<5)return false;
  if(x.equals(y))return true;
  // Only accept a single internal transposition on long names. Preserve age and squad suffixes.
  if(x.length()!=y.length()||x.length()<10||!x.matches("[a-z]+")||!y.matches("[a-z]+"))return false;
  int i=0;
  while(i<x.length()&&x.charAt(i)==y.charAt(i))i++;
  return i>=2&&i+3<x.length()&&x.charAt(i)==y.charAt(i+1)&&x.charAt(i+1)==y.charAt(i)
     &&x.regionMatches(i+2,y,i+2,x.length()-i-2);
 }
}
