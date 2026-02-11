#!/bin/bash
export ANDROID_HOME=$HOME/android-sdk
export GRADLE_HOME=/data/data/com.termux/files/usr/tmp/gradle-8.5
export PATH="$GRADLE_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

cd /data/data/com.termux/files/home/FilmCam
gradle assembleDebug --no-daemon 2>&1
