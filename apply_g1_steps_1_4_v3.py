
# -*- coding: utf-8 -*-
import os, subprocess
git add -A
git commit -m "fix(reports): correct ZXing reflection signature (int.class) in PdfReportDesign QR generator"
git push
.\gradlew :app:assembleDebug