#!/usr/bin/env python3
"""
SW2.5 Official High-Definition Portrait Builder (v33 - Official Full-Color + Unified Artbook Harmony Edition)
- Uses genuine official FULL-COLOR illustrations wherever available:
    1) 2.5 TRPG ONLINE.pdf (67 pages, native embedded PNGs up to 10866x5197 & 4726x3624 + alpha smasks):
       - All 20 core/OPB/AR playable races + gender/job variants in full color
       - All 4 Weakling lineages (+ gender variants) in full color
       - All 14 Barbaros races (Diabolo, Drake, Drake Broken, Drake Dragon, Basilisk, Dark Troll,
         Albol, Baba Yaga, Centaur, Scissor Scorpion, Dawn, Kobold, Lamia, Larva) in full color
       - Arcane Relic full-color cover/spread art (Female Dark Dwarf black-flame smith, Furred Lildraken,
         Fungi Melia, Large Herbivore Lycant)
    2) 種族.pdf color plates p.8-9 (300 DPI): Beast-form Lycant Grappler, Elf Archer, Female Human Gunner
- Uses clean, zero-noise Unified Warm-Ivory & Charcoal-Slate Artbook rendering for monochrome book-only
  portraits (85 named supplement NPCs, Burlight 7 traditional costumes, CBB classes, remaining AR rare subraces).
- Harmonizes ALL full-color and monochrome portraits onto the EXACT SAME warm alabaster-ivory studio backdrop
  (#F7F3EC) and subtle 5.5% gallery edge framing with NLM denoising + WebP Q=90 so color & monochrome portraits
  sit side-by-side with complete visual unity and zero noise.
"""

import io
import math
import struct
import subprocess
import zipfile
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = Path(__file__).resolve().parents[1]
PAK_PATH = REPO_ROOT / "app/src/main/assets/modern_icons_128.pak"
REF_V29_PAK = REPO_ROOT / "tools/legacy_v29_icons_reference.pak"
V29_ZIP_FALLBACK = REPO_ROOT.parent / "artifacts/file_generation/ttl=63d/output/sw25_repo_v29_handover_full.zip"
UPLOAD_DIR = REPO_ROOT.parent / "user_uploaded_files/ttl=63d/user_uploaded"

PDF1_PAGES_DIR = Path("/tmp/kaogura_all_300")
PDF2_PAGES_DIR = Path("/tmp/kaogura2_300")
PDF3_PAGES_DIR = Path("/tmp/shuzoku_300")
PDF3_COLOR_DIR = Path("/tmp/shuzoku_300_color")
ONLINE_IMGS_DIR = Path("/tmp/trpg_online_imgs")

INTERMEDIATE_DIR = REPO_ROOT.parent / "artifacts/file_generation/ttl=63d/intermediate"
OUT_SIZE = 192
WEBP_QUALITY = 90

# Shared SW2.5 Official Artbook Studio Palette (#F7F3EC warm alabaster-ivory backdrop across BOTH color & mono!)
INK_COL = np.array([28.0, 26.0, 34.0], dtype=np.float32)          # Deep charcoal-espresso ink (#1C1A22)
DARK_MID_COL = np.array([116.0, 112.0, 120.0], dtype=np.float32)  # Warm taupe-slate shadow (#747078)
LIGHT_MID_COL = np.array([212.0, 206.0, 198.0], dtype=np.float32) # Soft warm bisque shading (#D4CEC6)
PAPER_HI_COL = np.array([247.0, 243.0, 236.0], dtype=np.float32)  # Clean warm alabaster-ivory (#F7F3EC)
PAPER_TUPLE = (247, 243, 236)

SHUZOKU_TARGET_PAGES = [
    17, 19, 21, 23, 25, 34, 36, 38, 40, 42, 44,
    45, 46, 48, 49, 50, 51, 52, 59, 61, 63, 75,
]

COARSE_HALFTONE_KEYS = {
    "race_alv_male",
}


def ensure_v29_reference_pak() -> Path:
    if not REF_V29_PAK.exists() and V29_ZIP_FALLBACK.exists():
        with zipfile.ZipFile(V29_ZIP_FALLBACK, "r") as zf:
            REF_V29_PAK.write_bytes(zf.read("app/src/main/assets/modern_icons_128.pak"))
    return REF_V29_PAK


def ensure_rendered_sources():
    pdf1 = UPLOAD_DIR / "顔グラ①.pdf"
    if not (PDF1_PAGES_DIR / "page-01.png").exists() and pdf1.exists():
        PDF1_PAGES_DIR.mkdir(parents=True, exist_ok=True)
        subprocess.run(["pdftoppm", "-png", "-r", "300", str(pdf1), str(PDF1_PAGES_DIR / "page")], check=True)

    pdf2 = UPLOAD_DIR / "顔グラ②.pdf"
    if not (PDF2_PAGES_DIR / "page-01.png").exists() and pdf2.exists():
        PDF2_PAGES_DIR.mkdir(parents=True, exist_ok=True)
        subprocess.run(["pdftoppm", "-png", "-r", "300", str(pdf2), str(PDF2_PAGES_DIR / "page")], check=True)

    pdf3 = UPLOAD_DIR / "種族.pdf"
    if pdf3.exists():
        PDF3_PAGES_DIR.mkdir(parents=True, exist_ok=True)
        for pno in SHUZOKU_TARGET_PAGES:
            target_png = PDF3_PAGES_DIR / f"p-{pno:02d}.png"
            if not target_png.exists():
                subprocess.run(
                    ["pdftoppm", "-png", "-r", "300", "-f", str(pno), "-l", str(pno), str(pdf3), str(PDF3_PAGES_DIR / "p")],
                    check=True,
                )
        PDF3_COLOR_DIR.mkdir(parents=True, exist_ok=True)
        for pno in (1, 8, 9):
            target_c = PDF3_COLOR_DIR / f"p-{pno:02d}.png"
            if not target_c.exists():
                subprocess.run(
                    ["pdftoppm", "-png", "-r", "300", "-f", str(pno), "-l", str(pno), str(pdf3), str(PDF3_COLOR_DIR / "p")],
                    check=True,
                )

    pdf_online = UPLOAD_DIR / "2.5     TRPG ONLINE.pdf"
    if pdf_online.exists() and not (ONLINE_IMGS_DIR / "img-001.png").exists():
        ONLINE_IMGS_DIR.mkdir(parents=True, exist_ok=True)
        subprocess.run(["pdfimages", "-png", str(pdf_online), str(ONLINE_IMGS_DIR / "img")], check=True)


