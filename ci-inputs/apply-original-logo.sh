#!/usr/bin/env bash
set -euo pipefail
PROJECT="$1"
install -D ci-inputs/original-center-logo.jpg "$PROJECT/app/src/main/res/drawable-nodpi/ic_center_logo.jpg"
python3 - "$PROJECT/app/src/main/java/com/imam/muttaqeen/v9/feature/authentication/LoginScreen.kt" <<'PY'
import pathlib, sys
p = pathlib.Path(sys.argv[1])
s = p.read_text(encoding="utf-8")
if "R.drawable.ic_center_logo" not in s:
    start = s.find('        Text("مركز إمام المتقين الطبي"')
    end = s.find('        Text("الإصدار V9"', start if start >= 0 else 0)
    if start < 0 or end < 0:
        raise SystemExit("LOGIN_LOGO_INSERT_ANCHOR_NOT_FOUND")
    image = '''        Image(
            painter = painterResource(id = R.drawable.ic_center_logo),
            contentDescription = "شعار مركز إمام المتقين الطبي",
            modifier = Modifier.size(width = 220.dp, height = 175.dp),
        )
        Spacer(Modifier.height(12.dp))
'''
    s = s[:start] + image + s[end:]
for imp in [
    "import androidx.compose.foundation.Image",
    "import androidx.compose.foundation.layout.size",
    "import androidx.compose.ui.res.painterResource",
    "import com.imam.muttaqeen.v9.R",
]:
    if imp not in s:
        s = s.replace("package com.imam.muttaqeen.v9.feature.authentication\n", "package com.imam.muttaqeen.v9.feature.authentication\n\n" + imp + "\n", 1)
p.write_text(s, encoding="utf-8")
PY
test -s "$PROJECT/app/src/main/res/drawable-nodpi/ic_center_logo.jpg"
grep -q 'R.drawable.ic_center_logo' "$PROJECT/app/src/main/java/com/imam/muttaqeen/v9/feature/authentication/LoginScreen.kt"
echo "ORIGINAL_CENTER_LOGO_INTEGRATION=PASS"
