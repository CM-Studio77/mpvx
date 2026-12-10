"""
scripts/generate_app_assets.py
Automated asset generation for MPVX Player:
- Mipmap launcher icons (mdpi, hdpi, xhdpi, xxhdpi, xxxhdpi)
- TV Leanback banner
- Google Play Store High-Res Icon (512x512 RGBA)
- Google Play Store Feature Graphic (1024x500 RGB)
- 8 Framed Phone Presentation Mockups (1080x2400)
"""

import os
import io
import math
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import resvg_py

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Master Vector SVGs adhering to Next-player / MPVX Obsidian Electric Neon aesthetic
SVG_MASTER_ICON = """<svg viewBox="0 0 108 108" width="108" height="108" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <!-- Ambient Violet Radial Glow -->
    <radialGradient id="bgGlow" cx="54" cy="54" r="65" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#2A1452"/>
      <stop offset="45%" stop-color="#170F30"/>
      <stop offset="100%" stop-color="#0E0B1A"/>
    </radialGradient>

    <!-- Main Torus Diagonal Gradient: Electric Cyan -> Hyper Indigo -> Neon Violet -> Hot Rose -->
    <linearGradient id="torusGrad" x1="27" y1="27" x2="81" y2="81" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#00F5FF"/>
      <stop offset="35%" stop-color="#6366F1"/>
      <stop offset="70%" stop-color="#A855F7"/>
      <stop offset="100%" stop-color="#F43F5E"/>
    </linearGradient>

    <!-- Inner Rim Gradient -->
    <linearGradient id="innerRimGrad" x1="27" y1="81" x2="81" y2="27" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#EC4899"/>
      <stop offset="50%" stop-color="#A855F7"/>
      <stop offset="100%" stop-color="#00F5FF"/>
    </linearGradient>

    <!-- Glossy Ice-White Play Button Gradient -->
    <linearGradient id="playGrad" x1="42.5" y1="41" x2="66" y2="68" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#FFFFFF"/>
      <stop offset="50%" stop-color="#F8FAFC"/>
      <stop offset="100%" stop-color="#E2E8F0"/>
    </linearGradient>

    <!-- Soft Ambient Bloom Filter -->
    <filter id="bloomFilter" x="-30%" y="-30%" width="160%" height="160%">
      <feGaussianBlur stdDeviation="3.5" result="blur"/>
      <feComposite in="SourceGraphic" in2="blur" operator="over"/>
    </filter>
  </defs>

  <!-- Deep Obsidian Indigo Base Canvas -->
  <rect width="108" height="108" fill="#0E0B1A"/>
  <rect width="108" height="108" fill="url(#bgGlow)"/>

  <!-- Concentric Ambient Ripple Waves: Cyan & Purple -->
  <circle cx="54" cy="54" r="34" stroke="#00F5FF" stroke-opacity="0.14" stroke-width="1.2" fill="none"/>
  <circle cx="54" cy="54" r="44" stroke="#A855F7" stroke-opacity="0.10" stroke-width="0.8" fill="none"/>

  <!-- 3D Tilted Torus Group (-35 degrees tilt) -->
  <g transform="rotate(-35 54 54)">
    <!-- Outer Ambient Bloom -->
    <circle cx="54" cy="54" r="31" stroke="#A855F7" stroke-opacity="0.25" stroke-width="14" fill="none" filter="url(#bloomFilter)"/>
    <!-- Inner Rim Glow -->
    <circle cx="54" cy="54" r="27" stroke="url(#innerRimGrad)" stroke-width="9" fill="none"/>
    <!-- Main Luminous 3D Torus -->
    <circle cx="54" cy="54" r="27" stroke="url(#torusGrad)" stroke-width="6.5" fill="none"/>
    <!-- Upper Specular Sheen Arc -->
    <path d="M33,38 C38,30 45.5,27 54,27 C62.5,27 70,30 75,38" stroke="#FFFFFF" stroke-opacity="0.85" stroke-width="2.0" stroke-linecap="round" fill="none"/>
  </g>

  <!-- Non-rotated Center Play Triangle Drop Shadow -->
  <path d="M48.5,42.5 L67.5,53.5 C69.5,54.7 69.5,57.3 67.5,58.5 L48.5,69.5 C46.5,70.7 44,69.2 44,67 L44,45 C44,42.8 46.5,41.3 48.5,42.5 Z" fill="#000000" fill-opacity="0.40"/>

  <!-- Non-rotated Glossy Ice-White Play Button -->
  <path d="M47,41 L66,52 C68,53.2 68,55.8 66,57 L47,68 C45,69.2 42.5,67.7 42.5,65.5 L42.5,43.5 C42.5,41.3 45,39.8 47,41 Z" fill="url(#playGrad)"/>

  <!-- Top Specular Highlight Edge -->
  <path d="M44,43.5 L66,54.5" stroke="#FFFFFF" stroke-opacity="0.65" stroke-width="1.0" fill="none"/>
</svg>
"""

