#!/usr/bin/env python3
"""
Fix Gson @SerializedName to kotlinx.serialization @SerialName

This script:
1. Replaces import statements
2. Replaces all @SerializedName with @SerialName
3. Adds @Serializable annotation to all data classes
"""

import re
import sys
from pathlib import Path

def fix_file(file_path: Path) -> dict:
    """Fix a single Kotlin file"""
    content = file_path.read_text()
    original_content = content

    changes = {
        'file': str(file_path),
        'annotations_replaced': 0,
        'imports_fixed': False,
        'serializable_added': 0,
        'had_changes': False
    }

    # Step 1: Replace import
    if 'import com.google.gson.annotations.SerializedName' in content:
        content = content.replace(
            'import com.google.gson.annotations.SerializedName',
            'import kotlinx.serialization.SerialName'
        )
        changes['imports_fixed'] = True

        # Add @Serializable import if not present
        if 'import kotlinx.serialization.Serializable' not in content:
            content = content.replace(
                'import kotlinx.serialization.SerialName',
                'import kotlinx.serialization.SerialName\nimport kotlinx.serialization.Serializable'
            )

    # Step 2: Replace @SerializedName with @SerialName
    annotation_count = content.count('@SerializedName')
    if annotation_count > 0:
        content = content.replace('@SerializedName', '@SerialName')
        changes['annotations_replaced'] = annotation_count

    # Step 3: Add @Serializable to data classes that don't have it
    # Match: "data class ClassName(" but not "@Serializable\ndata class"
    lines = content.split('\n')
    new_lines = []
    i = 0
    while i < len(lines):
        line = lines[i]

        # Check if this is a data class without @Serializable
        if line.strip().startswith('data class '):
            # Check if previous line has @Serializable
            prev_line = new_lines[-1].strip() if new_lines else ''
            if not prev_line.startswith('@Serializable'):
                # Add @Serializable with proper indentation
                indent = len(line) - len(line.lstrip())
                new_lines.append(' ' * indent + '@Serializable')
                changes['serializable_added'] += 1

        new_lines.append(line)
        i += 1

    content = '\n'.join(new_lines)

    # Write back if changed
    if content != original_content:
        file_path.write_text(content)
        changes['had_changes'] = True

    return changes

def main():
    files_to_fix = [
        # Network models
        'app/src/main/java/com/danila/voiceassistant/network/models/ChatModels.kt',
        'app/src/main/java/com/danila/voiceassistant/network/models/ErrorResponse.kt',
        'app/src/main/java/com/danila/voiceassistant/network/models/WorkspaceModels.kt',
        'app/src/main/java/com/danila/voiceassistant/network/models/AuthModels.kt',
        'app/src/main/java/com/danila/voiceassistant/network/models/ProjectModels.kt',
        'app/src/main/java/com/danila/voiceassistant/network/models/NotificationModels.kt',
        # Other files
        'app/src/main/java/com/danila/voiceassistant/network/ChatService.kt',
        'app/src/main/java/com/danila/voiceassistant/ui/auth/AuthWebViewActivity.kt',
        'app/src/main/java/com/danila/voiceassistant/auth/JwtTokenExtractor.kt',
    ]

    base_dir = Path('/home/anakin/programming/daylink/apps/android')

    all_changes = []
    for file_rel_path in files_to_fix:
        file_path = base_dir / file_rel_path
        if not file_path.exists():
            print(f"❌ File not found: {file_path}")
            continue

        print(f"📝 Processing: {file_rel_path}")
        changes = fix_file(file_path)

        if changes['had_changes']:
            all_changes.append(changes)
            print(f"   ✅ Fixed: {changes['annotations_replaced']} annotations, "
                  f"{changes['serializable_added']} @Serializable added")
        else:
            print(f"   ⏭️  No changes needed")

    print("\n" + "="*80)
    print("SUMMARY")
    print("="*80)
    print(f"Total files fixed: {len(all_changes)}")
    total_annotations = sum(c['annotations_replaced'] for c in all_changes)
    total_serializable = sum(c['serializable_added'] for c in all_changes)
    print(f"Total @SerializedName → @SerialName: {total_annotations}")
    print(f"Total @Serializable added: {total_serializable}")

    return 0 if all_changes else 1

if __name__ == '__main__':
    sys.exit(main())
