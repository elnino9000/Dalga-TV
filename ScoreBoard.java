package app.dalgatv.izle;

import java.util.*;
import java.util.concurrent.*;
import java.io.IOException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

// A valid empty response is distinct from an unreadable or failed request.
final class ScoreBoard {
 static final long PERIOD=45000;
 static String[] plus(String[] base,String[] more){
  String[] all=Arrays.copyOf(base,base.length+more.length);
  System.arraycopy(more,0,all,base.length,more.length);
  return all;
 }
 static final String[] URLS=plus(new String[]{Scout.SCORES,Scout.FLASH,Scout.FOOT,Scout.STATS},LiveResults.URLS);
 static final String[] NAMES=plus(new String[]{"LiveScore","Flashscore","Footlive","SoccerStats247"},LiveResults.NAMES);
 interface Reader { String get(String url)throws Exception; }
 final String[] details=new String[NAMES.length];
 long completedAt;
 void describe(Batch[] batches,boolean done){
  if(done)completedAt=System.currentTimeMillis();
  for(int i=0;i<batches.length;i++){
   Batch b=batches[i];
   details[i]=b==null?(done?"Zaman aşımı":"Bekleniyor…"):b.failure!=null?b.failure:
    b.matches.isEmpty()?"Yanıt geçerli · 0 canlı maç":b.matches.size()+" canlı maç";
  }
 }
 final List<String> errors=new ArrayList<>();
 List<Feeds.Match> rows=new ArrayList<>();
 boolean success;
 final List<String> warnings=new ArrayList<>();
 static final class Batch {
  final int source;
  final List<Feeds.Match> matches;
  final String failure;
  Batch(int source,List<Feeds.Match> matches,String failure){
   this.source=source;this.matches=matches;this.failure=failure;
  }
 }
 static Batch fetch(int i,Reader reader,List<String> leagues){
  String reason="verisi okunamadı";
  for(int attempt=0;attempt<2&&!Thread.currentThread().isInterrupted();attempt++){
   String data;
   try{data=reader.get(URLS[i]);}
   catch(Exception ex){
    if(ex instanceof InterruptedException){Thread.currentThread().interrupt();break;}
    if(ex instanceof java.io.FileNotFoundException||ex instanceof javax.net.ssl.SSLHandshakeException||
       String.valueOf(ex.getMessage()).matches(".*(?:HTTP|code:).*4[0-9]{2}.*")){
     reason="erişim hatası";break;
    }
    reason=ex instanceof java.net.SocketTimeoutException?"zaman aşımı":"bağlantı hatası";
    continue;
   }
   try{return new Batch(i,parse(i,data,leagues),null);}
   catch(Exception ex){reason="stale".equals(ex.getMessage())?"verisi eski":"sayfa veya veri biçimi tanınmadı";if(i!=0)break;}
  }
  return new Batch(i,null,reason);
 }
 static ScoreBoard load(Reader reader,List<String> leagues){
  ExecutorService pool=Executors.newFixedThreadPool(URLS.length);
  try{return load(reader,leagues,pool,11000);}
  finally{pool.shutdownNow();}
 }
 static ScoreBoard load(Reader reader,List<String> leagues,ExecutorService pool,long timeoutMs){
  return load(reader,leagues,pool,timeoutMs,null);
 }
 static ScoreBoard load(Reader reader,List<String> leagues,ExecutorService pool,long timeoutMs,java.util.function.Consumer<ScoreBoard> first){
  ScoreBoard result=new ScoreBoard();
  CompletionService<Batch> completed=new ExecutorCompletionService<>(pool);
  List<Future<Batch>> pending=new ArrayList<>();
  Batch[] batches=new Batch[URLS.length];
  Index early=first==null?null:new Index();
  int published=0;
  long nextPreview=0;
  long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMs);
  try{
   for(int i=0;i<URLS.length;i++){
    final int id=i;
    pending.add(completed.submit(()->fetch(id,reader,leagues)));
   }
   for(int i=0;i<URLS.length;i++){
    // Flush accumulated results while slow providers are still outstanding.
    boolean changed=early!=null&&early.rows.size()>published;
    long now=System.nanoTime();
    if(changed&&(published==0||now>=nextPreview)){
     ScoreBoard snapshot=new ScoreBoard();snapshot.success=true;
     for(Feeds.Match match:early.rows)snapshot.rows.add(match.copy());
     snapshot.rows.sort(Comparator.comparingInt(Competitions::priority));
     published=early.rows.size();nextPreview=now+TimeUnit.MILLISECONDS.toNanos(600);
     snapshot.describe(batches,false);first.accept(snapshot);changed=false;
    }
    long until=changed?Math.min(deadline,nextPreview):deadline;
    Future<Batch> done=completed.poll(Math.max(0,until-System.nanoTime()),TimeUnit.NANOSECONDS);
    if(done==null){
     if(changed&&until<deadline){i--;continue;}
     break;
    }
    try{
     Batch batch=done.get();batches[batch.source]=batch;
     if(early!=null&&batch.matches!=null)
      for(Feeds.Match match:batch.matches)early.add(match.copy());
    }
    catch(ExecutionException ignored){}
   }
  }catch(InterruptedException interrupted){
   Thread.currentThread().interrupt();return result;
  }finally{for(Future<?> f:pending)f.cancel(true);}
  // Completion order must not decide the displayed name, score or guide metadata.
  Index index=new Index();
  for(int i=0;i<batches.length;i++){
   Batch batch=batches[i];
   if(batch==null||batch.failure!=null){
    result.errors.add(NAMES[i]);
    result.warnings.add(NAMES[i]+" "+(batch==null?"zaman aşımı":batch.failure));
    continue;
   }
   result.success=true;
   for(Feeds.Match match:batch.matches)index.add(match);
  }
  result.describe(batches,true);
  result.rows=index.rows;
  result.rows.sort(Comparator.comparingInt(Competitions::priority));
  return result;
 }

 // Index each side separately so fuzzy comparison runs only against plausible opponents.
 static final class Index {
  final List<Feeds.Match> rows=new ArrayList<>();
  final Map<String,Set<Feeds.Match>> clubs=new HashMap<>();
  static String squad(String name){
   String s=TeamNames.squad(name.replaceAll("(?i)\\bwfc\\b","women"));
   if(s.matches("w|women|ladies|kadin|kadın"))return "women";
   return s.equals("ii")?"b":s;
  }
  static List<String> words(String name){
   String s=java.text.Normalizer.normalize(name.toLowerCase(Locale.ROOT).replace('ı','i'),java.text.Normalizer.Form.NFD)
    .replaceAll("\\p{M}","").replaceAll("[^\\p{L}0-9]+"," ")
    .replaceAll("\\bu ?[0-9]{2}\\b"," ").replaceAll("\\butd\\b","united")
    .replaceAll("\\b(?:fc|afc|fk|sk|sc|cf|sv|lfc|wfc|women|ladies|kadin|w|ii|b|kulubu|spor)\\b"," ")
    .replaceAll("(?<=\\p{L}{3})spor\\b","").trim();
   return Arrays.asList(s.split(" +"));
  }
  // Accept a shortened club name only when both sides agree and region or kickoff corroborates it.
  static boolean shortForm(String a,String b){
   List<String> x=words(a),y=words(b);
   if(x.size()>y.size()){List<String> t=x;x=y;y=t;}
   // A provider may include initials before the club name or join separate words.
   if(!y.containsAll(x)){
    String left=String.join("",x),right=String.join("",y);
    if(left.length()>=5&&left.equals(right))return true;
    List<String> coreX=new ArrayList<>(x),coreY=new ArrayList<>(y);
    coreX.removeIf(t->t.matches("[a-z]{1,2}"));
    coreY.removeIf(t->t.matches("[a-z]{1,2}"));
    if(coreX.isEmpty()||coreY.isEmpty())return false;
    String aCore=String.join("",coreX),bCore=String.join("",coreY);
    if(TeamNames.similar(aCore,bCore))return true;
    if(coreX.size()<2||!coreY.containsAll(coreX))return false;
   }
   for(String word:x)if(word.length()>=3&&!word.matches("united|city|club|sporting|town|athletic|[0-9]+"))return true;
   return false;
  }
  void keys(Set<String> keys,String name,Set<String> aliases){
   for(String word:words(name))if(word.length()>=3)keys.add(word);
   keys.add(Feeds.norm(name));keys.add(Feeds.team(name));keys.add(TeamNames.simplified(name));
   keys.add(TeamNames.key(name));keys.addAll(aliases);keys.remove("");
  }
  Set<String> names(Feeds.Match m){
   Set<String> names=new LinkedHashSet<>();
   if(!m.homeCode.isEmpty())names.add(m.homeCode);
   if(!m.awayCode.isEmpty())names.add(m.awayCode);
   keys(names,m.home,m.left);keys(names,m.away,m.right);m.names().index(names);
   return names;
  }
  final Map<String,Set<Feeds.Match>> starts=new HashMap<>();
  static boolean side(String a,Set<String> aa,String b,Set<String> bb,String region){
   return TeamIndex.overlap(a,aa,b,bb);
  }
  final Map<String,Set<Feeds.Match>> ids=new HashMap<>();
  void registerTime(Feeds.Match m){
   if(!m.eventId.isEmpty())ids.computeIfAbsent(m.eventId,k->new LinkedHashSet<>()).add(m);
   if(m.start>0)starts.computeIfAbsent(Scout.countryKey(m.country)+"/"+(m.start/600000),k->new LinkedHashSet<>()).add(m);
  }
  void register(Feeds.Match m){
   registerTime(m);
   for(String key:names(m))clubs.computeIfAbsent(key,k->new LinkedHashSet<>()).add(m);
  }
  // Bind new localized spellings to the matched event before retrying other
  // catalog rows. Only strong evidence may teach a new spelling.
  void learn(List<Feeds.Match> guides){
   for(int pass=0;pass<2;pass++){
    boolean changed=false;
    for(Feeds.Match g:guides){
     if(!"Futbol".equals(g.sport))continue;
     Feeds.Match m=guide(g);if(m==null)continue;
     boolean id=!m.eventId.isEmpty()&&m.eventId.equals(g.eventId);
     int score=m.names().score(g.names(),reverse,true);
     if(!id&&score<200&&(score<178||m.start==0||g.start==0))continue;
     int before=m.left.size()+m.right.size();
     m.alias(reverse?g.away:g.home,reverse?g.home:g.away);
     m.left.addAll(reverse?g.right:g.left);m.right.addAll(reverse?g.left:g.right);
     if(before!=m.left.size()+m.right.size()){register(m);changed=true;}
    }
    if(!changed)break;
   }
  }
  Feeds.Match guide(Feeds.Match m){
   return find(m,names(m),true);
  }
  // An exact opponent anchors a shortened or slightly damaged name.
  // Keep squad markers, numbers and collision checks in find().
  static boolean fragment(MatchNames.Side a,MatchNames.Side b){
   if(!a.digits.equals(b.digits))return false;
   for(String x:a.parts)for(String y:b.parts){
    if(x.length()<6||y.length()<6)continue;
    if(x.equals(y))return true;
    if(Math.min(x.length(),y.length())>=8&&MatchNames.typo(x,y))return true;
   }
   return false;
  }
  boolean reverse;
  private Feeds.Match find(Feeds.Match m,Set<String> names,boolean guide){
   Set<Feeds.Match> possible=new LinkedHashSet<>();
   for(String key:names){Set<Feeds.Match> matches=clubs.get(key);if(matches!=null)possible.addAll(matches);}
   Feeds.Match found=null;reverse=false;int best=0;
   String region=Scout.countryKey(m.country);
   if(guide&&region.isEmpty())region=Scout.countryKey(Competitions.region(m));
   if(!m.eventId.isEmpty())possible.addAll(ids.getOrDefault(m.eventId,Collections.emptySet()));
   if(m.start>0&&!region.isEmpty())for(long bucket=m.start/600000-1;bucket<=m.start/600000+1;bucket++)
    possible.addAll(starts.getOrDefault(region+"/"+bucket,Collections.emptySet()));
   for(Feeds.Match old:possible){
    if(!m.eventId.isEmpty()&&!old.eventId.isEmpty()&&!m.eventId.equals(old.eventId))continue;
    boolean timed=m.start>0&&old.start>0;
    if(timed&&Math.abs(m.start-old.start)>600000)continue;
    String other=Scout.countryKey(old.country);
    if(guide&&other.isEmpty())other=Scout.countryKey(Competitions.region(old));
    boolean sameRegion=!region.isEmpty()&&region.equals(other);
    for(int direction=0;direction<2;direction++){
     boolean flip=direction==1;
     if(flip&&!timed&&!sameRegion)continue;
     String a=flip?m.away:m.home,b=flip?m.home:m.away;
     // A provider code may omit the reserve marker. Require both supplied
     // codes, identical competition and kickoff. Never infer a reserve alias.
     boolean coded=timed&&sameRegion&&old.start==m.start&&old.league!=null&&m.league!=null
        &&!old.homeCode.isEmpty()&&!old.awayCode.isEmpty()&&!old.homeCode.equals(old.awayCode)
        &&old.homeCode.equals(Feeds.norm(a))&&old.awayCode.equals(Feeds.norm(b))
        &&!Feeds.norm(m.league).isEmpty()&&Feeds.norm(old.league).equals(Feeds.norm(m.league));
     // A compressed pair is usable only at the same kick-off in the same
     // competition. Collisions tie below exact matches, never teach aliases.
     MatchNames.Side qh=flip?m.names().away:m.names().home,qa=flip?m.names().home:m.names().away;
     if(guide&&timed&&sameRegion&&old.start==m.start&&old.league!=null&&m.league!=null
        &&!Feeds.norm(old.league).isEmpty()&&Feeds.norm(old.league).equals(Feeds.norm(m.league))
        &&old.names().home.contextual(qh)&&old.names().away.contextual(qa)
        &&(!old.names().home.full.equals(qh.full)||!old.names().away.full.equals(qa.full))){
      int compactRank=145;
      if(compactRank>best){found=old;reverse=flip;best=compactRank;}
      else if(compactRank==best&&found!=old)found=null;
     }
     if(coded){
      int codeRank=205;
      if(codeRank>best){found=old;reverse=flip;best=codeRank;}
      else if(codeRank==best)found=null;
      continue;
     }
     if(!old.names().home.category.equals((flip?m.names().away:m.names().home).category)
        ||!old.names().away.category.equals((flip?m.names().home:m.names().away).category))continue;
     MatchNames.Side homeSide=flip?m.names().away:m.names().home,awaySide=flip?m.names().home:m.names().away;
     if(!old.names().home.digits.isEmpty()&&!homeSide.digits.isEmpty()&&!old.names().home.digits.equals(homeSide.digits)
        ||!old.names().away.digits.isEmpty()&&!awaySide.digits.isEmpty()&&!old.names().away.digits.equals(awaySide.digits))continue;
     boolean left=side(old.home,old.left,a,flip?m.right:m.left,region);
     boolean right=side(old.away,old.right,b,flip?m.left:m.right,region);
     int rank=left&&right?4:0;
     if(rank==0&&(timed||sameRegion)&&(guide||Collections.disjoint(old.evidence,m.evidence))){
      boolean homeMatch=left||shortForm(old.home,a);
      boolean awayMatch=right||shortForm(old.away,b);
      if(homeMatch&&awayMatch)rank=2;
      else if(homeMatch&&(old.names().away.contracted(awaySide)||awaySide.contracted(old.names().away))
        ||awayMatch&&(old.names().home.contracted(homeSide)||homeSide.contracted(old.names().home)))rank=2;
      else if(left&&(Scout.typo(old.away,b)||TeamNames.abbreviated(old.away,b,timed))
           ||right&&(Scout.typo(old.home,a)||TeamNames.abbreviated(old.home,a,timed)))rank=2;
     }
     if(rank==0&&guide&&timed&&sameRegion&&Math.abs(m.start-old.start)<=120000
       &&Feeds.norm(a).length()>=7&&Feeds.norm(b).length()>=7
       &&Scout.typo(old.home,a)&&Scout.typo(old.away,b))rank=1;
     boolean identified=!m.eventId.isEmpty()&&m.eventId.equals(old.eventId);
     int strength=old.names().score(m.names(),flip,timed||sameRegion);
     if(rank==0&&strength!=0&&(guide||Collections.disjoint(old.evidence,m.evidence)))rank=1;
     if(rank==0&&(guide||Collections.disjoint(old.evidence,m.evidence))
       &&(left&&fragment(old.names().away,awaySide)||right&&fragment(old.names().home,homeSide)))rank=1;
     if(rank==0&&!identified)continue;
     if(!region.isEmpty()&&!other.isEmpty()&&!sameRegion&&!identified&&rank<4)continue;
     rank=Math.max(rank*40,strength);
     if(identified)rank+=300;
     if(!flip&&identified)rank++;
     if(rank>best){best=rank;found=old;reverse=flip;}
     else if(rank==best&&(old!=found||flip!=reverse))found=null;
    }
   }
   return found;
  }
  // Supplementary tickers may teach names only after resolving a unique
  // existing pair. Never let an extra page manufacture a live fixture.
  void confirm(List<Feeds.Match> observations){
   for(int pass=0;pass<2;pass++){
    boolean changed=false;
    for(Feeds.Match m:observations){
     Feeds.Match hit=guide(m);
     if(hit==null||!Collections.disjoint(hit.evidence,m.evidence))continue;
     MatchNames n=hit.names(),q=m.names();
     if(!n.home.category.equals((reverse?q.away:q.home).category)||
        !n.away.category.equals((reverse?q.home:q.away).category))continue;
     int strength=n.score(q,reverse,true);
     if(strength<172&&!(m.start>0&&hit.start>0&&strength>=144))continue;
     hit.alias(reverse?m.away:m.home,reverse?m.home:m.away);
     hit.left.addAll(reverse?m.right:m.left);hit.right.addAll(reverse?m.left:m.right);
     hit.evidence.addAll(m.evidence);
     register(hit);changed=true;
    }
    if(!changed)break;
   }
  }
  void add(Feeds.Match m){
   Set<String> names=names(m);
   Feeds.Match found=find(m,names,false);
   if(found==null){found=m;rows.add(m);}
   else{
    found.evidence.addAll(m.evidence);
    if(found.eventId.isEmpty())found.eventId=m.eventId;
    if(found.names().home.category.equals((reverse?m.names().away:m.names().home).category)
       &&found.names().away.category.equals((reverse?m.names().home:m.names().away).category))
     found.alias(reverse?m.away:m.home,reverse?m.home:m.away);
    found.left.addAll(reverse?m.right:m.left);found.right.addAll(reverse?m.left:m.right);
    found.stations.putAll(m.stations);
    if(found.start==0)found.start=m.start;
    if(found.country.isEmpty())found.country=m.country;
    if(found.time==null||found.time.isEmpty()||found.time.matches("1H|2H|LIVE"))found.time=m.time;
    if(!reverse&&found.score.replace(":","").trim().isEmpty())found.score=m.score;
   }
   registerTime(found);
   for(String key:names)clubs.computeIfAbsent(key,k->new LinkedHashSet<>()).add(found);
  }
 }
 static List<Feeds.Match> parse(int i,String data,List<String> leagues)throws Exception{
  long now=System.currentTimeMillis();
  List<Feeds.Match> rows=new ArrayList<>();
  if(i>=4)return new LiveResults(i-4,now).parse(data);
  if(i==0)rows=Feeds.live(data,leagues);
  else{
   Document page=Jsoup.parse(data);
   String container=i==1?"#score-data":i==2?".feedGame, .compTitle":".league-header__country, .match-row, .match-row--live";
   String live=i==1?"#score-data span.live, #score-data a.live":i==2?".feedGame[data-status~=^(1T|2T|HT|ET|1ET|2ET|LIVE|1H|2H)$]":".match-row--live";
   if(page.select(container).isEmpty())throw new IOException();
   if(i==1&&page.select("#score-data a[href^=/match/], #score-data .live").isEmpty()
      &&!page.select("#score-data").text().matches("(?is).*no (live )?(games|matches|events).*"))throw new IOException();
   if(i==2&&page.select(".feedGame[data-status]").isEmpty())throw new IOException();
   if(i==3&&page.select(".match-row, .match-row--live").isEmpty())throw new IOException();
   if(i==1)Scout.flash(rows,page,false,true);
   else if(i==2)Scout.foot(rows,page,now,false,true);
   else Scout.stats(rows,page,false,true);
   if(rows.isEmpty()&&!page.select(live).isEmpty())throw new IOException();
   if(i==2&&rows.isEmpty())for(org.jsoup.nodes.Element e:page.select(".feedGame[data-status]"))
    if(!Feeds.phase(e.attr("data-status")).isEmpty())throw new IOException();
  }
  rows.removeIf(m->!m.live(now)||m.home.trim().isEmpty()||m.away.trim().isEmpty());
  return rows;
 }
 String message(boolean offline){
  if(!success)return offline?"İnternet bağlantısı yok":"Canlı maç verisi alınamadı";
  return rows.isEmpty()?"Şu an canlı maç yok":"";
 }
 static String key(Feeds.Match m){
  return Feeds.norm(m.home)+"|"+Feeds.norm(m.away)+"|"+Feeds.norm(m.league);
 }
 static String minute(Feeds.Match m){
  String time=m.time==null?"":m.time.trim();
  String phase=Feeds.phase(time);
  if(phase.equals("HT"))return "Devre arası";
  if(!phase.isEmpty())return phase;
  if(time.matches("[0-9]+([+][0-9]+)?"))return time+"′";
  return time;
 }
}
