package app.dalgatv.izle;

public class QualityCheck {
 public static void main(String[] args)throws Exception{
  java.util.List<String> queue=new java.util.ArrayList<>(),started=new java.util.ArrayList<>();
  for(int i=0;i<350;i++)queue.add("url"+i);
  java.util.Map<String,Integer> results=Quality.measure(queue,java.util.Map.of(),
    java.util.concurrent.Executors.newSingleThreadExecutor(),url->{
     int height=started.contains(url)?1080:0;started.add(url);return height;
    },System.nanoTime()+5000000000L);
  if(!started.subList(0,350).equals(queue)||results.size()!=350||results.containsValue(0))
   throw new AssertionError("Retry blocked a new player");
  int best=Quality.best(java.util.List.of("bad","720","1080","1440","2160"),Integer::parseInt);
  if(Quality.best(java.util.List.of("2160","4320"),Integer::parseInt)!=4320)throw new AssertionError("8K after UHD");
  if(best!=2160)throw new AssertionError("Missed late UHD");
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
