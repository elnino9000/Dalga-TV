package app.dalgatv.izle;

import androidx.media3.datasource.DefaultHttpDataSource;
import java.util.Map;

final class MediaInput {
 static DefaultHttpDataSource.Factory http(String url){
  Map<String,String> fields=StreamOptions.forUrl(url);
  return new DefaultHttpDataSource.Factory()
    .setUserAgent(fields.getOrDefault("User-Agent",NetworkPolicy.AGENT))
    .setDefaultRequestProperties(fields).setConnectTimeoutMs(6500).setReadTimeoutMs(17000);
 }
}
