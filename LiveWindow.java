package app.dalgatv.izle;

import java.net.URI;
import java.util.*;

// Two segments ahead, only for a single-rendition, unencrypted fMP4 broadcast.
final class LiveWindow {
 static final int AHEAD=2;
 static List<String> parse(String base,String playlist){
  List<String> parts=new ArrayList<>();
  if(!playlist.startsWith("#EXTM3U")||!playlist.contains("#EXT-X-MAP:")||
     !playlist.contains("#EXT-X-MEDIA-SEQUENCE:")||playlist.contains("#EXT-X-ENDLIST")||
     playlist.contains("#EXT-X-KEY:")||playlist.contains("#EXT-X-BYTERANGE")||
     playlist.contains("#EXT-X-DISCONTINUITY")||playlist.contains("#EXT-X-STREAM-INF"))return parts;
  try{
   URI root=URI.create(base);
   if(!Feeds.validSport(base.replace(".fmp4.m3u8",".m3u8"))||!"http".equals(root.getScheme()))return parts;
   boolean pending=false;
   for(String line:playlist.split("\\r?\\n")){
    line=line.trim();
    if(line.startsWith("#EXTINF:"))pending=true;
    if(line.isEmpty()||line.startsWith("#"))continue;
    URI child=root.resolve(line);
    if(!pending||!root.getScheme().equals(child.getScheme())||!root.getAuthority().equals(child.getAuthority())||
       child.getFragment()!=null||child.getQuery()!=null||!child.getPath().endsWith(".fmp4")||parts.size()>=60)return Collections.emptyList();
    parts.add(child.toString());pending=false;
   }
  }catch(IllegalArgumentException bad){return Collections.emptyList();}
  return parts;
 }
 static List<String> after(List<String> parts,String current){
  int i=parts.indexOf(current);
  if(i<0)return Collections.emptyList();
  return parts.subList(i+1,Math.min(parts.size(),i+1+AHEAD));
 }
}
