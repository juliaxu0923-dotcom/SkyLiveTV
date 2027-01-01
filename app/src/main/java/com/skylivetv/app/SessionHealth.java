package com.skylivetv.app;

/** Keeps a working source through short interruptions and live-window changes. */
final class SessionHealth {
 private String source="";
 private boolean established;
 private int stagnantSamples, failures;
 private long failureSince=-1;
 void clear(){source="";established=false;resetFailures();}
 void beginAttempt(String url,boolean knownWorking){
  if(!source.equals(url)){clear();source=url;}
  established|=knownWorking;stagnantSamples=0;
 }
 void firstFrame(){established=true;}
 boolean established(){return established;}
 void resetProgress(){stagnantSamples=0;}
 void resetFailures(){stagnantSamples=0;failures=0;failureSince=-1;}
 boolean progressStalled(long advancedMs,boolean playing){
  if(!playing||advancedMs<0||advancedMs>60000){resetProgress();return false;}
  if(advancedMs>=1500){resetFailures();return false;}
  return ++stagnantSamples>=3;
 }
 boolean retrySameSource(long now){
  if(!established)return false;
  if(failureSince<0)failureSince=now;
  failures++;
  return failures<3||now-failureSince<60000;
 }
}
