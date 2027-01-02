#!/usr/bin/env python3
"""
SW2.5 Official High-Definition Portrait Builder (v30 - Complete Edition: 顔グラ① + 顔グラ②)
- Extracts all 82 official 300-DPI NPC, Guardian, Race, and Class portraits from 顔グラ①.pdf (54 pages)
- Extracts all 24 official 300-DPI Bulright NPC, Martial School, and Regional Attire portraits from 顔グラ②.pdf (17 pages),
  including 300-DPI native upgrades for Weiss Harves, Iris Harves, Donon IV, and Yekyura
- De-vignettes and HD-remasters the remaining 17 Rulebook II/III portraits and unique monster/companion icons
- Applies skin-preserving Atelier multi-zone tritone colorization, edge-preserving screentone denoising,
  natural hair-contour studio backdrop separation (zero hard oval edges), and crisp 192x192 Lanczos + UnsharpMask
- Packs all 155 unique master slices into app/src/main/assets/modern_icons_128.pak (MI12 v1 binary format, 192x192 WebP)
"""

import io
import math
import struct
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = Path(__file__).resolve().parents[1]
PAK_PATH = REPO_ROOT / "app/src/main/assets/modern_icons_128.pak"
PDF1_PAGES_DIR = Path("/tmp/kaogura_all_300")
PDF2_PAGES_DIR = Path("/tmp/kaogura2_300")
INTERMEDIATE_DIR = REPO_ROOT.parent / "artifacts/file_generation/ttl=63d/intermediate"
OUT_SIZE = 192
WEBP_QUALITY = 78


def unpack_existing_pak(pak_path: Path) -> dict[str, Image.Image]:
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
    out = {}
    for k, off, ln in entries:
        out[k] = Image.open(io.BytesIO(payload[off:off + ln])).convert("RGB")
    return out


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