SVG_FOREGROUND = """<svg viewBox="0 0 108 108" width="108" height="108" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <linearGradient id="torusGrad" x1="27" y1="27" x2="81" y2="81" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#00F5FF"/>
      <stop offset="35%" stop-color="#6366F1"/>
      <stop offset="70%" stop-color="#A855F7"/>
      <stop offset="100%" stop-color="#F43F5E"/>
    </linearGradient>

    <linearGradient id="innerRimGrad" x1="27" y1="81" x2="81" y2="27" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#EC4899"/>
      <stop offset="50%" stop-color="#A855F7"/>
      <stop offset="100%" stop-color="#00F5FF"/>
    </linearGradient>

    <linearGradient id="playGrad" x1="42.5" y1="41" x2="66" y2="68" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#FFFFFF"/>
      <stop offset="50%" stop-color="#F8FAFC"/>
      <stop offset="100%" stop-color="#E2E8F0"/>
    </linearGradient>

    <filter id="bloomFilter" x="-30%" y="-30%" width="160%" height="160%">
      <feGaussianBlur stdDeviation="3.5" result="blur"/>
      <feComposite in="SourceGraphic" in2="blur" operator="over"/>
    </filter>
  </defs>

  <g transform="rotate(-35 54 54)">
    <circle cx="54" cy="54" r="31" stroke="#A855F7" stroke-opacity="0.25" stroke-width="14" fill="none" filter="url(#bloomFilter)"/>
    <circle cx="54" cy="54" r="27" stroke="url(#innerRimGrad)" stroke-width="9" fill="none"/>
    <circle cx="54" cy="54" r="27" stroke="url(#torusGrad)" stroke-width="6.5" fill="none"/>
    <path d="M33,38 C38,30 45.5,27 54,27 C62.5,27 70,30 75,38" stroke="#FFFFFF" stroke-opacity="0.85" stroke-width="2.0" stroke-linecap="round" fill="none"/>
  </g>

  <path d="M48.5,42.5 L67.5,53.5 C69.5,54.7 69.5,57.3 67.5,58.5 L48.5,69.5 C46.5,70.7 44,69.2 44,67 L44,45 C44,42.8 46.5,41.3 48.5,42.5 Z" fill="#000000" fill-opacity="0.40"/>
  <path d="M47,41 L66,52 C68,53.2 68,55.8 66,57 L47,68 C45,69.2 42.5,67.7 42.5,65.5 L42.5,43.5 C42.5,41.3 45,39.8 47,41 Z" fill="url(#playGrad)"/>
  <path d="M44,43.5 L66,54.5" stroke="#FFFFFF" stroke-opacity="0.65" stroke-width="1.0" fill="none"/>
</svg>
"""

