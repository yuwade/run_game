#!/bin/bash
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$PWD/.tools/jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
testDir=build/tests
mkdir -p "$testDir"
javac --release 8 -encoding UTF-8 -d "$testDir" \
    app/src/main/java/com/cloudhop/game/{Runner,RunnerModeInfo,CaptureSwitch,BodyMotion,CaptureTracker,CameraRetry,MoveNetInput,Move,Gait,Guidance,TrackProjection,Countdown,HammerRace,RaceSession,DriveControls,DriveRange,MotionObject,PreviewRate,RangeMenu,RaceStream,LanRecovery,WideLens,Yuv420,UpdateDownload}.java \
    app/src/test/java/com/cloudhop/game/*.java tests/CaptureGuidanceTest.java
java -cp "$testDir" com.cloudhop.game.BodyMotionTest
java -cp "$testDir" com.cloudhop.game.ClassicMotionTest
java -cp "$testDir" com.cloudhop.game.CaptureTrackerTest
java -cp "$testDir" com.cloudhop.game.CameraRetryTest
java -cp "$testDir" com.cloudhop.game.RunnerTest
java -cp "$testDir" com.cloudhop.game.RunnerModeInfoTest
java -cp "$testDir" com.cloudhop.game.CaptureSwitchTest
java -cp "$testDir" com.cloudhop.game.TrackProjectionTest
java -cp "$testDir" com.cloudhop.game.CountdownTest
java -cp "$testDir" com.cloudhop.game.HammerRaceTest
java -cp "$testDir" com.cloudhop.game.RaceSessionTest
java -cp "$testDir" com.cloudhop.game.DriveControlsTest
java -cp "$testDir" com.cloudhop.game.MotionObjectTest
java -cp "$testDir" com.cloudhop.game.PreviewRateTest
java -cp "$testDir" com.cloudhop.game.DriveRangeTest
java -cp "$testDir" com.cloudhop.game.RangeMenuTest
java -cp "$testDir" com.cloudhop.game.LanRecoveryTest
java -cp "$testDir" com.cloudhop.game.WideLensTest
java -cp "$testDir" com.cloudhop.game.Yuv420Test
java -cp "$testDir" com.cloudhop.game.CaptureGuidanceTest
java -cp "$testDir" com.cloudhop.game.UpdateDownloadTest