def unpack_pak(pak_path: Path) -> dict[str, Image.Image]:
    if not pak_path.exists():
        return {}
    raw = pak_path.read_bytes()
    if raw[:4] != b"MI12":
        return {}
    _, count = struct.unpack(">HH", raw[4:8])
    pos = 8
    entries = []
    for _ in range(count):
        klen = struct.unpack(">H", raw[pos:pos + 2])[0]
        pos += 2
        key = raw[pos:pos + klen].decode("utf-8")
        pos += klen
        off, ln = struct.unpack(">II", raw[pos:pos + 8])
        pos += 8
        entries.append((key, off, ln))
    payload = raw[pos:]
    return {
        k: Image.open(io.BytesIO(payload[off:off + ln])).convert("RGB")
        for k, off, ln in entries
    }


def detect_portrait_boxes(pages_dir: Path, page_num: int, min_w=350, max_w=1100, min_h=380, max_h=1700):
    p = pages_dir / f"page-{page_num:02d}.png"
    img = cv2.imread(str(p))
    gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    _, bw = cv2.threshold(gray, 110, 255, cv2.THRESH_BINARY_INV)
    contours, _ = cv2.findContours(bw, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    boxes = []
    for cnt in contours:
        x, y, w, h = cv2.boundingRect(cnt)
        if min_w <= w <= max_w and min_h <= h <= max_h and (h / float(w)) >= 0.92:
            boxes.append((x, y, w, h))
    boxes.sort(key=lambda b: (b[1] // 220, b[0]))
    dedup = []
    for b in boxes:
        if any(abs(b[0] - d[0]) < 80 and abs(b[1] - d[1]) < 80 for d in dedup):
            continue
        dedup.append(b)
    return img, dedup


def apply_gallery_vignette(rgb_float: np.ndarray, W: int) -> np.ndarray:
    """Shared subtle 5.5% warm gallery edge framing across ALL color & monochrome portraits."""
    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32) / float(W)
    rad2 = (xx - 0.50) ** 2 + (yy - 0.48) ** 2
    vign = 1.0 - 0.055 * np.clip((rad2 - 0.18) / 0.34, 0.0, 1.0)[:, :, None]
    return np.clip(rgb_float * vign, 0, 255).astype(np.uint8)


def apply_unified_tone_curve(norm: np.ndarray, W: int) -> np.ndarray:
    """Maps normalized [0, 1] luminance to the unified SW2.5 warm ivory & charcoal-slate palette."""
    n3 = norm[:, :, None]
    m1 = np.clip(n3 / 0.40, 0.0, 1.0)
    seg1 = INK_COL * (1.0 - m1) + DARK_MID_COL * m1

    m2 = np.clip((n3 - 0.40) / (0.76 - 0.40), 0.0, 1.0)
    seg2 = DARK_MID_COL * (1.0 - m2) + LIGHT_MID_COL * m2

    m3 = np.clip((n3 - 0.76) / (1.00 - 0.76), 0.0, 1.0)
    seg3 = LIGHT_MID_COL * (1.0 - m3) + PAPER_HI_COL * m3

    rgb = np.where(n3 < 0.40, seg1, np.where(n3 < 0.76, seg2, seg3))
    return apply_gallery_vignette(rgb, W)


def clean_height_chart_lines(crop_rgb: Image.Image) -> Image.Image:
    """
    Cleanly removes thin horizontal black height-chart lines in the white background of img-001.png
    without touching character hair, eyes, or outlines.
    """
    arr = np.asarray(crop_rgb, dtype=np.uint8).copy()
    r, g, b = arr[:, :, 0].astype(np.int16), arr[:, :, 1].astype(np.int16), arr[:, :, 2].astype(np.int16)
    is_bg_white = (r > 246) & (g > 246) & (b > 246)
    chroma = np.maximum(np.maximum(r, g), b) - np.minimum(np.minimum(r, g), b)
    is_neutral = (chroma < 22) & (~is_bg_white)

    H, W = is_bg_white.shape
    above_white = np.zeros((H, W), dtype=bool)
    below_white = np.zeros((H, W), dtype=bool)
    for dy in range(1, 16):
        above_white[dy:, :] |= is_bg_white[:-dy, :]
        below_white[:-dy, :] |= is_bg_white[dy:, :]

    ruler_mask = is_neutral & above_white & below_white
    ruler_u8 = cv2.dilate(ruler_mask.astype(np.uint8) * 255, np.ones((3, 1), np.uint8), iterations=1) > 0
    arr[ruler_u8] = [255, 255, 255]
    return Image.fromarray(arr, mode="RGB")


def beautify_fullcolor_portrait(pil_img: Image.Image, out_size: int = OUT_SIZE) -> Image.Image:
    """
    Denoises and harmonizes official full-color artwork onto the shared SW2.5 warm alabaster-ivory
    studio backdrop (#F7F3EC) with cohesive artbook color balance and crisp linework.
    """
    W = 384
    im_hi = pil_img.convert("RGB").resize((W, W), Image.Resampling.LANCZOS)
    bgr = cv2.cvtColor(np.asarray(im_hi, dtype=np.uint8), cv2.COLOR_RGB2BGR)

    denoised_bgr = cv2.fastNlMeansDenoisingColored(bgr, None, h=3.2, hColor=3.5, templateWindowSize=7, searchWindowSize=19)
    rgb = cv2.cvtColor(denoised_bgr, cv2.COLOR_BGR2RGB).astype(np.float32)

    max_c = np.max(rgb, axis=2)
    min_c = np.min(rgb, axis=2)
    chroma = max_c - min_c
    whiteness = np.clip((min_c - 222.0) / 30.0, 0.0, 1.0) * np.clip((20.0 - chroma) / 20.0, 0.0, 1.0)
    w3 = whiteness[:, :, None]

    paper_scale = np.array([1.0 - 0.35 * (1.0 - 247.0 / 255.0),
                            1.0 - 0.35 * (1.0 - 243.0 / 255.0),
                            1.0 - 0.35 * (1.0 - 236.0 / 255.0)], dtype=np.float32)
    toned = rgb * paper_scale[None, None, :]
    rgb_harmonized = toned * (1.0 - w3) + PAPER_HI_COL[None, None, :] * w3

    hsv = cv2.cvtColor(np.clip(rgb_harmonized, 0, 255).astype(np.uint8), cv2.COLOR_RGB2HSV).astype(np.float32)
    hsv[:, :, 1] = np.clip(hsv[:, :, 1] * 0.95, 0.0, 232.0)
    rgb_bal = cv2.cvtColor(hsv.astype(np.uint8), cv2.COLOR_HSV2RGB).astype(np.float32)

    comp = apply_gallery_vignette(rgb_bal, W)
    out = Image.fromarray(comp, mode="RGB").resize((out_size, out_size), Image.Resampling.LANCZOS)
    return out.filter(ImageFilter.UnsharpMask(radius=0.72, percent=36, threshold=8))


def beautify_300dpi_portrait(
    pil_img: Image.Image,
    out_size: int = OUT_SIZE,
    coarse_halftone: bool = False,
) -> Image.Image:
    W = 320 if coarse_halftone else 448
    im_hi = pil_img.convert("RGB").resize((W, W), Image.Resampling.LANCZOS)
    arr = np.asarray(im_hi, dtype=np.float32)
    gray = 0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]
    gray_u8 = np.clip(gray, 0, 255).astype(np.uint8)

    if coarse_halftone:
        blur_dots = cv2.GaussianBlur(gray_u8, (7, 7), 1.65)
        closed_ink = cv2.morphologyEx(gray_u8, cv2.MORPH_CLOSE, np.ones((3, 3), np.uint8))
        ink_weight = np.clip((115.0 - closed_ink.astype(np.float32)) / 65.0, 0.0, 1.0)
        merged = gray_u8.astype(np.float32) * ink_weight + blur_dots.astype(np.float32) * (1.0 - ink_weight)
        gray_u8 = np.clip(merged, 0, 255).astype(np.uint8)

    nlm = cv2.fastNlMeansDenoising(gray_u8, None, h=9.5, templateWindowSize=7, searchWindowSize=21)
    descreened = cv2.bilateralFilter(nlm, d=9, sigmaColor=36, sigmaSpace=36)
    lum = descreened.astype(np.float32)

    raw_p_low = float(np.percentile(lum, 1.5))
    p_low = raw_p_low if raw_p_low <= 45.0 else min(135.0, raw_p_low * 0.88)
    p_high = max(210.0, float(np.percentile(lum, 90.0)))
    norm = np.clip((lum - p_low) / max(1.0, (p_high - p_low)), 0.0, 1.0)

    hi_zone = np.clip((norm - 0.84) / 0.16, 0.0, 1.0)
    smooth_hi = hi_zone * hi_zone * (3.0 - 2.0 * hi_zone)
    norm = np.where(norm > 0.84, 0.84 + 0.16 * smooth_hi, norm)

    comp = apply_unified_tone_curve(norm, W)
    out = Image.fromarray(comp, mode="RGB").resize((out_size, out_size), Image.Resampling.LANCZOS)
    return out.filter(ImageFilter.UnsharpMask(radius=0.75, percent=42, threshold=10))


def restore_v29_legacy_single_pass(pil_img: Image.Image, out_size: int = OUT_SIZE) -> Image.Image:
    W = 256
    im_up = pil_img.convert("RGB").resize((W, W), Image.Resampling.LANCZOS)
    arr = np.asarray(im_up, dtype=np.float32)
    gray = 0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]

    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32) / float(W)
    r = np.sqrt((xx - 0.50) ** 2 + (yy - 0.50) ** 2)
    est_vign = np.clip(1.0 - 1.35 * np.clip(r - 0.34, 0.0, 0.36) ** 1.35, 0.52, 1.0)
    lifted = np.clip(gray / est_vign, 0.0, 255.0)

    corner_fade = np.clip((r - 0.46) / 0.20, 0.0, 1.0)
    corner_fade = corner_fade * corner_fade * (3.0 - 2.0 * corner_fade)
    lifted = lifted * (1.0 - 0.72 * corner_fade) + 224.0 * (0.72 * corner_fade)

    u8 = np.clip(lifted, 0, 255).astype(np.uint8)
    nlm = cv2.fastNlMeansDenoising(u8, None, h=10.5, templateWindowSize=7, searchWindowSize=21)
    smooth = cv2.bilateralFilter(nlm, d=7, sigmaColor=28, sigmaSpace=28).astype(np.float32)

    norm = np.clip((smooth - 14.0) / (242.0 - 14.0), 0.0, 1.0)
    comp = apply_unified_tone_curve(norm, W)
    out = Image.fromarray(comp, mode="RGB").resize((out_size, out_size), Image.Resampling.LANCZOS)
    return out.filter(ImageFilter.UnsharpMask(radius=0.75, percent=38, threshold=10))