# Standalone high-res emblem for Feature Graphic & TV Banner
SVG_EMBLEM_ONLY = """<svg viewBox="0 0 108 108" width="108" height="108" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <linearGradient id="torusGrad" x1="27" y1="27" x2="81" y2="81" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#00F5FF"/>
      <stop offset="35%" stop-color="#6366F1"/>
      <stop offset="70%" stop-color="#A855F7"/>
      <stop offset="100%" stop-color="#F43F5E"/>
    </linearGradient>

    <linearGradient id="innerRimGrad" x1="27" y1="81" x2="81" y2="27" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#EC4899"/>
      <stop offset="50%" stop-color="#A855F7"/>
      <stop offset="100%" stop-color="#00F5FF"/>
    </linearGradient>

    <linearGradient id="playGrad" x1="42.5" y1="41" x2="66" y2="68" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="#FFFFFF"/>
      <stop offset="50%" stop-color="#F8FAFC"/>
      <stop offset="100%" stop-color="#E2E8F0"/>
    </linearGradient>

    <filter id="bloomFilter" x="-40%" y="-40%" width="180%" height="180%">
      <feGaussianBlur stdDeviation="4.5" result="blur"/>
      <feComposite in="SourceGraphic" in2="blur" operator="over"/>
    </filter>
  </defs>

  <g transform="rotate(-35 54 54)">
    <circle cx="54" cy="54" r="31" stroke="#A855F7" stroke-opacity="0.35" stroke-width="15" fill="none" filter="url(#bloomFilter)"/>
    <circle cx="54" cy="54" r="27" stroke="url(#innerRimGrad)" stroke-width="9" fill="none"/>
    <circle cx="54" cy="54" r="27" stroke="url(#torusGrad)" stroke-width="6.8" fill="none"/>
    <path d="M33,38 C38,30 45.5,27 54,27 C62.5,27 70,30 75,38" stroke="#FFFFFF" stroke-opacity="0.9" stroke-width="2.2" stroke-linecap="round" fill="none"/>
  </g>

  <path d="M48.5,42.5 L67.5,53.5 C69.5,54.7 69.5,57.3 67.5,58.5 L48.5,69.5 C46.5,70.7 44,69.2 44,67 L44,45 C44,42.8 46.5,41.3 48.5,42.5 Z" fill="#000000" fill-opacity="0.45"/>
  <path d="M47,41 L66,52 C68,53.2 68,55.8 66,57 L47,68 C45,69.2 42.5,67.7 42.5,65.5 L42.5,43.5 C42.5,41.3 45,39.8 47,41 Z" fill="url(#playGrad)"/>
  <path d="M44,43.5 L66,54.5" stroke="#FFFFFF" stroke-opacity="0.75" stroke-width="1.2" fill="none"/>
</svg>
"""

def render_svg(svg_str, width, height):
    png_bytes = resvg_py.svg_to_bytes(svg_string=svg_str, width=width, height=height, shape_rendering="geometric_precision")
    return Image.open(io.BytesIO(png_bytes)).convert("RGBA")

def create_circular_mask(size):
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, size - 1, size - 1), fill=255)
    return mask

