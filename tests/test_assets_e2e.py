"""
MPVX Player - End-to-End Asset Validation Test Suite
Automated, requirement-driven, opaque-box E2E test suite validating all acceptance criteria
from ORIGINAL_REQUEST.md and PROJECT.md for the MPVX Player logo and store asset redesign.

Tiers:
  - Tier 1: Feature Coverage (>=5 checks per feature for F1..F6)
  - Tier 2: Boundary & Corner Cases (Dimensions, Channel Modes, File Sizes, Safe Zones, Non-triviality)
  - Tier 3: Cross-Feature Combinations (AAPT2/Gradle Compilation, Vector-to-Raster Color Palette, Referential Integrity)
  - Tier 4: Real-World Store Acceptance (Full Store Deployment Readiness Audit across all target directories)
"""

import os
import sys
import math
import glob
import json
import subprocess
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path
from PIL import Image
import numpy as np

# Root directory of the MPVX project
REPO_ROOT = Path(__file__).resolve().parent.parent

# Standard XML Namespaces
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
AAPT_NS = "{http://schemas.android.com/aapt}"


def get_image_info(path):
    """Utility to safely extract image metadata and pixel array."""
    with Image.open(path) as img:
        img_format = img.format
        mode = img.mode
        size = img.size
        # Force load into memory to verify stream integrity
        img.load()
        arr = np.array(img)
    file_size = os.path.getsize(path)
    return {
        "path": str(path),
        "format": img_format,
        "mode": mode,
        "size": size,
        "width": size[0],
        "height": size[1],
        "file_size": file_size,
        "array": arr,
    }


# ==============================================================================
# Tier 1: Feature Coverage (F1 to F6)
# ==============================================================================