def crop_boxed_portrait(img_bgr, box):
    x, y, w, h = box
    pad = 8
    ix0, iy0, ix1, iy1 = x + pad, y + pad, x + w - pad, y + h - pad
    iw = ix1 - ix0
    ih = iy1 - iy0
    safe_h = ih - 64
    side = min(iw, safe_h)
    cy0 = iy0 + max(0, int((safe_h - side) * 0.14))
    cx0 = ix0 + (iw - side) // 2
    crop_bgr = img_bgr[cy0:cy0 + side, cx0:cx0 + side]
    return Image.fromarray(cv2.cvtColor(crop_bgr, cv2.COLOR_BGR2RGB))


def crop_with_padding(im_rgb: Image.Image, box: tuple[int, int, int, int], bg_col=PAPER_TUPLE) -> Image.Image:
    x0, y0, x1, y1 = box
    w, h = x1 - x0, y1 - y0
    canvas = Image.new("RGB", (w, h), bg_col)
    sx0, sy0 = max(0, x0), max(0, y0)
    sx1, sy1 = min(im_rgb.width, x1), min(im_rgb.height, y1)
    if sx1 > sx0 and sy1 > sy0:
        sub = im_rgb.crop((sx0, sy0, sx1, sy1))
        canvas.paste(sub, (sx0 - x0, sy0 - y0))
    return canvas


