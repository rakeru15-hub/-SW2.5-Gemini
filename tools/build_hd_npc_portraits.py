#!/usr/bin/env python3
"""
SW2.5 Official High-Definition Portrait Builder (v32 - Complete Race & Arcane Relic Unified Edition)
- Strictly idempotent: reads legacy 128x128 icons ONLY from tools/legacy_v29_icons_reference.pak (never recursive on PAK_PATH)
- Extracts 140 official 300-DPI portraits across:
    1) 顔グラ①.pdf (54 pages -> 82 portraits: Rulebook/Supplement NPCs, CBB classes, 16 core/OPB races, 4 Weaklings)
    2) 顔グラ②.pdf (17 pages -> 24 portraits: Burlight NPCs, regional classes, 7 Burlight traditional costumes)
    3) 種族.pdf   (84 pages -> 34 portraits: Arcane Relic 5 new races [Spriggan normal/giant, Abyssborn F/M,
       Hyman M/F, Fluorite priest/mage, Dark Dwarf M/F], gender complements [Alv M, Soleil M, Shadow F],
       and all 20 official Arcane Relic rare subraces!)
- Eliminates screentone/halftone print dots (including coarse binary manga screentones) and JPEG grain via
  pre-descreening + fastNlMeansDenoising + full bilateral descreening + smooth paper-white highlight clamping
  + high-threshold edge-only sharpening + WebP Q=90
- Unifies ALL 169 portraits under ONE cohesive SW2.5 Official Artbook Warm Ivory & Charcoal-Slate Palette
  (zero per-icon rainbow tints, zero flood-fill mask leaks)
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
INTERMEDIATE_DIR = REPO_ROOT.parent / "artifacts/file_generation/ttl=63d/intermediate"
OUT_SIZE = 192
WEBP_QUALITY = 90

# Unified SW2.5 Official Artbook 4-Stop Tone Curve (100% cohesive across all 169 portraits)
INK_COL = np.array([28.0, 26.0, 34.0], dtype=np.float32)          # Deep charcoal-espresso ink (#1C1A22)
DARK_MID_COL = np.array([116.0, 112.0, 120.0], dtype=np.float32)  # Warm taupe-slate shadow (#747078)
LIGHT_MID_COL = np.array([212.0, 206.0, 198.0], dtype=np.float32) # Soft warm bisque shading (#D4CEC6)
PAPER_HI_COL = np.array([247.0, 243.0, 236.0], dtype=np.float32)  # Clean warm alabaster-ivory (#F7F3EC)

SHUZOKU_TARGET_PAGES = [
    17, 19, 21, 23, 25, 34, 36, 38, 40, 42, 44,
    45, 46, 48, 49, 50, 51, 52, 59, 61, 63, 75,
]

COARSE_HALFTONE_KEYS = {
    "race_alv_male",
    "race_soleil_male",
    "race_shadow_female",
    "race_fluorite_mage",
}


def ensure_v29_reference_pak() -> Path:
    if not REF_V29_PAK.exists() and V29_ZIP_FALLBACK.exists():
        with zipfile.ZipFile(V29_ZIP_FALLBACK, "r") as zf:
            REF_V29_PAK.write_bytes(zf.read("app/src/main/assets/modern_icons_128.pak"))
    return REF_V29_PAK


def ensure_rendered_pdfs():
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

    # Subtle 5.5% warm gallery edge framing (no flood-fill seams)
    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32) / float(W)
    rad2 = (xx - 0.50) ** 2 + (yy - 0.48) ** 2
    vign = 1.0 - 0.055 * np.clip((rad2 - 0.18) / 0.34, 0.0, 1.0)[:, :, None]
    return np.clip(rgb * vign, 0, 255).astype(np.uint8)


def beautify_300dpi_portrait(
    pil_img: Image.Image,
    out_size: int = OUT_SIZE,
    coarse_halftone: bool = False,
) -> Image.Image:
    """
    Denoises printed halftone screentones & JPEG scan grain completely while keeping line-art crisp,
    then applies the unified SW2.5 artbook palette.
    """
    W = 320 if coarse_halftone else 448
    im_hi = pil_img.convert("RGB").resize((W, W), Image.Resampling.LANCZOS)
    arr = np.asarray(im_hi, dtype=np.float32)
    gray = 0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]
    gray_u8 = np.clip(gray, 0, 255).astype(np.uint8)

    if coarse_halftone:
        # Melt binary 60-LPI manga screentone dots into continuous midtones while keeping structural ink edges
        blur_dots = cv2.GaussianBlur(gray_u8, (7, 7), 1.65)
        # Preserve solid ink strokes (where 3x3 morphological closing stays dark < 95)
        closed_ink = cv2.morphologyEx(gray_u8, cv2.MORPH_CLOSE, np.ones((3, 3), np.uint8))
        ink_weight = np.clip((115.0 - closed_ink.astype(np.float32)) / 65.0, 0.0, 1.0)
        merged = gray_u8.astype(np.float32) * ink_weight + blur_dots.astype(np.float32) * (1.0 - ink_weight)
        gray_u8 = np.clip(merged, 0, 255).astype(np.uint8)

    # 1. Remove JPEG mosquito noise & scan grain via Non-Local Means
    nlm = cv2.fastNlMeansDenoising(gray_u8, None, h=9.5, templateWindowSize=7, searchWindowSize=21)

    # 2. Melt printed halftone dots into smooth continuous shading while preserving crisp ink edges
    descreened = cv2.bilateralFilter(nlm, d=9, sigmaColor=36, sigmaSpace=36)
    lum = descreened.astype(np.float32)

    # 3. Clean highlight & ink normalization (also restores rich ink contrast on light pencil/wash art)
    raw_p_low = float(np.percentile(lum, 1.5))
    p_low = raw_p_low if raw_p_low <= 45.0 else min(135.0, raw_p_low * 0.88)
    p_high = max(210.0, float(np.percentile(lum, 90.0)))
    norm = np.clip((lum - p_low) / max(1.0, (p_high - p_low)), 0.0, 1.0)

    # Smooth shoulder near paper white so faint paper specks flatten cleanly to 1.0
    hi_zone = np.clip((norm - 0.84) / 0.16, 0.0, 1.0)
    smooth_hi = hi_zone * hi_zone * (3.0 - 2.0 * hi_zone)
    norm = np.where(norm > 0.84, 0.84 + 0.16 * smooth_hi, norm)

    comp = apply_unified_tone_curve(norm, W)
    out = Image.fromarray(comp, mode="RGB").resize((out_size, out_size), Image.Resampling.LANCZOS)
    # High threshold (10) sharpens ONLY high-contrast ink lines, never flat skin or backgrounds
    return out.filter(ImageFilter.UnsharpMask(radius=0.75, percent=42, threshold=10))


def restore_v29_legacy_single_pass(pil_img: Image.Image, out_size: int = OUT_SIZE) -> Image.Image:
    """
    Single-pass, zero-blowout restoration for the 17 untouched v29 Rulebook II/III portraits
    and monster/companion icons, harmonized to the exact same unified palette without amplifying corner noise.
    """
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
    safe_h = ih - 64  # Strip bottom "イラスト■..." credit bar cleanly
    side = min(iw, safe_h)
    cy0 = iy0 + max(0, int((safe_h - side) * 0.14))
    cx0 = ix0 + (iw - side) // 2
    crop_bgr = img_bgr[cy0:cy0 + side, cx0:cx0 + side]
    return Image.fromarray(cv2.cvtColor(crop_bgr, cv2.COLOR_BGR2RGB))


# Only keep the 17 genuine Rulebook II/III named NPCs + Kobold + 9 Monster/Companion masters from v29
KEEP_V29_LEGACY_KEYS = {
    "npc_vanderken_magnus", "npc_circe_lancaster", "npc_dulgrock_sunbeard",
    "npc_luna_arshonia", "npc_falfa_fresia", "npc_demian", "npc_matyas_hipsthal",
    "npc_erwin_kudlicka", "npc_lukasz_vanveiren", "npc_nadinejeme_guinumere",
    "npc_chenakka", "npc_cedric_montand", "npc_tajiwar_baldedard",
    "npc_lidiya_algeeva", "npc_gavril_azarov", "npc_joos_vanheiren",
    "npc_matti_hautaniemi",
    "art_kobold_boss",
    "comp_mount", "comp_golem",
    "mon_barbaros", "mon_beast", "mon_boss", "mon_construct",
    "mon_dragon", "mon_magitech", "mon_undead",
}


def build_all():
    ref_pak = ensure_v29_reference_pak()
    ensure_rendered_pdfs()
    v29_originals = unpack_pak(ref_pak)
    raw_crops: dict[str, Image.Image] = {}

    # 1. Extract 82 portraits from 顔グラ①.pdf (54 pages)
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
            53: [("race_weakling_garuda", "top"), ("race_weakling_tannoz", "top")],
            54: [("race_weakling_basilisk", "top"), ("race_weakling_minotaur", "top")],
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
                raw_crops[key] = crop_boxed_portrait(img_bgr, b)

        MANUAL_SPECS_1 = [
            ("cls_cbb_fencer_girl",       19, (570,  1110, 740,  1280)),
            ("cls_cbb_heavy_warrior",     19, (850,  1140, 1030, 1320)),
            ("cls_cbb_scout_male",        19, (1440, 860,  1620, 1040)),
            ("cls_cbb_scout_female",      19, (1760, 855,  1940, 1035)),
            ("cls_cbb_mage_female",       19, (1395, 2068, 1585, 2258)),
            ("cls_cbb_archer_elf",        19, (1760, 2060, 1930, 2230)),
            ("cls_cbb_spellsword_female", 20, (1405, 650,  1585, 830)),
            ("cls_cbb_magitech_boy",      20, (1775, 760,  1955, 940)),
            ("race_human",                21, (635,  560,  1045, 970)),
            ("race_elf",                  21, (1450, 550,  1860, 960)),
            ("race_dwarf",                22, (595,  560,  1095, 1060)),
            ("race_tabbit",               22, (1410, 560,  1910, 1060)),
            ("race_runefolk",             23, (640,  480,  1070, 910)),
            ("race_nightmare",            23, (1450, 440,  1890, 880)),
            ("race_lycant",               24, (655,  475,  1085, 905)),
            ("race_lildraken",            24, (1440, 455,  1920, 935)),
            ("race_grassrunner",          25, (640,  465,  1090, 915)),
            ("race_melia",                25, (1445, 455,  1905, 915)),
            ("race_tiens",                26, (490,  445,  910,  865)),
            ("race_leprechaun",           26, (1420, 455,  1890, 925)),
            ("npc_dl_alexandra",          27, (625,  742,  1105, 1222)),
            ("npc_dl_katia",              28, (1435, 505,  1975, 1045)),
            ("npc_dl_zai",                29, (595,  525,  1135, 1065)),
            ("npc_dl_tautumi",            30, (1400, 435,  1940, 975)),
            ("npc_dl_nanaly",             31, (715,  470,  1215, 970)),
            ("cls_druid_elf",             32, (560,  520,  1030, 990)),
            ("cls_demonruler_nightmare",  33, (600,  555,  1060, 1015)),
            ("race_alv",                  49, (595,  625,  1095, 1125)),
            ("race_weakling",             50, (595,  555,  1095, 1055)),
            ("race_shadow",               51, (615,  535,  1105, 1025)),
            ("race_soleil",               52, (615,  530,  1115, 1030)),
            ("mon_demon",                 33, (940,  530,  1210, 800)),
        ]
        for key, pno, box in MANUAL_SPECS_1:
            im = Image.open(PDF1_PAGES_DIR / f"page-{pno:02d}.png").crop(box).convert("RGB")
            if key == "npc_dl_alexandra":
                d = ImageDraw.Draw(im)
                d.rectangle([0, 0, 118, 42], fill=(255, 255, 255))
            raw_crops[key] = im

    # 2. Extract 24 portraits from 顔グラ②.pdf (『ブルライト博物誌』 17 pages)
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
                raw_crops[key] = crop_boxed_portrait(img_bgr, b)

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
            raw_crops[key] = im

    # 3. Extract 34 portraits from 種族.pdf (『アーケインレリック ―種族と秘宝―』 84 pages)
    shuzoku_keys: list[str] = []
    if PDF3_PAGES_DIR.exists():
        MANUAL_SPECS_3 = [
            # AR新種族 5種族（形態・男女・職業別 全10種）
            ("race_spriggan",               17, (750,  1410, 1110, 1770)),
            ("race_spriggan_giant",         17, (1030, 810,  1590, 1370)),
            ("race_abyssborn",              19, (1560, 620,  1940, 1000)),
            ("race_abyssborn_male",         59, (895,  2375, 1275, 2755)),
            ("race_hyman",                  21, (890,  600,  1290, 1000)),
            ("race_hyman_female",           61, (1635, 2460, 1935, 2760)),
            ("race_fluorite",               23, (880,  680,  1400, 1200)),
            ("race_fluorite_mage",          63, (1585, 2420, 1925, 2760)),
            ("race_dark_dwarf",             25, (960,  910,  1540, 1490)),
            ("race_dark_dwarf_female",      25, (500,  880,  940,  1320)),

            # OPB種族 男女補完 3種
            ("race_alv_male",               45, (1555, 2275, 1915, 2635)),
            ("race_soleil_male",            49, (580,  1980, 960,  2360)),
            ("race_shadow_female",          51, (820,  2360, 1160, 2700)),

            # AR希少種 全20種（＋ミストエルフ男女）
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
            ("race_lycant_large_herb_m",    42, (780,  690,  1120, 1030)),
            ("race_lildraken_smallwing",    44, (460,  780,  820,  1140)),
            ("race_lildraken_furred",       44, (820,  720,  1160, 1060)),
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
        for key, pno, box in MANUAL_SPECS_3:
            png_path = PDF3_PAGES_DIR / f"p-{pno:02d}.png"
            if not png_path.exists():
                continue
            if pno not in page_cache:
                page_cache[pno] = Image.open(png_path).convert("RGB")
            im = page_cache[pno].crop(box)
            if key == "race_alv_male":
                # Cleanly mask top-left corner maid hem & top-right credit corner
                d = ImageDraw.Draw(im)
                d.polygon([(0, 0), (88, 0), (0, 82)], fill=(255, 255, 255))
            raw_crops[key] = im
            shuzoku_keys.append(key)

    final_images: dict[str, Image.Image] = {}

    for key, crop_im in raw_crops.items():
        final_images[key] = beautify_300dpi_portrait(
            crop_im,
            coarse_halftone=(key in COARSE_HALFTONE_KEYS),
        )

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
    print(f"Wrote {PAK_PATH}: {len(encoded_blobs)} unified-tone noise-free 192x192 masters | {total_kb:.1f} KiB total ({avg_kb:.2f} KiB/icon)")

    INTERMEDIATE_DIR.mkdir(parents=True, exist_ok=True)
    for sheet_name, subset in [
        ("v32_shuzoku_contact_sheet.png", shuzoku_keys),
        ("v32_unified_all_races_classes_sheet.png", [k for k in ordered_keys if not k.startswith("npc_")]),
    ]:
        if not subset:
            continue
        cols = 6 if sheet_name == "v32_shuzoku_contact_sheet.png" else 9
        rows = math.ceil(len(subset) / cols)
        cw, ch = 204, 232
        sheet = Image.new("RGB", (cols * cw, rows * ch), (13, 19, 34))
        draw = ImageDraw.Draw(sheet)
        for idx, k in enumerate(subset):
            im = final_images[k].resize((192, 192), Image.Resampling.LANCZOS)
            cx = (idx % cols) * cw + 6
            cy = (idx // cols) * ch + 6
            sheet.paste(im, (cx, cy))
            lbl = k.replace("race_", "")[:24]
            draw.text((cx + 2, cy + 202), lbl, fill=(226, 232, 240))
        out_p = INTERMEDIATE_DIR / sheet_name
        sheet.save(out_p)
        print("Saved preview:", out_p.resolve())


if __name__ == "__main__":
    build_all()