class TestTier1FeatureCoverage(unittest.TestCase):
    """Tier 1: Feature Coverage (>=5 distinct checks per feature)."""

    # --------------------------------------------------------------------------
    # F1: Vector Adaptive Launcher Icons
    # --------------------------------------------------------------------------
    def test_f1_01_background_vector_xml_exists_and_parses(self):
        """F1.1: ic_launcher_background.xml exists in app/src/main/res/drawable/ and is valid XML."""
        xml_path = REPO_ROOT / "app/src/main/res/drawable/ic_launcher_background.xml"
        self.assertTrue(xml_path.exists(), f"Missing vector background: {xml_path}")
        tree = ET.parse(xml_path)
        root = tree.getroot()
        self.assertEqual(root.tag, "vector", f"Root tag must be <vector>, got <{root.tag}>")
        paths = root.findall(".//path")
        self.assertGreaterEqual(len(paths), 1, "Vector background must contain at least one <path>")

    def test_f1_02_foreground_vector_xml_exists_and_parses(self):
        """F1.2: ic_launcher_foreground.xml exists in app/src/main/res/drawable/ and is valid XML."""
        xml_path = REPO_ROOT / "app/src/main/res/drawable/ic_launcher_foreground.xml"
        self.assertTrue(xml_path.exists(), f"Missing vector foreground: {xml_path}")
        tree = ET.parse(xml_path)
        root = tree.getroot()
        self.assertEqual(root.tag, "vector", f"Root tag must be <vector>, got <{root.tag}>")
        paths = root.findall(".//path")
        self.assertGreaterEqual(len(paths), 1, "Vector foreground must contain at least one <path>")

    def test_f1_03_monochrome_vector_xml_exists_and_parses(self):
        """F1.3: ic_launcher_monochrome.xml exists and defines monochrome layer for Material You."""
        xml_path = REPO_ROOT / "app/src/main/res/drawable/ic_launcher_monochrome.xml"
        self.assertTrue(xml_path.exists(), f"Missing monochrome vector: {xml_path}")
        tree = ET.parse(xml_path)
        root = tree.getroot()
        self.assertEqual(root.tag, "vector", f"Root tag must be <vector>, got <{root.tag}>")
        paths = root.findall(".//path")
        self.assertGreaterEqual(len(paths), 1, "Monochrome vector must define path geometry")

    def test_f1_04_splash_logo_vector_xml_exists_and_parses(self):
        """F1.4: Splash logo vector (ic_mpvx_splash_logo.xml or ic_kr_splash_logo.xml) exists and parses cleanly."""
        splash_mpvx = REPO_ROOT / "app/src/main/res/drawable/ic_mpvx_splash_logo.xml"
        splash_kr = REPO_ROOT / "app/src/main/res/drawable/ic_kr_splash_logo.xml"
        exists = splash_mpvx.exists() or splash_kr.exists()
        self.assertTrue(exists, "Neither ic_mpvx_splash_logo.xml nor ic_kr_splash_logo.xml found in res/drawable")
        chosen = splash_mpvx if splash_mpvx.exists() else splash_kr
        tree = ET.parse(chosen)
        root = tree.getroot()
        self.assertEqual(root.tag, "vector", f"Splash root tag must be <vector>, got <{root.tag}>")

    def test_f1_05_vector_viewport_dimensions_conform_to_android_spec(self):
        """F1.5: Adaptive launcher vector dimensions conform to 108dp x 108dp viewport spec."""
        for filename in ["ic_launcher_background.xml", "ic_launcher_foreground.xml", "ic_launcher_monochrome.xml"]:
            xml_path = REPO_ROOT / f"app/src/main/res/drawable/{filename}"
            if not xml_path.exists():
                self.fail(f"Required vector XML {filename} does not exist")
            root = ET.parse(xml_path).getroot()
            width = root.attrib.get(f"{ANDROID_NS}width")
            height = root.attrib.get(f"{ANDROID_NS}height")
            viewport_w = root.attrib.get(f"{ANDROID_NS}viewportWidth")
            viewport_h = root.attrib.get(f"{ANDROID_NS}viewportHeight")
            self.assertEqual(width, "108dp", f"{filename} android:width must be 108dp, got {width}")
            self.assertEqual(height, "108dp", f"{filename} android:height must be 108dp, got {height}")
            self.assertEqual(viewport_w, "108", f"{filename} viewportWidth must be 108, got {viewport_w}")
            self.assertEqual(viewport_h, "108", f"{filename} viewportHeight must be 108, got {viewport_h}")

    def test_f1_06_adaptive_icon_wrappers_exist_and_wire_layers(self):
        """F1.6: mipmap-anydpi-v26 contains ic_launcher.xml & ic_launcher_round.xml referencing vector layers."""
        for name in ["ic_launcher.xml", "ic_launcher_round.xml"]:
            wrapper_path = REPO_ROOT / f"app/src/main/res/mipmap-anydpi-v26/{name}"
            self.assertTrue(wrapper_path.exists(), f"Missing adaptive wrapper {wrapper_path}")
            root = ET.parse(wrapper_path).getroot()
            self.assertEqual(root.tag, "adaptive-icon", f"{name} root must be <adaptive-icon>")
            bg = root.find("background")
            fg = root.find("foreground")
            self.assertIsNotNone(bg, f"{name} missing <background> tag")
            self.assertIsNotNone(fg, f"{name} missing <foreground> tag")
            self.assertEqual(bg.attrib.get(f"{ANDROID_NS}drawable"), "@drawable/ic_launcher_background")
            self.assertEqual(fg.attrib.get(f"{ANDROID_NS}drawable"), "@drawable/ic_launcher_foreground")

    # --------------------------------------------------------------------------
    # F2: Mipmap Raster Density Icons & Android TV Banner
    # --------------------------------------------------------------------------
    def test_f2_01_mdpi_density_icons_exist_and_match_dimensions(self):
        """F2.1: mipmap-mdpi icons exist: ic_launcher (48x48), ic_launcher_round (48x48), foreground (108x108)."""
        base = REPO_ROOT / "app/src/main/res/mipmap-mdpi"
        for name, expected_dim in [("ic_launcher.png", (48, 48)), ("ic_launcher_round.png", (48, 48)), ("ic_launcher_foreground.png", (108, 108))]:
            p = base / name
            self.assertTrue(p.exists(), f"Missing {p}")
            info = get_image_info(p)
            self.assertEqual(info["size"], expected_dim, f"{p} dimension mismatch")

    def test_f2_02_hdpi_density_icons_exist_and_match_dimensions(self):
        """F2.2: mipmap-hdpi icons exist: ic_launcher (72x72), ic_launcher_round (72x72), foreground (162x162)."""
        base = REPO_ROOT / "app/src/main/res/mipmap-hdpi"
        for name, expected_dim in [("ic_launcher.png", (72, 72)), ("ic_launcher_round.png", (72, 72)), ("ic_launcher_foreground.png", (162, 162))]:
            p = base / name
            self.assertTrue(p.exists(), f"Missing {p}")
            info = get_image_info(p)
            self.assertEqual(info["size"], expected_dim, f"{p} dimension mismatch")

    def test_f2_03_xhdpi_density_icons_exist_and_match_dimensions(self):
        """F2.3: mipmap-xhdpi icons exist: ic_launcher (96x96), ic_launcher_round (96x96), foreground (216x216)."""
        base = REPO_ROOT / "app/src/main/res/mipmap-xhdpi"
        for name, expected_dim in [("ic_launcher.png", (96, 96)), ("ic_launcher_round.png", (96, 96)), ("ic_launcher_foreground.png", (216, 216))]:
            p = base / name
            self.assertTrue(p.exists(), f"Missing {p}")
            info = get_image_info(p)
            self.assertEqual(info["size"], expected_dim, f"{p} dimension mismatch")

    def test_f2_04_xxhdpi_density_icons_exist_and_match_dimensions(self):
        """F2.4: mipmap-xxhdpi icons exist: ic_launcher (144x144), ic_launcher_round (144x144), foreground (324x324)."""
        base = REPO_ROOT / "app/src/main/res/mipmap-xxhdpi"
        for name, expected_dim in [("ic_launcher.png", (144, 144)), ("ic_launcher_round.png", (144, 144)), ("ic_launcher_foreground.png", (324, 324))]:
            p = base / name
            self.assertTrue(p.exists(), f"Missing {p}")
            info = get_image_info(p)
            self.assertEqual(info["size"], expected_dim, f"{p} dimension mismatch")

    def test_f2_05_xxxhdpi_density_icons_exist_and_match_dimensions(self):
        """F2.5: mipmap-xxxhdpi icons exist: ic_launcher (192x192), ic_launcher_round (192x192), foreground (432x432)."""
        base = REPO_ROOT / "app/src/main/res/mipmap-xxxhdpi"
        for name, expected_dim in [("ic_launcher.png", (192, 192)), ("ic_launcher_round.png", (192, 192)), ("ic_launcher_foreground.png", (432, 432))]:
            p = base / name
            self.assertTrue(p.exists(), f"Missing {p}")
            info = get_image_info(p)
            self.assertEqual(info["size"], expected_dim, f"{p} dimension mismatch")

    def test_f2_06_android_tv_leanback_banner_exists_and_matches_dimensions(self):
        """F2.6: Android TV Leanback Banner exists at app/src/main/res/mipmap-xhdpi/banner.png with 320x180 px."""
        banner_path = REPO_ROOT / "app/src/main/res/mipmap-xhdpi/banner.png"
        self.assertTrue(banner_path.exists(), f"Missing Android TV Leanback banner at {banner_path}")
        info = get_image_info(banner_path)
        self.assertEqual(info["size"], (320, 180), f"TV Banner must be 320x180 px, got {info['size']}")

    # --------------------------------------------------------------------------
    # F3: Android Project Integration & Manifest Reference
    # --------------------------------------------------------------------------
    def test_f3_01_manifest_parses_cleanly(self):
        """F3.1: AndroidManifest.xml exists and is well-formed XML."""
        manifest_path = REPO_ROOT / "app/src/main/AndroidManifest.xml"
        self.assertTrue(manifest_path.exists(), f"Missing AndroidManifest: {manifest_path}")
        tree = ET.parse(manifest_path)
        root = tree.getroot()
        self.assertEqual(root.tag, "manifest")

    def test_f3_02_manifest_icon_attribute_referenced(self):
        """F3.2: AndroidManifest <application> defines android:icon="@mipmap/ic_launcher"."""
        manifest_path = REPO_ROOT / "app/src/main/AndroidManifest.xml"
        root = ET.parse(manifest_path).getroot()
        app = root.find("application")
        self.assertIsNotNone(app, "Missing <application> tag in AndroidManifest.xml")
        icon_attr = app.attrib.get(f"{ANDROID_NS}icon")
        self.assertEqual(icon_attr, "@mipmap/ic_launcher", f"android:icon must be @mipmap/ic_launcher, got {icon_attr}")

    def test_f3_03_manifest_round_icon_attribute_referenced(self):
        """F3.3: AndroidManifest <application> defines android:roundIcon="@mipmap/ic_launcher_round"."""
        manifest_path = REPO_ROOT / "app/src/main/AndroidManifest.xml"
        root = ET.parse(manifest_path).getroot()
        app = root.find("application")
        self.assertIsNotNone(app, "Missing <application> tag in AndroidManifest.xml")
        round_icon_attr = app.attrib.get(f"{ANDROID_NS}roundIcon")
        self.assertEqual(round_icon_attr, "@mipmap/ic_launcher_round", f"android:roundIcon must be @mipmap/ic_launcher_round, got {round_icon_attr}")

    def test_f3_04_manifest_banner_attribute_referenced(self):
        """F3.4: AndroidManifest <application> defines android:banner="@mipmap/banner" for Android TV."""
        manifest_path = REPO_ROOT / "app/src/main/AndroidManifest.xml"
        root = ET.parse(manifest_path).getroot()
        app = root.find("application")
        self.assertIsNotNone(app, "Missing <application> tag in AndroidManifest.xml")
        banner_attr = app.attrib.get(f"{ANDROID_NS}banner")
        self.assertEqual(banner_attr, "@mipmap/banner", f"android:banner must be @mipmap/banner, got {banner_attr}")

    def test_f3_05_splash_theme_configuration_references_valid_drawable(self):
        """F3.5: Android 12+ splash theme references an existing splash drawable in res/drawable."""
        themes_v31 = REPO_ROOT / "app/src/main/res/values-v31/themes.xml"
        self.assertTrue(themes_v31.exists(), f"Missing {themes_v31}")
        root = ET.parse(themes_v31).getroot()
        # Find item with name="android:windowSplashScreenAnimatedIcon"
        splash_icon_ref = None
        for item in root.findall(".//item"):
            if item.attrib.get("name") == "android:windowSplashScreenAnimatedIcon":
                splash_icon_ref = item.text.strip() if item.text else ""
                break
        self.assertIsNotNone(splash_icon_ref, "Missing android:windowSplashScreenAnimatedIcon item in values-v31/themes.xml")
        self.assertTrue(splash_icon_ref.startswith("@drawable/"), f"Splash icon ref must start with @drawable/, got {splash_icon_ref}")
        drawable_name = splash_icon_ref.replace("@drawable/", "")
        drawable_file = REPO_ROOT / f"app/src/main/res/drawable/{drawable_name}.xml"
        self.assertTrue(drawable_file.exists(), f"Splash icon drawable {drawable_file} referenced in theme does not exist")

    # --------------------------------------------------------------------------
    # F4: 512x512 Google Play Store App Icon
    # --------------------------------------------------------------------------
    def test_f4_01_playstore_512_icon_exists_in_store_assets(self):
        """F4.1: 512x512 App Icon exists in store directory (store_assets/PlayStore_App_Icon_512x512.png or store_assets/icon_512.png)."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_App_Icon_512x512.png",
            REPO_ROOT / "store_assets/icon_512.png",
            REPO_ROOT / "PlayStore_App_Icon_512x512.png",
        ]
        found = any(p.exists() for p in candidates)
        self.assertTrue(found, f"Play Store 512x512 icon missing in store_assets (checked: {[str(c) for c in candidates]})")

    def test_f4_02_playstore_512_icon_exact_dimensions(self):
        """F4.2: Play Store 512 icon has exact dimensions of (512, 512) pixels."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_App_Icon_512x512.png",
            REPO_ROOT / "store_assets/icon_512.png",
            REPO_ROOT / "PlayStore_App_Icon_512x512.png",
        ]
        chosen = next((p for p in candidates if p.exists()), None)
        self.assertIsNotNone(chosen, "Play Store icon not found")
        info = get_image_info(chosen)
        self.assertEqual(info["size"], (512, 512), f"Icon dimensions must be (512, 512), got {info['size']}")

    def test_f4_03_playstore_512_icon_format_and_color_mode(self):
        """F4.3: Play Store 512 icon is a valid 32-bit PNG with RGBA or RGB color mode."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_App_Icon_512x512.png",
            REPO_ROOT / "store_assets/icon_512.png",
            REPO_ROOT / "PlayStore_App_Icon_512x512.png",
        ]
        chosen = next((p for p in candidates if p.exists()), None)
        self.assertIsNotNone(chosen, "Play Store icon not found")
        info = get_image_info(chosen)
        self.assertEqual(info["format"], "PNG", f"Icon format must be PNG, got {info['format']}")
        self.assertIn(info["mode"], ["RGBA", "RGB"], f"Icon color mode must be RGBA or RGB, got {info['mode']}")

    def test_f4_04_playstore_512_icon_file_size_limit(self):
        """F4.4: Play Store 512 icon file size does not exceed 1024 KB (1,048,576 bytes)."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_App_Icon_512x512.png",
            REPO_ROOT / "store_assets/icon_512.png",
            REPO_ROOT / "PlayStore_App_Icon_512x512.png",
        ]
        chosen = next((p for p in candidates if p.exists()), None)
        self.assertIsNotNone(chosen, "Play Store icon not found")
        size_bytes = os.path.getsize(chosen)
        max_bytes = 1024 * 1024
        self.assertLessEqual(size_bytes, max_bytes, f"Icon file size {size_bytes} exceeds 1MB limit ({max_bytes} bytes)")
        self.assertGreater(size_bytes, 1024, "Icon file size is suspiciously small (< 1KB)")

    def test_f4_05_playstore_512_icon_fastlane_or_docs_deployment(self):
        """F4.5: App icon is deployed to publishing pipeline (fastlane/metadata/.../icon.png or docs/assets/icon.png)."""
        candidates = [
            REPO_ROOT / "fastlane/metadata/android/en-US/images/icon.png",
            REPO_ROOT / "docs/assets/icon.png",
            REPO_ROOT / "app/src/main/ic_launcher-playstore.png",
        ]
        found = any(p.exists() for p in candidates)
        self.assertTrue(found, f"Play Store icon not deployed to fastlane, docs, or app root (checked: {[str(c) for c in candidates]})")

    # --------------------------------------------------------------------------
    # F5: 1024x500 Google Play Store Feature Graphic Banner
    # --------------------------------------------------------------------------
    def test_f5_01_feature_graphic_exists_in_store_assets(self):
        """F5.1: Feature Graphic exists in store directory (store_assets/PlayStore_Feature_Graphic_1024x500.png or store_assets/feature_graphic_1024x500.png)."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_Feature_Graphic_1024x500.png",
            REPO_ROOT / "store_assets/feature_graphic_1024x500.png",
            REPO_ROOT / "PlayStore_Feature_Graphic_1024x500.png",
        ]
        found = any(p.exists() for p in candidates)
        self.assertTrue(found, f"Feature Graphic missing in store_assets (checked: {[str(c) for c in candidates]})")

    def test_f5_02_feature_graphic_exact_dimensions_1024x500(self):
        """F5.2: Feature Graphic has exact dimensions of (1024, 500) pixels."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_Feature_Graphic_1024x500.png",
            REPO_ROOT / "store_assets/feature_graphic_1024x500.png",
            REPO_ROOT / "PlayStore_Feature_Graphic_1024x500.png",
        ]
        chosen = next((p for p in candidates if p.exists()), None)
        self.assertIsNotNone(chosen, "Feature Graphic not found")
        info = get_image_info(chosen)
        self.assertEqual(info["size"], (1024, 500), f"Feature graphic dimensions must be (1024, 500), got {info['size']}")

    def test_f5_03_feature_graphic_strictly_rgb_mode_no_alpha(self):
        """F5.3: Feature Graphic is strictly RGB (24-bit NO alpha channel, mandated by Google Play Console)."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_Feature_Graphic_1024x500.png",
            REPO_ROOT / "store_assets/feature_graphic_1024x500.png",
            REPO_ROOT / "PlayStore_Feature_Graphic_1024x500.png",
        ]
        chosen = next((p for p in candidates if p.exists()), None)
        self.assertIsNotNone(chosen, "Feature Graphic not found")
        info = get_image_info(chosen)
        self.assertEqual(info["mode"], "RGB", f"Google Play Console mandates 24-bit RGB (strictly NO alpha channel). Got {info['mode']}")

    def test_f5_04_feature_graphic_file_size_limit_15mb(self):
        """F5.4: Feature Graphic file size does not exceed 15 MB (15 * 1024 * 1024 bytes)."""
        candidates = [
            REPO_ROOT / "store_assets/PlayStore_Feature_Graphic_1024x500.png",
            REPO_ROOT / "store_assets/feature_graphic_1024x500.png",
            REPO_ROOT / "PlayStore_Feature_Graphic_1024x500.png",
        ]
        chosen = next((p for p in candidates if p.exists()), None)
        self.assertIsNotNone(chosen, "Feature Graphic not found")
        size_bytes = os.path.getsize(chosen)
        max_bytes = 15 * 1024 * 1024
        self.assertLessEqual(size_bytes, max_bytes, f"Feature Graphic size {size_bytes} exceeds 15MB limit")
        self.assertGreater(size_bytes, 10240, "Feature Graphic size is suspiciously small (< 10KB)")

    def test_f5_05_feature_graphic_fastlane_or_docs_deployment(self):
        """F5.5: Feature Graphic is deployed to publishing directories (fastlane/metadata/.../featureGraphic.png or docs/assets/banner.png)."""
        candidates = [
            REPO_ROOT / "fastlane/metadata/android/en-US/images/featureGraphic.png",
            REPO_ROOT / "docs/assets/banner.png",
        ]
        found = any(p.exists() for p in candidates)
        self.assertTrue(found, f"Feature graphic not deployed to fastlane or docs (checked: {[str(c) for c in candidates]})")

    # --------------------------------------------------------------------------
    # F6: Promotional Presentation Mockups
    # --------------------------------------------------------------------------
    def test_f6_01_promotional_mockups_directory_exists(self):
        """F6.1: Promotional mockups directory exists (store_assets/phone_mockups/ or fastlane/.../phoneScreenshots/)."""
        candidates = [
            REPO_ROOT / "store_assets/phone_mockups",
            REPO_ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots",
        ]
        found = any(p.exists() and p.is_dir() for p in candidates)
        self.assertTrue(found, f"Mockups directory not found (checked: {[str(c) for c in candidates]})")

    def test_f6_02_promotional_mockups_count_at_least_one(self):
        """F6.2: Mockups directory contains at least 1 promotional image file (PNG/JPG)."""
        mockup_dirs = [
            REPO_ROOT / "store_assets/phone_mockups",
            REPO_ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots",
        ]
        images = []
        for d in mockup_dirs:
            if d.exists() and d.is_dir():
                images.extend(list(d.glob("*.png")) + list(d.glob("*.jpg")))
        self.assertGreaterEqual(len(images), 1, f"Expected at least 1 mockup screenshot, found {len(images)}")

    def test_f6_03_promotional_mockups_dimensions_standard_portrait(self):
        """F6.3: Mockups have valid portrait presentation dimensions (e.g., 1080x2400 or portrait aspect ratio > 1.7)."""
        mockup_dirs = [
            REPO_ROOT / "store_assets/phone_mockups",
            REPO_ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots",
        ]
        images = []
        for d in mockup_dirs:
            if d.exists() and d.is_dir():
                images.extend(list(d.glob("*.png")) + list(d.glob("*.jpg")))
        if not images:
            self.skipTest("No mockup images found to validate dimensions")

        for img_path in images:
            info = get_image_info(img_path)
            w, h = info["width"], info["height"]
            self.assertGreater(h, w, f"Mockup {img_path.name} must be portrait (height > width, got {w}x{h})")
            aspect = h / float(w)
            # Portrait phones typically have aspect ratio between 1.7 (16:9) and 2.4 (21:9)
            self.assertTrue(1.7 <= aspect <= 2.5, f"Mockup {img_path.name} aspect ratio {aspect:.2f} out of expected range [1.7, 2.5]")

    def test_f6_04_promotional_mockups_valid_png_and_non_empty(self):
        """F6.4: Mockup images are non-empty valid image files with size > 50KB."""
        mockup_dirs = [
            REPO_ROOT / "store_assets/phone_mockups",
            REPO_ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots",
        ]
        images = []
        for d in mockup_dirs:
            if d.exists() and d.is_dir():
                images.extend(list(d.glob("*.png")) + list(d.glob("*.jpg")))
        if not images:
            self.skipTest("No mockup images found to validate file size")

        for img_path in images:
            size_bytes = os.path.getsize(img_path)
            self.assertGreater(size_bytes, 50 * 1024, f"Mockup {img_path.name} suspiciously small ({size_bytes} bytes < 50KB)")

    def test_f6_05_promotional_mockups_distinct_content(self):
        """F6.5: If multiple mockups are provided, ensure they are visually distinct (not duplicate copies)."""
        mockup_dirs = [
            REPO_ROOT / "store_assets/phone_mockups",
            REPO_ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots",
        ]
        images = []
        for d in mockup_dirs:
            if d.exists() and d.is_dir():
                images.extend(list(d.glob("*.png")) + list(d.glob("*.jpg")))
        if len(images) < 2:
            self.skipTest("Less than 2 mockups found; distinctness check skipped")

        # Compare pixel hashes/means across mockups
        means = []
        for img_path in images[:4]:
            info = get_image_info(img_path)
            means.append(np.mean(info["array"]))
        # Verify that not all means are identical (which would indicate identical files)
        unique_means = len(set(round(m, 2) for m in means))
        self.assertGreater(unique_means, 1, "Mockup images appear to be identical duplicate copies")


# ==============================================================================
# Tier 2: Boundary & Corner Cases
# ==============================================================================

class TestTier2BoundaryAndCornerCases(unittest.TestCase):
    """Tier 2: Boundary & Corner Cases (Dimensions, Channel Modes, File Sizes, Safe Zones, Non-triviality)."""

    def test_t2_01_exact_dimensions_all_raster_targets(self):
        """T2.1: Verify exact pixel dimensions across all target raster images."""
        expected_specs = {
            "app/src/main/res/mipmap-mdpi/ic_launcher.png": (48, 48),
            "app/src/main/res/mipmap-mdpi/ic_launcher_round.png": (48, 48),
            "app/src/main/res/mipmap-mdpi/ic_launcher_foreground.png": (108, 108),
            "app/src/main/res/mipmap-hdpi/ic_launcher.png": (72, 72),
            "app/src/main/res/mipmap-hdpi/ic_launcher_round.png": (72, 72),
            "app/src/main/res/mipmap-hdpi/ic_launcher_foreground.png": (162, 162),
            "app/src/main/res/mipmap-xhdpi/ic_launcher.png": (96, 96),
            "app/src/main/res/mipmap-xhdpi/ic_launcher_round.png": (96, 96),
            "app/src/main/res/mipmap-xhdpi/ic_launcher_foreground.png": (216, 216),
            "app/src/main/res/mipmap-xhdpi/banner.png": (320, 180),
            "app/src/main/res/mipmap-xxhdpi/ic_launcher.png": (144, 144),
            "app/src/main/res/mipmap-xxhdpi/ic_launcher_round.png": (144, 144),
            "app/src/main/res/mipmap-xxhdpi/ic_launcher_foreground.png": (324, 324),
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png": (192, 192),
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png": (192, 192),
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png": (432, 432),
        }
        for rel_path, dim in expected_specs.items():
            p = REPO_ROOT / rel_path
            self.assertTrue(p.exists(), f"Missing raster target {rel_path}")
            info = get_image_info(p)
            self.assertEqual(info["size"], dim, f"Dimension mismatch for {rel_path}: expected {dim}, got {info['size']}")

    def test_t2_02_channel_modes_and_alpha_strictness(self):
        """T2.2: Verify channel modes and strict alpha requirements."""
        # 1. Feature Graphic must be strictly RGB (no alpha)
        banner_candidates = [
            REPO_ROOT / "store_assets/PlayStore_Feature_Graphic_1024x500.png",
            REPO_ROOT / "store_assets/feature_graphic_1024x500.png",
            REPO_ROOT / "PlayStore_Feature_Graphic_1024x500.png",
            REPO_ROOT / "docs/assets/banner.png",
        ]
        for bp in banner_candidates:
            if bp.exists():
                info = get_image_info(bp)
                self.assertEqual(info["mode"], "RGB", f"Banner {bp.name} must strictly be mode RGB (got {info['mode']})")

        # 2. Foreground icons must support transparency (RGBA)
        fg_paths = list(REPO_ROOT.glob("app/src/main/res/mipmap-*/ic_launcher_foreground.png"))
        self.assertGreater(len(fg_paths), 0, "No foreground icons found")
        for fg in fg_paths:
            info = get_image_info(fg)
            self.assertEqual(info["mode"], "RGBA", f"Foreground icon {fg} must be RGBA to support adaptive layering")

    def test_t2_03_file_size_upper_and_lower_bounds(self):
        """T2.3: Verify file sizes stay within reasonable mobile & store bounds."""
        # Icons < 1MB
        for icon_path in REPO_ROOT.glob("app/src/main/res/mipmap-*/*.png"):
            sz = os.path.getsize(icon_path)
            self.assertLess(sz, 500 * 1024, f"Mipmap icon {icon_path.name} is excessively large ({sz} bytes)")
            self.assertGreater(sz, 100, f"Mipmap icon {icon_path.name} is corrupt/empty ({sz} bytes)")

    def test_t2_04_pixel_variance_and_non_triviality(self):
        """T2.4: Ensure generated images are non-trivial (not solid black, blank, or dummy placeholder)."""
        test_images = [
            REPO_ROOT / "app/src/main/res/mipmap-xxhdpi/ic_launcher.png",
            REPO_ROOT / "app/src/main/res/mipmap-xxhdpi/ic_launcher_foreground.png",
            REPO_ROOT / "app/src/main/res/mipmap-xhdpi/banner.png",
        ]
        for img_path in test_images:
            if not img_path.exists():
                continue
            info = get_image_info(img_path)
            arr = info["array"]
            # Check standard deviation of RGB channels
            std_dev = np.std(arr[..., :3])
            self.assertGreater(std_dev, 15.0, f"Image {img_path.name} has std dev {std_dev:.2f} <= 15.0 (appears flat/monochrome dummy)")

    def test_t2_05_round_icon_transparent_corners(self):
        """T2.5: Verify that ic_launcher_round.png has alpha == 0 at all four outer corners (circular mask applied)."""
        round_icons = list(REPO_ROOT.glob("app/src/main/res/mipmap-*/ic_launcher_round.png"))
        self.assertGreater(len(round_icons), 0, "No round icons found to test")
        for p in round_icons:
            info = get_image_info(p)
            self.assertEqual(info["mode"], "RGBA", f"Round icon {p} must have alpha channel (RGBA)")
            arr = info["array"]
            h, w, c = arr.shape
            # Corners: top-left (0,0), top-right (0, w-1), bottom-left (h-1, 0), bottom-right (h-1, w-1)
            corners = [(0, 0), (0, w - 1), (h - 1, 0), (h - 1, w - 1)]
            for r, c_idx in corners:
                alpha = arr[r, c_idx, 3]
                self.assertEqual(alpha, 0, f"Corner ({r}, {c_idx}) in {p.parent.name}/{p.name} must be fully transparent (alpha=0), got {alpha}")

    def test_t2_06_adaptive_safe_zone_bleed_margin_compliance(self):
        """T2.6: Verify adaptive foreground content is safely positioned within the 72dp center circle."""
        fg_paths = list(REPO_ROOT.glob("app/src/main/res/mipmap-*/ic_launcher_foreground.png"))
        self.assertGreater(len(fg_paths), 0, "No foreground icons found")
        for fg in fg_paths:
            info = get_image_info(fg)
            arr = info["array"]
            h, w = info["height"], info["width"]
            alpha = arr[..., 3]
            # Center of the icon
            cy, cx = h / 2.0, w / 2.0
            # Safe zone radius: 72dp / 108dp * (w / 2) = w / 3
            safe_radius = w / 3.0

            # Compute centroid of non-transparent pixels
            visible_mask = alpha > 30
            self.assertTrue(np.any(visible_mask), f"Foreground icon {fg.name} has no visible pixels")
            y_indices, x_indices = np.where(visible_mask)
            mean_y = np.mean(y_indices)
            mean_x = np.mean(x_indices)

            # Centroid offset from center should be small (within 10% of width)
            dist_from_center = math.hypot(mean_x - cx, mean_y - cy)
            max_offset = w * 0.10
            self.assertLessEqual(dist_from_center, max_offset,
                                 f"Foreground centroid in {fg.parent.name} is off-center by {dist_from_center:.1f}px (max allowed {max_offset:.1f}px)")

            # Check that substantial mass is inside the safe radius
            y_coords, x_coords = np.ogrid[:h, :w]
            dist_map = np.hypot(x_coords - cx, y_coords - cy)
            inside_safe_zone = dist_map <= safe_radius
            safe_visible_pixels = np.count_nonzero(visible_mask & inside_safe_zone)
            total_visible_pixels = np.count_nonzero(visible_mask)

            safe_ratio = safe_visible_pixels / float(total_visible_pixels)
            # At least 60% of the visible foreground pixels must lie inside the 72dp safe zone
            self.assertGreaterEqual(safe_ratio, 0.60,
                                    f"Only {safe_ratio * 100:.1f}% of visible foreground is within safe zone in {fg.parent.name} (min 60% required)")


# ==============================================================================
# Tier 3: Cross-Feature Combinations
# ==============================================================================

class TestTier3CrossFeatureCombinations(unittest.TestCase):
    """Tier 3: Cross-Feature Combinations (Compilation, Color Palette Consistency, Referential Integrity)."""

    def test_t3_01_manifest_to_filesystem_referential_integrity(self):
        """T3.1: Verify AndroidManifest references (@mipmap/ic_launcher, @mipmap/ic_launcher_round, @mipmap/banner) map to real files."""
        manifest_path = REPO_ROOT / "app/src/main/AndroidManifest.xml"
        root = ET.parse(manifest_path).getroot()
        app = root.find("application")
        icon_ref = app.attrib.get(f"{ANDROID_NS}icon")
        round_ref = app.attrib.get(f"{ANDROID_NS}roundIcon")
        banner_ref = app.attrib.get(f"{ANDROID_NS}banner")

        self.assertEqual(icon_ref, "@mipmap/ic_launcher")
        self.assertEqual(round_ref, "@mipmap/ic_launcher_round")
        self.assertEqual(banner_ref, "@mipmap/banner")

        # Check that ic_launcher resolves to either anydpi-v26 xml or raster pngs
        anydpi_launcher = REPO_ROOT / "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml"
        mdpi_launcher = REPO_ROOT / "app/src/main/res/mipmap-mdpi/ic_launcher.png"
        self.assertTrue(anydpi_launcher.exists() or mdpi_launcher.exists(), "Manifest @mipmap/ic_launcher does not resolve")

        # Check banner resolves to mipmap-xhdpi/banner.png
        tv_banner = REPO_ROOT / "app/src/main/res/mipmap-xhdpi/banner.png"
        self.assertTrue(tv_banner.exists(), "Manifest @mipmap/banner does not resolve to banner.png")

    def test_t3_02_vector_to_raster_color_palette_consistency(self):
        """T3.2: Verify Obsidian Electric Neon color palette consistency between vector XML and raster PNGs."""
        # 1. Inspect Vector XMLs for signature colors
        fg_xml_path = REPO_ROOT / "app/src/main/res/drawable/ic_launcher_foreground.xml"
        bg_xml_path = REPO_ROOT / "app/src/main/res/drawable/ic_launcher_background.xml"
        self.assertTrue(fg_xml_path.exists(), "Missing foreground XML")
        self.assertTrue(bg_xml_path.exists(), "Missing background XML")

        fg_text = fg_xml_path.read_text(encoding="utf-8").upper()
        bg_text = bg_xml_path.read_text(encoding="utf-8").upper()

        # Check Cyan / Azure / Teal presence in vector
        cyan_markers = ["00F2FE", "00E5FF", "38BDF8", "00F5FF"]
        has_cyan_vector = any(m in fg_text or m in bg_text for m in cyan_markers)
        self.assertTrue(has_cyan_vector, "Vector drawables do not contain signature Electric Cyan/Azure palette stops")

        # 2. Inspect Raster PNG for Obsidian dark base and Cyan/Neon highlights
        raster_icon = REPO_ROOT / "app/src/main/res/mipmap-xxhdpi/ic_launcher.png"
        if not raster_icon.exists():
            raster_icon = REPO_ROOT / "PlayStore_App_Icon_512x512.png"
        self.assertTrue(raster_icon.exists(), "Missing raster icon for palette verification")

        info = get_image_info(raster_icon)
        arr = info["array"]
        rgb = arr[..., :3].astype(float)

        # Dark Obsidian background check: pixels with R < 35, G < 35, B < 40
        dark_pixels = np.count_nonzero((rgb[..., 0] < 35) & (rgb[..., 1] < 35) & (rgb[..., 2] < 45))
        self.assertGreater(dark_pixels, 50, "Raster icon missing dark obsidian background pixels")

        # Vibrant Cyan / Azure highlight check: pixels with G > 100, B > 150, B > R * 1.3
        cyan_pixels = np.count_nonzero((rgb[..., 1] > 100) & (rgb[..., 2] > 150) & (rgb[..., 2] > rgb[..., 0] * 1.3))
        self.assertGreater(cyan_pixels, 20, "Raster icon missing signature Electric Cyan/Azure highlight pixels")

    def test_t3_03_android_resource_compilation_via_gradle(self):
        """T3.3: Verify Android resource compilation succeeds via Gradle (:app:processLatestUniversalDebugResources)."""
        if os.environ.get("SKIP_GRADLE_RESOURCE_CHECK") in ("1", "true", "True") or os.environ.get("SKIP_GRADLE") in ("1", "true", "True"):
            self.skipTest("Skipping Gradle resource compilation check per environment variable flag")

        gradle_wrapper = REPO_ROOT / "gradlew.bat"
        if not gradle_wrapper.exists():
            self.skipTest("gradlew.bat not found in repo root")

        env = os.environ.copy()
        # Ensure JAVA_HOME is configured to Android Studio JBR if available
        jbr_path = r"C:\Program Files\Android\Android Studio\jbr"
        if os.path.exists(jbr_path):
            env["JAVA_HOME"] = jbr_path

        cmd = [str(gradle_wrapper), ":app:processLatestUniversalDebugResources", "--no-daemon", "--stacktrace"]
        try:
            res = subprocess.run(
                cmd,
                cwd=str(REPO_ROOT),
                env=env,
                capture_output=True,
                text=True,
                timeout=300,
            )
            self.assertEqual(res.returncode, 0,
                             f"Gradle resource compilation failed with returncode {res.returncode}:\n{res.stdout}\n{res.stderr}")
        except subprocess.TimeoutExpired:
            self.fail("Gradle resource compilation timed out after 300 seconds")


# ==============================================================================
# Tier 4: Real-World Store Acceptance
# ==============================================================================

class TestTier4RealWorldStoreAcceptance(unittest.TestCase):
    """Tier 4: Real-World Store Acceptance (Full Store Deployment Readiness Audit across all target directories)."""

    def test_t4_01_cross_directory_asset_synchronization(self):
        """T4.1: Ensure asset consistency across store_assets/, fastlane/, and docs/assets/."""
        # If fastlane icon exists, verify it matches store_assets icon dimensions
        store_icon = REPO_ROOT / "store_assets/PlayStore_App_Icon_512x512.png"
        if not store_icon.exists():
            store_icon = REPO_ROOT / "PlayStore_App_Icon_512x512.png"

        fastlane_icon = REPO_ROOT / "fastlane/metadata/android/en-US/images/icon.png"
        if fastlane_icon.exists() and store_icon.exists():
            s_info = get_image_info(store_icon)
            f_info = get_image_info(fastlane_icon)
            self.assertEqual(s_info["size"], f_info["size"], "Store assets and fastlane icon dimensions do not match")

        # If fastlane feature graphic exists, verify dimensions
        fastlane_banner = REPO_ROOT / "fastlane/metadata/android/en-US/images/featureGraphic.png"
        if fastlane_banner.exists():
            fb_info = get_image_info(fastlane_banner)
            self.assertEqual(fb_info["size"], (1024, 500), "Fastlane featureGraphic must be (1024, 500)")
            self.assertEqual(fb_info["mode"], "RGB", "Fastlane featureGraphic must strictly be RGB mode")

    def test_t4_02_google_play_store_deployment_readiness_audit(self):
        """T4.2: Comprehensive Google Play Store submission package audit."""
        audit_results = {
            "app_icon_512": False,
            "feature_graphic_1024x500": False,
            "screenshots_mockups": False,
            "launcher_drawables": False,
        }

        # Check icon
        icon_candidates = [
            REPO_ROOT / "store_assets/PlayStore_App_Icon_512x512.png",
            REPO_ROOT / "store_assets/icon_512.png",
            REPO_ROOT / "PlayStore_App_Icon_512x512.png",
        ]
        chosen_icon = next((p for p in icon_candidates if p.exists()), None)
        if chosen_icon:
            info = get_image_info(chosen_icon)
            if info["size"] == (512, 512) and info["file_size"] <= 1024 * 1024:
                audit_results["app_icon_512"] = True

        # Check feature graphic
        banner_candidates = [
            REPO_ROOT / "store_assets/PlayStore_Feature_Graphic_1024x500.png",
            REPO_ROOT / "store_assets/feature_graphic_1024x500.png",
            REPO_ROOT / "PlayStore_Feature_Graphic_1024x500.png",
        ]
        chosen_banner = next((p for p in banner_candidates if p.exists()), None)
        if chosen_banner:
            info = get_image_info(chosen_banner)
            if info["size"] == (1024, 500) and info["mode"] == "RGB" and info["file_size"] <= 15 * 1024 * 1024:
                audit_results["feature_graphic_1024x500"] = True

        # Check mockups
        mockup_dirs = [
            REPO_ROOT / "store_assets/phone_mockups",
            REPO_ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots",
        ]
        mockup_count = sum(len(list(d.glob("*.png")) + list(d.glob("*.jpg"))) for d in mockup_dirs if d.exists())
        if mockup_count >= 1:
            audit_results["screenshots_mockups"] = True

        # Check launcher drawables
        if (REPO_ROOT / "app/src/main/res/drawable/ic_launcher_foreground.xml").exists() and \
           (REPO_ROOT / "app/src/main/res/drawable/ic_launcher_background.xml").exists():
            audit_results["launcher_drawables"] = True

        # Report audit checklist
        print(f"\n[Store Audit Report]: {json.dumps(audit_results, indent=2)}")
        self.assertTrue(audit_results["app_icon_512"], "Store readiness audit failed: App Icon 512x512 not ready")
        self.assertTrue(audit_results["feature_graphic_1024x500"], "Store readiness audit failed: Feature Graphic not ready")
        self.assertTrue(audit_results["launcher_drawables"], "Store readiness audit failed: Launcher drawables not ready")
        self.assertTrue(audit_results["screenshots_mockups"], "Store readiness audit failed: Promotional Mockups / Screenshots not ready in store directory")

    def test_t4_03_docs_and_readme_asset_consistency(self):
        """T4.3: Verify docs/assets/icon.png and docs/assets/banner.png are valid and non-empty."""
        docs_icon = REPO_ROOT / "docs/assets/icon.png"
        docs_banner = REPO_ROOT / "docs/assets/banner.png"
        self.assertTrue(docs_icon.exists(), f"Missing docs icon at {docs_icon}")
        self.assertTrue(docs_banner.exists(), f"Missing docs banner at {docs_banner}")

        i_info = get_image_info(docs_icon)
        b_info = get_image_info(docs_banner)
        self.assertGreater(i_info["file_size"], 1024, "Docs icon is suspiciously small")
        self.assertGreater(b_info["file_size"], 1024, "Docs banner is suspiciously small")


# ==============================================================================
# Main Runner Entry Point
# ==============================================================================

if __name__ == "__main__":
    runner = unittest.TextTestRunner(verbosity=2)
    suite = unittest.TestSuite()
    loader = unittest.TestLoader()

    suite.addTests(loader.loadTestsFromTestCase(TestTier1FeatureCoverage))
    suite.addTests(loader.loadTestsFromTestCase(TestTier2BoundaryAndCornerCases))
    suite.addTests(loader.loadTestsFromTestCase(TestTier3CrossFeatureCombinations))
    suite.addTests(loader.loadTestsFromTestCase(TestTier4RealWorldStoreAcceptance))

    result = runner.run(suite)
    sys.exit(0 if result.wasSuccessful() else 1)
