import os
import io
import sys
import math
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import resvg_py

# 1. Generate ic_launcher_background.xml
bg_xml = '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <!-- Base Canvas Deep Obsidian Charcoal -->
    <path
        android:pathData="M0,0h108v108h-108z"
        android:fillColor="#090C12" />

    <!-- Ambient Center Radial Glow -->
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="radial"
                android:centerX="54"
                android:centerY="54"
                android:gradientRadius="65"
                android:startColor="#0D3B4C"
                android:centerColor="#0B1C28"
                android:endColor="#090C12" />
        </aapt:attr>
    </path>

    <!-- Concentric Ambient Ripple Waves -->
    <path
        android:pathData="M54,20 A34,34 0 1 1 53.99,20"
        android:strokeWidth="1.2"
        android:strokeColor="#2200E5FF"
        android:fillColor="#00000000" />

    <path
        android:pathData="M54,10 A44,44 0 1 1 53.99,10"
        android:strokeWidth="0.8"
        android:strokeColor="#1538BDF8"
        android:fillColor="#00000000" />
</vector>
'''

# 2. Generate ic_launcher_foreground.xml
fg_xml = '''<?xml version="1.0" encoding="utf-8"?>
<!-- MPVX Player Modern 3D Glass Launcher Foreground -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <!-- Group rotated -35 degrees around center (54,54) for dynamic 3D tilt -->
    <group
        android:pivotX="54"
        android:pivotY="54"
        android:rotation="-35">

        <!-- Outer Glowing Ring Blur / Ambient Bloom -->
        <path
            android:pathData="M54,23 C71,23 85,36.5 85,54 C85,71.5 71,85 54,85 C37,85 23,71.5 23,54 C23,36.5 37,23 54,23 Z"
            android:strokeWidth="14"
            android:strokeColor="#2500E5FF"
            android:fillColor="#00000000" />

        <!-- Cyan to Electric Blue Inner Glow Rim -->
        <path
            android:pathData="M54,27 C68.5,27 81,39 81,54 C81,69 68.5,81 54,81 C39.5,81 27,69 27,54 C27,39 39.5,27 54,27 Z"
            android:strokeWidth="9"
            android:fillColor="#00000000">
            <aapt:attr name="android:strokeColor">
                <gradient
                    android:type="sweep"
                    android:centerX="54"
                    android:centerY="54"
                    android:startColor="#00F2FE"
                    android:centerColor="#38BDF8"
                    android:endColor="#00F2FE" />
            </aapt:attr>
        </path>

        <!-- Main Tilted Glowing Torus Ring (Electric Cyan to Azure to Neon Magenta) -->
        <path
            android:pathData="M54,27 C68.5,27 81,39 81,54 C81,69 68.5,81 54,81 C39.5,81 27,69 27,54 C27,39 39.5,27 54,27 Z"
            android:strokeWidth="6.5"
            android:fillColor="#00000000">
            <aapt:attr name="android:strokeColor">
                <gradient
                    android:type="linear"
                    android:startX="27"
                    android:startY="27"
                    android:endX="81"
                    android:endY="81"
                    android:startColor="#00F2FE"
                    android:centerColor="#38BDF8"
                    android:endColor="#EC4899" />
            </aapt:attr>
        </path>

        <!-- Specular Highlight Sheen on Upper Torus Arc -->
        <path
            android:pathData="M33,38 C38,30 45.5,27 54,27 C62.5,27 70,30 75,38"
            android:strokeWidth="2.0"
            android:strokeLineCap="round"
            android:strokeColor="#80FFFFFF"
            android:fillColor="#00000000" />
    </group>

    <!-- Center Play Triangle Soft Drop Shadow -->
    <path
        android:pathData="M48.5,42.5 L67.5,53.5 C69.5,54.7 69.5,57.3 67.5,58.5 L48.5,69.5 C46.5,70.7 44,69.2 44,67 L44,45 C44,42.8 46.5,41.3 48.5,42.5 Z"
        android:fillColor="#45000000" />

    <!-- Center Pure Glossy White-to-Ice-Cyan Play Button -->
    <path
        android:pathData="M47,41 L66,52 C68,53.2 68,55.8 66,57 L47,68 C45,69.2 42.5,67.7 42.5,65.5 L42.5,43.5 C42.5,41.3 45,39.8 47,41 Z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="42.5"
                android:startY="41"
                android:endX="66"
                android:endY="68"
                android:startColor="#FFFFFF"
                android:centerColor="#F0FDFA"
                android:endColor="#CCFBF1" />
        </aapt:attr>
    </path>

    <!-- Center Play Triangle Top Specular Highlight Edge -->
    <path
        android:pathData="M44,43.5 L66,54.5"
        android:strokeWidth="1.0"
        android:strokeColor="#60FFFFFF"
        android:fillColor="#00000000" />