def beautify_bw_portrait(
    pil_img: Image.Image,
    mid_rgb=(128, 145, 192),
    out_size: int = OUT_SIZE
) -> Image.Image:
    W = 384
    im_hi = pil_img.convert("RGB").resize((W, W), Image.Resampling.LANCZOS)
    arr = np.asarray(im_hi, dtype=np.float32)
    gray = 0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]

    gray_u8 = np.clip(gray, 0, 255).astype(np.uint8)
    smooth_u8 = cv2.bilateralFilter(gray_u8, d=5, sigmaColor=20, sigmaSpace=20)
    lum = 0.70 * smooth_u8.astype(np.float32) + 0.30 * gray

    p_low = np.percentile(lum, 2.0)
    p_high = np.percentile(lum, 94.0)
    if p_high - p_low < 60:
        p_low, p_high = 15.0, 242.0
    norm = np.clip((lum - p_low) / max(1.0, (p_high - p_low)), 0.0, 1.0)
    norm = np.power(norm, 0.90)

    # Natural contour-following outer-background detection
    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32) / float(W)
    ink_barrier = (norm < 0.948).astype(np.uint8) * 255
    kernel_close = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (17, 17))
    sealed_barrier = cv2.morphologyEx(ink_barrier, cv2.MORPH_CLOSE, kernel_close)
    inner_face_core = (((xx - 0.50) / 0.17) ** 2 + ((yy - 0.46) / 0.21) ** 2) < 1.0
    sealed_barrier[inner_face_core] = 255
    paper_open = (sealed_barrier == 0).astype(np.uint8)

    _, labels = cv2.connectedComponents(paper_open, connectivity=4)
    bg_mask = np.zeros((W, W), dtype=np.float32)
    border_labels = set()
    border_labels.update(labels[0:4, :].flatten().tolist())
    border_labels.update(labels[0:int(W * 0.68), 0:4].flatten().tolist())
    border_labels.update(labels[0:int(W * 0.68), W - 4:W].flatten().tolist())
    border_labels.discard(0)
    for lb in border_labels:
        bg_mask[labels == lb] = 1.0

    if bg_mask.max() > 0:
        bg_mask = cv2.GaussianBlur(bg_mask, (17, 17), 4.2)
        bg_mask *= np.clip((norm - 0.74) / 0.22, 0.0, 1.0)

    # Skin-preserving Atelier 4-stop tritone curve
    ink_col = np.array([22.0, 21.0, 36.0], dtype=np.float32)
    mid_base = np.array(mid_rgb, dtype=np.float32)
    neutral_mid = np.array([138.0, 132.0, 136.0], dtype=np.float32)
    mid_col = 0.47 * mid_base + 0.53 * neutral_mid
    skin_col = np.array([252.0, 237.0, 225.0], dtype=np.float32)
    hi_col = np.array([255.0, 251.0, 247.0], dtype=np.float32)

    n3 = norm[:, :, None]
    m1 = np.clip(n3 / 0.44, 0.0, 1.0)
    seg1 = ink_col * (1.0 - m1) + mid_col * m1
    m2 = np.clip((n3 - 0.44) / (0.80 - 0.44), 0.0, 1.0)
    seg2 = mid_col * (1.0 - m2) + skin_col * m2
    m3 = np.clip((n3 - 0.80) / (1.00 - 0.80), 0.0, 1.0)
    seg3 = skin_col * (1.0 - m3) + hi_col * m3
    char_rgb = np.where(n3 < 0.44, seg1, np.where(n3 < 0.80, seg2, seg3))

    # Luminous pastel-studio backdrop
    rad2 = (xx - 0.50) ** 2 + (yy - 0.44) ** 2
    halo = np.exp(-rad2 / 0.16)[:, :, None]
    pastel_top = 0.32 * mid_base + 0.68 * np.array([234.0, 238.0, 246.0], dtype=np.float32)
    pastel_bot = 0.40 * mid_base + 0.60 * np.array([198.0, 206.0, 222.0], dtype=np.float32)
    bg_pastel = pastel_top[None, None, :] * (1.0 - yy[:, :, None]) + pastel_bot[None, None, :] * yy[:, :, None]
    bg_pastel = np.clip(bg_pastel + halo * 20.0, 0, 255)

    bgm3 = bg_mask[:, :, None]
    comp = char_rgb * (1.0 - bgm3) + bg_pastel * bgm3

    vign = 1.0 - 0.08 * np.clip((rad2 - 0.22) / 0.36, 0.0, 1.0)[:, :, None]
    comp = np.clip(comp * vign, 0, 255).astype(np.uint8)

    out = Image.fromarray(comp, mode="RGB").resize((out_size, out_size), Image.Resampling.LANCZOS)
    out = out.filter(ImageFilter.UnsharpMask(radius=0.85, percent=68, threshold=2))
    return out


def remaster_legacy_portrait(
    pil_img: Image.Image,
    mid_rgb=(135, 148, 188),
    is_monster: bool = False,
    out_size: int = OUT_SIZE
) -> Image.Image:
    W = 256
    im_up = pil_img.convert("RGB").resize((W, W), Image.Resampling.LANCZOS)
    arr = np.asarray(im_up, dtype=np.float32)

    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32) / float(W)
    r = np.sqrt((xx - 0.50) ** 2 + (yy - 0.50) ** 2)
    old_vign = np.clip(1.0 - 1.55 * np.clip(r - 0.34, 0.0, 0.40) ** 1.35, 0.24, 1.0)
    lifted = np.clip(arr / old_vign[:, :, None], 0.0, 255.0)

    if is_monster:
        u8 = lifted.astype(np.uint8)
        u8 = cv2.bilateralFilter(u8, d=5, sigmaColor=16, sigmaSpace=16)
        rad2 = (xx - 0.50) ** 2 + (yy - 0.50) ** 2
        v = 1.0 - 0.14 * np.clip((rad2 - 0.16) / 0.36, 0.0, 1.0)[:, :, None]
        u8 = np.clip(u8.astype(np.float32) * v, 0, 255).astype(np.uint8)
        out = Image.fromarray(u8, mode="RGB").resize((out_size, out_size), Image.Resampling.LANCZOS)
        return out.filter(ImageFilter.UnsharpMask(radius=0.9, percent=70, threshold=2))

    return beautify_bw_portrait(Image.fromarray(lifted.astype(np.uint8), mode="RGB"), mid_rgb=mid_rgb, out_size=out_size)


