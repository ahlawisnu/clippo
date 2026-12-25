#!/bin/sh

# Gradle Wrapper bootstrap (minimal)
DIRNAME=$(dirname "$0")
APP_HOME=$(cd "$DIRNAME" && pwd)

CLASSPATH=$APP_HOME/gradle/wrapper/gradle-wrapper.jar

exec java $JAVA_OPTS -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
