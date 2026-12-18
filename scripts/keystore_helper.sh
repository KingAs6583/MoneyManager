#!/bin/bash
# ==============================================================================
# Keystore Helper Script for GitHub Actions
# Use this script LOCALLY on your computer to safely convert your .jks file
# into a Base64 string so you can paste it into GitHub Secrets.
# ==============================================================================

COMMAND=$1
FILE=$2

if [ "$COMMAND" == "encode" ]; then
    if [ -z "$FILE" ]; then
        echo "❌ Error: Please provide the path to your .jks file."
        echo "Usage: ./keystore_helper.sh encode <path_to_keystore.jks>"
        exit 1
    fi

    if [ ! -f "$FILE" ]; then
        echo "❌ Error: File '$FILE' not found!"
        exit 1
    fi

    OUTPUT_FILE="github_keystore_base64.txt"

    echo "🔒 Encoding '$FILE' to Base64..."

    # Check OS to run the correct base64 command (Mac/Linux/GitBash)
    if [[ "$OSTYPE" == "darwin"* ]]; then
        base64 -i "$FILE" > "$OUTPUT_FILE"
    else
        base64 -w 0 "$FILE" > "$OUTPUT_FILE" 2>/dev/null || base64 "$FILE" > "$OUTPUT_FILE"
    fi

    echo "✅ Success! Your Keystore has been converted to text."
    echo "📄 The result is saved in: $OUTPUT_FILE"
    echo ""
    echo "⚠️  CRITICAL INSTRUCTIONS:"
    echo "1. Open '$OUTPUT_FILE' and copy ALL the text inside."
    echo "2. Paste it into your GitHub Repository Secret named: KEYSTORE_BASE64"
    echo "3. DELETE '$OUTPUT_FILE' immediately after copying it!"
    echo "4. NEVER commit the .jks or the .txt file to GitHub."
    echo ""

elif [ "$COMMAND" == "decode" ]; then
    if [ -z "$FILE" ]; then
        echo "❌ Error: Please provide the path to your base64 text file."
        echo "Usage: ./keystore_helper.sh decode <path_to_base64_file.txt>"
        exit 1
    fi

    echo "🔓 Decoding '$FILE' back to test.jks..."

    if [[ "$OSTYPE" == "darwin"* ]]; then
        base64 -D -i "$FILE" > test_decoded.jks
    else
        base64 -d "$FILE" > test_decoded.jks
    fi

    echo "✅ Success! File decoded to 'test_decoded.jks'."
    echo "Use this ONLY to verify your base64 string works locally."

else
    echo "========================================================"
    echo "  Money Manager - Keystore Security Helper"
    echo "========================================================"
    echo "Commands:"
    echo "  encode <file.jks>    - Converts your binary Keystore into a Base64 text file."
    echo "  decode <file.txt>    - Converts Base64 text back into a .jks file (for testing)."
    echo ""
    echo "Example:"
    echo "  ./scripts/keystore_helper.sh encode app/release.jks"
    echo "========================================================"
fi
