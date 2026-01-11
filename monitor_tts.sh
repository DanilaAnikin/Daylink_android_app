#!/bin/bash
# Monitor TTS-related logcat output in real-time

echo "Monitoring TTS logcat output..."
echo "Press Ctrl+C to stop"
echo "================================"
echo ""

# Clear logcat buffer first
adb logcat -c

# Monitor logcat with filters
adb logcat -v time | grep -iE "(AudioRoutingTtsManager|EnhancedTtsManager|SherpaTtsManager|TtsManager|TTS stopped|TTS queue cleared|Audio focus|speak\(\)|stop\(\))"
