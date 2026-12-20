package app.dalgatv.izle;

import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.regex.*;

// Convert at the source boundary. Neither the device zone nor the club's
// country determines the local time used by a broadcaster.
final class Kickoff {
 static final long[] UNKNOWN={0}, INVALID={};
 static ZoneId zone(String tag){
  String name=tag.trim();
  String z=name.toUpperCase(Locale.ROOT).replace(" ","");
  switch(z){
   case "Z":case "GMT":case "UTC":return ZoneOffset.UTC;
   case "WIB":return ZoneId.of("Asia/Jakarta");
   case "WITA":return ZoneId.of("Asia/Makassar");
   case "WIT":return ZoneId.of("Asia/Jayapura");
   case "TRT":return ZoneId.of("Europe/Istanbul");
   case "MSK":return ZoneId.of("Europe/Moscow");
   case "CET":return ZoneOffset.ofHours(1);
   case "CEST":case "EET":return ZoneOffset.ofHours(2);
   case "EEST":return ZoneOffset.ofHours(3);
   default:
    if(name.contains("/"))return ZoneId.of(name);
    String offset=z.replaceFirst("^(?:UTC|GMT)","");
    if(!offset.matches("[+-][0-9]{1,2}(?::?[0-9]{2})?"))throw new DateTimeException("Unknown zone");
    if(offset.matches("[+-][0-9]:[0-9]{2}"))offset=offset.substring(0,1)+"0"+offset.substring(1);
    return ZoneOffset.of(offset);
  }
 }
 static long[] local(LocalDateTime date,ZoneId zone){
  List<ZoneOffset> offsets=zone.getRules().getValidOffsets(date);
  long[] times=new long[offsets.size()];
  for(int i=0;i<times.length;i++)times[i]=date.toInstant(offsets.get(i)).toEpochMilli();
  return times; // daylight-saving gaps have zero candidates, overlaps two
 }
 static final DateTimeFormatter CLOCK=new DateTimeFormatterBuilder().parseCaseInsensitive()
    .appendPattern("H:mm[:ss]").toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT);
 static final DateTimeFormatter AMPM=DateTimeFormatter.ofPattern("h:mm a",Locale.US).withResolverStyle(ResolverStyle.STRICT);
 static LocalTime clock(String text){
  String s=text.trim().toUpperCase(Locale.US).replace('.',':').replaceAll(" *([AP]M)$"," $1");
  return LocalTime.parse(s,s.endsWith("M")?AMPM:CLOCK);
 }
 static long[] parse(String stamp,String displayed,String fallback){
  String raw=stamp.trim().replaceFirst("^(.{10}) +","$1T").replaceFirst(" +(?=[+-][0-9])","");
  try{
   if(raw.matches("[0-9]{10}|[0-9]{13}"))return new long[]{Long.parseLong(raw)*(raw.length()==10?1000L:1L)};
   if(raw.isEmpty())return UNKNOWN;
   if(raw.matches("[0-9]{14}")){
    LocalDateTime time=LocalDateTime.parse(raw,DateTimeFormatter.ofPattern("uuuuMMddHHmmss",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT));
    return local(time,zone(fallback));
   }
   if(raw.matches(".*T.*(?:[Zz]|[+-][0-9]{2}:?[0-9]{2})$")){
    raw=raw.replaceFirst("([+-][0-9]{2})([0-9]{2})$","$1:$2");
    return new long[]{OffsetDateTime.parse(raw).toInstant().toEpochMilli()};
   }
   LocalDate day=LocalDate.parse(raw.substring(0,10));
   String hour=displayed.trim();
   if(hour.isEmpty()&&raw.length()>11)hour=raw.substring(11);
   if(hour.isEmpty())return UNKNOWN;
   Matcher zoneSuffix=Pattern.compile("(?i)^(.+?)\\s*((?:UTC|GMT)?[+-][0-9:]+|UTC|GMT|Z|CEST|CET|EEST|EET|TRT|MSK|WIB)$").matcher(hour);
   if(zoneSuffix.matches()){fallback=zoneSuffix.group(2);hour=zoneSuffix.group(1);}
   return local(day.atTime(clock(hour)),zone(fallback));
  }catch(DateTimeException|IndexOutOfBoundsException|NumberFormatException bad){return INVALID;}
 }
 static String guideZone(String[] spec){
  if(spec.length>2&&!spec[2].isEmpty())return spec[2];
  switch(spec[1]){
   case "Mexico":return "America/Mexico_City";
   case "Chile":return "America/Santiago";
   case "Colombia":return "America/Bogota";
   case "Peru":return "America/Lima";
   case "Denmark":return "Europe/Copenhagen";
   case "Sweden":return "Europe/Stockholm";
   case "Norway":return "Europe/Oslo";
   case "UK":return "Europe/London";
   case "Spain":return "Europe/Madrid";
   default:return "";
  }
 }
 static boolean matches(long[] times,long start){
  for(long t:times)if(start==0||t==0||Math.abs(start-t)<=600000)return true;
  return false;
 }
}
