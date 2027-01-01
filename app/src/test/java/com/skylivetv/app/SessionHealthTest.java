package com.skylivetv.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class SessionHealthTest {
 @Test public void reselectingRememberedSourceIsProtectedBeforeItsNewFirstFrame(){
  SessionHealth health=new SessionHealth();health.beginAttempt("remembered",true);health.clear();
  health.beginAttempt("remembered",true);assertTrue(health.protectsReadyPlayback(true));
 }
 @Test public void firstFrameImmediatelyProtectsTheSessionBeforePersistentConfirmation(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",false);health.firstFrame();
  assertTrue(health.retrySameSource(0));assertTrue(health.retrySameSource(5000));
  health.beginAttempt("source",false);assertTrue(health.established());assertTrue(health.retrySameSource(15000));
 }
 @Test public void switchingRequiresFiveFailuresAndThreeContinuousMinutes(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",true);
  long[] times={0,30000,90000,179999,180000};
  for(int i=0;i<times.length;i++){
   health.beginAttempt("source",false); // Reprepare never clears the outage clock.
   assertTrue(health.established());
   assertEquals(i<4,health.retrySameSource(times[i]));
  }
 }
 @Test public void shortOutagesNeverAccumulateAcrossFirstFrameRecoveries(){
  SessionHealth health=new SessionHealth();health.beginAttempt("cctv13-source-three",true);
  for(int cycle=0;cycle<100;cycle++){
   long now=cycle*60000L;
   assertTrue(health.retrySameSource(now));
   health.beginAttempt("cctv13-source-three",false);
   health.firstFrame(); // Recovers in under the old ten-second progress sample.
   assertEquals(0,health.failureDurationMs(now+5000));
  }
 }
 @Test public void inPlaceRecoveryClearsTheContinuousFailureClock(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",true);
  health.retrySameSource(0);health.retrySameSource(120000);health.recovered();
  assertTrue(health.retrySameSource(240000));assertEquals(0,health.failureDurationMs(240000));
 }
 @Test public void reopeningSameUrlKeepsProtectionAndUsesSpacedRetries(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",true);
  health.retrySameSource(0);assertEquals(10000,health.retryDelayMs());
  health.beginAttempt("source",false);assertTrue(health.established());
  health.retrySameSource(30000);assertEquals(20000,health.retryDelayMs());
  health.retrySameSource(60000);assertEquals(30000,health.retryDelayMs());
  assertEquals(60000,health.failureDurationMs(60000));
 }
 @Test public void healthyProgressBreaksTheFailureStreak(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",true);
  health.retrySameSource(0);health.retrySameSource(30000);health.observeProgress(10000,true,false);
  assertTrue(health.retrySameSource(120000));assertTrue(health.retrySameSource(180000));
 }
 @Test public void smoothVideoWithFrozenOrJumpingClockIsProtected(){
  SessionHealth health=new SessionHealth();health.beginAttempt("cctv13-source-three",true);
  for(long clockDelta:new long[]{0,-90000,120000,1000}){
   health.retrySameSource(0);health.observeProgress(clockDelta,true,SessionHealth.framesAdvanced(100,150));
   assertEquals(0,health.failureDurationMs(600000));assertTrue(health.protectsReadyPlayback(true));
  }
 }
 @Test public void readySessionCannotBeRestartedJustBecauseClockAndCountersAreStale(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",true);
  for(int i=0;i<100;i++)health.observeProgress(0,true,false);
  assertTrue(health.protectsReadyPlayback(true));
  assertFalse(health.protectsReadyPlayback(false));
  assertFalse(SessionHealth.framesAdvanced(-1,-1));
  assertFalse(SessionHealth.framesAdvanced(100,0));
 }
 @Test public void sourceChangeAndBackgroundResetOldFailures(){
  SessionHealth health=new SessionHealth();health.beginAttempt("old",true);health.retrySameSource(0);
  health.beginAttempt("new",false);assertFalse(health.established());assertFalse(health.retrySameSource(60000));
  health.firstFrame();health.retrySameSource(70000);health.resetFailures();assertTrue(health.retrySameSource(200000));
 }
}