def load_online_composite(rgb_name: str, alpha_name: str | None) -> Image.Image:
    im = Image.open(ONLINE_IMGS_DIR / rgb_name).convert("RGB")
    if alpha_name and (ONLINE_IMGS_DIR / alpha_name).exists():
        al = Image.open(ONLINE_IMGS_DIR / alpha_name).convert("L")
        bg = Image.new("RGB", im.size, (255, 255, 255))
        im = Image.composite(im, bg, al)
    return im


KEEP_V29_LEGACY_KEYS = {
    "npc_vanderken_magnus", "npc_circe_lancaster", "npc_dulgrock_sunbeard",
    "npc_luna_arshonia", "npc_falfa_fresia", "npc_demian", "npc_matyas_hipsthal",
    "npc_erwin_kudlicka", "npc_lukasz_vanveiren", "npc_nadinejeme_guinumere",
    "npc_chenakka", "npc_cedric_montand", "npc_tajiwar_baldedard",
    "npc_lidiya_algeeva", "npc_gavril_azarov", "npc_joos_vanheiren",
    "npc_matti_hautaniemi",
    "comp_golem",
    "mon_barbaros", "mon_beast", "mon_boss", "mon_construct",
    "mon_dragon", "mon_magitech", "mon_undead",
}


def build_all():
    ref_pak = ensure_v29_reference_pak()
    ensure_rendered_sources()
    v29_originals = unpack_pak(ref_pak)

    mono_crops: dict[str, Image.Image] = {}
    color_crops: dict[str, Image.Image] = {}

    # =========================================================================
    # 1. Monochrome Official Book Illustrations (顔グラ①, 顔グラ②, 種族 rare subraces)
    # =========================================================================
    if PDF1_PAGES_DIR.exists():
        BOXED_PAGES_1 = {
            1:  [("npc_grz_rob_i", "top"), ("npc_grz_rosalia", "top")],
            2:  [("npc_grz_joel_ii", "top"), ("npc_grz_lena", "top")],
            3:  [("npc_grz_dora", "top")],
            4:  [("npc_grz_dr_zee", "top"), ("npc_grz_gizari", "top")],
            5:  [("npc_grz_daytona", "top"), ("npc_grz_kuriko", "top")],
            6:  [("npc_grz_zinzabert", "top"), ("npc_grz_yunifia", "top")],
            7:  [("npc_grz_alistair", "top"), ("npc_grz_jorg", "top")],
            8:  [("npc_vc_edward", "top"), ("npc_vc_ionis", "top"), ("npc_vc_karin", "top")],
            9:  [("npc_vc_teresa", "top"), ("npc_vc_cesare", "top")],
            10: [("npc_vc_naguzabara", "top"), ("npc_vc_yuinie", "top"), ("npc_vc_beneas", "top"), ("npc_vc_yourelhe", "top")],
            11: [("npc_vc_lapyusaris", "top")],
            12: [("npc_gautier", "top"), ("npc_kf_alice_alicedale", "top")],
            13: [("npc_kf_gaius", "top")],
            14: [("npc_kf_vivica_farg", "top"), ("npc_kf_beol", "top")],
            15: [("npc_kf_deringi_boyle", "top")],
            16: [("npc_kf_permot_irad", "top")],
            17: [("npc_kf_maria_tarl", "top"), ("npc_kf_vincent_andre", "top")],
            18: [("npc_kf_tanto_spirianu", "top"), ("npc_kf_chiche", "top")],
            34: [("npc_cyk_muiare", "top"), ("npc_cyk_hansbell", "top")],
            35: [("npc_cyk_raljenna", "top")],
            36: [("npc_cyk_stea", "top")],
            37: [("npc_cyk_ira", "top")],
            38: [("npc_cyk_stoururu", "top")],
            39: [("npc_cyk_westy", "top"), ("npc_cyk_asha", "top")],
            40: [("npc_cyk_reynard", "top"), ("npc_cyk_vivi", "top")],
            41: [("npc_cyk_nack", "top"), ("npc_cyk_dial", "top")],
            42: [("npc_cyk_jigkhan", "top"), ("npc_cyk_mystic_mary", "top")],
        }

        for pno, targets in BOXED_PAGES_1.items():
            img_bgr, boxes = detect_portrait_boxes(PDF1_PAGES_DIR, pno)
            if pno == 8 and len(boxes) >= 3:
                left_b = [b for b in boxes if b[0] < 1200]
                right_b = sorted([b for b in boxes if b[0] >= 1200], key=lambda b: b[1])
                ordered = [
                    (left_b[0], "npc_vc_ionis"),
                    (right_b[0], "npc_vc_edward"),
                    (right_b[1], "npc_vc_karin"),
                ]
            elif pno == 9 and len(boxes) >= 2:
                left_b = [b for b in boxes if b[0] < 1200]
                right_b = [b for b in boxes if b[0] >= 1200]
                ordered = [(left_b[0], "npc_vc_cesare"), (right_b[0], "npc_vc_teresa")]
            elif pno in (40, 41, 42) and len(boxes) >= 2:
                left_b = [b for b in boxes if b[0] < 1200]
                right_b = [b for b in boxes if b[0] >= 1200]
                ordered = [(left_b[0], targets[0][0]), (right_b[0], targets[1][0])]
            else:
                ordered = [(b, t[0]) for b, t in zip(boxes, targets)]

            for b, key in ordered:
                mono_crops[key] = crop_boxed_portrait(img_bgr, b)

        MANUAL_SPECS_1 = [
            ("cls_cbb_fencer_girl",       19, (570,  1110, 740,  1280)),
            ("cls_cbb_heavy_warrior",     19, (850,  1140, 1030, 1320)),
            ("cls_cbb_scout_male",        19, (1440, 860,  1620, 1040)),
            ("cls_cbb_scout_female",      19, (1760, 855,  1940, 1035)),
            ("cls_cbb_mage_female",       19, (1395, 2068, 1585, 2258)),
            ("cls_cbb_archer_elf",        19, (1760, 2060, 1930, 2230)),
            ("cls_cbb_spellsword_female", 20, (1405, 650,  1585, 830)),
            ("cls_cbb_magitech_boy",      20, (1775, 760,  1955, 940)),
            ("npc_dl_alexandra",          27, (625,  742,  1105, 1222)),
            ("npc_dl_katia",              28, (1435, 505,  1975, 1045)),
            ("npc_dl_zai",                29, (595,  525,  1135, 1065)),
            ("npc_dl_tautumi",            30, (1400, 435,  1940, 975)),
            ("npc_dl_nanaly",             31, (715,  470,  1215, 970)),
            ("cls_druid_elf",             32, (560,  520,  1030, 990)),
            ("cls_demonruler_nightmare",  33, (600,  555,  1060, 1015)),
            ("mon_demon",                 33, (940,  530,  1210, 800)),
        ]
        for key, pno, box in MANUAL_SPECS_1:
            im = Image.open(PDF1_PAGES_DIR / f"page-{pno:02d}.png").crop(box).convert("RGB")
            if key == "npc_dl_alexandra":
                d = ImageDraw.Draw(im)
                d.rectangle([0, 0, 118, 42], fill=(255, 255, 255))
            mono_crops[key] = im

    if PDF2_PAGES_DIR.exists():
        BOXED_PAGES_2 = {
            1: ["npc_weiss_harves", "npc_iris_harves"],
            2: ["npc_bl_damiano", "npc_bl_sam_burns"],
            3: ["npc_donon_iv", "npc_bl_semet"],
            4: ["npc_yekyura", "npc_bl_milana"],
            5: ["npc_bl_gauguin"],
            6: ["npc_bl_ricord", "npc_bl_sigurd"],
            7: ["npc_bl_zeppurgen", "npc_bl_niyor_nanna"],
            8: ["npc_bl_kalkana"],
            9: ["npc_bl_goko_fiftyone"],
        }
        for pno, keys_lr in BOXED_PAGES_2.items():
            img_bgr, boxes = detect_portrait_boxes(PDF2_PAGES_DIR, pno, min_w=395, max_w=440, min_h=610, max_h=665)
            boxes_lr = sorted(boxes, key=lambda b: b[0])
            for b, key in zip(boxes_lr, keys_lr):
                mono_crops[key] = crop_boxed_portrait(img_bgr, b)

        MANUAL_SPECS_2 = [
            ("cls_bl_pro_grappler",        5,  (1665, 1890, 2175, 2400)),
            ("cls_bl_dykehorn_icemage",    8,  (565,  1775, 985,  2195)),
            ("attire_bl_gondoliere",       11, (840,  225,  1340, 725)),
            ("attire_bl_dykehorn_armor",   12, (1020, 210,  1660, 850)),
            ("attire_bl_makajahat_motley", 13, (895,  315,  1395, 815)),
            ("attire_bl_skyweave",         14, (755,  475,  1355, 1075)),
            ("attire_bl_dakahm_weave",     15, (895,  275,  1465, 845)),
            ("attire_bl_pamana_dyed",      16, (955,  295,  1535, 875)),
            ("attire_bl_gladiator_dress",  17, (890,  415,  1450, 975)),
        ]
        for key, pno, box in MANUAL_SPECS_2:
            full_page = Image.open(PDF2_PAGES_DIR / f"page-{pno:02d}.png").convert("RGB")
            if key == "cls_bl_pro_grappler":
                sub = full_page.crop((1450, 1700, 2390, 2540))
                rot = sub.rotate(138, resample=Image.Resampling.BICUBIC, expand=False, center=(480, 445), fillcolor=(255, 255, 255))
                im = rot.crop((245, 205, 715, 675))
            else:
                im = full_page.crop(box)
                d = ImageDraw.Draw(im)
                if key == "attire_bl_gondoliere":
                    d.rectangle([0, 0, 56, 500], fill=(255, 255, 255))
                    d.rectangle([470, 95, 500, 265], fill=(255, 255, 255))
                elif key == "attire_bl_dykehorn_armor":
                    d.rectangle([0, 65, 84, 280], fill=(255, 255, 255))
                elif key == "attire_bl_makajahat_motley":
                    d.rectangle([418, 0, 500, 180], fill=(255, 255, 255))
                elif key == "attire_bl_dakahm_weave":
                    d.rectangle([490, 0, 570, 225], fill=(255, 255, 255))
                elif key == "attire_bl_pamana_dyed":
                    d.rectangle([0, 0, 96, 170], fill=(255, 255, 255))
                elif key == "attire_bl_gladiator_dress":
                    d.rectangle([428, 0, 560, 82], fill=(255, 255, 255))
            mono_crops[key] = im

    if PDF3_PAGES_DIR.exists():
        MANUAL_SPECS_3_MONO = [
            ("race_dark_dwarf",             25, (960,  910,  1540, 1490)),
            ("race_alv_male",               45, (1555, 2275, 1915, 2635)),
            ("race_elf_snow",               34, (470,  680,  770,  980)),
            ("race_elf_mist_f",             34, (775,  865,  1055, 1145)),
            ("race_elf_mist",               75, (1510, 1870, 1930, 2290)),
            ("race_tabbit_ribas",           36, (445,  725,  825,  1105)),
            ("race_tabbit_pika",            36, (820,  690,  1160, 1030)),
            ("race_runefolk_guard_m",       38, (505,  675,  805,  975)),
            ("race_runefolk_combat_f",      38, (825,  760,  1105, 1040)),
            ("race_nightmare_shadow",       40, (575,  685,  855,  965)),
            ("race_nightmare_soleil",       40, (845,  705,  1085, 945)),
            ("race_lycant_small_herb_f",    42, (490,  1030, 770,  1310)),
            ("race_lildraken_smallwing",    44, (460,  780,  820,  1140)),
            ("race_grassrunner_krimenos_m", 46, (460,  760,  780,  1080)),
            ("race_grassrunner_alysha_f",   46, (770,  860,  1110, 1200)),
            ("race_melia_fungi_m",          48, (500,  770,  800,  1070)),
            ("race_melia_carnivorous_f",    48, (800,  750,  1120, 1070)),
            ("race_tiens_mech_f",           50, (480,  820,  780,  1120)),
            ("race_tiens_demon_m",          50, (820,  680,  1120, 980)),
            ("race_leprechaun_explorer_m",  52, (540,  830,  860,  1150)),
            ("race_leprechaun_wanderer_f",  52, (830,  850,  1150, 1170)),
        ]
        page_cache: dict[int, Image.Image] = {}
        for key, pno, box in MANUAL_SPECS_3_MONO:
            png_path = PDF3_PAGES_DIR / f"p-{pno:02d}.png"
            if not png_path.exists():
                continue
            if pno not in page_cache:
                page_cache[pno] = Image.open(png_path).convert("RGB")
            im = page_cache[pno].crop(box)
            if key == "race_alv_male":
                d = ImageDraw.Draw(im)
                d.polygon([(0, 0), (88, 0), (0, 82)], fill=(255, 255, 255))
            mono_crops[key] = im

    # =========================================================================
    # 2. Official FULL-COLOR Illustrations (2.5 TRPG ONLINE.pdf + 種族.pdf color plates)
    # =========================================================================
    if ONLINE_IMGS_DIR.exists():
        # 2A. Solo Full-Color Race, Weakling & Barbaros Illustrations
        ONLINE_SOLO_SPECS = [
            ("race_human",                    "img-017.png", None,          (260, 45,  560, 345)),
            ("race_elf",                      "img-026.png", None,          (280, 45,  570, 335)),
            ("race_dwarf",                    "img-035.png", None,          (250, 225, 620, 595)),
            ("race_dwarf_female",             "img-040.png", None,          (235, 220, 575, 560)),
            ("race_tabbit",                   "img-049.png", None,          (380, 370, 730, 720)),
            ("race_runefolk",                 "img-058.png", None,          (285, 25,  565, 305)),
            ("race_nightmare",                "img-067.png", None,          (260, 205, 540, 485)),
            ("race_lycant",                   "img-076.png", None,          (275, 95,  565, 385)),
            ("race_lildraken",                "img-085.png", None,          (138, 28,  294, 184)),
            ("race_grassrunner",              "img-094.png", None,          (250, 105, 590, 445)),
            ("race_melia",                    "img-103.png", None,          (305, 95,  585, 375)),
            ("race_melia_male",               "img-108.png", None,          (275, 55,  555, 335)),
            ("race_tiens",                    "img-115.png", None,          (155, 10,  287, 142)),
            ("comp_mount",                    "img-115.png", None,          (215, 72,  395, 252)),
            ("race_leprechaun",               "img-124.png", None,          (132, 18,  302, 188)),
            ("race_alv",                      "img-131.png", "img-132.png", (300, 50,  550, 300)),
            ("race_shadow",                   "img-141.png", "img-142.png", (315, 42,  565, 292)),
            ("race_soleil",                   "img-151.png", "img-152.png", (275, 55,  565, 345)),
            ("race_spriggan",                 "img-161.png", "img-162.png", (205, 390, 455, 640)),
            ("race_spriggan_giant",           "img-161.png", "img-162.png", (315, 130, 645, 460)),
            ("race_abyssborn",                "img-171.png", "img-172.png", (305, 20,  545, 260)),
            ("race_hyman",                    "img-181.png", "img-182.png", (295, 25,  575, 305)),
            ("race_fluorite",                 "img-191.png", "img-192.png", (280, 85,  590, 395)),
            ("race_weakling",                 "img-211.png", "img-212.png", (285, 45,  555, 315)),
            ("race_weakling_garuda",          "img-211.png", "img-212.png", (285, 45,  555, 315)),
            ("race_weakling_tannoz",          "img-221.png", "img-222.png", (310, 55,  610, 355)),
            ("race_weakling_basilisk",        "img-225.png", "img-226.png", (290, 225, 590, 525)),
            ("race_weakling_minotaur",        "img-229.png", "img-230.png", (295, 155, 575, 435)),
            # 14 Official Full-Color Barbaros Races!
            ("race_barbaros_diabolo",         "img-233.png", "img-234.png", (140, 18,  284, 162)),
            ("race_barbaros_drake",           "img-241.png", "img-242.png", (180, 20,  316, 156)),
            ("race_barbaros_drake_broken",    "img-249.png", "img-250.png", (150, 18,  284, 152)),
            ("race_barbaros_drake_dragon",    "img-253.png", "img-254.png", (140, 8,   294, 162)),
            ("race_barbaros_basilisk",        "img-261.png", "img-262.png", (142, 58,  282, 198)),
            ("race_barbaros_darktroll",       "img-269.png", "img-270.png", (110, 32,  274, 196)),
            ("race_barbaros_albol",           "img-277.png", "img-278.png", (146, 36,  286, 176)),
            ("race_barbaros_babayaga",        "img-287.png", "img-288.png", (120, 22,  294, 196)),
            ("race_barbaros_centaur",         "img-295.png", "img-296.png", (120, 14,  274, 168)),
            ("race_barbaros_scissorscorpion", "img-303.png", "img-304.png", (145, 130, 295, 280)),
            ("race_barbaros_dawn",            "img-313.png", "img-314.png", (135, 14,  299, 178)),
            ("art_kobold_boss",               "img-321.png", "img-322.png", (135, 168, 309, 342)),
            ("race_barbaros_lamia",           "img-329.png", "img-330.png", (138, 56,  266, 184)),
            ("race_barbaros_larva",           "img-337.png", "img-338.png", (142, 34,  276, 168)),
        ]
        for key, rgb_n, al_n, box in ONLINE_SOLO_SPECS:
            if (ONLINE_IMGS_DIR / rgb_n).exists():
                im = load_online_composite(rgb_n, al_n)
                color_crops[key] = crop_with_padding(im, box, bg_col=(255, 255, 255))

        # 2B. 24 Ultra-HD Full-Color Race/Gender Portraits from 10866x5197 笛吹りな Lineup (img-001.png)
        p001 = ONLINE_IMGS_DIR / "img-001.png"
        if p001.exists():
            im001 = Image.open(p001).convert("RGB")
            LINEUP_001_SPECS = [
                ("race_runefolk_f2",         (290,  2240, 910,  2860)),
                ("race_dwarf_m2",            (800,  2420, 1340, 2960)),
                ("race_tabbit_white",        (1030, 2980, 1550, 3500)),
                ("race_nightmare_f_color",   (1160, 1890, 1760, 2490)),
                ("race_elf_f2",              (1670, 2110, 2190, 2630)),
                ("race_human_knight_color",  (2170, 2140, 2730, 2700)),
                ("race_lildraken_blue",      (2150, 1270, 3010, 2130)),
                ("race_grassrunner_f2",      (2620, 3120, 3120, 3620)),
                ("race_lycant_m2",           (2860, 1880, 3520, 2540)),
                ("race_leprechaun_f2",       (3170, 2870, 3670, 3370)),
                ("race_melia_pink",          (3460, 2300, 3980, 2820)),
                ("race_tiens_m2",            (3740, 1810, 4300, 2370)),
                ("race_shadow_female",       (4310, 2000, 4870, 2560)),
                ("race_weakling_garuda_m2",  (4700, 1620, 5300, 2220)),
                ("race_weakling_minotaur_m", (5530, 1640, 6310, 2420)),
                ("race_weakling_basilisk_f", (5840, 2200, 6500, 2860)),
                ("race_weakling_tannoz_f",   (6420, 2280, 7080, 2940)),
                ("race_soleil_male",         (6690, 1690, 7450, 2450)),
                ("race_alv_pink",            (7140, 2380, 7800, 3040)),
                ("race_fluorite_mage",       (7660, 2110, 8360, 2810)),
                ("race_hyman_female",        (8280, 2280, 8940, 2940)),
                ("race_abyssborn_male",      (8780, 1910, 9500, 2630)),
                ("race_spriggan_boy_m2",     (9530, 2620, 10150, 3240)),
                ("race_spriggan_giant_m2",   (9200, 400,  10140, 1340)),
            ]
            for key, box in LINEUP_001_SPECS:
                raw_c = crop_with_padding(im001, box, bg_col=(255, 255, 255))
                color_crops[key] = clean_height_chart_lines(raw_c)

        # 2C. 4 Ultra-HD Full-Color Arcane Relic Portraits from 4726x3624 今野隼史 Painting (img-351.png)
        p351 = ONLINE_IMGS_DIR / "img-351.png"
        if p351.exists():
            im351 = Image.open(p351).convert("RGB")
            PAINTING_351_SPECS = [
                ("race_dark_dwarf_female",   (1300, 1140, 2400, 2240)),
                ("race_lildraken_furred",    (960,  220,  2060, 1320)),
                ("race_melia_fungi_f",       (2750, 520,  3690, 1460)),
                ("race_lycant_large_herb_m", (3590, 330,  4210, 950)),
            ]
            for key, box in PAINTING_351_SPECS:
                color_crops[key] = crop_with_padding(im351, box, bg_col=PAPER_TUPLE)

    # 2D. 3 Full-Color 300-DPI Action Portraits from 種族.pdf p.8 & p.9
    if PDF3_COLOR_DIR.exists():
        p08 = PDF3_COLOR_DIR / "p-08.png"
        p09 = PDF3_COLOR_DIR / "p-09.png"
        if p08.exists():
            im08 = Image.open(p08).convert("RGB")
            color_crops["race_lycant_beast_color"] = crop_with_padding(im08, (990, 1490, 1830, 2330), bg_col=PAPER_TUPLE)
        if p09.exists():
            im09 = Image.open(p09).convert("RGB")
            color_crops["cls_color_elf_archer"] = crop_with_padding(im09, (270, 580, 750, 1060), bg_col=PAPER_TUPLE)
            color_crops["cls_color_human_gunner"] = crop_with_padding(im09, (1330, 2060, 1730, 2460), bg_col=PAPER_TUPLE)

    # =========================================================================
    # 3. Process All Masters (Color takes precedence where available!)
    # =========================================================================
    final_images: dict[str, Image.Image] = {}

    for key, crop_im in mono_crops.items():
        if key not in color_crops:
            final_images[key] = beautify_300dpi_portrait(
                crop_im,
                coarse_halftone=(key in COARSE_HALFTONE_KEYS),
            )

    for key, crop_im in color_crops.items():
        final_images[key] = beautify_fullcolor_portrait(crop_im)

    for k in sorted(KEEP_V29_LEGACY_KEYS):
        if k not in final_images and k in v29_originals:
            final_images[k] = restore_v29_legacy_single_pass(v29_originals[k])

    ordered_keys = sorted(final_images.keys())
    encoded_blobs: list[tuple[str, bytes]] = []
    for k in ordered_keys:
        buf = io.BytesIO()
        final_images[k].save(buf, format="WEBP", quality=WEBP_QUALITY, method=6)
        encoded_blobs.append((k, buf.getvalue()))

    header = bytearray()
    header.extend(b"MI12")
    header.extend(struct.pack(">HH", 1, len(encoded_blobs)))

    payload = bytearray()
    for k, blob in encoded_blobs:
        kb = k.encode("utf-8")
        off = len(payload)
        ln = len(blob)
        header.extend(struct.pack(">H", len(kb)))
        header.extend(kb)
        header.extend(struct.pack(">II", off, ln))
        payload.extend(blob)

    PAK_PATH.write_bytes(bytes(header) + bytes(payload))
    total_kb = PAK_PATH.stat().st_size / 1024.0
    avg_kb = (len(payload) / max(1, len(encoded_blobs))) / 1024.0
    print(
        f"Wrote {PAK_PATH}: {len(encoded_blobs)} masters "
        f"({len(color_crops)} FULL-COLOR + {len(encoded_blobs) - len(color_crops)} artbook mono) "
        f"| {total_kb:.1f} KiB total ({avg_kb:.2f} KiB/icon)"
    )

    INTERMEDIATE_DIR.mkdir(parents=True, exist_ok=True)
    color_key_list = sorted(color_crops.keys())
    for sheet_name, subset in [
        ("v33_fullcolor_portraits_sheet.png", color_key_list),
    ]:
        if not subset:
            continue
        cols = 9
        rows = math.ceil(len(subset) / cols)
        cw, ch = 196, 224
        sheet = Image.new("RGB", (cols * cw, rows * ch), (13, 19, 34))
        draw = ImageDraw.Draw(sheet)
        for idx, k in enumerate(subset):
            im = final_images[k].resize((182, 182), Image.Resampling.LANCZOS)
            cx = (idx % cols) * cw + 7
            cy = (idx // cols) * ch + 6
            sheet.paste(im, (cx, cy))
            lbl = k.replace("race_barbaros_", "barb:").replace("race_", "")[:22]
            draw.text((cx + 2, cy + 194), lbl, fill=(226, 232, 240))
        out_p = INTERMEDIATE_DIR / sheet_name
        sheet.save(out_p)
        print("Saved preview:", out_p.resolve())


if __name__ == "__main__":
    build_all()
