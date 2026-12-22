package app.dalgatv.izle;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

// A profile belongs to one live fixture. Generated codes are search keys only:
// never promote them to global club identities or use them as substring matches.
final class MatchNames {
 static final String DELIMITER="(?iu)\\s+(?:versus|gegen|contre|frente a|v[.]?s?[.]?|x|[/@:–—-]|karşı|contra|مقابل|karşısında|ضد|против)\\s+|\\s*[–—]\\s*|[-_]vs[-_]";
 static final Pattern SEP=Pattern.compile(DELIMITER+"|(?<=\\p{L})-(?=\\p{L})");
 static final Pattern NOISE=Pattern.compile("(?iu)(?:\\s*[|·]\\s*|\\s+)(?:live|canlı|hd|uhd|fhd|4k|[0-9]{3,4}p(?:[0-9]{2})?|server *[0-9]+)$");
 static final Pattern GENERIC=Pattern.compile("club|football|futbol|united|city|town|sporting|sports?|athletic|real|racing|olympic|inter|union|national|dynamo|dinamo|deportivo|central|north|south|east|west|saint|al");
 static final Pattern AGE=Pattern.compile("(?:^| )(?:u|under|sub|junior|ю) ?([0-9]{2})(?: |$)");
 static final Pattern WOMEN=Pattern.compile("(?:^| )(?:w|wfc|women|ladies|fem(?:inin[oa]?|enina)?|kadin|damen|жен|ж|سيدات)(?: |$)");
 static final Pattern RESERVE=Pattern.compile("(?:^| )(?:ii|b|reserves?|jong|резерв)(?: |$)");
 static String clean(String name){
  return Normalizer.normalize(name.toLowerCase(Locale.ROOT).replace('ı','i'),Normalizer.Form.NFKD)
    .replaceAll("\\p{M}+","").replace("ß","ss").replace("æ","ae").replace('ł','l').replace('ø','o')
    .replaceAll("[^\\p{L}0-9]+"," ").trim();
 }
 static String squad(String name){
  // Initials such as B.S.C. and W.A.C. are not reserve or women's markers.
  if(name.trim().matches("(?iu)(?:[\\p{L}][. ]+){1,4}[\\p{L}][.]?"))return "";
  String s=clean(name.replaceFirst("(?iu)^\\s*[bw][.]\\s*(?=\\p{L})",""));Matcher age=AGE.matcher(s);
  return (age.find()?"u"+age.group(1):"")+(WOMEN.matcher(s).find()?"w":"")+
    (RESERVE.matcher(s).find()?"b":s.endsWith(" iii")||s.endsWith(" c")?"iii":"");
 }
 private static final Map<Character,String> letters=new HashMap<>();
 static void alphabet(String chars,String values){
  String[] items=values.split(",",-1);
  if(chars.length()!=items.length)throw new IllegalStateException("Alphabet mismatch");
  for(int i=0;i<items.length;i++)letters.put(chars.charAt(i),items[i]);
 }
 static {
  alphabet("абвгдежзиклмнопрстуфхцчшщъыьэюяіїєґ","a,b,v,g,d,e,zh,z,i,k,l,m,n,o,p,r,s,t,u,f,kh,ts,ch,sh,shch,,y,,e,yu,ya,i,i,ye,g");
  alphabet("αβγδεζηθικλμνξοπρσςτυφχψω","a,v,g,d,e,z,i,th,i,k,l,m,n,x,o,p,r,s,s,t,y,f,ch,ps,o");
  alphabet("ابتثجحخدذرزسشصضطظعغفقكلمنهويىةپچگک","a,b,t,th,j,h,kh,d,dh,r,z,s,sh,s,d,t,z,a,gh,f,q,k,l,m,n,h,u,y,y,h,p,ch,g,k");
 }
 static String latin(String s){
  StringBuilder b=new StringBuilder();
  for(int i=0;i<s.length();i++){
   char c=s.charAt(i);String r=letters.get(c);
   if(r==null)b.append(c);else b.append(r);
  }
  return b.toString();
 }
 static String sound(String s){
  return s.replace("sh","s").replace("kh","h").replace("ph","f").replace("ch","c")
    .replace('q','k').replace('w','v').replaceAll("[aeiouy]","").replaceAll("(.)\\1+","$1");
 }
 static String compact(String s){
  // Remove dotted club suffixes without flattening arbitrary team initials.
  String t=clean(s.replaceAll("(?iu)\\b([fas])\\.\\s*([ck])\\.?(?=\\s|$)","$1$2")).replaceAll("\\b(?:fc|afc|cf|fk|sk|sc|sv|ac|club|spor|kulubu|фк|клуб)\\b"," ")
    .replaceAll("\\butd\\b","united").replaceAll("\\bst\\b","saint")
    .replaceAll("(?<=\\p{L}{4})spor\\b","").trim().replaceAll(" +"," ");
  t=t.replaceAll(" +(?:de|del|des|da|das|do|dos|di|du|la|le|el|of|van|von)(?= )"," ").replaceAll(" +"," ");
  return latin(t.isEmpty()?clean(s):t);
 }
 static String[] split(String label){
  if(label==null||label.length()>250)return null;
  String t=Normalizer.normalize(label,Normalizer.Form.NFKC).replaceAll("[\\p{Zs}\\t]+"," ").trim();
  t=t.replaceFirst("(?iu)^.*?[:|] +(?=.+(?: +(?:v[.]?s?[.]?|x|versus|[/@-]) +|[–—]).+)","").trim();
  for(int i=0;i<3;i++)t=NOISE.matcher(t).replaceFirst("").trim();
  t=t.replaceAll("(?iu) +[(](?:live|hd|fhd|uhd|4k|[0-9]{3,4}p|server *[0-9]+)[)]","").trim();
  String[] sides=t.split(DELIMITER);
  if(sides.length==1)sides=SEP.split(t);
  if(sides.length!=2||sides[0].trim().isEmpty()||sides[1].trim().isEmpty())return null;
  for(int i=0;i<2;i++){
   String plain=sides[i].replaceFirst(" +[(][A-Z]{2,5}[)]$","").trim();
   if(squad(plain).equals(squad(sides[i])))sides[i]=plain;
  }
  return sides;
 }
 // Only public path slugs with an explicit versus delimiter, never query tokens.
 static String[] slug(String url){
  try{
   String path=java.net.URI.create(url).getPath();
   if(path==null||path.length()>512)return null;
   for(String part:path.split("/")){
    if(!part.matches("(?iu).+[-_](?:vs|versus)[-_].+"))continue;
    return split(part.replaceFirst("(?i)\\.(?:m3u8|mpd)$","").replaceAll("[-_]+"," "));
   }
  }catch(IllegalArgumentException ignored){}
  return null;
 }
 static final class Side {
  final String original,category,full,digits,phonetic;
  final Set<String> exact=new LinkedHashSet<>(),codes=new LinkedHashSet<>(),parts=new LinkedHashSet<>();
  final String[] words;
  final boolean foreign;
  Side(String name,Set<String> aliases){
   original=name;category=squad(name);
   String text=compact(name);
   // Some tickers repeat a club's own initials after its full name.
   int lastSpace=name.trim().lastIndexOf(' ');
   if(lastSpace>0){
    String prefix=name.trim().substring(0,lastSpace),suffix=name.trim().substring(lastSpace+1);
    if(suffix.matches("[A-Z]{2,5}")&&squad(prefix).equals(category)){
     StringBuilder code=new StringBuilder();
     for(String w:clean(prefix).split(" "))if(!w.isEmpty())code.append(w.charAt(0));
     if(suffix.equalsIgnoreCase(code.toString()))text=compact(prefix);
    }
   }
   words=text.split(" ");full=text.replace(" ","");
   digits=full.replaceAll("[^0-9]","");
   phonetic=sound(full);foreign=!latin(name.toLowerCase(Locale.ROOT)).equals(name.toLowerCase(Locale.ROOT));
   exact.add(full);exact.add(Feeds.norm(name));exact.add(TeamNames.key(name));
   for(String alias:aliases){
    if(alias.length()<2||alias.length()>100)continue;
    exact.add(alias);exact.add(latin(alias));
   }
   exact.remove("");
   if(words.length==1&&full.length()>=6&&full.endsWith("spor"))codes.add(full.substring(0,1)+"s");
   if(words.length==1&&full.length()>=7)codes.add(full.substring(0,2)+full.charAt(full.length()-1));
   StringBuilder initials=new StringBuilder();
   for(String w:words){
    if(w.isEmpty()||w.matches("de|del|da|do|of|la|van|von"))continue;
    initials.append(w.charAt(0));
    if(w.length()>=4&&!GENERIC.matcher(w).matches()&&!w.matches("[0-9]+")){
     parts.add(w);codes.add(w.substring(0,3));
     if(w.length()>=6)codes.add(w.substring(0,4));
     String c=w.charAt(0)+sound(w.substring(1));
     if(c.length()>=3)codes.add(c.substring(0,3));
    }
   }
   if(initials.length()>=2)codes.add(initials.toString());
   if(words.length>1&&words.length<=5){
    // Mixed initials and shortened words, e.g. Nor Har, NHar, N.Harbour.
    for(int prefix=1;prefix<=4;prefix++){
     StringBuilder mixed=new StringBuilder();
     for(String word:words)mixed.append(word,0,Math.min(word.length(),prefix));
     if(mixed.length()>=3)codes.add(mixed.toString());
    }
    String first=words[0],last=words[words.length-1];
    if(first.length()>=4&&last.length()>=4){
     for(int n=1;n<=4;n++){
      codes.add(first.substring(0,n)+last);
      codes.add(first+last.substring(0,n));
     }
    }
   }
   if(words.length>=2){
    String a=words[0],b=words[words.length-1];
    if(a.length()>=2&&b.length()>=2){
     codes.add(a.substring(0,1)+b.substring(0,2));codes.add(a.substring(0,2)+b.charAt(0));
     codes.add(a.substring(0,2)+b.substring(0,2));
    }
   }
  }
  // Compact broadcaster labels sometimes concatenate the first three
  // characters of each word, including a squad marker or a shortened year.
  // Only the fixture index can use these with full contextual safeguards.
  boolean contextual(Side query){
   if(full.equals(query.full)&&category.equals(query.category))return true;
   if(words.length<2||words.length>6)return false;
   StringBuilder joined=new StringBuilder(),reordered=new StringBuilder();
   for(String word:words){
    joined.append(word,0,Math.min(word.length(),3));
    if(reordered.length()>0)reordered.insert(0,' ');
    reordered.insert(0,word);
   }
   return joined.length()>=4&&joined.toString().equals(query.full)
    ||reordered.toString().equals(String.join(" ",query.words));
  }
  void index(Set<String> keys){
   keys.addAll(exact);keys.addAll(codes);keys.addAll(parts);
   if(phonetic.length()>=4)keys.add("~"+phonetic);
   // One deletion on either side indexes an insertion, substitution or swap,
   // even when neither spelling shares the original prefix or suffix.
   if(full.length()>=6&&full.length()<=24){
    keys.add("~d"+full);
    for(int i=0;i<full.length();i++)keys.add("~d"+full.substring(0,i)+full.substring(i+1));
   }
   if(full.length()>=7){
    keys.add("^"+full.substring(0,4));keys.add("$"+full.substring(full.length()-4));
   }
  }
  boolean abbreviation(Side shortName){
   if(shortName.words.length!=words.length||words.length<2)return false;
   int shared=0;
   for(int i=0;i<words.length;i++){
    String word=shortName.words[i];
    if(words[i].equals(word)){shared+=word.length();continue;}
    if(word.isEmpty()||!words[i].startsWith(word))return false;
   }
   return shared>=4;
  }
  // Match a contracted word by its initial and a distinctive retained suffix.
  // Allow a dotted leading initial on the other provider's side.
  boolean contracted(Side other){
   if(!category.equals(other.category)||!digits.equals(other.digits))return false;
   if(original.indexOf(39)<0&&original.indexOf('’')<0&&original.indexOf('‘')<0&&original.indexOf('.')<0&&original.indexOf('`')<0&&original.indexOf('ʼ')<0)return false;
   String a=compact(original.replaceAll("(?iu)(\\p{L})['’‘`ʼ.](?=\\p{L}{5})","$1"));
   String[] x=a.split(" "),y=other.words;
   if(x.length!=y.length)return false;
   boolean shortened=false;
   for(int i=0;i<x.length;i++){
    String small=x[i],large=y[i];
    if(small.equals(large))continue;
    if(small.isEmpty()||large.isEmpty()||small.charAt(0)!=large.charAt(0))return false;
    if(small.length()==1||large.length()==1)continue;
    if(small.length()<6||small.length()+2>large.length()||!large.endsWith(small.substring(1)))return false;
    if(!original.matches("(?isu).*\\p{L}['’‘`ʼ.]\\p{L}{5}.*"))return false;
    shortened=true;
   }
   return shortened;
  }
  // A multi-word label may be reordered while one distinctive word has
  // a typo. Require a unique one-to-one alignment and an intact anchor.
  boolean aligned(Side other){
   if(words.length<2||words.length>5||words.length!=other.words.length)return false;
   int used=0,changes=0;boolean anchor=false;
   for(String w:words){
    int match=-1;
    for(int j=0;j<other.words.length;j++){
     if((used&(1<<j))!=0)continue;
     String v=other.words[j];
     if(w.equals(v)){match=j;break;}
     if(Math.min(w.length(),v.length())<5||Math.abs(w.length()-v.length())>1)continue;
     if(!typo("."+w,"."+v))continue;
     if(match>=0)return false;
     match=j;
    }
    if(match<0)return false;
    used|=1<<match;
    if(!w.equals(other.words[match]))changes++;
    else if(w.length()>=4&&!GENERIC.matcher(w).matches())anchor=true;
   }
   return changes==1&&anchor;
  }
  // Allow several different prefix lengths, e.g. W. Harb. Ath.
  // No arbitrary substrings or global alias table.
  boolean prefixes(Side shorter){
   if(words.length<2||words.length>5||words.length!=shorter.words.length)return false;
   int kept=0;boolean distinct=false;
   for(int i=0;i<words.length;i++){
    String part=shorter.words[i];
    if(part.isEmpty()||!words[i].startsWith(part))return false;
    if(part.length()>=3&&!GENERIC.matcher(words[i]).matches())distinct=true;
    kept+=part.length();
   }
   return distinct&&kept>=5;
  }
  int compare(Side other){
   if(!category.equals(other.category)||full.length()<2||other.full.length()<2)return 0;
   if(!digits.isEmpty()&&!other.digits.isEmpty()&&!digits.equals(other.digits))return 0;
   if(full.equals(other.full)||!Collections.disjoint(exact,other.exact))return 100;
   if(!digits.equals(other.digits))return 0;
   if(contracted(other)||other.contracted(this))return 85;
   if(words.length>1&&words.length==other.words.length){
    boolean shortWord=false,compatible=true;
    for(int i=0;i<words.length;i++){
     String a=words[i],b=other.words[i];
     if(a.equals(b))continue;
     if(a.length()<=3&&b.startsWith(a)||b.length()<=3&&a.startsWith(b))shortWord=true;
     else if(!typo(a,b))compatible=false;
    }
    if(shortWord&&compatible&&Math.min(full.length(),other.full.length())>=6)return 79;
   }
   if(words.length==other.words.length&&words.length>1&&parts.size()>0
      &&!Collections.disjoint(parts,other.parts)&&new HashSet<>(Arrays.asList(words)).equals(new HashSet<>(Arrays.asList(other.words))))return 89;
   // Reordered multi-word names with one spelling error. Require an exact
   // distinctive token, matching squad and digits, and a strong opponent.
   if(words.length==other.words.length&&words.length>=2&&words.length<=6&&!Collections.disjoint(parts,other.parts)){
    List<String> a=new ArrayList<>(Arrays.asList(words)),b=new ArrayList<>(Arrays.asList(other.words));
    a.removeIf(w->b.remove(w));
    if(a.size()==1&&b.size()==1&&typo(a.get(0),b.get(0)))return 78;
   }
   if(parts.contains(other.full)||other.parts.contains(full)||abbreviation(other)||other.abbreviation(this))return 82;
   if((foreign||other.foreign)&&phonetic.length()>=4&&phonetic.equals(other.phonetic))return 80;
   if(codes.contains(other.full)||other.codes.contains(full))return Math.min(full.length(),other.full.length())<3?55:72;
   if(typo(full,other.full))return 86;
   if(prefixes(other)||other.prefixes(this))return 74;
   if(aligned(other))return 80;
   // A shortened name can itself be misspelled. Require an exact opponent
   // and independent support through the low-score guard in score().
   if(words.length==1&&other.words.length>1&&full.length()>=6)
    for(String word:other.parts)if(typo(full,word))return 68;
   if(other.words.length==1&&words.length>1&&other.full.length()>=6)
    for(String word:parts)if(typo(other.full,word))return 68;
   if(full.length()>=5&&other.full.length()>=5&&Math.min(full.length(),other.full.length())==5
      &&full.charAt(0)==other.full.charAt(0)&&typo("."+full,"."+other.full))return 70;
   for(String value:exact)if(value.length()>=7&&typo(value,other.full))return 81;
   for(String value:other.exact)if(value.length()>=7&&typo(value,full))return 81;
   return 0;
  }
 }
 // Bounded Damerau-Levenshtein, including neighbouring key transpositions.
 static boolean typo(String a,String b){
  int n=a.length(),m=b.length(),limit=Math.min(n,m)>=11?2:1;
  if(Math.min(n,m)<6||Math.max(n,m)>90||Math.abs(n-m)>limit)return false;
  if(a.charAt(0)!=b.charAt(0)&&a.charAt(n-1)!=b.charAt(m-1))return false;
  int[] prev=new int[m+1],older=new int[m+1],next=new int[m+1];
  for(int j=0;j<=m;j++)prev[j]=j;
  for(int i=1;i<=n;i++){
   next[0]=i;int best=i;
   for(int j=1;j<=m;j++){
    int v=Math.min(1+Math.min(next[j-1],prev[j]),prev[j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
    if(i>1&&j>1&&a.charAt(i-1)==b.charAt(j-2)&&a.charAt(i-2)==b.charAt(j-1))v=Math.min(v,older[j-2]+1);
    next[j]=v;best=Math.min(best,v);
   }
   if(best>limit)return false;
   int[] t=older;older=prev;prev=next;next=t;
  }
  return prev[m]<=limit;
 }
 final Side home,away;
 final int leftCount,rightCount;
 MatchNames(String a,String b){this(a,b,Collections.emptySet(),Collections.emptySet());}
 MatchNames(String a,String b,Set<String> left,Set<String> right){
  home=new Side(a,left);away=new Side(b,right);leftCount=left.size();rightCount=right.size();
 }
 void index(Set<String> keys){home.index(keys);away.index(keys);}
 int score(MatchNames other,boolean reversed,boolean corroborated){
  Side a=reversed?other.away:other.home,b=reversed?other.home:other.away;
  int h=home.compare(a);if(h==0)return 0;
  int v=away.compare(b);if(v==0)return 0;
  if(h==100&&v==100)return 200;
  // Generated three-letter codes need both sides and independent context.
  // A two-letter initialism also needs an exactly matched opponent.
  if(h+v<(corroborated?144:172))return 0;
  if(Math.min(h,v)<72&&(!corroborated||Math.max(h,v)<100))return 0;
  if(home.compare(b)+away.compare(a)>=h+v)return 0;
  return h+v;
 }
 // A shortened broadcast label can retain only a common club prefix.
 // Require a full, distinctive opposing team and an unambiguous orientation.
 static boolean truncated(Side shortSide,Side extended){
  if(!shortSide.category.equals(extended.category)||!shortSide.digits.equals(extended.digits)
     ||shortSide.words.length!=1||extended.words.length<2)return false;
  if(extended.words.length==2&&extended.words[0].matches("[a-z]{2,3}")&&
     extended.original.matches("[A-Z]{2,3} .+")&&extended.words[1].equals(shortSide.full)
     &&shortSide.full.length()>=8)return true;
  if(extended.parts.isEmpty())return false;
  String prefix=extended.words[0];
  return prefix.length()>=8&&GENERIC.matcher(prefix).matches()&&
    (shortSide.full.equals(prefix)||shortSide.full.length()>=3&&prefix.startsWith(shortSide.full)
       &&shortSide.original.trim().endsWith("."));
 }
 static boolean anchor(Side a,Side b){
  return a.full.length()>=6&&!a.parts.isEmpty()&&a.full.equals(b.full)&&a.category.equals(b.category);
 }
 static boolean shortenedPair(Side a,Side b,Side x,Side y){
  return anchor(a,x)&&(truncated(b,y)||truncated(y,b))||anchor(b,y)&&(truncated(a,x)||truncated(x,a));
 }
 boolean broadcast(MatchNames other){
  if(direction(other,true)!=0)return true;
  return shortenedPair(home,away,other.home,other.away)!=shortenedPair(home,away,other.away,other.home);
 }
 int direction(MatchNames other,boolean corroborated){
  int direct=score(other,false,corroborated),flipped=score(other,true,corroborated);
  return direct==flipped?0:direct>flipped?direct:-flipped;
 }
}
