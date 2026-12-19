package app.dalgatv.izle;

import java.util.*;
import java.io.IOException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

// A valid empty response is distinct from an unreadable or failed request.
final class ScoreBoard {
 static final long PERIOD=45000;
 static final String[] URLS={Scout.SCORES,Scout.FLASH,Scout.FOOT,Scout.STATS};
 static final String[] NAMES={"LiveScore","Flashscore","Footlive","SoccerStats247"};
 interface Reader { String get(String url)throws Exception; }
 final List<String> errors=new ArrayList<>();
 List<Feeds.Match> rows=new ArrayList<>();
 boolean success;
 static ScoreBoard load(Reader reader,List<String> leagues){
  ScoreBoard result=new ScoreBoard();
  for(int i=0;i<URLS.length;i++){
   if(Thread.currentThread().isInterrupted())break;
   try{
    List<Feeds.Match> rows=parse(i,reader.get(URLS[i]),leagues);
    result.success=true;
    if(rows.isEmpty())continue;
    rows.sort(Comparator.comparingInt(Competitions::priority));
    result.rows=rows;
    break;
   }catch(Exception failure){result.errors.add(NAMES[i]);}
  }
  return result;
 }
 static List<Feeds.Match> parse(int i,String data,List<String> leagues)throws Exception{
  long now=System.currentTimeMillis();
  List<Feeds.Match> rows=new ArrayList<>();
  if(i==0)rows=Feeds.live(data,leagues);
  else{
   Document page=Jsoup.parse(data);
   String container=i==1?"#score-data":i==2?".feedGame, .compTitle":".league-header__country, .match-row";
   String live=i==1?"#score-data span.live, #score-data a.live":i==2?".feedGame[data-status~=^(1T|2T|HT|ET|1ET|2ET|LIVE|1H|2H)$]":".match-row--live";
   if(page.select(container).isEmpty())throw new IOException();
   if(i==1)Scout.flash(rows,data);
   else if(i==2)Scout.foot(rows,data,now);
   else Scout.stats(rows,data);
   if(rows.isEmpty()&&!page.select(live).isEmpty())throw new IOException();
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
  if(time.equalsIgnoreCase("HT"))return "Devre arası";
  if(time.matches("[0-9]+([+][0-9]+)?"))return time+"′";
  return time;
 }
}
