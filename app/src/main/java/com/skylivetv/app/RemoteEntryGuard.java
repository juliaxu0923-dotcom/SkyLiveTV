package com.skylivetv.app;

/** Rejects the confirm key that opened a new window, including late releases/repeats. */
final class RemoteEntryGuard {
 static final String EXTRA_DOWN_TIME="feature_entry_key_down_time";
 private final long enteredAt,incomingDownTime;
 private long acceptedDownTime=-1;
 private boolean active=true;
 RemoteEntryGuard(long enteredAt,long incomingDownTime){this.enteredAt=enteredAt;this.incomingDownTime=incomingDownTime;}
 boolean consume(int action,int repeat,long downTime,long now){
  if(!active)return false;
  if(now-enteredAt<800||(incomingDownTime>0&&downTime==incomingDownTime)||(downTime>0&&downTime<enteredAt))return true;
  if(action==0){if(repeat>0&&acceptedDownTime<0)return true;acceptedDownTime=downTime;return false;}
  if(action==1&&acceptedDownTime>=0&&downTime==acceptedDownTime){active=false;return false;}
  return true;
 }
 static boolean confirm(int key){return key==23||key==66||key==160;}
}
