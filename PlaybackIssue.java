package app.dalgatv.izle;

import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.HttpDataSource;

final class PlaybackIssue {
 static boolean terminal(Throwable failure){
  for(int i=0;failure!=null&&i<10;i++,failure=failure.getCause()){
   if(failure instanceof HttpDataSource.InvalidResponseCodeException){
    int code=((HttpDataSource.InvalidResponseCodeException)failure).responseCode;
    return code==401||code==403||code==404||code==410||code==429||code==451;
   }
  }
  return false;
 }
 static String describe(PlaybackException error){
  Throwable t=error;
  for(int i=0;t!=null&&i<10;i++,t=t.getCause()){
   if(t instanceof HttpDataSource.InvalidResponseCodeException){
    int code=((HttpDataSource.InvalidResponseCodeException)t).responseCode;
    if(code==401||code==403)return "Erişim reddedildi ("+code+")";
    if(code==404||code==410)return "Yayın adresi kaldırılmış ("+code+")";
    if(code==429)return "İstek sınırı aşıldı (429)";
    return "Yayın sunucusu hatası ("+code+")";
   }
   if(t instanceof javax.net.ssl.SSLException)return "Güvenli bağlantı kurulamadı";
   if(t instanceof java.net.UnknownHostException)return "Sunucu adresi çözülemedi";
   if(t instanceof java.net.SocketTimeoutException)return "Yayın zaman aşımına uğradı";
  }
  switch(error.errorCode){
   case PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED:return "Şifresiz HTTP bağlantısı engellendi";
   case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:return "Ağ bağlantısı kurulamadı";
   case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:return "Bağlantı zaman aşımına uğradı";
   case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:return "Cihaz bu görüntü biçimini desteklemiyor";
   case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:return "Yayın listesi geçersiz";
   default:return "Oynatma hatası ("+error.errorCode+")";
  }
 }
}
