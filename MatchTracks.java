package app.dalgatv.izle;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;

// A high-bitrate 720p AVC rendition can outrank a more efficient 1080p HEVC
// rendition in bitrate-only mode. Keep the selected camera and audio group.
final class MatchTracks {
 static TrackSelectionOverride highest(Tracks tracks){
  return choose(tracks,true);
 }
 static TrackSelectionOverride choose(Tracks tracks,boolean highest){
  TrackSelectionOverride fallback=null;
  Format bestFormat=null;
  for(Tracks.Group group:tracks.getGroups()){
   if(group.getType()!=C.TRACK_TYPE_VIDEO)continue;
   int best=-1;boolean selectedHd=false;
   for(int i=0;i<group.length;i++){
    Format f=group.getTrackFormat(i);
    if(!group.isTrackSupported(i)||f.height<1080||f.height>4320||f.width<f.height)continue;
    if(group.isTrackSelected(i))selectedHd=true;
    if(best<0||better(f,group.getTrackFormat(best)))best=i;
   }
   if(best<0)continue;
   if(group.isSelected()){
    if(!highest&&selectedHd||group.isTrackSelected(best))return null;
    return new TrackSelectionOverride(group.getMediaTrackGroup(),best);
   }
   // A separate codec group may be the only one with a supported HD track.
   if(bestFormat==null||better(group.getTrackFormat(best),bestFormat)){
    bestFormat=group.getTrackFormat(best);
    fallback=new TrackSelectionOverride(group.getMediaTrackGroup(),best);
   }
  }
  return fallback;
 }
 static boolean better(Format a,Format b){
  if(a.height!=b.height)return a.height>b.height;
  if(a.frameRate!=b.frameRate)return a.frameRate>b.frameRate;
  return a.bitrate>b.bitrate;
 }
}