</vector>
'''

# 3. Generate ic_launcher_monochrome.xml
mono_xml = '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <group
        android:pivotX="54"
        android:pivotY="54"
        android:rotation="-35">
        <path
            android:pathData="M54,27 C68.5,27 81,39 81,54 C81,69 68.5,81 54,81 C39.5,81 27,69 27,54 C27,39 39.5,27 54,27 Z"
            android:strokeWidth="6.5"
            android:strokeColor="#FFFFFFFF"
            android:fillColor="#00000000" />
    </group>

    <path
        android:pathData="M47,41 L66,52 C68,53.2 68,55.8 66,57 L47,68 C45,69.2 42.5,67.7 42.5,65.5 L42.5,43.5 C42.5,41.3 45,39.8 47,41 Z"
        android:fillColor="#FFFFFFFF" />
</vector>
'''

# 4. Generate ic_mpvx_splash_logo.xml
splash_xml = '''<?xml version="1.0" encoding="utf-8"?>
<!-- MPVX Player Splash Screen Emblem -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="120dp"
    android:height="120dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <group
        android:pivotX="54"
        android:pivotY="54"
        android:rotation="-35">
        <path
            android:pathData="M54,23 C71,23 85,36.5 85,54 C85,71.5 71,85 54,85 C37,85 23,71.5 23,54 C23,36.5 37,23 54,23 Z"
            android:strokeWidth="14"
            android:strokeColor="#2500E5FF"
            android:fillColor="#00000000" />

        <path
            android:pathData="M54,27 C68.5,27 81,39 81,54 C81,69 68.5,81 54,81 C39.5,81 27,69 27,54 C27,39 39.5,27 54,27 Z"
            android:strokeWidth="6.5"
            android:fillColor="#00000000">
            <aapt:attr name="android:strokeColor">
                <gradient
                    android:type="linear"
                    android:startX="27"
                    android:startY="27"
                    android:endX="81"
                    android:endY="81"
                    android:startColor="#00F2FE"
                    android:centerColor="#38BDF8"
                    android:endColor="#EC4899" />
            </aapt:attr>
        </path>
    </group>

    <path
        android:pathData="M48.5,42.5 L67.5,53.5 C69.5,54.7 69.5,57.3 67.5,58.5 L48.5,69.5 C46.5,70.7 44,69.2 44,67 L44,45 C44,42.8 46.5,41.3 48.5,42.5 Z"
        android:fillColor="#45000000" />

    <path
        android:pathData="M47,41 L66,52 C68,53.2 68,55.8 66,57 L47,68 C45,69.2 42.5,67.7 42.5,65.5 L42.5,43.5 C42.5,41.3 45,39.8 47,41 Z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="42.5"
                android:startY="41"
                android:endX="66"
                android:endY="68"
                android:startColor="#FFFFFF"
                android:centerColor="#F0FDFA"
                android:endColor="#CCFBF1" />
        </aapt:attr>
    </path>
</vector>
'''

BANNER_ONLY = "--banner-only" in sys.argv

if not BANNER_ONLY:
    # Write XML drawables
    os.makedirs("app/src/main/res/drawable", exist_ok=True)
    with open("app/src/main/res/drawable/ic_launcher_background.xml", "w", encoding="utf-8") as f:
        f.write(bg_xml)
    with open("app/src/main/res/drawable/ic_launcher_foreground.xml", "w", encoding="utf-8") as f:
        f.write(fg_xml)
    with open("app/src/main/res/drawable/ic_launcher_monochrome.xml", "w", encoding="utf-8") as f:
        f.write(mono_xml)
    with open("app/src/main/res/drawable/ic_mpvx_splash_logo.xml", "w", encoding="utf-8") as f:
        f.write(splash_xml)

    print("Saved vector drawables successfully.")

