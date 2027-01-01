package com.skylivetv.app;

import java.util.List;
import java.util.Set;

final class SourceSelection {
 static final String CCTV1_CONFIRMED="http://shangyan-livod-cdn.cmsrict.com/gitv_live/G_CCTV-1-HQ/G_CCTV-1-HQ.m3u8";
 static int indexOf(String primary,List<String> backups,String url){
  if(primary.equals(url))return 0;
  int index=backups.indexOf(url);return index<0?-1:index+1;
 }
 static int preferred(String channel,String primary,List<String> backups,String manual,String successful){
  int index=indexOf(primary,backups,manual);if(index>=0)return index;
  if(Playlist.key(channel).equals("CCTV1")){index=indexOf(primary,backups,CCTV1_CONFIRMED);if(index>=0)return index;}
  index=indexOf(primary,backups,successful);if(index>=0)return index;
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