PALETTES = {
    # Granzale (13 + Rob I)
    "npc_grz_rob_i":            (196, 154, 98),
    "npc_grz_rosalia":          (152, 148, 206),
    "npc_grz_joel_ii":          (96,  134, 196),
    "npc_grz_lena":             (215, 118, 108),
    "npc_grz_dora":             (204, 138, 92),
    "npc_grz_dr_zee":           (106, 158, 148),
    "npc_grz_gizari":           (222, 126, 152),
    "npc_grz_daytona":          (142, 108, 182),
    "npc_grz_kuriko":           (116, 162, 186),
    "npc_grz_zinzabert":        (110, 132, 192),
    "npc_grz_yunifia":          (166, 158, 206),
    "npc_grz_alistair":         (198, 156, 94),
    "npc_grz_jorg":             (184, 124, 92),
    # Vice City (10)
    "npc_vc_ionis":             (126, 142, 168),
    "npc_vc_edward":            (118, 136, 166),
    "npc_vc_karin":             (204, 116, 132),
    "npc_vc_cesare":            (118, 156, 168),
    "npc_vc_teresa":            (186, 102, 126),
    "npc_vc_naguzabara":        (192, 92,  104),
    "npc_vc_yuinie":            (102, 145, 198),
    "npc_vc_beneas":            (156, 104, 174),
    "npc_vc_yourelhe":          (192, 156, 106),
    "npc_vc_lapyusaris":        (134, 164, 212),
    # Kingsfall (11)
    "npc_gautier":              (114, 138, 178),
    "npc_kf_alice_alicedale":   (212, 162, 108),
    "npc_kf_gaius":             (188, 142, 98),
    "npc_kf_vivica_farg":       (194, 106, 112),
    "npc_kf_beol":              (104, 148, 182),
    "npc_kf_deringi_boyle":     (206, 118, 88),
    "npc_kf_permot_irad":       (96,  176, 206),
    "npc_kf_maria_tarl":        (114, 168, 144),
    "npc_kf_vincent_andre":     (164, 152, 132),
    "npc_kf_tanto_spirianu":    (196, 168, 122),
    "npc_kf_chiche":            (132, 184, 152),
    # Demons Line 5 Guardians
    "npc_dl_alexandra":         (148, 168, 206),
    "npc_dl_katia":             (205, 132, 112),
    "npc_dl_zai":               (106, 138, 186),
    "npc_dl_tautumi":           (116, 172, 204),
    "npc_dl_nanaly":            (198, 118, 126),
    # Cyrekode (14)
    "npc_cyk_muiare":           (188, 136, 104),
    "npc_cyk_hansbell":         (114, 142, 186),
    "npc_cyk_raljenna":         (134, 126, 172),
    "npc_cyk_stea":             (176, 148, 116),
    "npc_cyk_ira":              (104, 156, 192),
    "npc_cyk_stoururu":         (188, 154, 102),
    "npc_cyk_westy":            (124, 184, 178),
    "npc_cyk_asha":             (206, 164, 104),
    "npc_cyk_reynard":          (118, 164, 188),
    "npc_cyk_vivi":             (122, 174, 214),
    "npc_cyk_nack":             (184, 146, 108),
    "npc_cyk_dial":             (116, 156, 178),
    "npc_cyk_jigkhan":          (192, 134, 92),
    "npc_cyk_mystic_mary":      (162, 146, 204),
    # Bulright Lore Official NPCs (11 new + 4 monarchs upgraded at 300 DPI)
    "npc_bl_damiano":           (178, 142, 102),
    "npc_bl_sam_burns":         (118, 156, 188),
    "npc_bl_semet":             (208, 164, 92),
    "npc_bl_milana":            (222, 116, 142),
    "npc_bl_gauguin":           (194, 132, 98),
    "npc_bl_ricord":            (124, 152, 178),
    "npc_bl_sigurd":            (108, 158, 204),
    "npc_bl_zeppurgen":         (142, 166, 184),
    "npc_bl_niyor_nanna":       (118, 182, 206),
    "npc_bl_kalkana":           (132, 168, 202),
    "npc_bl_goko_fiftyone":     (146, 138, 198),
    # Bulright Martial Schools & 7 Traditional Attires
    "cls_bl_pro_grappler":      (204, 126, 96),
    "cls_bl_dykehorn_icemage":  (112, 174, 212),
    "attire_bl_gondoliere":     (102, 162, 208),
    "attire_bl_dykehorn_armor": (128, 156, 186),
    "attire_bl_makajahat_motley": (198, 118, 158),
    "attire_bl_skyweave":       (124, 186, 178),
    "attire_bl_dakahm_weave":   (204, 138, 96),
    "attire_bl_pamana_dyed":    (208, 168, 92),
    "attire_bl_gladiator_dress":(198, 114, 108),
    # 18 Official Races
    "race_human":               (108, 144, 192),
    "race_elf":                 (116, 178, 156),
    "race_dwarf":               (192, 132, 92),
    "race_tabbit":              (196, 158, 112),
    "race_runefolk":            (122, 158, 188),
    "race_nightmare":           (146, 116, 188),
    "race_lycant":              (178, 138, 102),
    "race_lildraken":           (116, 158, 142),
    "race_grassrunner":         (138, 182, 112),
    "race_melia":               (132, 188, 146),
    "race_tiens":               (116, 154, 198),
    "race_leprechaun":          (168, 142, 112),
    "race_alv":                 (168, 106, 148),
    "race_weakling":            (138, 156, 178),
    "race_shadow":              (112, 128, 162),
    "race_soleil":              (214, 142, 88),
    "race_weakling_garuda":     (124, 168, 196),
    "race_weakling_tannoz":     (104, 162, 168),
    "race_weakling_basilisk":   (148, 124, 176),
    "race_weakling_minotaur":   (188, 124, 98),
    # 10 Official Classes
    "cls_cbb_fencer_girl":      (116, 164, 196),
    "cls_cbb_heavy_warrior":    (128, 144, 178),
    "cls_cbb_scout_male":       (118, 154, 144),
    "cls_cbb_scout_female":     (186, 144, 106),
    "cls_cbb_mage_female":      (148, 118, 192),
    "cls_cbb_archer_elf":       (122, 176, 136),
    "cls_cbb_spellsword_female":(184, 124, 142),
    "cls_cbb_magitech_boy":     (106, 162, 192),
    "cls_druid_elf":            (108, 176, 128),
    "cls_demonruler_nightmare": (172, 104, 152),
    # 21 Rulebook II/III NPCs
    "npc_weiss_harves":         (106, 148, 198),
    "npc_iris_harves":          (214, 136, 156),
    "npc_vanderken_magnus":     (148, 122, 196),
    "npc_donon_iv":             (176, 136, 104),
    "npc_yekyura":              (198, 118, 144),
    "npc_circe_lancaster":      (156, 126, 194),
    "npc_dulgrock_sunbeard":    (196, 138, 92),
    "npc_luna_arshonia":        (212, 112, 104),
    "npc_falfa_fresia":         (122, 186, 144),
    "npc_demian":               (196, 96,  112),
    "npc_matyas_hipsthal":      (188, 156, 108),
    "npc_erwin_kudlicka":       (108, 152, 194),
    "npc_lukasz_vanveiren":     (166, 106, 138),
    "npc_nadinejeme_guinumere": (204, 174, 114),
    "npc_chenakka":             (134, 188, 138),
    "npc_cedric_montand":       (194, 152, 104),
    "npc_tajiwar_baldedard":    (182, 144, 102),
    "npc_lidiya_algeeva":       (122, 162, 204),
    "npc_gavril_azarov":        (114, 146, 192),
    "npc_joos_vanheiren":       (122, 174, 132),
    "npc_matti_hautaniemi":     (184, 144, 104),
}

