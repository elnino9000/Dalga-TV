package app.dalgatv.izle;

import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import androidx.media3.datasource.*;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class HttpMediaTest {
 @Test public void readPlaintextPlaylistWithOptions() throws Exception{
  InetAddress loop=InetAddress.getByName("127.0.0.1");
  try(ServerSocket server=new ServerSocket(0,1,loop)){
   server.setSoTimeout(5000);
   String url="http://127.0.0.1:"+server.getLocalPort()+"/sample.m3u8";
   String body="#EXTM3U\n#EXTINF:5,\nchunk.ts\n";
   FutureTask<String> test=new FutureTask<>(()->{
    try(Socket client=server.accept()){
     client.setSoTimeout(5000);
     BufferedReader input=new BufferedReader(new InputStreamReader(client.getInputStream(),StandardCharsets.US_ASCII));
     StringBuilder request=new StringBuilder();
     for(String line;(line=input.readLine())!=null&&!line.isEmpty();)request.append(line).append('\n');
     client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.apple.mpegurl\r\nContent-Length: "+body.length()+"\r\nConnection: close\r\n\r\n"+body).getBytes(StandardCharsets.US_ASCII));
     return request.toString().toLowerCase(Locale.ROOT);
    }
   });
   new Thread(test).start();
   StreamOptions.install(Feeds.playlist("#EXTINF:-1,Test\n#EXTVLCOPT:http-user-agent=LydiaTest\n"+url+"|Referer=https%3A%2F%2Ftest.example%2F"));
   DataSource source=MediaInput.http(url).createDataSource();
   try{
    source.open(new DataSpec(Uri.parse(url)));
    assertEquals(body,new String(DataSourceUtil.readToEnd(source),StandardCharsets.US_ASCII));
    String req=test.get(6,TimeUnit.SECONDS);
    assertTrue(req.contains("user-agent: lydiatest"));
    assertTrue(req.contains("referer: https://test.example/"));
   }finally{source.close();StreamOptions.install(Collections.emptyList());}
  }
 }
}