# SVG equivalent for pixel-perfect rendering with resvg
def get_icon_svg(size=512):
    return f'''<svg viewBox="0 0 108 108" width="{size}" height="{size}" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <radialGradient id="bgGlow" cx="50%" cy="50%" r="60%">
      <stop offset="0%" stop-color="#0E4556" />
      <stop offset="45%" stop-color="#0B202D" />
      <stop offset="100%" stop-color="#080B10" />
    </radialGradient>
    <linearGradient id="torusGrad" x1="27" y1="27" x2="81" y2="81" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#00F2FE" />
      <stop offset="50%" stop-color="#38BDF8" />
      <stop offset="100%" stop-color="#EC4899" />
    </linearGradient>
    <linearGradient id="playGrad" x1="42.5" y1="41" x2="66" y2="68" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#FFFFFF" />
      <stop offset="60%" stop-color="#F0FDFA" />
      <stop offset="100%" stop-color="#CCFBF1" />
    </linearGradient>
  </defs>

  <!-- Background base -->
  <rect width="108" height="108" fill="#080B10" />
  <rect width="108" height="108" fill="url(#bgGlow)" />

  <!-- Concentric ambient waves -->
  <circle cx="54" cy="54" r="34" fill="none" stroke="#00E5FF" stroke-width="1.2" stroke-opacity="0.18" />
  <circle cx="54" cy="54" r="44" fill="none" stroke="#38BDF8" stroke-width="0.8" stroke-opacity="0.12" />

  <!-- 3D Tilted Torus Group -->
  <g transform="rotate(-35 54 54)">
    <!-- Halo -->
    <circle cx="54" cy="54" r="27" fill="none" stroke="#00E5FF" stroke-width="14" stroke-opacity="0.22" />
    <!-- Glowing Rim -->
    <circle cx="54" cy="54" r="27" fill="none" stroke="#00F2FE" stroke-width="8.5" stroke-opacity="0.5" />
    <!-- Torus Ring -->
    <circle cx="54" cy="54" r="27" fill="none" stroke="url(#torusGrad)" stroke-width="6.5" />
    <!-- Specular Highlight -->
    <path d="M33,38 C38,30 45.5,27 54,27 C62.5,27 70,30 75,38" fill="none" stroke="#FFFFFF" stroke-width="2.0" stroke-linecap="round" stroke-opacity="0.55" />
  </g>

  <!-- Center Play Button Drop Shadow -->
  <path d="M48.5,42.5 L67.5,53.5 C69.5,54.7 69.5,57.3 67.5,58.5 L48.5,69.5 C46.5,70.7 44,69.2 44,67 L44,45 C44,42.8 46.5,41.3 48.5,42.5 Z" fill="#000000" fill-opacity="0.45" />

  <!-- Center Play Button -->
  <path d="M47,41 L66,52 C68,53.2 68,55.8 66,57 L47,68 C45,69.2 42.5,67.7 42.5,65.5 L42.5,43.5 C42.5,41.3 45,39.8 47,41 Z" fill="url(#playGrad)" />

  <!-- Specular top edge on play triangle -->
  <path d="M44,43.5 L66,54.5" fill="none" stroke="#FFFFFF" stroke-width="1.0" stroke-opacity="0.45" />
</svg>
'''

# 5. Render 512x512 app icon in memory
svg_icon_512 = get_icon_svg(512)
png_bytes_512 = resvg_py.svg_to_bytes(svg_icon_512)
icon_512_im = Image.open(io.BytesIO(png_bytes_512)).convert("RGBA")

if not BANNER_ONLY:
    # Save Play Store 512x512 icon
    os.makedirs("store_assets", exist_ok=True)
    os.makedirs("docs/assets", exist_ok=True)
    icon_512_im.save("PlayStore_App_Icon_512x512.png")
    icon_512_im.save("store_assets/icon_512.png")
    icon_512_im.convert("RGB").save("docs/assets/icon.png")
    print("Saved 512x512 Play Store icon.")

    # 6. Render Mipmap densities
    densities = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }

    for folder, dim in densities.items():
        target_dir = os.path.join("app/src/main/res", folder)
        os.makedirs(target_dir, exist_ok=True)

        # Square / Adaptive preview
        sq = icon_512_im.resize((dim, dim), Image.Resampling.LANCZOS)
        sq.save(os.path.join(target_dir, "ic_launcher.png"))

        # Round icon (apply circular mask)
        mask = Image.new("L", (dim, dim), 0)
        draw_mask = ImageDraw.Draw(mask)
        draw_mask.ellipse((0, 0, dim - 1, dim - 1), fill=255)

        round_im = Image.new("RGBA", (dim, dim), (0, 0, 0, 0))
        round_im.paste(sq, (0, 0), mask=mask)
        round_im.save(os.path.join(target_dir, "ic_launcher_round.png"))

        print(f"Generated {folder} ({dim}x{dim}) square and round icons.")

# 7. Generate Play Store Feature Graphic 1024x500 RGB banner (ASO-safe margins, zero clipping)
banner = Image.new("RGBA", (1024, 500), "#080B10")
b_draw = ImageDraw.Draw(banner)

for y in range(500):
    ratio = y / 500.0
    mid = 1.0 - abs(ratio - 0.5) * 2.0
    r = int(6 + mid * 8)
    g = int(10 + mid * 24)
    b = int(16 + mid * 36)
    b_draw.line([(0, y), (1024, y)], fill=(r, g, b, 255))

