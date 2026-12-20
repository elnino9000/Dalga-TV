package app.dalgatv.izle;

public class QualityCheck {
 public static void main(String[] args)throws Exception{
  if(Quality.sampledHeight(new byte[1024])!=0)throw new AssertionError("Non-video accepted");
  for(String type:new String[]{"mpegts","mp4"})for(int height:new int[]{720,1080,1440}){
   int width=height*16/9;
   Process p=new ProcessBuilder("ffmpeg","-v","error","-f","lavfi","-i",
     "color=size="+width+"x"+height+":rate=25","-frames:v","5","-c:v","libx264",
     "-threads","1","-preset","ultrafast","-movflags","frag_keyframe+empty_moov","-f",type,"pipe:1")
     .redirectError(ProcessBuilder.Redirect.INHERIT).start();
   byte[] ts=p.getInputStream().readAllBytes();
   if(p.waitFor()!=0||Quality.sampledHeight(ts)!=height)throw new AssertionError("Expected "+height);
  }
  System.out.println("Server video size checks passed");
 }
}