def generate_mipmaps():
    print("--- Generating Mipmap Icons ---")
    densities = [
        ("mipmap-mdpi", 48, 108),
        ("mipmap-hdpi", 72, 162),
        ("mipmap-xhdpi", 96, 216),
        ("mipmap-xxhdpi", 144, 324),
        ("mipmap-xxxhdpi", 192, 432),
    ]

    # Pre-render master composite at 1080x1080 for clean antialiased downsampling
    master_composite = render_svg(SVG_MASTER_ICON, 1080, 1080)

    # For legacy square and round icons, crop to the 72dp center safe zone (720x720 inside 1080x1080)
    # with standard padding (center 780x780 for legacy launcher presence)
    crop_size = int(1080 * (78.0 / 108.0))
    offset = (1080 - crop_size) // 2
    cropped_core = master_composite.crop((offset, offset, offset + crop_size, offset + crop_size))

    for folder, icon_dim, fg_dim in densities:
        out_dir = os.path.join(PROJECT_ROOT, "app", "src", "main", "res", folder)
        os.makedirs(out_dir, exist_ok=True)

        # 1. Square legacy launcher icon: ic_launcher.png
        square_icon = cropped_core.resize((icon_dim, icon_dim), Image.Resampling.LANCZOS)
        square_path = os.path.join(out_dir, "ic_launcher.png")
        square_icon.save(square_path, "PNG", optimize=True)
        print(f"Saved {square_path} ({square_icon.size})")

        # 2. Round legacy launcher icon: ic_launcher_round.png
        round_icon = cropped_core.resize((icon_dim, icon_dim), Image.Resampling.LANCZOS)
        mask = create_circular_mask(icon_dim)
        round_icon.putalpha(mask)
        round_path = os.path.join(out_dir, "ic_launcher_round.png")
        round_icon.save(round_path, "PNG", optimize=True)
        print(f"Saved {round_path} ({round_icon.size})")

        # 3. Adaptive foreground layer: ic_launcher_foreground.png
        fg_icon = render_svg(SVG_FOREGROUND, fg_dim, fg_dim)
        fg_path = os.path.join(out_dir, "ic_launcher_foreground.png")
        fg_icon.save(fg_path, "PNG", optimize=True)
        print(f"Saved {fg_path} ({fg_icon.size})")

def generate_tv_banner():
    print("--- Generating Android TV Leanback Banner (320x180) ---")
    width, height = 320, 180
    banner = Image.new("RGBA", (width, height), (14, 11, 26, 255))
    draw = ImageDraw.Draw(banner)

    # Ambient radial violet glow on left center
    glow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    gdraw = ImageDraw.Draw(glow)
    for r in range(120, 0, -8):
        alpha = int(45 * (1.0 - r / 120.0))
        gdraw.ellipse((40 - r, 90 - r, 40 + r, 90 + r), fill=(42, 20, 82, alpha))
    banner = Image.alpha_composite(banner, glow)

    # Glowing emblem
    emblem = render_svg(SVG_EMBLEM_ONLY, 130, 130)
    banner.paste(emblem, (15, 25), emblem)

    # Load font
    font_path = os.path.join(PROJECT_ROOT, "app", "src", "main", "res", "font", "roboto_flex.ttf")
    if not os.path.exists(font_path):
        font_path = r"C:\Windows\Fonts\segoeuib.ttf"
    
    font_title = ImageFont.truetype(font_path, 34)
    font_sub = ImageFont.truetype(font_path, 13)

    # Text rendering with electric cyan glow
    tdraw = ImageDraw.Draw(banner)
    # Glow shadow
    tdraw.text((156, 56), "MPVX", font=font_title, fill=(0, 245, 255, 90))
    tdraw.text((155, 55), "MPVX", font=font_title, fill=(255, 255, 255, 255))
    
    # Subtitle
    tdraw.text((156, 98), "4K HDR & MUSIC", font=font_sub, fill=(168, 85, 247, 230))
    
    # Border accent line
    tdraw.line([(0, height - 2), (width, height - 2)], fill=(0, 245, 255, 120), width=2)

    out_path = os.path.join(PROJECT_ROOT, "app", "src", "main", "res", "mipmap-xhdpi", "banner.png")
    banner_rgb = banner.convert("RGB")
    banner_rgb.save(out_path, "PNG", optimize=True)
    print(f"Saved TV banner: {out_path} ({banner_rgb.size}, mode={banner_rgb.mode})")

