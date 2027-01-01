package com.skylivetv.app;

import java.io.*;
import java.net.*;
import java.util.*;
import java.text.SimpleDateFormat;

/** Shared native VOD data and bounded public HTTP reads. Only Qiyou is connected. */
final class VodCatalog {
 static final String UA="NiuBTV/2.0 (https://github.com/juliaxu0923-dotcom/SkyLiveTV; public video catalog)";
 static final class Stream {final String url,label,mime;final int score;Stream(String u,String l,String m,int s){url=u;label=l;mime=m;score=s;}}
 static final class Item {
  String provider,id,title,description="",year="",license="",licenseUrl="",author="",page="",poster="",albumId="",published="",access="";
  String mediaType="";int declaredCount;boolean nonVip;
  final ArrayList<Stream> streams=new ArrayList<>();
  Item(String p,String i,String t){provider=p;id=i;title=t;}
 }
 static final class Page {final ArrayList<Item> items=new ArrayList<>();int next=-1,total=-1;}
 static final class Episode {final String title;final Item item;final ArrayList<Stream> streams;Episode(String t,Item i,List<Stream> s){title=t;item=i;streams=new ArrayList<>(s);}}
 static String enc(String s)throws UnsupportedEncodingException{return URLEncoder.encode(s,"UTF-8").replace("+","%20");}
 static String plain(String s){return s.replaceAll("(?is)<[^>]*>"," ").replace("&amp;","&").replace("&quot;","\"").replace("&#39;","'").replace("&lt;","<").replace("&gt;",">").replaceAll("\\s+"," ").trim();}
 static String stamp(long ms){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA);f.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));return ms<=0?"":f.format(new Date(ms));}
 static String normal(String s){return s.toLowerCase(Locale.US).replaceAll("[\\s\\p{Punct}《》〈〉「」『』]","");}
 static ArrayList<Item> filter(List<Item> items,String words){ArrayList<Item> out=new ArrayList<>();String q=normal(words);for(Item item:items)if(q.isEmpty()||normal(item.title).contains(q))out.add(item);return out;}
 static String get(String url)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache");c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Accept","*/*");
  try{int status=c.getResponseCode();if(status!=200)throw new IOException("片库 HTTP "+status);
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>6*1024*1024)throw new IOException("片库响应过大");}return out.toString("UTF-8");}
  }finally{c.disconnect();}
 }
}
