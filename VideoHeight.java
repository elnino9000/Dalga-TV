package app.dalgatv.izle;

import androidx.media3.container.NalUnitUtil;

final class VideoHeight {
 // Estimate cadence from one video PID, preferring decode timestamps for reordered frames.
 static float fps(byte[] data){
  if(data==null)return 0;
  long[] times=new long[40];
  int count=0,pid=-1,mode=0;
  for(int o=0;o+188<=data.length&&count<times.length;o+=188){
   if(data[o]!=0x47)return 0;
   if((data[o+1]&0xc0)!=0x40||(data[o+3]&0xd0)!=0x10)continue;
   int id=((data[o+1]&31)<<8)|(data[o+2]&255);
   int p=o+4;
   if((data[o+3]&32)!=0)p+=1+(data[p]&255);
   if(p+14>o+188||data[p]!=0||data[p+1]!=0||data[p+2]!=1||(data[p+3]&0xf0)!=0xe0)continue;
   int flags=data[p+7]&0xc0;
   if(flags<128||pid>=0&&(pid!=id||mode!=flags))continue;
   int bytes=flags==192?10:5;
   if((data[p+8]&255)<bytes||p+9+bytes>o+188)continue;
   p+=bytes+4;
   if((data[p]&data[p+2]&data[p+4]&1)==0)continue;
   pid=id;mode=flags;
   times[count++]=((long)(data[p]&14)<<29)|((long)(data[p+1]&255)<<22)|
    ((long)(data[p+2]&254)<<14)|((data[p+3]&255)<<7)|((data[p+4]&254)>>1);
  }
  if(count<5)return 0;
  java.util.Arrays.sort(times,0,count);
  long[] delta=new long[count-1];
  for(int i=1;i<count;i++)delta[i-1]=times[i]-times[i-1];
  java.util.Arrays.sort(delta);
  long ticks=delta[delta.length/2];
  if(ticks<750||ticks>9000)return 0;
  int reliable=0;
  for(long d:delta)if(Math.abs(d-ticks)<=2)reliable++;
  return reliable*4>=delta.length*3?90000f/ticks:0;
 }
 // Collect one video PID's elementary stream, omitting MPEG-TS, adaptation and PES headers.
 static int read(byte[] data){
  if(data==null)return 0;
  if(data.length>=8&&data[0]!=0x47)return Feeds.fragmentedHeight(data);
  int pid=-1,length=0;
  byte[] es=new byte[data.length];
  for(int offset=0;offset+188<=data.length;offset+=188){
   if(data[offset]!=0x47)return 0;
   if((data[offset+1]&0x80)!=0||(data[offset+3]&0xd0)!=0x10)continue;
   int current=((data[offset+1]&31)<<8)|(data[offset+2]&255);
   int p=offset+4;
   if((data[offset+3]&0x20)!=0)p+=1+(data[p]&255);
   if((data[offset+1]&0x40)!=0){
    if(p+9>offset+188||data[p]!=0||data[p+1]!=0||data[p+2]!=1||(data[p+3]&0xf0)!=0xe0)continue;
    if(pid<0)pid=current;
    p+=9+(data[p+8]&255);
   }
   if(current!=pid||p>=offset+188)continue;
   int count=offset+188-p;
   System.arraycopy(data,p,es,length,count);length+=count;
  }
  for(int i=0;i+8<length;i++){
   if(es[i]!=0||es[i+1]!=0||es[i+2]!=1)continue;
   if((es[i+3]&255)==66&&(es[i+4]&255)==1){
    try{
     NalUnitUtil.H265SpsData hevc=NalUnitUtil.parseH265SpsNalUnit(es,i+3,length,null);
     if(hevc.width>0&&hevc.width<=8192&&hevc.height>=120&&hevc.height<=4320)return hevc.height;
    }catch(RuntimeException malformed){continue;}
   }
   if((es[i+3]&31)!=7)continue;
   try{
    NalUnitUtil.SpsData sps=NalUnitUtil.parseSpsNalUnit(es,i+3,length);
    if(sps.width>0&&sps.width<=8192&&sps.height>=120&&sps.height<=4320)return sps.height;
   }catch(RuntimeException malformed){continue;}
  }
  return 0;
 }
}
