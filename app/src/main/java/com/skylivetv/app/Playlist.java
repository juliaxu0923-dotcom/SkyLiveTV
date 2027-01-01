package com.skylivetv.app;

import java.util.ArrayList;
import java.util.Locale;

/** Shared parser for file import, LAN import and public catalogs. */
final class Playlist {
 static final class Entry {
  final String name, url;
  Entry(String name, String url) { this.name=name; this.url=url; }
 }
 static ArrayList<Entry> parse(String data) {
  ArrayList<Entry> entries=new ArrayList<>();
  String name="频道";
  for(String raw:data.replace("\uFEFF", "").split("\\r?\\n|\\r")) {
   String line=raw.trim();
   if(line.startsWith("#EXTINF:")) {
    int comma=line.indexOf(',');
    name=comma<0?"频道":line.substring(comma+1).trim();
   } else if(!line.isEmpty()&&!line.startsWith("#")) {
    int comma=line.indexOf(',');
    if(!isUrl(line)&&comma>0) {
     name=line.substring(0,comma).trim();
     line=line.substring(comma+1).trim();
    }
    if(isUrl(line)) entries.add(new Entry(name.isEmpty()?"频道":name,line));
    name="频道";
   }
  }
  return entries;
 }
 static boolean isUrl(String value) { return value.startsWith("http://")||value.startsWith("https://"); }
 static String key(String name) {
  String key=name.toUpperCase(Locale.US).replaceAll("[\\s_-]", "");
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("^CCTV([0-9]+\\+?)").matcher(key);
  if(m.find())return "CCTV"+m.group(1);
  return key.replaceAll("[（(].*", "").replaceAll("(超高清|高清|标清|HD|SD|4K|1080P|720P)$", "");
 }
 static boolean sameChannel(String a,String b) { return key(a).equals(key(b)); }
}
