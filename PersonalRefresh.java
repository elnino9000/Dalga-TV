package app.dalgatv.izle;

import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.*;
import java.util.*;

// Read only documents chosen in the system picker. Provider-issued URLs are
// opaque. Never construct a token or transfer headers from an older URL.
final class PersonalRefresh {
 static final String KEY="liveDocuments";
 static final long LEAD=60000;
 static void remember(ContentResolver resolver,SharedPreferences prefs,Uri uri,boolean append){
  Set<String> documents=new HashSet<>(prefs.getStringSet(KEY,Collections.emptySet()));
  if(!append){
   for(String old:documents)if(uri==null||!old.equals(uri.toString()))try{
    resolver.releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);
   }catch(SecurityException ignored){}
   documents.clear();
  }
  if(uri!=null){
   try{resolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
   catch(SecurityException ignored){} // A temporary read grant may still be active.
   documents.add(uri.toString());
  }
  prefs.edit().putStringSet(KEY,documents).apply();
 }
 static String identity(String[] row){
  String address=row[1].split("[?]",2)[0];
  return row[2]+"\n"+row[0]+"\n"+address;
 }
 static List<String[]> renewed(List<String[]> old,List<String[]> incoming,long now){
  Map<String,String[]> valid=new HashMap<>();
  Set<String> collisions=new HashSet<>();
  for(String[] row:incoming){
   if(!row[1].startsWith("https://")||NetworkPolicy.expiring(row[1],now,5000))continue;
   String key=identity(row);
   String[] prior=valid.putIfAbsent(key,row);
   if(prior!=null&&!Arrays.equals(prior,row))collisions.add(key);
  }
  List<String[]> result=new ArrayList<>();
  for(String[] row:old){
   String key=identity(row);
   String[] next=valid.get(key);
   if(next!=null&&!collisions.contains(key)&&NetworkPolicy.expiring(row[1],now,LEAD)
      &&!NetworkPolicy.expiring(next[1],now,remaining(row[1],now)))result.add(next);
   else result.add(row);
  }
  return result;
 }
 static long remaining(String url,long now){
  return Math.max(0,NetworkPolicy.expiresAt(url)-now);
 }
 static List<String[]> read(ContentResolver resolver,Set<String> docs){
  List<String[]> incoming=new ArrayList<>();
  for(String document:docs){
   Uri uri=Uri.parse(document);
   if(!"content".equals(uri.getScheme()))continue;
   try(InputStream in=resolver.openInputStream(uri)){
    if(in==null)continue;
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    byte[] buf=new byte[8192];int n;
    while((n=in.read(buf))!=-1){
     if(out.size()+n>5000000)throw new IOException();
     out.write(buf,0,n);
    }
    incoming.addAll(Feeds.playlist(out.toString("UTF-8")));
   }catch(IOException|RuntimeException ignored){}
  }
  return incoming;
 }
}
