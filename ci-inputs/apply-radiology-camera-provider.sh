#!/usr/bin/env bash
set -euo pipefail
PROJECT="${1:?project directory required}"
python3 - "$PROJECT" <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
import sys
project=Path(sys.argv[1])
manifest=project/"app/src/main/AndroidManifest.xml"
if not manifest.is_file(): raise SystemExit("ANDROID_MANIFEST_NOT_FOUND")
tree=ET.parse(manifest); root=tree.getroot()
android="{http://schemas.android.com/apk/res/android}"
app=root.find("application")
if app is None: raise SystemExit("APPLICATION_NODE_MISSING")
authority="${applicationId}.fileprovider"
for provider in app.findall("provider"):
    if provider.get(android+"authorities")==authority:
        raise SystemExit("FILE_PROVIDER_ALREADY_EXISTS_REVIEW_REQUIRED")
provider=ET.SubElement(app,"provider",{
    android+"name":"androidx.core.content.FileProvider",
    android+"authorities":authority,
    android+"exported":"false",
    android+"grantUriPermissions":"true"
})
meta=ET.SubElement(provider,"meta-data",{
    android+"name":"android.support.FILE_PROVIDER_PATHS",
    android+"resource":"@xml/radiology_file_paths"
})
tree.write(manifest,encoding="utf-8",xml_declaration=True)
xml_dir=project/"app/src/main/res/xml"; xml_dir.mkdir(parents=True,exist_ok=True)
paths=xml_dir/"radiology_file_paths.xml"
paths.write_text('''<?xml version="1.0" encoding="utf-8"?>
<paths xmlns:android="http://schemas.android.com/apk/res/android">
    <cache-path name="radiology_camera_temp" path="radiology-camera/" />
</paths>
''',encoding="utf-8")
print("FILE_PROVIDER_MANIFEST=PASS")
print("FILE_PROVIDER_CACHE_PATH=PASS")
PY
