package com.skylivetv.app;

/** Keeps a working source through short interruptions and live-window changes. */
final class SessionHealth {
 private String source="";
 private boolean established;
 private int failures;
 private long failureSince=-1;
 void clear(){source="";established=false;resetFailures();}
 void beginAttempt(String url,boolean knownWorking){
  if(!source.equals(url)){clear();source=url;}
  established|=knownWorking;
 }
 void firstFrame(){established=true;recovered();}
 void recovered(){resetFailures();}
 boolean established(){return established;}
 void resetFailures(){failures=0;failureSince=-1;}
 void observeProgress(long advancedMs,boolean playing,boolean videoFramesAdvanced){
  if(playing&&(videoFramesAdvanced||(advancedMs>=1500&&advancedMs<=60000)))recovered();
 }
 boolean protectsReadyPlayback(boolean ready){return established&&ready;}
 static boolean framesAdvanced(long before,long after){return before>=0&&after>before;}
 boolean retrySameSource(long now){
  if(!established)return false;
  if(failureSince<0)failureSince=now;
  failures++;
  return failures<5||now-failureSince<180000;
 }
 long retryDelayMs(){return Math.min(30000,Math.max(1,failures)*10000L);}
 long failureDurationMs(long now){return failureSince<0?0:Math.max(0,now-failureSince);}
}
