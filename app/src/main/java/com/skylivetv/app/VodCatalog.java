package com.skylivetv.app;

import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/** Native clients for public, license-described catalogs. No extraction plugins or private APIs. */
final class VodCatalog {
 static final int PAGE_SIZE=24;
 static final String CHINESE="filetype:video deepcat:\"Videos of films in Chinese\"";
 static final String SERIALS="filetype:video deepcat:\"Film serials\"";
 static final String CLASSICS="collection:feature_films AND mediatype:movies AND licenseurl:*publicdomain* AND year:[1900 TO 1931]";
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
 static String scalar(Object value){if(value instanceof JSONArray)return ((JSONArray)value).length()==0?"":scalar(((JSONArray)value).opt(0));return value==null||value==JSONObject.NULL?"":String.valueOf(value);}
 static String plain(String s){return s.replaceAll("(?is)<[^>]*>"," ").replace("&amp;","&").replace("&quot;","\"").replace("&#39;","'").replace("&lt;","<").replace("&gt;",">").replaceAll("\\s+"," ").trim();}
 static String meta(JSONObject m,String key){JSONObject field=m.optJSONObject(key);return field==null?"":plain(field.optString("value"));}
 static boolean allowedLicense(String shortName,String url,boolean copyrighted){
  String name=shortName.toLowerCase(Locale.US);
  if(!copyrighted&&(name.equals("public domain")||name.equals("pd")||name.equals("cc0")))return true;
  try{URI uri=new URI(url);String host=uri.getHost(),path=uri.getPath();if(!("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))||host==null||path==null||!(host.equalsIgnoreCase("creativecommons.org")||host.equalsIgnoreCase("www.creativecommons.org")))return false;
   return path.startsWith("/publicdomain/")||path.startsWith("/licenses/publicdomain/")||path.matches("/licenses/by(?:-sa)?/[0-9.]+/?");
  }catch(Exception e){return false;}
 }
 static String cleanTitle(String s){return s.replaceFirst("^File:","").replaceFirst("(?i)\\.(webm|ogv|mp4|mov)$","").replace('_',' ');}
 static String seriesStem(String title){
  Matcher m=Pattern.compile("(?i)^(.+?)[ ,:–—-]+(?:chapter|episode|ep\\.?|part)\\s*\\d+\\b").matcher(title);
  return m.find()?m.group(1).trim():"";
 }
 static int episodeNumber(String title){Matcher m=Pattern.compile("(?i)(?:chapter|episode|ep\\.?|part)\\s*(\\d+)").matcher(title);return m.find()?Integer.parseInt(m.group(1)):Integer.MAX_VALUE;}
 static void orderStreams(List<Stream> streams){Collections.sort(streams,(a,b)->Integer.compare(b.score,a.score));}
 static String get(String url)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache");c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Accept","application/json");
  try{int status=c.getResponseCode();if(status!=200)throw new IOException("片库 HTTP "+status);
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>6*1024*1024)throw new IOException("片库响应过大");}return out.toString("UTF-8");}
  }finally{c.disconnect();}
 }
 static Page parseCommons(String json)throws Exception{
  JSONObject root=new JSONObject(json);if(root.has("error"))throw new IOException(root.getJSONObject("error").optString("info","片库查询失败"));Page result=new Page();
  JSONObject continuation=root.optJSONObject("continue");if(continuation!=null)result.next=continuation.optInt("gsroffset",-1);
  JSONObject query=root.optJSONObject("query"),pages=query==null?null:query.optJSONObject("pages");if(pages==null)return result;
  ArrayList<JSONObject> sorted=new ArrayList<>();Iterator<String> keys=pages.keys();while(keys.hasNext())sorted.add(pages.getJSONObject(keys.next()));Collections.sort(sorted,(a,b)->Integer.compare(a.optInt("index"),b.optInt("index")));
  for(JSONObject page:sorted){JSONArray info=page.optJSONArray("videoinfo");if(info==null||info.length()==0)continue;JSONObject v=info.getJSONObject(0),m=v.optJSONObject("extmetadata");if(m==null)continue;
   String license=meta(m,"LicenseShortName"),licenseUrl=meta(m,"LicenseUrl");if(!allowedLicense(license,licenseUrl,!meta(m,"Copyrighted").equalsIgnoreCase("False")))continue;
   Item item=new Item("commons",page.optString("title"),cleanTitle(page.optString("title")));item.license=license;item.licenseUrl=licenseUrl;item.author=meta(m,"Artist");item.page=v.optString("descriptionurl");item.description=meta(m,"ImageDescription");item.year=meta(m,"DateTimeOriginal");item.poster=v.optString("thumburl");
   JSONArray derivatives=v.optJSONArray("derivatives");HashSet<String> urls=new HashSet<>();
   if(derivatives!=null)for(int i=0;i<derivatives.length();i++){JSONObject d=derivatives.getJSONObject(i);String type=d.optString("type"),url=d.optString("src");int height=d.optInt("height");if(!url.startsWith("https://")||!type.startsWith("video/")||!urls.add(url))continue;
    int score=height<=720?1000+height:Math.max(0,900-height);if(type.contains("vp9"))score+=1500;else if(type.contains("vp8"))score+=2000;else if(type.contains("mp4v"))score+=500;
    item.streams.add(new Stream(url,(height>0?height+"p · ":"")+(type.contains("vp9")?"VP9":type.contains("vp8")?"VP8":type.contains("mp4v")?"MPEG4":"视频"),type.split(";")[0],score));}
   String original=v.optString("url").split("\\?")[0];if(original.startsWith("https://")&&urls.add(original))item.streams.add(new Stream(original,"原始文件（兼容性取决于电视）",original.endsWith(".ogv")?"video/ogg":original.endsWith(".mp4")?"video/mp4":"video/webm",0));
   orderStreams(item.streams);if(!item.streams.isEmpty())result.items.add(item);
  }return result;
 }
 static Page commons(String query,int offset)throws Exception{
  return parseCommons(get("https://commons.wikimedia.org/w/api.php?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit="+PAGE_SIZE+"&gsroffset="+offset+"&gsrsearch="+enc(query)+"&prop=videoinfo&viprop=url%7Cderivatives%7Cextmetadata&viurlwidth=320"));
 }
 static Page parseArchiveSearch(String json)throws Exception{
  Page page=new Page();JSONObject response=new JSONObject(json).optJSONObject("response");if(response==null)throw new IOException("片库没有返回搜索结果");page.total=response.optInt("numFound");int start=response.optInt("start");JSONArray docs=response.optJSONArray("docs");if(docs==null)return page;
  if(start+docs.length()<page.total)page.next=start+docs.length();
  for(int i=0;i<docs.length();i++){JSONObject d=docs.getJSONObject(i);String license=scalar(d.opt("licenseurl"));if(!allowedLicense("",license,true))continue;
   String id=d.optString("identifier");if(!id.matches("[A-Za-z0-9_.-]+"))continue;Item item=new Item("archive",id,scalar(d.opt("title")));item.year=scalar(d.opt("year"));item.license="Public domain（片库标注）";item.licenseUrl=license;item.author=scalar(d.opt("creator"));item.page="https://archive.org/details/"+id;item.poster="https://archive.org/services/img/"+id;item.description=plain(scalar(d.opt("description")));page.items.add(item);
  }return page;
 }
 static Page archive(String words,int offset)throws Exception{
  String q=CLASSICS;if(!words.trim().isEmpty())q+=" AND ("+words.replaceAll("[^\\p{L}\\p{N}\\s]"," ").trim()+")";
  return parseArchiveSearch(get("https://archive.org/advancedsearch.php?q="+enc(q)+"&fl[]=identifier&fl[]=title&fl[]=year&fl[]=licenseurl&fl[]=creator&rows="+PAGE_SIZE+"&page="+(offset/PAGE_SIZE+1)+"&sort[]=downloads+desc&output=json"));
 }
 static ArrayList<Episode> parseArchiveFiles(Item item,String json)throws Exception{
  JSONObject root=new JSONObject(json),m=root.optJSONObject("metadata");if(m==null||root.optBoolean("is_dark")||scalar(m.opt("access-restricted-item")).equalsIgnoreCase("true")||scalar(m.opt("access-restricted-item")).equals("1"))throw new IOException("此条目限制直接播放");
  String license=scalar(m.opt("licenseurl"));if(!allowedLicense("",license,true))throw new IOException("未提供可用的开放许可");item.licenseUrl=license;item.author=scalar(m.opt("creator"));item.description=plain(scalar(m.opt("description")));
  LinkedHashMap<String,ArrayList<Stream>> groups=new LinkedHashMap<>();JSONArray files=root.optJSONArray("files");if(files==null)throw new IOException("没有视频文件");
  for(int i=0;i<files.length();i++){JSONObject f=files.getJSONObject(i);String name=f.optString("name"),lower=name.toLowerCase(Locale.US);if(!lower.endsWith(".mp4")||f.optBoolean("private")||lower.contains("_thumb"))continue;
   String original=f.optString("original");if(original.isEmpty())original=name;String key=original.replaceFirst("(?i)(_512kb|_h264|_ia)?\\.[^.]+$","");ArrayList<Stream> streams=groups.get(key);if(streams==null){streams=new ArrayList<>();groups.put(key,streams);}
   int height=f.optInt("height",0),score=(height<=720?1000+height:500)+(f.optString("format").toLowerCase(Locale.US).contains("h.264")?2000:0);
   streams.add(new Stream("https://archive.org/download/"+enc(item.id)+"/"+enc(name).replace("%2F","/"),(height>0?height+"p · ":"")+f.optString("format","MP4"),"video/mp4",score));
  }
  ArrayList<Episode> result=new ArrayList<>();for(Map.Entry<String,ArrayList<Stream>> group:groups.entrySet()){orderStreams(group.getValue());result.add(new Episode(groups.size()==1?item.title:cleanTitle(group.getKey()),item,group.getValue()));}
  Collections.sort(result,(a,b)->{int c=Integer.compare(episodeNumber(a.title),episodeNumber(b.title));return c==0?a.title.compareToIgnoreCase(b.title):c;});if(result.isEmpty())throw new IOException("条目没有可直接播放的 MP4 文件");return result;
 }
 static ArrayList<Episode> details(Item item)throws Exception{
  if(item.provider.equals("archive"))return parseArchiveFiles(item,get("https://archive.org/metadata/"+enc(item.id)));
  String stem=seriesStem(item.title);Page page;
  if(!stem.isEmpty())page=commons("filetype:video intitle:\""+stem.replace("\"","")+"\"",0);
  else page=parseCommons(get("https://commons.wikimedia.org/w/api.php?action=query&format=json&prop=videoinfo&viprop=url%7Cderivatives%7Cextmetadata&titles="+enc(item.id)));
  ArrayList<Episode> episodes=new ArrayList<>();for(Item other:page.items)if(stem.isEmpty()||seriesStem(other.title).equalsIgnoreCase(stem))episodes.add(new Episode(other.title,other,other.streams));
  Collections.sort(episodes,(a,b)->Integer.compare(episodeNumber(a.title),episodeNumber(b.title)));if(episodes.isEmpty())throw new IOException("未找到许可明确且可直接播放的视频");return episodes;
 }
}
