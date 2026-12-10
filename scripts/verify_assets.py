"""
scripts/verify_assets.py
Comprehensive verification script for MPVX Player assets.
Verifies file existence, pixel dimensions, color modes, and file size constraints.
"""

import os
import xml.etree.ElementTree as ET
from PIL import Image

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def verify_all():
    print("=== MPVX Asset Verification Starting ===")
    errors = []

    # 1. VectorDrawables Check
    xml_files = [
        "app/src/main/res/drawable/ic_launcher_background.xml",
        "app/src/main/res/drawable/ic_launcher_foreground.xml",
        "app/src/main/res/drawable/ic_launcher_monochrome.xml",
        "app/src/main/res/drawable/ic_kr_splash_logo.xml",
        "app/src/main/res/drawable/ic_mpvx_splash_logo.xml",
        "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
        "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
    ]
    for rel_path in xml_files:
        full_path = os.path.join(PROJECT_ROOT, rel_path)
        if not os.path.exists(full_path):
            errors.append(f"Missing XML file: {rel_path}")
            continue
        try:
            tree = ET.parse(full_path)
            root = tree.getroot()
            print(f" [PASS] XML Valid: {rel_path} (root: <{root.tag}>)")
        except Exception as e:
            errors.append(f"Invalid XML in {rel_path}: {e}")

    # 2. Mipmap Density Check
    expected_mipmaps = {
        "mipmap-mdpi/ic_launcher.png": (48, 48),
        "mipmap-mdpi/ic_launcher_round.png": (48, 48),
        "mipmap-mdpi/ic_launcher_foreground.png": (108, 108),
        "mipmap-hdpi/ic_launcher.png": (72, 72),
        "mipmap-hdpi/ic_launcher_round.png": (72, 72),
        "mipmap-hdpi/ic_launcher_foreground.png": (162, 162),
        "mipmap-xhdpi/ic_launcher.png": (96, 96),
        "mipmap-xhdpi/ic_launcher_round.png": (96, 96),
        "mipmap-xhdpi/ic_launcher_foreground.png": (216, 216),
        "mipmap-xhdpi/banner.png": (320, 180),
        "mipmap-xxhdpi/ic_launcher.png": (144, 144),
        "mipmap-xxhdpi/ic_launcher_round.png": (144, 144),
        "mipmap-xxhdpi/ic_launcher_foreground.png": (324, 324),
        "mipmap-xxxhdpi/ic_launcher.png": (192, 192),
        "mipmap-xxxhdpi/ic_launcher_round.png": (192, 192),
        "mipmap-xxxhdpi/ic_launcher_foreground.png": (432, 432),
    }

    for rel_sub, (w, h) in expected_mipmaps.items():
        p = os.path.join(PROJECT_ROOT, "app", "src", "main", "res", rel_sub)
        if not os.path.exists(p):
            errors.append(f"Missing mipmap file: {rel_sub}")
            continue
        with Image.open(p) as img:
            if img.size != (w, h):
                errors.append(f"Wrong dimensions for {rel_sub}: expected ({w}, {h}), got {img.size}")
            else:
                print(f" [PASS] Mipmap: {rel_sub} -> {img.size}")

    # 3. 512x512 Store Icons Check
    icon_paths = [
        "store_assets/PlayStore_App_Icon_512x512.png",
        "fastlane/metadata/android/en-US/images/icon.png",
        "docs/assets/icon.png",
        "app/src/main/ic_launcher-playstore.png",
    ]
    for rel_path in icon_paths:
        p = os.path.join(PROJECT_ROOT, rel_path)
        if not os.path.exists(p):
            errors.append(f"Missing icon: {rel_path}")
            continue
        with Image.open(p) as img:
            sz = os.path.getsize(p)
            if img.size != (512, 512):
                errors.append(f"Wrong icon size in {rel_path}: {img.size}")
            if sz > 1024 * 1024:
                errors.append(f"Icon file exceeds 1024 KB: {rel_path} ({sz} bytes)")
            print(f" [PASS] 512 Icon: {rel_path} -> {img.size}, mode={img.mode}, {sz/1024:.1f} KB")

    # 4. 1024x500 Feature Graphics Check
    feat_paths = [
        "store_assets/PlayStore_Feature_Graphic_1024x500.png",
        "fastlane/metadata/android/en-US/images/featureGraphic.png",
        "docs/assets/banner.png",
    ]
    for rel_path in feat_paths:
        p = os.path.join(PROJECT_ROOT, rel_path)
        if not os.path.exists(p):
            errors.append(f"Missing feature graphic: {rel_path}")
            continue
        with Image.open(p) as img:
            sz = os.path.getsize(p)
            if img.size != (1024, 500):
                errors.append(f"Wrong feature graphic size in {rel_path}: {img.size}")
            if img.mode != "RGB":
                errors.append(f"Feature graphic MUST have mode RGB (strictly no alpha): {rel_path} has {img.mode}")
            if sz > 15 * 1024 * 1024:
                errors.append(f"Feature graphic exceeds 15 MB: {rel_path}")
            print(f" [PASS] Feature Graphic: {rel_path} -> {img.size}, mode={img.mode}, {sz/1024:.1f} KB")

    # 5. Promotional Mockups Check (1080x2400)
    mockup_files = [
        "1_dual_engine_4k.png",
        "2_hud_layout_editor.png",
        "3_smart_media_browser.png",
        "4_adaptive_light_dock.png",
        "5_material3_themes.png",
        "6_music_studio_dsp.png",
        "7_network_nas_streaming.png",
        "8_private_video_vault.png",
    ]

    for mfile in mockup_files:
        for folder in ["store_assets/phone_mockups", "fastlane/metadata/android/en-US/images/phoneScreenshots"]:
            p = os.path.join(PROJECT_ROOT, folder, mfile)
            if not os.path.exists(p):
                errors.append(f"Missing mockup: {folder}/{mfile}")
                continue
            with Image.open(p) as img:
                if img.size != (1080, 2400):
                    errors.append(f"Wrong mockup size in {folder}/{mfile}: {img.size}")
                else:
                    print(f" [PASS] Mockup: {folder}/{mfile} -> {img.size}")

    if errors:
        print("\n❌ Verification FAILED with errors:")
        for err in errors:
            print(f"  - {err}")
        return False
    else:
        print("\n✅ ALL ASSET VERIFICATION CHECKS PASSED PERFECTLY!")
        return True

if __name__ == "__main__":
    success = verify_all()
    exit(0 if success else 1)
