#!/usr/bin/env python3
#
# SPDX-FileCopyrightText: 2025-2026 The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

import sys
from copy import copy
from pathlib import Path
from tempfile import TemporaryDirectory

android_root = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(android_root / 'tools/extract-utils'))

from extract_utils.bp_builder import FileBpBuilder
from extract_utils.bp_encoder import BpJSONEncoder
from extract_utils.fixups_blob import (
    blob_fixup,
    blob_fixups_user_type,
)

from extract_utils.main import (
    ExtractUtils,
    ExtractUtilsModule,
)
from extract_utils.makefiles import write_elfs_package, write_packages_inclusion

blob_fixups: blob_fixups_user_type = {
    'vendor/bin/hw/vendor.dolby.media.c2-default-service-dax': blob_fixup()
        # Patch AIDL (0x150 -> 0x160) and HIDL (0x110 -> 0x120) ComponentStore sizes for Android 17
        .binary_regex_replace(
            rb'\x71\x03\x00\x94\x00\*\x80\x52\xf3\x03\x00\x94',
            b'\x71\x03\x00\x94\x00\x2c\x80\x52\xf3\x03\x00\x94',
        )
        .binary_regex_replace(
            rb'\x0e\x03\x00\x94\x00\x22\x80\x52\x3c\x03\x00\x94',
            b'\x0e\x03\x00\x94\x00\x24\x80\x52\x3c\x03\x00\x94',
        ),
    'vendor/lib64/soundfx/libswdapaidl.so': blob_fixup()
        # Bypass Sony device check (dolby::DlbGenClass2::check) in DapSwEffectContext::init
        .binary_regex_replace(
            rb'\x84\xdc\x0a\x91\xa3\x02\x00\x12\x21\x00\x80\x52',
            b'\x84\xdc\x0a\x91\x23\x00\x80\x52\x21\x00\x80\x52',
        )
        # Use SL_IID_DAP descriptor type so AudioFlinger does not suspend global DAP
        .binary_regex_replace(
            rb'fa81dbde-588b-11ed-9b6a-0242ac120002',
            b'46d279d9-9be7-453d-9d7c-ef937f675587',
        ),
    'vendor/lib64/soundfx/libswgamedapaidl.so': blob_fixup()
        # Bypass Sony device check (dolby::DlbGenClass2::check)
        .binary_regex_replace(
            rb'\x84\x64\x0a\x91\xa3\x02\x00\x12\xe1\x03\x1f\*',
            b'\x84\x64\x0a\x91\x23\x00\x80\x52\xe1\x03\x1f\x2a',
        ),
}  # fmt: skip


class DolbyModule(ExtractUtilsModule):
    def cleanup(self):
        # The vendor output directory is also the source repository.
        # Let extract-utils overwrite only the files in proprietary-files.txt.
        pass

    def write_makefiles(self, legacy, extract_factory):
        # Stage generation so the empty BoardConfigVendor.mk never replaces ours.
        root = Path(self.vendor_path)
        with TemporaryDirectory(dir=root) as tmp:
            output = Path(tmp)
            (output / 'proprietary').symlink_to(root / 'proprietary')
            staged = copy(self)
            staged.vendor_path = tmp
            ExtractUtilsModule.write_makefiles(staged, legacy, extract_factory)
            for name in ('Android.bp', 'Android.mk', 'dolby-vendor.mk'):
                (output / name).replace(root / name)


def write_dolby_packages(ctx, packages):
    # These EXTRACT_ONLY prebuilts need properties the default rules omit.
    files = blobs.file_list.all_files
    encoder = BpJSONEncoder(legacy=ctx.legacy)
    names = []

    def add_service(binary, service):
        file = files.get_file(f'vendor/bin/hw/{binary}')
        builder = FileBpBuilder(file, len('vendor/bin/'), 'proprietary', encoder)
        builder.set_owner(packages.vendor)
        package = write_elfs_package([file], builder, packages, is_bin=True)
        if package is None:
            return
        etc = 'proprietary/vendor/etc'
        builder.set('init_rc', [f'{etc}/init/{service}.rc'])
        builder.set('vintf_fragments', [f'{etc}/vintf/manifest/{service}.xml'])
        builder.write(ctx.bp_out)
        names.append(package)

    add_service('vendor.dolby.dms.service', 'dms-service')
    codec = 'vendor.dolby.media.c2-default-service-dax'
    add_service(codec, codec)
    write_packages_inclusion(names, ctx.product_mk_out)


module = DolbyModule(
    'dolby',
    'neoteric',
    blob_fixups=blob_fixups,
    device_rel_path='vendor/dolby',
    skip_main_proprietary_file=True,
)
module.vendor_rel_path = module.device_rel_path
module.vendor_path = module.device_path
module.vendor_rro_path = str(Path(module.vendor_path) / 'rro_overlays')
blobs = module.add_proprietary_file(
    'proprietary-files.txt',
    post_makefile_generation_fn=write_dolby_packages,
)

if __name__ == '__main__':
    utils = ExtractUtils.device(module)
    utils.run()