# Ambient cyan/pink cinema glow behind emblem and right corner
glow_overlay = Image.new("RGBA", (1024, 500), (0, 0, 0, 0))
g_draw = ImageDraw.Draw(glow_overlay)
g_draw.ellipse((24, 45, 396, 415), fill=(0, 229, 255, 34))
g_draw.ellipse((70, 85, 355, 370), fill=(56, 189, 248, 46))
g_draw.ellipse((760, -60, 1080, 260), fill=(236, 72, 153, 24))
glow_overlay = glow_overlay.filter(ImageFilter.GaussianBlur(40))
banner = Image.alpha_composite(banner, glow_overlay)

# Masked rounded-corner MPVX emblem centered on left with safe padding & crisp glass rim
emblem = icon_512_im.resize((296, 296), Image.Resampling.LANCZOS)
emblem_mask = Image.new("L", (296, 296), 0)
ImageDraw.Draw(emblem_mask).rounded_rectangle([(0, 0), (295, 295)], radius=56, fill=255)
banner.paste(emblem, (68, 102), mask=emblem_mask)
ImageDraw.Draw(banner).rounded_rectangle(
    [(68, 102), (363, 397)],
    radius=56,
    outline=(56, 189, 248, 70),
    width=2,
)

def _load_font(candidates, size):
    for path in candidates:
        try:
            return ImageFont.truetype(path, size)
        except Exception:
            continue
    return ImageFont.load_default()

BOLD_FONTS = [r"C:\Windows\Fonts\segoeuib.ttf", "arialbd.ttf", "DejaVuSans-Bold.ttf"]
REG_FONTS = [r"C:\Windows\Fonts\segoeui.ttf", "arial.ttf", "DejaVuSans.ttf"]

font_title = _load_font(BOLD_FONTS, 54)
font_sub = _load_font(BOLD_FONTS, 24)
font_sub2 = _load_font(REG_FONTS, 20)
font_chips = _load_font(BOLD_FONTS, 17)

t_draw = ImageDraw.Draw(banner)
col_x = 412
max_right = 958  # Strict 66px right safe zone so Play Store card never clips

# Title + ASO value proposition subtitles
t_draw.text((col_x, 108), "MPVX PLAYER", fill="#FFFFFF", font=font_title)
t_draw.text((col_x, 176), "4K HDR Video & Hi-Res Media Player", fill="#38BDF8", font=font_sub)
t_draw.text((col_x, 214), "libmpv Dual Engine  |  Media3  |  AI Subtitles", fill="#CBD5E1", font=font_sub2)

# Subtle gradient accent divider rule
t_draw.line([(col_x, 256), (max_right - 10, 256)], fill=(56, 189, 248, 120), width=2)
t_draw.line([(col_x, 256), (col_x + 190, 256)], fill=(236, 72, 153, 210), width=2)

# Two balanced rows of legible feature badges (wrapped strictly BEFORE draw)
chips = [
    ("4K HDR10+ & MKV", "#00F2FE"),
    ("libmpv + Media3", "#38BDF8"),
    ("AI Subtitles", "#A78BFA"),
    ("Torrent & WebDAV", "#38BDF8"),
    ("Jellyfin & SMB", "#00F2FE"),
    ("Private Vault", "#EC4899"),
]
chip_x = col_x
chip_y = 282
pad_h = 16
pad_v = 9

for label, border_hex in chips:
    bbox = t_draw.textbbox((0, 0), label, font=font_chips)
    tw = bbox[2] - bbox[0]
    th = bbox[3] - bbox[1]
    rw = tw + pad_h * 2
    rh = th + pad_v * 2 + 2

    if chip_x + rw > max_right:
        chip_x = col_x
        chip_y += rh + 12

    t_draw.rounded_rectangle(
        [chip_x, chip_y, chip_x + rw, chip_y + rh],
        radius=rh // 2,
        fill=(15, 23, 42, 230),
        outline=border_hex,
        width=1,
    )
    t_draw.text((chip_x + pad_h, chip_y + pad_v - 1), label, fill="#F1F5F9", font=font_chips)
    chip_x += rw + 10

# Save strictly RGB Play Store Feature Graphic across all store directories
banner_rgb = banner.convert("RGB")
banner_targets = [
    "PlayStore_Feature_Graphic_1024x500.png",
    "store_assets/PlayStore_Feature_Graphic_1024x500.png",
    "store_assets/feature_graphic_1024x500.png",
    "fastlane/metadata/android/en-US/images/featureGraphic.png",
    "docs/assets/banner.png",
]
for target in banner_targets:
    os.makedirs(os.path.dirname(target) or ".", exist_ok=True)
    banner_rgb.save(target, "PNG", optimize=True)
    print(f"Saved clean 1024x500 RGB Feature Graphic: {target} ({os.path.getsize(target)/1024:.1f} KB)")