def generate_playstore_icon():
    print("--- Generating Google Play Store 512x512 High-Res App Icon ---")
    icon_512 = render_svg(SVG_MASTER_ICON, 512, 512)
    
    destinations = [
        os.path.join(PROJECT_ROOT, "store_assets", "PlayStore_App_Icon_512x512.png"),
        os.path.join(PROJECT_ROOT, "fastlane", "metadata", "android", "en-US", "images", "icon.png"),
        os.path.join(PROJECT_ROOT, "docs", "assets", "icon.png"),
        os.path.join(PROJECT_ROOT, "app", "src", "main", "ic_launcher-playstore.png"),
    ]

    for dest in destinations:
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        icon_512.save(dest, "PNG", optimize=True)
        file_size_kb = os.path.getsize(dest) / 1024.0
        print(f"Saved {dest} (512x512, mode={icon_512.mode}, size={file_size_kb:.1f} KB)")

def generate_feature_graphic():
    print("--- Generating Google Play Feature Graphic (1024x500 RGB) ---")
    width, height = 1024, 500
    banner = Image.new("RGBA", (width, height), (14, 11, 26, 255))
    
    # Ambient multi-layer cinema glow
    glow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    gdraw = ImageDraw.Draw(glow)
    
    # Radial glow around emblem (left-center: x=250, y=250)
    for r in range(350, 0, -14):
        alpha = int(70 * (1.0 - r / 350.0))
        gdraw.ellipse((240 - r, 250 - r, 240 + r, 250 + r), fill=(42, 20, 82, alpha))
    
    # Soft cyan/rose ambient aura
    for r in range(220, 0, -12):
        alpha = int(40 * (1.0 - r / 220.0))
        gdraw.ellipse((240 - r, 250 - r, 240 + r, 250 + r), fill=(0, 245, 255, alpha))

    # Top-right subtle ambient light
    for r in range(300, 0, -15):
        alpha = int(25 * (1.0 - r / 300.0))
        gdraw.ellipse((900 - r, 50 - r, 900 + r, 50 + r), fill=(168, 85, 247, alpha))

    banner = Image.alpha_composite(banner, glow)

    # 3D Glowing MPVX Emblem
    emblem = render_svg(SVG_EMBLEM_ONLY, 380, 380)
    banner.paste(emblem, (50, 60), emblem)

    # Typography & Badges
    font_path = os.path.join(PROJECT_ROOT, "app", "src", "main", "res", "font", "roboto_flex.ttf")
    if not os.path.exists(font_path):
        font_path = r"C:\Windows\Fonts\segoeuib.ttf"

    font_title = ImageFont.truetype(font_path, 52)
    font_sub = ImageFont.truetype(font_path, 21)
    font_badge = ImageFont.truetype(font_path, 15)

    draw = ImageDraw.Draw(banner)
    text_x = 460

    # Title with soft cyan neon shadow
    draw.text((text_x + 1, 101), "MPVX PLAYER", font=font_title, fill=(0, 245, 255, 80))
    draw.text((text_x, 100), "MPVX PLAYER", font=font_title, fill=(255, 255, 255, 255))

    # Subtitle
    draw.text((text_x, 168), "Dual-Engine 4K HDR & Hi-Res Music Studio", font=font_sub, fill=(226, 232, 240, 240))

    # Decorative neon divider line
    draw.line([(text_x, 208), (text_x + 480, 208)], fill=(0, 245, 255, 120), width=2)
    draw.line([(text_x, 208), (text_x + 180, 208)], fill=(168, 85, 247, 220), width=2)

    # Feature Pill Badges (emoji-free so truetype fonts never render tofu boxes)
    badges = [
        ("libmpv + ExoPlayer Dual Engine", (0, 245, 255)),
        ("4K HDR10+ & Anime4K Shaders", (168, 85, 247)),
        ("AI Subtitles, Torrent & Private Vault", (244, 63, 94)),
    ]

    badge_y = 236
    for text, color in badges:
        bbox = draw.textbbox((0, 0), text, font=font_badge)
        text_w = bbox[2] - bbox[0]
        text_h = bbox[3] - bbox[1]
        pill_w = text_w + 32
        pill_h = 38
        
        # Pill background (dark translucent slate)
        draw.rounded_rectangle(
            [(text_x, badge_y), (text_x + pill_w, badge_y + pill_h)],
            radius=19,
            fill=(23, 20, 42, 220),
            outline=color + (180,),
            width=1
        )
        
        draw.text((text_x + 16, badge_y + 9), text, font=font_badge, fill=(255, 255, 255, 245))
        badge_y += 50

    # Strict Google Play requirement: Must be RGB (NO alpha channel)
    banner_rgb = banner.convert("RGB")

    destinations = [
        os.path.join(PROJECT_ROOT, "store_assets", "PlayStore_Feature_Graphic_1024x500.png"),
        os.path.join(PROJECT_ROOT, "fastlane", "metadata", "android", "en-US", "images", "featureGraphic.png"),
        os.path.join(PROJECT_ROOT, "docs", "assets", "banner.png"),
    ]

    for dest in destinations:
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        banner_rgb.save(dest, "PNG", optimize=True)
        file_size_kb = os.path.getsize(dest) / 1024.0
        print(f"Saved {dest} (1024x500, mode={banner_rgb.mode}, size={file_size_kb:.1f} KB)")

