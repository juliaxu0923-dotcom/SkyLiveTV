package com.skylivetv.app;

import java.net.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Explicit release smoke check, separate from deterministic unit tests. No full media downloads. */
public final class NativeVodNetworkCheck {
 public static void main(String[] args)throws Exception{
  JSONArray samples=new JSONArray();boolean movie=false,anime=false;
  for(String id:new String[]{"123276-1-1","123352-1-1","66071-2-1","210-1-172","210-2-1"}){JSONObject row=new JSONObject().put("episode",id);try{
   VodCatalog.Item ep=new VodCatalog.Item("qiyou-episode",id,id);ep.page=SiteCatalog.ORIGIN+"/vodplay/"+id+".html";ArrayList<VodCatalog.Stream> streams=SiteCatalog.resolve(ep);String playlist=streams.get(0).url,manifest=VodCatalog.get(playlist),media="";
   for(String line:manifest.split("\\r?\\n")){String v=line.trim();if(!v.isEmpty()&&!v.startsWith("#")){media=new URI(playlist).resolve(v).toString();break;}}
   if(!media.startsWith("https://"))throw new IOException("No HTTPS media sample");HttpURLConnection c=VodTls.open(new URL(media));c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setRequestProperty("User-Agent",VodCatalog.UA);c.setRequestProperty("Range","bytes=0-3");
   try{int status=c.getResponseCode();if(status!=200&&status!=206)throw new IOException("Media HTTP "+status);try(InputStream in=c.getInputStream()){byte[] header=new byte[4];int count=0;while(count<4){int n=in.read(header,count,4-count);if(n<0)break;count+=n;}if(count<4)throw new IOException("Incomplete transport header");row.put("media_status",status).put("header_bytes",count).put("ts_sync",header[0]==0x47);}}finally{c.disconnect();}
   row.put("success",true).put("media_host",new URI(playlist).getHost());if(id.startsWith("123276")||id.startsWith("123352")||id.startsWith("66071"))movie=true;else anime=true;
  }catch(Exception error){row.put("success",false).put("error",error.getMessage()==null?error.getClass().getSimpleName():error.getMessage());}samples.put(row);}
  JSONObject report=new JSONObject().put("scope","Actual Java resolver + HLS + four transport header bytes; no keys, full media, Cookie or Referer overrides").put("samples",samples).put("movie_pass",movie).put("anime_pass",anime);
  Path file=Paths.get("build/reports/native-vod-network.json");Files.createDirectories(file.getParent());Files.write(file,report.toString(2).getBytes(StandardCharsets.UTF_8));System.out.println(report.toString(2));if(!movie||!anime)throw new IOException("Native VOD smoke check requires a reachable movie and anime sample");
 }
}
