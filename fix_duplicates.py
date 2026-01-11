#!/usr/bin/env python3
"""Fix duplicate @SerialName annotations and add @Contextual for Map<String, Any>"""

import re
from pathlib import Path

def fix_workspace_models():
    """Fix WorkspaceModels.kt with duplicate @SerialName"""
    file_path = Path('/home/anakin/programming/daylink/apps/android/app/src/main/java/com/danila/voiceassistant/network/models/WorkspaceModels.kt')
    content = file_path.read_text()

    # Fix duplicate @SerialName annotations
    # Replace: @SerialName("xxx")\n    @SerialName("xxx")
    # With: @SerialName("xxx")
    content = re.sub(
        r'(@SerialName\("[^"]+"\))\n\s+\1',
        r'\1',
        content
    )

    file_path.write_text(content)
    print("✅ Fixed WorkspaceModels.kt duplicates")

def fix_map_any_serialization():
    """Fix Map<String, Any> serialization issues"""
    files = [
        'app/src/main/java/com/danila/voiceassistant/network/ChatService.kt',
        'app/src/main/java/com/danila/voiceassistant/network/models/IssueModels.kt',
        'app/src/main/java/com/danila/voiceassistant/network/models/WorkspaceModels.kt',
    ]

    base_dir = Path('/home/anakin/programming/daylink/apps/android')

    for file_rel in files:
        file_path = base_dir / file_rel
        if not file_path.exists():
            continue

        content = file_path.read_text()
        original = content

        # Add Contextual import if needed
        if 'Map<String, Any>' in content and 'import kotlinx.serialization.Contextual' not in content:
            content = content.replace(
                'import kotlinx.serialization.Serializable',
                'import kotlinx.serialization.Contextual\nimport kotlinx.serialization.Serializable'
            )

        # Add @Contextual to Map<String, Any> properties
        # Pattern: val xxx: Map<String, Any>
        content = re.sub(
            r'(val \w+: )(Map<String, Any>)',
            r'\1@Contextual \2',
            content
        )

        if content != original:
            file_path.write_text(content)
            print(f"✅ Fixed {file_rel}")

def main():
    fix_workspace_models()
    fix_map_any_serialization()
    print("\n✅ All fixes applied!")

if __name__ == '__main__':
    main()
