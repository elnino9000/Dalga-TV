package app.dalgatv.izle;

import com.github.tomakehurst.wiremock.WireMockServer;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class TransportTest {
 @Test public void badOrSlowResponseDoesNotPoisonNextRequest() throws Exception {
  WireMockServer server=new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort());
  server.start();
  try{
   String url="http://127.0.0.1:"+server.port();
   server.stubFor(get("/offline").willReturn(aResponse().withStatus(503)));
   server.stubFor(get("/slow").willReturn(ok("late").withFixedDelay(800)));
   server.stubFor(get("/backup").willReturn(ok("ready")));
   assertThrows(java.io.IOException.class,()->Feeds.quick(url+"/offline"));
   assertThrows(java.net.SocketTimeoutException.class,()->Feeds.readPage(url+"/slow",2000,100));
   assertEquals("ready",Feeds.quick(url+"/backup"));
  }finally{server.stop();}
 }
}
