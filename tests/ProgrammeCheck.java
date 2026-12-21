package app.dalgatv.izle;
import java.util.*;

public class ProgrammeCheck {
 public static void main(String[] args){
  long now=10000000;
  Directory channels=new Directory();
  channels.add("Coast Sports 01 HD","fr","","https://test.example/coast.m3u8");
  channels.add("Coast Sports 2","fr","","https://test.example/two.m3u8");
  channels.add("Coast Sports 1 UHD","fr","","https://test.example/uhd.m3u8");
  Feeds.Match fixture=new Feeds.Match();
  fixture.stations.put("Coast Sport 1","");
  if(!new World.RegionalIndex(channels).find(fixture).keySet().equals(Set.of("https://test.example/coast.m3u8")))throw new AssertionError("unique regional");
  channels.add("Coast Sports 01 HD","de","","https://test.example/german.m3u8");
  World.RegionalIndex regional=new World.RegionalIndex(channels);
  if(!regional.find(fixture).isEmpty())throw new AssertionError("market ambiguous");
  fixture.stations.clear();fixture.stations.put("Coast Sport 1 · Germany","");
  if(!regional.find(fixture).keySet().equals(Set.of("https://test.example/german.m3u8")))throw new AssertionError("wrong market");
  org.json.JSONArray slots=new org.json.JSONArray();
  for(int i=0;i<901;i++)slots.put(new org.json.JSONArray().put(now-5400000).put(now+60000)
    .put("Sport "+i).put("Spain").put("Coast vs Harbour").put("sports"+i+".es"));
  slots.put(new org.json.JSONArray().put(now-5400000).put(now).put("Ended").put("Spain").put("Coast vs Harbour").put("ended.es"));
  if(World.prepare(slots,now).length()!=901)throw new AssertionError("active second-half programme dropped");
  Directory d=new Directory();
  for(String id:List.of("Sports2.tr@HD","Sports2.fr","Sports2.tr@West","Sports1.tr","Sports2+.tr","Sports2UHD.tr"))
   d.parse("#EXTINF:-1 tvg-id=\""+id+"\",Test\nhttps://test.example/"+id.replace('@','-')+".m3u8");
  World.ProgrammeIndex index=new World.ProgrammeIndex(d);
  Feeds.Match game=new Feeds.Match();
  game.airIds.put("s.ports.2.hd.tr",500L);
  if(!index.find(game,499).keySet().equals(Set.of("https://test.example/Sports2.tr-HD.m3u8")))
   throw new AssertionError("channel, region or edition mismatch");
  if(!index.find(game,500).isEmpty())throw new AssertionError("expired");
  d.parse("#EXTINF:-1 tvg-id=\"Sports.2.tr\",Other\nhttps://test.example/other.m3u8");
  if(!new World.ProgrammeIndex(d).find(game,499).isEmpty())throw new AssertionError("ambiguous ID");
  game.airIds.clear();game.airIds.put("sports.2.tr",500L);
  if(!new World.ProgrammeIndex(d).find(game,499).keySet().equals(Set.of("https://test.example/other.m3u8")))
   throw new AssertionError("exact ID");
  System.out.println("Programme identity checks passed");
 }
}
