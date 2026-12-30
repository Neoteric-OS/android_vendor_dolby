#!/usr/bin/env python3
#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

import sys
from pathlib import Path
from runpy import run_path

if __name__ == '__main__':
    script = Path(__file__).resolve().with_name('extract-files.py')
    sys.argv.insert(1, '--regenerate_makefiles')
    run_path(str(script), run_name='__main__')