def generate_phone_mockups():
    print("--- Generating 8 Framed Phone Presentation Mockups (1080x2400) ---")
    mockups_config = [
        {
            "filename": "1_dual_engine_4k.png",
            "screenshot": "ss_01_cinema_engine.png",
            "tag": "DUAL PLAYBACK ENGINE",
            "title": "4K HDR CINEMA PLAYBACK",
            "subtitle": "Seamlessly switch between libmpv & ExoPlayer with full hardware decoding.",
            "pills": ["⚡ libmpv v0.39", "🎬 ExoPlayer 2.19", "✨ 4K HDR & Dolby Vision"],
            "accent": (0, 245, 255)
        },
        {
            "filename": "2_hud_layout_editor.png",
            "screenshot": "ss_02_hud_layout.png",
            "tag": "CUSTOM CONTROLS & GESTURES",
            "title": "VISUAL HUD LAYOUT EDITOR",
            "subtitle": "Drag & drop toolbar, 9 customizable seekbar styles, and 18 quick-access playback tools.",
            "pills": ["🎛️ Drag & Drop HUD", "🌊 9 Seekbar Styles", "⚡ 18 Quick Tools"],
            "accent": (168, 85, 247)
        },
        {
            "filename": "3_smart_media_browser.png",
            "screenshot": "ss_03_library_dark.png",
            "tag": "SMART MEDIA MANAGEMENT",
            "title": "INTUITIVE MEDIA BROWSER",
            "subtitle": "Instant folder indexing, fast thumbnail caching, watch progress, and pinned folders.",
            "pills": ["⚡ Zero-Lag Indexing", "📌 Folder Pinning", "⏱️ Resume Timeline"],
            "accent": (0, 245, 255)
        },
        {
            "filename": "4_adaptive_light_dock.png",
            "screenshot": "ss_04_library_light.png",
            "tag": "ERGONOMIC INTERFACE",
            "title": "ADAPTIVE DAYLIGHT & MINI DOCK",
            "subtitle": "Crisp daylight theme with floating navigation dock for effortless one-handed control.",
            "pills": ["☀️ Daylight Light Theme", "⚓ Floating Mini Dock", "📱 One-Handed UI"],
            "accent": (244, 63, 94)
        },
        {
            "filename": "5_material3_themes.png",
            "screenshot": "ss_05_themes.png",
            "tag": "DYNAMIC PERSONALIZATION",
            "title": "43+ MATERIAL 3 THEMES",
            "subtitle": "Material You wallpaper dynamic theming, pure AMOLED black, and custom hex accents.",
            "pills": ["🎨 Material You Dynamic", "🖤 True AMOLED Black", "💎 43 Custom Presets"],
            "accent": (168, 85, 247)
        },
        {
            "filename": "6_music_studio_dsp.png",
            "screenshot": "ss_06_music_audio.png",
            "tag": "STUDIO AUDIO ENGINE",
            "title": "HI-RES 10-BAND EQUALIZER",
            "subtitle": "Bit-perfect FLAC/ALAC decoding, 10-band parametric EQ, bass boost, and pitch shift.",
            "pills": ["🎵 10-Band EQ", "🔊 Bass & Treble Boost", "🎧 Bit-Perfect Lossless"],
            "accent": (0, 245, 255)
        },
        {
            "filename": "7_network_nas_streaming.png",
            "screenshot": "ss_07_network_nas.png",
            "tag": "NETWORK & CLOUD STREAMING",
            "title": "SMB, SFTP & CLOUD SERVERS",
            "subtitle": "Stream your entire media library directly over LAN, SMB v2/v3, SFTP, WebDAV, and Jellyfin.",
            "pills": ["🌐 SMB v2/v3 & SFTP", "📁 WebDAV & NAS", "🍿 Jellyfin Server"],
            "accent": (168, 85, 247)
        },
        {
            "filename": "8_private_video_vault.png",
            "screenshot": "ss_08_mpvconf_stats.png",
            "tag": "PRO ANALYTICS & VAULT",
            "title": "PRO STATS & PRIVATE VAULT",
            "subtitle": "Real-time frame drop metrics, hardware decoder analytics, AV sync, and encrypted vault.",
            "pills": ["📊 Real-Time Analytics", "⚙️ Custom mpv.conf", "🔒 Biometric Private Vault"],
            "accent": (0, 245, 255)
        },
    ]

    font_path = os.path.join(PROJECT_ROOT, "app", "src", "main", "res", "font", "roboto_flex.ttf")
    if not os.path.exists(font_path):
        font_path = r"C:\Windows\Fonts\segoeuib.ttf"

    font_tag = ImageFont.truetype(font_path, 22)
    font_title = ImageFont.truetype(font_path, 44)
    font_sub = ImageFont.truetype(font_path, 25)
    font_pill = ImageFont.truetype(font_path, 20)

    for cfg in mockups_config:
        canvas = Image.new("RGBA", (1080, 2400), (14, 11, 26, 255))
        
        # Ambient top radial glow
        glow = Image.new("RGBA", (1080, 2400), (0, 0, 0, 0))
        gdraw = ImageDraw.Draw(glow)
        for r in range(500, 0, -25):
            alpha = int(45 * (1.0 - r / 500.0))
            gdraw.ellipse((540 - r, 200 - r, 540 + r, 200 + r), fill=(42, 20, 82, alpha))
            if r < 300:
                alpha_c = int(25 * (1.0 - r / 300.0))
                gdraw.ellipse((540 - r, 180 - r, 540 + r, 180 + r), fill=cfg["accent"] + (alpha_c,))
        canvas = Image.alpha_composite(canvas, glow)

        draw = ImageDraw.Draw(canvas)

        # 1. Header Tag
        draw.text((70, 75), cfg["tag"], font=font_tag, fill=cfg["accent"] + (230,))

        # 2. Headline
        draw.text((70, 118), cfg["title"], font=font_title, fill=(255, 255, 255, 255))

        # 3. Subtitle (wrapped)
        draw.text((70, 180), cfg["subtitle"], font=font_sub, fill=(203, 213, 225, 230))

        # 4. Feature Pills
        pill_x = 70
        pill_y = 245
        for pill_text in cfg["pills"]:
            bbox = draw.textbbox((0, 0), pill_text, font=font_pill)
            pw = bbox[2] - bbox[0] + 36
            ph = 44
            draw.rounded_rectangle(
                [(pill_x, pill_y), (pill_x + pw, pill_y + ph)],
                radius=22,
                fill=(26, 20, 48, 220),
                outline=cfg["accent"] + (180,),
                width=1
            )
            draw.text((pill_x + 18, pill_y + 10), pill_text, font=font_pill, fill=(255, 255, 255, 240))
            pill_x += pw + 18

        # 5. Phone Chassis Mockup
        # Frame dimensions:
        phone_x1 = 70
        phone_y1 = 330
        phone_x2 = 1010
        phone_y2 = 2360
        bezel = 14
        corner_r = 48

        # Ambient chassis shadow
        shadow = Image.new("RGBA", (1080, 2400), (0, 0, 0, 0))
        sdraw = ImageDraw.Draw(shadow)
        sdraw.rounded_rectangle(
            [(phone_x1 - 12, phone_y1 - 6), (phone_x2 + 12, phone_y2 + 16)],
            radius=corner_r + 8,
            fill=(0, 0, 0, 120)
        )
        shadow = shadow.filter(ImageFilter.GaussianBlur(16))
        canvas = Image.alpha_composite(canvas, shadow)

        # Draw phone bezel (dark titanium obsidian with subtle metallic border)
        draw = ImageDraw.Draw(canvas)
        draw.rounded_rectangle(
            [(phone_x1, phone_y1), (phone_x2, phone_y2)],
            radius=corner_r,
            fill=(22, 20, 32, 255),
            outline=(75, 85, 99, 180),
            width=2
        )

        # Screen area
        screen_x1 = phone_x1 + bezel
        screen_y1 = phone_y1 + bezel
        screen_x2 = phone_x2 - bezel
        screen_y2 = phone_y2 - bezel
        screen_w = screen_x2 - screen_x1
        screen_h = screen_y2 - screen_y1

        # Load and scale screenshot
        ss_path = os.path.join(PROJECT_ROOT, "docs", "assets", cfg["screenshot"])
        if os.path.exists(ss_path):
            ss_img = Image.open(ss_path).convert("RGBA")
            # Resize screenshot to screen_w, screen_h
            ss_resized = ss_img.resize((screen_w, screen_h), Image.Resampling.LANCZOS)
            
            # Mask screenshot with inner screen rounded corners
            screen_mask = Image.new("L", (screen_w, screen_h), 0)
            smdraw = ImageDraw.Draw(screen_mask)
            smdraw.rounded_rectangle([(0, 0), (screen_w, screen_h)], radius=corner_r - bezel, fill=255)
            
            # Composite screen
            canvas.paste(ss_resized, (screen_x1, screen_y1), screen_mask)

        # Front Camera / Speaker Notch (Dynamic Pill)
        notch_w = 120
        notch_h = 24
        notch_x1 = 540 - (notch_w // 2)
        notch_y1 = screen_y1 + 14
        draw.rounded_rectangle(
            [(notch_x1, notch_y1), (notch_x1 + notch_w, notch_y1 + notch_h)],
            radius=12,
            fill=(0, 0, 0, 240)
        )
        draw.ellipse((notch_x1 + 18, notch_y1 + 5, notch_x1 + 32, notch_y1 + 19), fill=(10, 15, 30, 255))

        # Bottom Home Indicator Bar
        bar_w = 140
        bar_x1 = 540 - (bar_w // 2)
        bar_y1 = screen_y2 - 16
        draw.rounded_rectangle([(bar_x1, bar_y1), (bar_x1 + bar_w, bar_y1 + 4)], radius=2, fill=(255, 255, 255, 140))

        # Save to both target locations
        destinations = [
            os.path.join(PROJECT_ROOT, "store_assets", "phone_mockups", cfg["filename"]),
            os.path.join(PROJECT_ROOT, "fastlane", "metadata", "android", "en-US", "images", "phoneScreenshots", cfg["filename"]),
        ]

        for dest in destinations:
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            canvas.save(dest, "PNG", optimize=True)
            print(f"Saved mockup: {dest} (1080x2400)")

def main():
    print("=== Starting MPVX Automated Asset Generation ===")
    generate_mipmaps()
    generate_tv_banner()
    generate_playstore_icon()
    generate_feature_graphic()
    generate_phone_mockups()
    print("=== All MPVX Assets Generated Successfully ===")

if __name__ == "__main__":
    main()