SKIP_DUPLICATE_LEGACY_KEYS = {
    "pc_knight", "pc_fencer", "pc_archer", "pc_gunner", "pc_mage", "pc_fairy",
    "pc_scout", "pc_bard", "pc_warleader", "pc_elf", "pc_dwarf", "pc_tabbit",
    "pc_runefolk", "pc_lildraken", "pc_nightmare", "comp_fellow",
    "art_dwarf_smith", "art_dwarf_paladin", "art_female_dwarf", "art_paladin_lady",
    "art_beast_lycant", "art_fox_lycant_girl", "art_tiens_rider", "art_melia_lv10",
    "art_grass_hat", "art_noble_knight", "art_merchant_master"
}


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


def build_all():
    existing = unpack_existing_pak(PAK_PATH)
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
            ("cls_cbb_fencer_girl",       19, (560, 1125, 810, 1375)),
            ("cls_cbb_heavy_warrior",     19, (825, 1160, 1085, 1420)),
            ("cls_cbb_scout_male",        19, (1395, 870, 1655, 1130)),
            ("cls_cbb_scout_female",      19, (1735, 865, 1995, 1125)),
            ("cls_cbb_mage_female",       19, (1415, 2065, 1685, 2335)),
            ("cls_cbb_archer_elf",        19, (1770, 2075, 2040, 2345)),
            ("cls_cbb_spellsword_female", 20, (1395, 695, 1685, 985)),
            ("cls_cbb_magitech_boy",      20, (1750, 775, 2030, 1055)),
            ("race_human",                21, (635, 560, 1045, 970)),
            ("race_elf",                  21, (1450, 550, 1860, 960)),
            ("race_dwarf",                22, (595, 560, 1095, 1060)),
            ("race_tabbit",               22, (1410, 560, 1910, 1060)),
            ("race_runefolk",             23, (640, 480, 1070, 910)),
            ("race_nightmare",            23, (1450, 440, 1890, 880)),
            ("race_lycant",               24, (655, 475, 1085, 905)),
            ("race_lildraken",            24, (1440, 455, 1920, 935)),
            ("race_grassrunner",          25, (640, 465, 1090, 915)),
            ("race_melia",                25, (1445, 455, 1905, 915)),
            ("race_tiens",                26, (520, 445, 970, 895)),
            ("race_leprechaun",           26, (1420, 455, 1890, 925)),
            ("npc_dl_alexandra",          27, (625, 742, 1105, 1222)),
            ("npc_dl_katia",              28, (1435, 505, 1975, 1045)),
            ("npc_dl_zai",                29, (595, 525, 1135, 1065)),
            ("npc_dl_tautumi",            30, (1400, 435, 1940, 975)),
            ("npc_dl_nanaly",             31, (715, 470, 1215, 970)),
            ("cls_druid_elf",             32, (560, 520, 1030, 990)),
            ("cls_demonruler_nightmare",  33, (600, 555, 1060, 1015)),
            ("race_alv",                  49, (595, 625, 1095, 1125)),
            ("race_weakling",             50, (595, 555, 1095, 1055)),
            ("race_shadow",               51, (615, 535, 1105, 1025)),
            ("race_soleil",               52, (615, 530, 1115, 1030)),
            ("mon_demon",                 33, (940, 530, 1210, 800)),
        ]
        for key, pno, box in MANUAL_SPECS_1:
            im = Image.open(PDF1_PAGES_DIR / f"page-{pno:02d}.png").crop(box).convert("RGB")
            if key == "npc_dl_alexandra":
                d = ImageDraw.Draw(im)
                d.rectangle([0, 0, 118, 42], fill=(255, 255, 255))
            raw_crops[key] = im

    # 2. Extract 24 portraits from 顔グラ②.pdf (『ブルライト博物誌』 17 pages)
    pdf2_keys = []
    if PDF2_PAGES_DIR.exists():
        # Standard 417x637 portrait boxes sorted left-to-right (x) on each page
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
            assert len(boxes_lr) == len(keys_lr), f"PDF2 page {pno}: expected {len(keys_lr)} boxes, got {boxes_lr}"
            for b, key in zip(boxes_lr, keys_lr):
                raw_crops[key] = crop_boxed_portrait(img_bgr, b)
                pdf2_keys.append(key)

        # Unboxed Martial School & Regional Cultural Attire portraits (9)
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
                # Upright-orient the mid-backflip pro-grappler head & collar cleanly
                sub = full_page.crop((1450, 1700, 2390, 2540))
                rot = sub.rotate(138, resample=Image.Resampling.BICUBIC, expand=False, center=(480, 445), fillcolor=(255, 255, 255))
                im = rot.crop((245, 205, 715, 675))
            else:
                im = full_page.crop(box)
                d = ImageDraw.Draw(im)
                # Cleanly erase adjacent title banner / callout box corners outside character outlines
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
            pdf2_keys.append(key)

    final_images: dict[str, Image.Image] = {}

    for key, crop_im in raw_crops.items():
        if key == "mon_demon":
            final_images[key] = beautify_bw_portrait(crop_im, mid_rgb=(176, 88, 124))
        else:
            pal = PALETTES.get(key, (128, 148, 188))
            final_images[key] = beautify_bw_portrait(crop_im, mid_rgb=pal)

    MONSTER_KEYS = {
        "comp_mount", "comp_golem",
        "mon_barbaros", "mon_dragon", "mon_undead", "mon_magitech",
        "mon_construct", "mon_beast", "mon_boss",
        "art_drake_lord", "art_kobold_boss", "art_dragon_admiral", "art_tavern_dragon"
    }
    for k, old_im in existing.items():
        if k in final_images or k in SKIP_DUPLICATE_LEGACY_KEYS:
            continue
        pal = PALETTES.get(k, (132, 148, 186))
        final_images[k] = remaster_legacy_portrait(old_im, mid_rgb=pal, is_monster=(k in MONSTER_KEYS))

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
    print(f"Wrote {PAK_PATH}: {len(encoded_blobs)} unique HD 192x192 masters | {total_kb:.1f} KiB total ({avg_kb:.2f} KiB/icon)")

    INTERMEDIATE_DIR.mkdir(parents=True, exist_ok=True)
    subsets = [
        ("hd_npc_portraits_contact_sheet.png", [k for k in ordered_keys if k.startswith("npc_")]),
        ("hd_races_classes_contact_sheet.png", [k for k in ordered_keys if not k.startswith("npc_")]),
    ]
    if pdf2_keys:
        subsets.append(("hd_burlight_pdf2_contact_sheet.png", pdf2_keys))

    for sheet_name, subset in subsets:
        cols = 6 if "pdf2" in sheet_name else 9
        rows = math.ceil(len(subset) / cols)
        cw, ch = 198, 224
        sheet = Image.new("RGB", (cols * cw, rows * ch), (13, 19, 34))
        draw = ImageDraw.Draw(sheet)
        for idx, k in enumerate(subset):
            im = final_images[k].resize((184, 184), Image.Resampling.LANCZOS)
            cx = (idx % cols) * cw + 7
            cy = (idx // cols) * ch + 6
            sheet.paste(im, (cx, cy))
            lbl = k.replace("npc_", "").replace("attire_bl_", "att:")[:22]
            draw.text((cx + 2, cy + 194), lbl, fill=(226, 232, 240))
        out_p = INTERMEDIATE_DIR / sheet_name
        sheet.save(out_p)
        print("Updated preview:", out_p)


if __name__ == "__main__":
    build_all()
