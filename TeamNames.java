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
 static String simplified(String name){
  String clean=Normalizer.normalize(name.toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD)
    .replaceAll("\\p{M}","").replaceAll("[^\\p{L}0-9]+"," ").trim()
    .replaceAll("\\b(?:afc|fc|fk|cf|sc|sk|sv|spor|kulubu|klubu)\\b","").trim();
  return Feeds.norm(clean.replaceFirst("(?<=.{4})spor$",""));
 }
 static String[] tokens(String name){
  String clean=Normalizer.normalize(name.toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFD)
   .replaceAll("\\p{M}","").replaceAll("[^\\p{L}0-9]+"," ").trim()
   .replaceAll("\\b(?:afc|fc|fk|cf|sc|sk|sv)\\b"," ").trim()
   .replaceAll(" +(?:de|del|des|da|das|do|dos|di|du|la|le|el|of|van|von)(?= )"," ");
  return clean.split(" +");
 }
 // Require an exact opponent and corroborating kickoff or region at the call site.
 static boolean abbreviated(String a,String b,boolean allowShort){
  if(!squad(a).equals(squad(b)))return false;
  String[] x=tokens(a),y=tokens(b);
  if(x.length>y.length){String[] t=x;x=y;y=t;}
  if(x.length==1&&y.length==2&&allowShort)
   return x[0].length()>=5&&x[0].equals(y[0])&&y[1].matches("\\p{L}{3,}");
  if(x.length<2||x.length!=y.length)return false;
  int changes=0,common=0;
  for(int i=0;i<x.length;i++){
   if(x[i].equals(y[i])){common+=x[i].length();continue;}
   String shorter=x[i].length()<y[i].length()?x[i]:y[i];
   String longer=shorter.equals(x[i])?y[i]:x[i];
   if(!shorter.matches("\\p{L}{3,}")||!longer.startsWith(shorter)||++changes>1)return false;
  }
  return common>=4;
 }
 static boolean similar(String a,String b){
  if(!squad(a).equals(squad(b)))return false;
  String x=simplified(a),y=simplified(b);
  if(x.equals(y))return x.length()>=3;
  int n=x.length(),m=y.length(),limit=Math.max(n,m);
  if(Math.min(n,m)<7||limit>96||Math.abs(n-m)>limit/8||
     !x.replaceAll("[^0-9]","").equals(y.replaceAll("[^0-9]","")))return false;
  int[] costs=new int[m+1];
  for(int j=0;j<=m;j++)costs[j]=j;
  for(int i=1;i<=n;i++){
   int diag=costs[0];costs[0]=i;
   for(int j=1;j<=m;j++){
    int old=costs[j];
    costs[j]=Math.min(Math.min(old,costs[j-1])+1,diag+(x.charAt(i-1)==y.charAt(j-1)?0:1));
    diag=old;
   }
  }
  return 1.0-costs[m]/(double)limit>=0.875;
 }
 static boolean equivalent(String a,String b){
  String left=simplified(a);
  if(left.length()>=3&&left.equals(simplified(b))&&squad(a).equals(squad(b)))return true;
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
