package com.skylivetv.app;

import java.util.List;
import java.util.Set;

final class SourceSelection {
 static final String CCTV1_CONFIRMED="http://shangyan-livod-cdn.cmsrict.com/gitv_live/G_CCTV-1-HQ/G_CCTV-1-HQ.m3u8";
 static int indexOf(String primary,List<String> backups,String url){
  if(primary.equals(url))return 0;
  int index=backups.indexOf(url);return index<0?-1:index+1;
 }
 static int restore(String primary,List<String> backups,String url){
  if(url==null||url.isEmpty())return -1;
  try{
   java.net.URI uri=new java.net.URI(url);
   if(!("http".equalsIgnoreCase(uri.getScheme())||"https".equalsIgnoreCase(uri.getScheme()))||uri.getHost()==null)return -1;
  }catch(java.net.URISyntaxException e){return -1;}
  int existing=indexOf(primary,backups,url);
  if(existing>=0)return existing;
  backups.add(url);return backups.size();
 }
 static boolean canLock(boolean firstFrame,boolean foreground,boolean playing,long advancedMs){
  return firstFrame&&foreground&&playing&&advancedMs>=1500&&advancedMs<=60000;
 }
 static boolean canDiscover(String primary,List<String> backups,String locked,Set<String> failed,boolean playing){
  return !playing&&(locked.isEmpty()||indexOf(primary,backups,locked)<0||failed.contains(locked));
 }
 static int preferred(String channel,String primary,List<String> backups,String manual,String successful){
  int index=indexOf(primary,backups,manual);if(index>=0)return index;
  index=indexOf(primary,backups,successful);if(index>=0)return index;
  if(Playlist.key(channel).equals("CCTV1")){index=indexOf(primary,backups,CCTV1_CONFIRMED);if(index>=0)return index;}
  if(Playlist.key(channel).startsWith("CCTV")){
   String prefix="http://shangyan-livod-cdn.cmsrict.com/gitv_live/";
   if(primary.startsWith(prefix))return 0;
   for(int i=0;i<backups.size();i++)if(backups.get(i).startsWith(prefix))return i+1;
  }
  return 0;
 }
 static int next(String primary,List<String> backups,Set<String> failed){
  if(!failed.contains(primary))return 0;
  for(int i=0;i<backups.size();i++)if(!failed.contains(backups.get(i)))return i+1;
  return -1;
 }
}
