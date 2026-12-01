#!/bin/bash
# Run script for Eco Warrior
# Menjalankan game setelah kompilasi

set -e

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="$PROJECT_DIR/build"
LIB_DIR="$PROJECT_DIR/lib"

echo "=== Eco Warrior Run Script ==="
echo "Project: $PROJECT_DIR"
echo ""

# Find SQLite JDBC
SQLITE_JDBC_JAR=$(find "$LIB_DIR" -name "sqlite-jdbc-*.jar" | head -1)

if [ -z "$SQLITE_JDBC_JAR" ]; then
    echo "ERROR: SQLite JDBC driver not found in $LIB_DIR"
    echo "Run ./compile.sh first to download dependencies"
    exit 1
fi

# Check if build exists
if [ ! -d "$BUILD_DIR" ] || [ -z "$(ls -A "$BUILD_DIR")" ]; then
    echo "Build directory empty or missing. Running compile.sh first..."
    "$PROJECT_DIR/compile.sh"
    if [ $? -ne 0 ]; then
        echo "Compilation failed"
        exit 1
    fi
fi

# Set classpath
CLASSPATH="$BUILD_DIR:$LIB_DIR/*"

echo "Starting Eco Warrior: Aksi Aspirasi Konoha"
echo "Classpath: $CLASSPATH"
echo "Main class: com.ecowarrior.Main"
echo ""

# Run with optimal JVM options for 60 FPS lightweight Swing
java -cp "$CLASSPATH" \
    -Djava.awt.headless=false \
    -Dsun.java2d.opengl=true \
    -Dsun.java2d.opengl.fbobject=false \
    -Dsun.java2d.noddraw=true \
    -Dsun.java2d.uiScale.enabled=false \
    -Xmx512m \
    -Xms256m \
    com.ecowarrior.Main

EXIT_CODE=$?

if [ $EXIT_CODE -eq 0 ]; then
    echo ""
    echo "Game exited normally."
else
    echo ""
    echo "Game exited with code: $EXIT_CODE"
fi

exit $EXIT_CODE