#!/bin/bash
# Compile script for Eco Warrior
# Kompilasi manual terminal sesuai PRD

set -e  # Exit on error

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SRC_DIR="$PROJECT_DIR/src"
BUILD_DIR="$PROJECT_DIR/build"
LIB_DIR="$PROJECT_DIR/lib"
AUDIO_DIR="$PROJECT_DIR/assets/audio"

echo "=== Eco Warrior Build Script ==="
echo "Project: $PROJECT_DIR"
echo "Source: $SRC_DIR"
echo "Build: $BUILD_DIR"
echo ""

# Create build directory
mkdir -p "$BUILD_DIR"

# Check and convert MP3 to WAV if ffmpeg is available
if command -v ffmpeg &> /dev/null && [ -d "$AUDIO_DIR" ]; then
    echo "Checking audio assets..."
    for mp3 in "$AUDIO_DIR"/*.mp3 "$AUDIO_DIR"/bgm/*.mp3; do
        if [ -f "$mp3" ]; then
            wav="${mp3%.mp3}.wav"
            if [ ! -f "$wav" ]; then
                echo "Converting $(basename "$mp3") to WAV..."
                ffmpeg -y -i "$mp3" -ac 2 -ar 44100 "$wav" -loglevel error
            fi
        fi
    done
fi

# Check for SQLite JDBC driver
SQLITE_JDBC_JAR=""
for jar in "$LIB_DIR"/sqlite-jdbc-*.jar; do
    if [ -f "$jar" ]; then
        SQLITE_JDBC_JAR="$jar"
        break
    fi
done

if [ -z "$SQLITE_JDBC_JAR" ]; then
    echo "Downloading SQLite JDBC driver..."
    mkdir -p "$LIB_DIR"
    # Download sqlite-jdbc (version 3.45.1.0 - compatible with Java 17+)
    curl -L -o "$LIB_DIR/sqlite-jdbc-3.45.1.0.jar" \
        "https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.45.1.0/sqlite-jdbc-3.45.1.0.jar"
    SQLITE_JDBC_JAR="$LIB_DIR/sqlite-jdbc-3.45.1.0.jar"
fi

echo "Using SQLite JDBC: $SQLITE_JDBC_JAR"

# Compile
echo ""
echo "Compiling Java sources..."

CLASSPATH="$BUILD_DIR:$SQLITE_JDBC_JAR"

# Find all Java files
JAVA_FILES=$(find src -name "*.java" | tr '\n' ' ')

javac -d "$BUILD_DIR" -cp "$CLASSPATH" -sourcepath src $JAVA_FILES

if [ $? -eq 0 ]; then
    echo ""
    echo "=== Compilation Successful ==="
    echo "Classes compiled to: $BUILD_DIR"
    echo ""
    echo "To run the game, execute: ./run.sh"
else
    echo ""
    echo "=== Compilation Failed ==="
    exit 1
fi
