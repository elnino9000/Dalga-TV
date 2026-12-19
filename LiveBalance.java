package app.dalgatv.izle;

// All times in milliseconds. Use the moving media window rather than the wall
// clock: upstream programme timestamps can differ from the handset by minutes.
final class LiveBalance {
 static final long TARGET=12000, MIN=10000, MAX=15000;
 static final long NONE=-1, DEFAULT=-2;
 private long lastJump=-60000,lastStall=-60000;
 private boolean recovering;
 void reset(){lastJump=lastStall=-60000;recovering=false;}
 boolean stall(long now){
  if(now-lastJump<2500)return false; // skip the buffer caused by our own seek
  recovering=true;
  boolean repeated=now-lastStall<=45000;
  lastStall=now;
  return repeated;
 }
 long position(long now,long duration,long position,boolean seekable){
  if(now-lastJump<10000)return NONE;
  boolean afterStall=recovering;
  recovering=false;
  long lag=duration-position;
  if(duration<=0||position<0||!seekable){
   if(!afterStall)return NONE;
   if(duration>0&&position>=0&&lag<=MAX)return NONE;
   lastJump=now;return DEFAULT;
  }
  // Leave a margin for segment boundaries in normal playback. After a
  // network interruption skip the obsolete portion as soon as it is playable.
  if(lag<=(afterStall?MAX:MAX+2000))return NONE;
  lastJump=now;
  return duration-TARGET;
 }
}
