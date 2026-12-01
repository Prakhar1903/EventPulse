#!/usr/bin/env bash
# EventPulse Security, Compliance & Play Store Audit Script

set -e

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

ERRORS=0

echo -e "${YELLOW}===============================================${NC}"
echo -e "${YELLOW}   EventPulse Pre-Launch & Play Store Audit    ${NC}"
echo -e "${YELLOW}===============================================${NC}"

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

# 1. Check for forbidden branding in active codebase (android/ and backend/)
echo -n "1. Checking for forbidden university branding in android/ and backend/... "
BRANDING_HITS=$(grep -rnE "(ums\.lpu\.in|lputouch|ums\.lovely\.university)" android/ backend/ || true)
if [ -n "$BRANDING_HITS" ]; then
    echo -e "${RED}FAILED${NC}"
    echo "Found branding strings in active code:"
    echo "$BRANDING_HITS"
    ERRORS=$((ERRORS + 1))
else
    echo -e "${GREEN}PASSED${NC}"
fi

# 2. Check for banned USE_EXACT_ALARM permission
echo -n "2. Checking for banned USE_EXACT_ALARM in AndroidManifest.xml... "
if grep -q "android.permission.USE_EXACT_ALARM" android/app/src/main/AndroidManifest.xml; then
    echo -e "${RED}FAILED (USE_EXACT_ALARM present)${NC}"
    ERRORS=$((ERRORS + 1))
else
    echo -e "${GREEN}PASSED (Clean)${NC}"
fi

# 3. Check for SCHEDULE_EXACT_ALARM in manifest
echo -n "3. Verifying SCHEDULE_EXACT_ALARM is declared... "
if grep -q "android.permission.SCHEDULE_EXACT_ALARM" android/app/src/main/AndroidManifest.xml; then
    echo -e "${GREEN}PASSED${NC}"
else
    echo -e "${RED}FAILED (Missing SCHEDULE_EXACT_ALARM)${NC}"
    ERRORS=$((ERRORS + 1))
fi

# 4. Check for hardcoded API keys or ngrok URLs in android/
echo -n "4. Checking for hardcoded keys and ngrok URLs in android/... "
KEY_OR_NGROK_HITS=$(grep -rnE "(ngrok|AIza[0-9A-Za-z_-]{35}|AQ\.[A-Za-z0-9._-]{20,})" android/app/src/ android/app/build.gradle.kts || true)
if [ -n "$KEY_OR_NGROK_HITS" ]; then
    echo -e "${RED}FAILED (Found hardcoded key or ngrok URL)${NC}"
    echo "$KEY_OR_NGROK_HITS"
    ERRORS=$((ERRORS + 1))
else
    echo -e "${GREEN}PASSED${NC}"
fi

# 5. Check SDK versions: compileSdk=36, targetSdk=36
echo -n "5. Checking compileSdk and targetSdk are 36 (Android 16)... "
COMPILE_SDK=$(grep -E "compileSdk = 36" android/app/build.gradle.kts || true)
TARGET_SDK=$(grep -E "targetSdk = 36" android/app/build.gradle.kts || true)
if [ -n "$COMPILE_SDK" ] && [ -n "$TARGET_SDK" ]; then
    echo -e "${GREEN}PASSED${NC}"
else
    echo -e "${RED}FAILED (compileSdk or targetSdk is not 36)${NC}"
    ERRORS=$((ERRORS + 1))
fi

# 6. Check ML Kit Text Recognition dependency version 19.0.2
echo -n "6. Checking ML Kit text recognition version is 19.0.2... "
if grep -q "play-services-mlkit-text-recognition:19.0.2" android/app/build.gradle.kts; then
    echo -e "${GREEN}PASSED${NC}"
else
    echo -e "${RED}FAILED${NC}"
    ERRORS=$((ERRORS + 1))
fi

# 7. Check enableEdgeToEdge() in MainActivity
echo -n "7. Checking enableEdgeToEdge() in MainActivity... "
if grep -q "enableEdgeToEdge()" android/app/src/main/java/com/eventpulse/app/ui/MainActivity.kt; then
    echo -e "${GREEN}PASSED${NC}"
else
    echo -e "${RED}FAILED${NC}"
    ERRORS=$((ERRORS + 1))
fi

# 8. Check R8 shrinking enabled in release build
echo -n "8. Checking isShrinkResources = true in release build... "
if grep -q "isShrinkResources = true" android/app/build.gradle.kts; then
    echo -e "${GREEN}PASSED${NC}"
else
    echo -e "${RED}FAILED${NC}"
    ERRORS=$((ERRORS + 1))
fi

echo -e "${YELLOW}===============================================${NC}"
if [ $ERRORS -eq 0 ]; then
    echo -e "${GREEN}ALL AUDIT CHECKS PASSED! Ready for Play Store Submission.${NC}"
    exit 0
else
    echo -e "${RED}Audit failed with $ERRORS error(s). Please fix before submitting.${NC}"
    exit 1
fi
