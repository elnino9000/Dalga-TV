package app.dalgatv.izle;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;

// A high-bitrate 720p AVC rendition can outrank a more efficient 1080p HEVC
// rendition in bitrate-only mode. Keep the selected camera and audio group.
final class MatchTracks {
 // Retain all supported Full HD and UHD variants in the selected adaptive group.
 static TrackSelectionOverride adaptive(Tracks tracks){
  TrackSelectionOverride peak=highest(tracks);
  for(Tracks.Group group:tracks.getGroups()){
   if(group.getType()!=C.TRACK_TYPE_VIDEO||!group.isAdaptiveSupported())continue;
   if(peak==null?!group.isSelected():!peak.mediaTrackGroup.equals(group.getMediaTrackGroup()))continue;
   java.util.List<Integer> allowed=new java.util.ArrayList<>();
   boolean same=true;
   for(int i=0;i<group.length;i++){
    boolean include=eligible(group,i)&&group.getTrackFormat(i).height<=2160;
    if(include)allowed.add(i);
    if(include!=group.isTrackSelected(i))same=false;
   }
   if(!allowed.isEmpty())return same?null:new TrackSelectionOverride(group.getMediaTrackGroup(),allowed);
  }
  return peak;
 }
 static TrackSelectionOverride highest(Tracks tracks){
  return choose(tracks,true);
 }
 static TrackSelectionOverride choose(Tracks tracks,boolean highest){
  return choose(tracks,highest,1080);
 }
 static TrackSelectionOverride choose(Tracks tracks,boolean highest,int minimum){
  Format current=null,best=null;
  Tracks.Group target=null;
  int index=-1;
  for(Tracks.Group group:tracks.getGroups()){
   if(group.getType()!=C.TRACK_TYPE_VIDEO)continue;
   for(int i=0;i<group.length;i++)if(group.isTrackSelected(i)){
    Format f=group.getTrackFormat(i);
    if((f.roleFlags&C.ROLE_FLAG_TRICK_PLAY)==0){
     current=f;
     if(!highest&&eligible(group,i))return null;
    }
   }
  }
  for(Tracks.Group group:tracks.getGroups()){
   if(group.getType()!=C.TRACK_TYPE_VIDEO)continue;
   for(int i=0;i<group.length;i++){
    if(!eligible(group,i)||group.getTrackFormat(i).height<minimum)continue;
    Format f=group.getTrackFormat(i);
    // Compare codec groups without silently changing the angle or language.
    if(current!=null&&!group.isSelected()&&(current.roleFlags!=f.roleFlags||
        !java.util.Objects.equals(current.language,f.language)||
        !java.util.Objects.equals(current.label,f.label)))continue;
    if(best==null||better(f,best)||(!better(best,f)&&group.isTrackSelected(i))){
     best=f;target=group;index=i;
    }
   }
  }
  if(target==null||target.isTrackSelected(index)&&targetIsSingle(target))return null;
  return new TrackSelectionOverride(target.getMediaTrackGroup(),index);
 }
 private static boolean targetIsSingle(Tracks.Group group){
  int count=0;
  for(int i=0;i<group.length;i++)if(group.isTrackSelected(i))count++;
  return count==1;
 }
 private static boolean eligible(Tracks.Group group,int i){
  Format f=group.getTrackFormat(i);
  return group.isTrackSupported(i)&&LiveGate.fullHd(f.height)&&f.height<=4320&&f.width>=f.height&&
    (f.roleFlags&C.ROLE_FLAG_TRICK_PLAY)==0;
 }
 static boolean better(Format a,Format b){
  if(a.height!=b.height)return a.height>b.height;
  if(a.frameRate!=b.frameRate)return a.frameRate>b.frameRate;
  return a.bitrate>b.bitrate;
 }
}
