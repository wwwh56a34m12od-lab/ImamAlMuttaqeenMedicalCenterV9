#!/usr/bin/env bash
set -euo pipefail
PROJECT="${1:?project directory required}"
python3 - "$PROJECT" <<'PY'
from pathlib import Path
import re, sys
project=Path(sys.argv[1])
manifest=project/"app/src/main/AndroidManifest.xml"
if not manifest.is_file(): raise SystemExit("ANDROID_MANIFEST_NOT_FOUND")
text=manifest.read_text(encoding="utf-8")
if 'xmlns:android="http://schemas.android.com/apk/res/android"' not in text:
    text,n=re.subn(r'<manifest\b', '<manifest xmlns:android="http://schemas.android.com/apk/res/android"', text, count=1)
    if n != 1: raise SystemExit("MANIFEST_ROOT_TAG_MISSING")
if "androidx.core.content.FileProvider" in text:
    raise SystemExit("FILE_PROVIDER_ALREADY_EXISTS_REVIEW_REQUIRED")
provider='''
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/radiology_file_paths" />
        </provider>
'''
text,n=re.subn(r'</application\s*>', provider+'\n    </application>', text, count=1)
if n != 1: raise SystemExit("APPLICATION_CLOSE_TAG_MISSING")
manifest.write_text(text,encoding="utf-8")
xml_dir=project/"app/src/main/res/xml"; xml_dir.mkdir(parents=True,exist_ok=True)
(xml_dir/"radiology_file_paths.xml").write_text('''<?xml version="1.0" encoding="utf-8"?>
<paths xmlns:android="http://schemas.android.com/apk/res/android">
    <cache-path name="radiology_camera_temp" path="radiology-camera/" />
</paths>
''',encoding="utf-8")
print("FILE_PROVIDER_MANIFEST=PASS")
print("FILE_PROVIDER_CACHE_PATH=PASS")
PY
