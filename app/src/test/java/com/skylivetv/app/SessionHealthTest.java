package com.skylivetv.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class SessionHealthTest {
 @Test public void firstFrameImmediatelyProtectsTheSessionBeforePersistentConfirmation(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",false);health.firstFrame();
  assertTrue(health.retrySameSource(0));assertTrue(health.retrySameSource(5000));
  health.beginAttempt("source",false);assertTrue(health.established());assertTrue(health.retrySameSource(15000));
 }
 @Test public void switchingRequiresBothRepeatedFailuresAndAtLeastAMinute(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",true);
  assertTrue(health.retrySameSource(0));assertTrue(health.retrySameSource(10000));assertTrue(health.retrySameSource(59000));
  assertFalse(health.retrySameSource(60000));
 }
 @Test public void healthyProgressBreaksTheFailureStreak(){
  SessionHealth health=new SessionHealth();health.beginAttempt("source",true);
  health.retrySameSource(0);health.retrySameSource(30000);assertFalse(health.progressStalled(10000,true));
  assertTrue(health.retrySameSource(120000));assertTrue(health.retrySameSource(180000));
 }
 @Test public void liveWindowChangesAndPauseCannotCountAsStalls(){
  SessionHealth health=new SessionHealth();
  assertFalse(health.progressStalled(0,true));assertFalse(health.progressStalled(-90000,true));
  assertFalse(health.progressStalled(0,true));assertFalse(health.progressStalled(120000,true));
  assertFalse(health.progressStalled(0,true));assertFalse(health.progressStalled(0,false));
  assertFalse(health.progressStalled(0,true));assertFalse(health.progressStalled(0,true));assertTrue(health.progressStalled(0,true));
 }
 @Test public void sourceChangeAndBackgroundResetOldFailures(){
  SessionHealth health=new SessionHealth();health.beginAttempt("old",true);health.retrySameSource(0);
  health.beginAttempt("new",false);assertFalse(health.established());assertFalse(health.retrySameSource(60000));
  health.firstFrame();health.retrySameSource(70000);health.resetFailures();assertTrue(health.retrySameSource(200000));
 }
}
