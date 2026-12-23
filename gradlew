#!/bin/sh
#
# Launcher Gradle Wrapper: запускает org.gradle.wrapper.GradleWrapperMain из gradle/wrapper/gradle-wrapper.jar.
# Версия Gradle берётся из gradle/wrapper/gradle-wrapper.properties.
#

APP_HOME=$(cd "$(dirname "$0")" && pwd -P) || exit 1
CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"

if [ -n "$JAVA_HOME" ]; then
    JAVACMD="$JAVA_HOME/bin/java"
else
    JAVACMD=java
fi

if ! command -v "$JAVACMD" >/dev/null 2>&1 && [ ! -x "$JAVACMD" ]; then
    echo "ERROR: JAVA_HOME не задан и java не найдена в PATH" >&2
    exit 1
fi

exec "$JAVACMD" -Xmx64m -Xms64m -Dorg.gradle.appname=gradlew \
    -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
