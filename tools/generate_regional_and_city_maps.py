#!/usr/bin/env python3
"""
SW2.5 地方詳細地図（ブルライト・ドーデン・オーレルム・コルガナ・東方広域）＆ 主要都市街区詳細地図（グランゼール・キングスフォール・ユーシズ・ヴァイスシティ・ハーヴェス）生成器 (v29)
- 大陸全体マップ（Tier 1）→ 地方詳細マップ（Tier 2）→ 街区詳細マップ（Tier 3）のシームレス3階層アトラスを構成するアセットと座標定義を一括生成します。
- 今後の数十回以上の改修・新地域サプリ追加時も、本スクリプトへ地域・都市定義を追記して実行するだけで WebP アセットと JSON 定義が再生成されます。
"""

import json
import math
import sqlite3
from pathlib import Path
import cv2
import numpy as np
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parents[1]
ASSETS_DIR = REPO_ROOT / "app/src/main/assets"
MAP_ASSETS_DIR = ASSETS_DIR / "map"
DB_PATH = ASSETS_DIR / "sw25_master.db"


def fbm_2d(h, w, octaves=5, base_gx=8, base_gy=6, persistence=0.54, seed=101):
    rng = np.random.default_rng(seed)
    acc = np.zeros((h, w), dtype=np.float32)
    amp = 1.0
    tot = 0.0
    for o in range(octaves):
        gx = min(w // 2, base_gx * (2 ** o))
        gy = min(h // 2, base_gy * (2 ** o))
        if gx < 2 or gy < 2:
            continue
        g = rng.random((gy, gx), dtype=np.float32)
        up = cv2.resize(g, (w, h), interpolation=cv2.INTER_CUBIC)
        acc += up * amp
        tot += amp
        amp *= persistence
    return np.clip(acc / max(tot, 1e-6), 0.0, 1.0)


def ridged_2d(h, w, octaves=5, base_gx=10, base_gy=8, seed=202):
    rng = np.random.default_rng(seed)
    acc = np.zeros((h, w), dtype=np.float32)
    weight = np.ones((h, w), dtype=np.float32)
    amp = 0.55
    tot = 0.0
    for o in range(octaves):
        gx = min(w // 2, base_gx * (2 ** o))
        gy = min(h // 2, base_gy * (2 ** o))
        g = rng.random((gy, gx), dtype=np.float32)
        up = cv2.resize(g, (w, h), interpolation=cv2.INTER_CUBIC)
        sig = 1.0 - np.abs(up * 2.0 - 1.0)
        sig = (sig * sig) * weight
        weight = np.clip(sig * 1.8, 0.15, 1.0)
        acc += sig * amp
        tot += amp
        amp *= 0.52
    return np.clip(acc / max(tot, 1e-6), 0.0, 1.0)


def catmull_open(pts, subdiv=8):
    if len(pts) < 2:
        return pts
    ext = [pts[0]] + list(pts) + [pts[-1]]
    out = []
    for i in range(1, len(ext) - 2):
        p0, p1, p2, p3 = [np.array(ext[k], dtype=float) for k in (i - 1, i, i + 1, i + 2)]
        for s in range(subdiv):
            t = s / float(subdiv)
            pt = 0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * (t ** 3))
            out.append([round(float(pt[0]), 2), round(float(pt[1]), 2)])
    out.append([round(float(pts[-1][0]), 2), round(float(pts[-1][1]), 2)])
    return out


def catmull_closed(pts, subdiv=9):
    n = len(pts)
    out = []
    for i in range(n):
        p0, p1, p2, p3 = [np.array(pts[(i + k) % n], dtype=float) for k in (-1, 0, 1, 2)]
        for s in range(subdiv):
            t = s / float(subdiv)
            pt = 0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * (t ** 3))
            out.append([float(pt[0]), float(pt[1])])
    return out


# =============================================================================
# 1. 地方詳細マップ定義（0..1000 地方専用正規化座標：密集する全拠点を美しく展開！）
# =============================================================================
def build_regional_atlas_specs():
    return [
        {
            "atlasId": "regional_bullight",
            "title": "ブルライト地方 精密詳細図",
            "subtitle": "『ブルライト博物誌』『冒険の国グランゼール』『魔導の学府ユーシズ』準拠・全16拠点",
            "macroRegionIds": ["bullight"],
            "assetPath": "map/region_bullight_hires.webp",
            "worldCrop": [78, 505, 468, 885],
            "seed": 3101,
            "landPolys": [
                # ブルライト本土（西：カスロット海岸〜マカジャハット半島〜ハーヴェス大湾〜奈落教断崖〜サンドキア南東岬〜死骸区半島）
                [(0, 0), (1000, 0), (1000, 740), (965, 815), (905, 795), (845, 855), (735, 885),
                 (625, 865), (535, 832), (482, 816), (436, 912), (378, 902), (312, 825), (235, 775),
                 (145, 655), (72, 515), (54, 345), (68, 175), (110, 65), (0, 35)]
            ],
            "islands": [
                [(515, 885), (545, 878), (552, 898), (522, 904)],
                [(262, 818), (284, 814), (288, 832), (266, 835)]
            ],
            "lakes": [
                {"name": "ボドロフ湖(奈落湖)", "pos": [508, 518], "poly": [(488, 515), (518, 506), (534, 526), (514, 542), (486, 534)]},
                {"name": "キュピー湿原", "pos": [742, 718], "poly": [(716, 708), (758, 702), (774, 728), (744, 742), (712, 732)]}
            ],
            "rivers": [
                {"name": "ウォルタ大河", "width": 2.4, "pos": [482, 668], "pts": [(610, 395), (548, 468), (514, 522), (496, 635), (484, 738), (480, 822)]},
                {"name": "グランゼール東支流", "width": 1.6, "pos": [598, 588], "pts": [(665, 495), (602, 568), (498, 632)]},
                {"name": "ユーシズ魔導水路", "width": 1.5, "pos": [805, 575], "pts": [(855, 465), (822, 585), (762, 712), (735, 882)]}
            ],
            "trenches": [
                # ふんばり剣溝（大地を刻む巨大剣痕）
                {"name": "ふんばり剣溝", "pts": [(432, 682), (466, 698), (506, 706)]}
            ],
            "mountains": [
                {"name": "ディルフラム大山脈", "elev": 0.96, "width": 68, "pts": [(775, 45), (835, 195), (885, 345), (925, 505), (945, 655)]},
                {"name": "ダイケホーン白銀氷嶺", "elev": 0.92, "width": 54, "pts": [(305, 505), (362, 548), (415, 522)]},
                {"name": "北部国境山嶺", "elev": 0.80, "width": 52, "pts": [(215, 72), (435, 88), (645, 78)]}
            ],
            "biomes": [
                {"kind": "desert", "name": "カスロット大砂漠", "center": [210, 395], "radii": [165, 255], "angle": -14},
                {"kind": "flower", "name": "ファーベルト花平原", "center": [468, 688], "radii": [85, 62], "angle": 8},
                {"kind": "forest", "name": "“魔力の森”コロロポッカ", "center": [832, 435], "radii": [96, 86], "angle": -10},
                {"kind": "wetland", "name": "キュピー霧湿原", "center": [742, 722], "radii": [78, 56], "angle": 5},
                {"kind": "snow", "name": "", "center": [362, 535], "radii": [68, 54], "angle": 0},
                {"kind": "ruin", "name": "魔動死骸荒野", "center": [905, 738], "radii": [74, 64], "angle": 12}
            ],
            "seaLabels": [
                {"text": "オーランドレック海", "x": 385, "y": 958},
                {"text": "ハーヴェス湾", "x": 495, "y": 866},
                {"text": "マカジャハット外洋", "x": 165, "y": 828}
            ],
            "nodePositions": {
                "bullight_mirage": [168, 188],
                "bullight_rajaha": [208, 432],
                "bullight_makajahat": [298, 722],
                "bullight_dikehorn": [362, 565],
                "bullight_jiniasta": [455, 442],
                "bullight_bodorof_falls": [504, 548],
                "bullight_granzale": [585, 578],
                "bullight_farbelt_funbari": [465, 692],
                "bullight_harves": [482, 804],
                "bullight_abyss_church": [416, 892],
                "bullight_sandkia": [618, 742],
                "bullight_chikatro": [692, 458],
                "bullight_kyupie_devilshare": [738, 724],
                "bullight_yushiz": [818, 612],
                "bullight_kororopokka": [838, 428],
                "bullight_carcass": [904, 736]
            }
        },
        {
            "atlasId": "regional_dorden",
            "title": "ドーデン地方 精密詳細図",
            "subtitle": "『鉄道の都キングスフォール』＆ドーデン横断鉄道・鋼の国家同盟 全7拠点",
            "macroRegionIds": ["dorden"],
            "assetPath": "map/region_dorden_hires.webp",
            "worldCrop": [75, 205, 478, 542],
            "seed": 3102,
            "landPolys": [
                # ドーデン本土（西岸グロッソ大湾・スィーク海岸・北部コルガナ山麓・南部ブルライト高原）
                [(315, 0), (1000, 0), (1000, 1000), (145, 1000), (195, 895), (305, 795),
                 (372, 685), (342, 565), (295, 435), (282, 275), (298, 115)]
            ],
            "islands": [
                # アルショニ島
                [(48, 395), (108, 285), (208, 272), (254, 378), (232, 512), (142, 568), (58, 505)],
                [(252, 232), (275, 224), (280, 248), (258, 254)]
            ],
            "lakes": [
                {"name": "ルアーナ大湖", "pos": [562, 726], "poly": [(495, 718), (542, 672), (622, 682), (648, 738), (605, 778), (522, 774)]}
            ],
            "rivers": [
                {"name": "グロッソ大河", "width": 2.3, "pos": [442, 704], "pts": [(502, 736), (438, 698), (372, 668)]},
                {"name": "マグノア草原河", "width": 1.6, "pos": [635, 585], "pts": [(712, 412), (642, 548), (588, 676)]}
            ],
            "trenches": [],
            "mountains": [
                {"name": "ノーザンファング連山", "elev": 0.95, "width": 66, "pts": [(385, 88), (565, 68), (765, 84), (935, 122)]},
                {"name": "元ヒスドゥール浮遊連峰", "elev": 0.90, "width": 52, "pts": [(298, 372), (345, 432), (388, 478)]},
                {"name": "ディルフラム北嶺", "elev": 0.88, "width": 58, "pts": [(795, 895), (868, 945), (945, 975)]}
            ],
            "biomes": [
                {"kind": "forest", "name": "フレジア静寂大森林", "center": [768, 318], "radii": [155, 128], "angle": -8},
                {"kind": "flower", "name": "マグノア大草原", "center": [602, 545], "radii": [145, 105], "angle": 6},
                {"kind": "abyss", "name": "大裂穴クレーター", "center": [332, 425], "radii": [56, 48], "angle": 0}
            ],
            "seaLabels": [
                {"text": "スィーク海", "x": 135, "y": 155},
                {"text": "スィーク海峡", "x": 268, "y": 425},
                {"text": "グロッソ湾", "x": 265, "y": 715}
            ],
            "nodePositions": {
                "dorden_arshonia": [154, 422],
                "dorden_hisdule": [334, 424],
                "dorden_kingsfall": [408, 634],
                "dorden_magnoa": [602, 568],
                "dorden_orfeed": [556, 808],
                "dorden_fresia": [774, 316],
                "dorden_gokelburg": [896, 618]
            }
        },
        {
            "atlasId": "regional_aurelm",
            "title": "オーレルム地方 精密詳細図",
            "subtitle": "『グリフォンロード ―黄金のキャラバン―』東西500km大平原・全8拠点",
            "macroRegionIds": ["aurelm"],
            "assetPath": "map/region_aurelm_hires.webp",
            "worldCrop": [448, 678, 688, 888],
            "seed": 3103,
            "landPolys": [
                # 北に鮮血海湾岸、東と南は混沌海、西はブルライト山岳境
                [(0, 135), (155, 85), (365, 118), (645, 132), (835, 156), (908, 255),
                 (924, 525), (892, 775), (725, 882), (445, 912), (165, 875), (55, 765), (0, 745)]
            ],
            "islands": [
                [(946, 612), (972, 606), (978, 632), (950, 638)]
            ],
            "lakes": [
                {"name": "クワヘリ塩湖", "pos": [698, 232], "poly": [(664, 224), (718, 212), (742, 244), (706, 266), (662, 254)]}
            ],
            "rivers": [
                {"name": "ゴード大河", "width": 2.6, "pos": [592, 368], "pts": [(365, 212), (518, 328), (605, 392), (765, 455), (916, 482)]},
                {"name": "ナザレア運河水系", "width": 1.6, "pos": [762, 315], "pts": [(716, 258), (788, 286), (898, 312)]}
            ],
            "trenches": [],
            "mountains": [
                {"name": "黄金竜ゼンドリファーエンの山脈", "elev": 0.96, "width": 66, "pts": [(142, 812), (368, 854), (618, 842), (824, 778)]},
                {"name": "西境ディルフラム南嶺", "elev": 0.88, "width": 54, "pts": [(42, 215), (64, 445), (78, 665)]}
            ],
            "biomes": [
                {"kind": "desert", "name": "“死の砂漠”ゼルガ", "center": [248, 565], "radii": [165, 195], "angle": 12},
                {"kind": "salt", "name": "カルザーラ白塩原", "center": [212, 285], "radii": [118, 76], "angle": 6},
                {"kind": "flower", "name": "オーレルム陽光大平原", "center": [512, 515], "radii": [185, 145], "angle": -5},
                {"kind": "forest", "name": "黄樹の森", "center": [812, 378], "radii": [86, 98], "angle": 0}
            ],
            "seaLabels": [
                {"text": "鮮血海 (ブラッドシー)", "x": 515, "y": 55},
                {"text": "混沌海", "x": 935, "y": 895}
            ],
            "nodePositions": {
                "aurelm_zelgafort": [196, 542],
                "aurelm_goldran_peak": [152, 768],
                "aurelm_dadoami": [378, 412],
                "aurelm_caravan_camp": [498, 526],
                "aurelm_ailia_aliia": [612, 396],
                "aurelm_nazalea": [792, 272],
                "aurelm_martias": [838, 492],
                "aurelm_ruduk": [718, 646]
            }
        },
        {
            "atlasId": "regional_kolgana",
            "title": "コルガナ地方・デモンズライン＆“奈落” 詳細図",
            "subtitle": "『ヴァイスシティ』『デモンズライン』＆“奈落の壁”・ギルド総本部 全9拠点",
            "macroRegionIds": ["kolgana_abyss"],
            "assetPath": "map/region_kolgana_hires.webp",
            "worldCrop": [175, 20, 655, 265],
            "seed": 3104,
            "landPolys": [
                # 西はスィーク海、北は奈落、東はアビス海大湾入と東対岸
                [(88, 1000), (72, 745), (96, 485), (138, 315), (255, 175), (425, 92),
                 (585, 56), (705, 95), (728, 345), (724, 655), (768, 925), (868, 765),
                 (965, 535), (1000, 535), (1000, 1000)]
            ],
            "islands": [
                [(785, 625), (812, 618), (818, 645), (790, 652)]
            ],
            "lakes": [],
            "rivers": [
                {"name": "ビスクーネ大河", "width": 2.8, "pos": [445, 748], "pts": [(135, 712), (275, 742), (455, 764), (612, 728), (726, 662)]}
            ],
            "trenches": [
                # 奈落の壁（全長数千km・高さ100m超の守護巨壁）
                {"name": "“奈落の壁”", "pts": [(325, 295), (485, 342), (615, 354), (724, 338)]}
            ],
            "mountains": [
                {"name": "コルガナ火山・雪嶺山脈", "elev": 0.94, "width": 62, "pts": [(245, 445), (385, 412), (512, 435)]},
                {"name": "ノーザンファング北麓", "elev": 0.88, "width": 56, "pts": [(185, 945), (435, 932), (665, 958)]}
            ],
            "biomes": [
                {"kind": "snow", "name": "コルガナ極寒凍土", "center": [425, 515], "radii": [295, 225], "angle": 0},
                {"kind": "abyss", "name": "世界最大の魔神源泉“奈落”", "center": [595, 165], "radii": [165, 125], "angle": -5}
            ],
            "seaLabels": [
                {"text": "アビス海 (哨戒海域)", "x": 825, "y": 425},
                {"text": "スィーク海北洋", "x": 58, "y": 255}
            ],
            "nodePositions": {
                "kolgana_kurzholm": [148, 518],
                "kolgana_tuulhidar": [356, 462],
                "kolgana_oksushilda": [378, 258],
                "kolgana_the_abyss": [618, 138],
                "kolgana_abyss_wall": [568, 346],
                "kolgana_guild_hq": [468, 568],
                "kolgana_vice_city": [268, 658],
                "kolgana_sanrion": [254, 836],
                "kolgana_abyss_sea": [806, 518]
            }
        },
        {
            "atlasId": "regional_eastern",
            "title": "東方広域（ウルシラ・ランドール・ザムサスカ・ケルディオン）詳細図",
            "subtitle": "『星座の町サイレックオード』・セブレイ大樹海・ランドール回廊・混沌海 全12拠点",
            "macroRegionIds": ["ursila", "randorl", "zamsaska", "kerdion"],
            "assetPath": "map/region_eastern_hires.webp",
            "worldCrop": [445, 55, 985, 975],
            "seed": 3105,
            "landPolys": [
                # ランドール〜ウルシラ〜ザムサスカ東大陸部
                [(0, 195), (145, 272), (242, 198), (375, 88), (545, 42), (765, 36), (868, 76),
                 (904, 215), (885, 435), (842, 578), (748, 638), (615, 622), (475, 575),
                 (305, 526), (175, 518), (65, 582), (0, 585)],
                # 南東ケルディオン大陸
                [(552, 836), (658, 792), (812, 788), (955, 818), (976, 956), (785, 974), (585, 958)]
            ],
            "islands": [
                # ギギナール島
                [(154, 616), (196, 594), (242, 604), (254, 638), (222, 666), (168, 658)],
                [(482, 786), (512, 780), (518, 804), (488, 808)]
            ],
            "lakes": [],
            "rivers": [
                {"name": "フラドー大河", "width": 2.3, "pos": [148, 438], "pts": [(68, 325), (132, 412), (172, 472), (175, 520)]},
                {"name": "セブレイ大河", "width": 2.1, "pos": [456, 418], "pts": [(375, 316), (452, 412), (512, 488), (545, 618)]},
                {"name": "ウラスール河", "width": 1.6, "pos": [765, 422], "pts": [(645, 396), (746, 432), (882, 442)]}
            ],
            "trenches": [],
            "mountains": [
                {"name": "ブリエヴィドザ山脈", "elev": 0.94, "width": 58, "pts": [(45, 278), (145, 328), (248, 378), (312, 425)]},
                {"name": "ウルシラ中央山嶺", "elev": 0.90, "width": 58, "pts": [(562, 248), (628, 336), (656, 428), (622, 522)]},
                {"name": "ケルディオン未踏山脈", "elev": 0.90, "width": 56, "pts": [(645, 888), (775, 876), (892, 912)]}
            ],
            "biomes": [
                {"kind": "forest", "name": "セブレイ大樹海", "center": [438, 405], "radii": [155, 142], "angle": 12},
                {"kind": "abyss", "name": "ザムサスカ魔王領", "center": [746, 118], "radii": [136, 82], "angle": -8},
                {"kind": "abyss", "name": "", "center": [258, 382], "radii": [62, 52], "angle": 0},
                {"kind": "forest", "name": "ケルディオン原生林", "center": [772, 868], "radii": [155, 72], "angle": 4}
            ],
            "seaLabels": [
                {"text": "アビス海", "x": 205, "y": 135},
                {"text": "鮮血海 (ブラッドシー)", "x": 248, "y": 705},
                {"text": "混沌海", "x": 495, "y": 745}
            ],
            "nodePositions": {
                "randorl_skull_castle": [258, 382],
                "randorl_halshika": [168, 478],
                "randorl_giginar": [202, 632],
                "ursila_sebrey": [378, 315],
                "ursila_suhbar": [612, 224],
                "zamsaska_rusea": [746, 108],
                "ursila_avalf": [538, 472],
                "ursila_ulvadur": [465, 536],
                "ursila_eyutolgo": [746, 434],
                "ursila_cyrekode": [592, 578],
                "ursila_haroon": [658, 612],
                "kerdion_expedition_port": [708, 866]
            }
        }
    ]


def render_regional_webp(spec, w=1440, h=1080):
    sx = w / 1000.0
    sy = h / 1000.0
    seed = spec["seed"]

    base_land = np.zeros((h, w), dtype=np.uint8)
    for poly in spec["landPolys"]:
        smooth = catmull_closed(poly, subdiv=8)
        pts = np.array([[p[0] * sx, p[1] * sy] for p in smooth], dtype=np.int32)
        cv2.fillPoly(base_land, [pts], 255)
    for isl in spec["islands"]:
        smooth = catmull_closed(isl, subdiv=7)
        pts = np.array([[p[0] * sx, p[1] * sy] for p in smooth], dtype=np.int32)
        cv2.fillPoly(base_land, [pts], 255)

    d_in = cv2.distanceTransform((base_land > 0).astype(np.uint8), cv2.DIST_L2, 5)
    d_out = cv2.distanceTransform((base_land == 0).astype(np.uint8), cv2.DIST_L2, 5)
    sdf = d_in - d_out

    c_n1 = fbm_2d(h, w, octaves=5, base_gx=14, base_gy=10, seed=seed + 1) * 2.0 - 1.0
    c_n2 = fbm_2d(h, w, octaves=5, base_gx=42, base_gy=32, seed=seed + 2) * 2.0 - 1.0
    # 画面端(切り出し境界)では変位を抑え、海岸線のみ美しいリアス式ディテールを付与
    edge_band = np.exp(-np.abs(sdf) / 46.0)
    warped = sdf + (c_n1 * 18.0 + c_n2 * 7.0) * edge_band

    # 地方内全ノードの陸地ピン留め（kolgana_abyss_sea のみ海域保持）
    for rid, (nx, ny) in spec["nodePositions"].items():
        cx, cy = int(nx * sx), int(ny * sy)
        if rid == "kolgana_abyss_sea":
            cv2.circle(warped, (cx, cy), 22, -30.0, -1)
        else:
            r_px = 14
            y0, y1 = max(0, cy - r_px), min(h, cy + r_px + 1)
            x0, x1 = max(0, cx - r_px), min(w, cx + r_px + 1)
            yy_g, xx_g = np.ogrid[y0:y1, x0:x1]
            cone = r_px - np.sqrt((xx_g - cx) ** 2 + (yy_g - cy) ** 2)
            warped[y0:y1, x0:x1] = np.maximum(warped[y0:y1, x0:x1], cone * 0.9)

    land_mask = (warped > 0).astype(np.uint8) * 255

    lake_mask = np.zeros((h, w), dtype=np.uint8)
    for lk in spec["lakes"]:
        tmp = np.zeros((h, w), dtype=np.uint8)
        pts = np.array([[p[0] * sx, p[1] * sy] for p in catmull_closed(lk["poly"], subdiv=7)], dtype=np.int32)
        cv2.fillPoly(tmp, [pts], 255)
        for rid, (nx, ny) in spec["nodePositions"].items():
            cv2.circle(tmp, (int(nx * sx), int(ny * sy)), 12, 0, -1)
        lake_mask = cv2.bitwise_or(lake_mask, cv2.bitwise_and(tmp, land_mask))

    eff_land = cv2.bitwise_and(land_mask, cv2.bitwise_not(lake_mask))
    dist_in = cv2.distanceTransform((eff_land > 0).astype(np.uint8), cv2.DIST_L2, 5)
    dist_sea = cv2.distanceTransform((land_mask == 0).astype(np.uint8), cv2.DIST_L2, 5)
    dist_lake = cv2.distanceTransform((lake_mask > 0).astype(np.uint8), cv2.DIST_L2, 5)

    n_macro = fbm_2d(h, w, octaves=5, base_gx=8, base_gy=6, seed=seed + 10)
    n_det = fbm_2d(h, w, octaves=5, base_gx=26, base_gy=20, seed=seed + 11)
    r_hi = ridged_2d(h, w, octaves=5, base_gx=12, base_gy=9, seed=seed + 12)
    r_fine = ridged_2d(h, w, octaves=5, base_gx=28, base_gy=21, seed=seed + 13)

    plain = np.clip(dist_in / 54.0, 0.0, 1.0) ** 0.68
    elev = plain * (0.16 + 0.24 * n_macro + 0.14 * r_hi + 0.08 * n_det)

    mt_env = np.zeros((h, w), dtype=np.float32)
    mt_core = np.zeros((h, w), dtype=np.float32)
    for mt in spec["mountains"]:
        pts = np.array([[p[0] * sx, p[1] * sy] for p in catmull_open(mt["pts"], subdiv=8)], dtype=np.int32)
        tmp = np.zeros((h, w), dtype=np.uint8)
        cv2.polylines(tmp, [pts], False, 255, thickness=6)
        w_px = mt["width"] * (w / 1000.0)
        wide = cv2.GaussianBlur(tmp.astype(np.float32) / 255.0, (0, 0), sigmaX=w_px * 0.5)
        narrow = cv2.GaussianBlur(tmp.astype(np.float32) / 255.0, (0, 0), sigmaX=w_px * 0.18)
        if wide.max() > 0:
            wide /= wide.max()
        if narrow.max() > 0:
            narrow /= narrow.max()
        ev = float(mt["elev"])
        mt_env = np.maximum(mt_env, wide * ev)
        mt_core = np.maximum(mt_core, narrow * ev)

    elev += (mt_env * (0.22 + 0.56 * (r_hi ** 1.25)) + mt_core * (0.28 + 0.52 * (r_fine ** 1.35))) * np.clip(dist_in / 12.0, 0.0, 1.0)

    # 河谷および「ふんばり剣溝」の地形彫刻
    rv_mask = np.zeros((h, w), dtype=np.uint8)
    for rv in spec["rivers"]:
        pts = np.array([[p[0] * sx, p[1] * sy] for p in catmull_open(rv["pts"], subdiv=8)], dtype=np.int32)
        cv2.polylines(rv_mask, [pts], False, 255, thickness=7)
    v_blur = cv2.GaussianBlur(rv_mask.astype(np.float32) / 255.0, (0, 0), sigmaX=11.0)
    if v_blur.max() > 0:
        v_blur /= v_blur.max()
    elev *= (1.0 - 0.42 * v_blur)

    for tr in spec["trenches"]:
        if "剣溝" in tr["name"]:
            t_mask = np.zeros((h, w), dtype=np.uint8)
            pts = np.array([[p[0] * sx, p[1] * sy] for p in catmull_open(tr["pts"], subdiv=8)], dtype=np.int32)
            cv2.polylines(t_mask, [pts], False, 255, thickness=5)
            tb = cv2.GaussianBlur(t_mask.astype(np.float32) / 255.0, (0, 0), sigmaX=4.0)
            if tb.max() > 0:
                tb /= tb.max()
            elev -= tb * 0.48

    elev = np.where(eff_land > 0, elev, 0.0).astype(np.float32)

    dzdx = cv2.Sobel(elev, cv2.CV_32F, 1, 0, ksize=3) * 6.6
    dzdy = cv2.Sobel(elev, cv2.CV_32F, 0, 1, ksize=3) * 6.6
    az, alt = math.radians(315.0), math.radians(40.0)
    lx, ly, lz = math.cos(az) * math.cos(alt), math.sin(az) * math.cos(alt), math.sin(alt)
    slope = np.sqrt(dzdx * dzdx + dzdy * dzdy)
    hill = np.clip((-dzdx * lx - dzdy * ly + lz) / np.sqrt(slope * slope + 1.0), 0.14, 1.0)
    shade = (0.52 + 0.80 * hill) * (1.0 - np.clip(slope * 0.13, 0.0, 0.26))

    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    yy /= float(h)
    xx /= float(w)

    sea_r = 7.0 + 8.0 * yy + 8.0 * n_macro
    sea_g = 22.0 + 26.0 * yy + 12.0 * n_macro
    sea_b = 42.0 + 44.0 * yy + 18.0 * n_macro
    shelf = np.exp(-dist_sea / 48.0)
    shoal = np.exp(-dist_sea / 9.0)
    surf = np.exp(-dist_sea / 2.6)
    bathy = (np.floor(dist_sea / 18.0) % 2 == 0).astype(np.float32) * shelf * 0.08
    sea_r += shelf * 16.0 + shoal * 38.0 + surf * 44.0 + bathy * 18.0
    sea_g += shelf * 58.0 + shoal * 96.0 + surf * 68.0 + bathy * 38.0
    sea_b += shelf * 86.0 + shoal * 116.0 + surf * 72.0 + bathy * 48.0

    land_r = 36.0 + 36.0 * plain + 20.0 * n_det
    land_g = 66.0 + 36.0 * plain + 22.0 * n_det
    land_b = 44.0 + 18.0 * plain + 12.0 * n_det

    for bm in spec["biomes"]:
        tmp = np.zeros((h, w), dtype=np.uint8)
        cx, cy = int(bm["center"][0] * sx), int(bm["center"][1] * sy)
        rx, ry = int(bm["radii"][0] * sx), int(bm["radii"][1] * sy)
        cv2.ellipse(tmp, (cx, cy), (rx, ry), float(bm["angle"]), 0, 360, 255, -1)
        bw = cv2.GaussianBlur(tmp.astype(np.float32) / 255.0, (0, 0), sigmaX=max(rx, ry) * 0.38)
        bw = np.clip(bw * (0.70 + 0.45 * n_macro), 0.0, 0.90)
        k = bm["kind"]
        if k == "desert":
            dune = 0.5 + 0.5 * np.sin((yy * 145.0 + xx * 28.0 + n_det * 3.6) * math.pi)
            tr, tg, tb = 174.0 + 26.0 * dune, 136.0 + 20.0 * dune, 78.0 + 14.0 * dune
        elif k == "flower":
            tr, tg, tb = 88.0 + 38.0 * n_det, 118.0 + 32.0 * n_det, 48.0 + 14.0 * n_det
        elif k == "salt":
            tr, tg, tb = 190.0 + 16.0 * n_det, 198.0 + 15.0 * n_det, 204.0 + 14.0 * n_det
        elif k == "forest":
            can = n_det * 0.6 + r_fine * 0.4
            tr, tg, tb = 18.0 + 16.0 * can, 70.0 + 34.0 * can, 44.0 + 20.0 * can
        elif k == "wetland":
            tr, tg, tb = 38.0 + 16.0 * n_det, 76.0 + 22.0 * n_det, 74.0 + 24.0 * n_det
        elif k == "ruin":
            tr, tg, tb = 92.0 + 24.0 * r_fine, 74.0 + 18.0 * n_det, 64.0 + 16.0 * n_det
        elif k == "snow":
            tr, tg, tb = 156.0 + 36.0 * n_det, 172.0 + 34.0 * n_det, 192.0 + 28.0 * n_det
        else:
            tr, tg, tb = 78.0 + 44.0 * r_fine, 22.0 + 16.0 * n_det, 114.0 + 48.0 * r_fine
        land_r = land_r * (1.0 - bw) + tr * bw
        land_g = land_g * (1.0 - bw) + tg * bw
        land_b = land_b * (1.0 - bw) + tb * bw

    rock_w = np.clip((elev - 0.46) / 0.34, 0.0, 0.88)
    land_r = land_r * (1.0 - rock_w) + (106.0 + 20.0 * n_det) * rock_w
    land_g = land_g * (1.0 - rock_w) + (98.0 + 18.0 * n_det) * rock_w
    land_b = land_b * (1.0 - rock_w) + (90.0 + 16.0 * n_det) * rock_w

    snow_w = np.clip((elev - 0.86) / 0.24, 0.0, 0.84) * (0.45 + 0.55 * r_fine)
    land_r = land_r * (1.0 - snow_w) + 230.0 * snow_w
    land_g = land_g * (1.0 - snow_w) + 236.0 * snow_w
    land_b = land_b * (1.0 - snow_w) + 245.0 * snow_w

    land_r *= shade
    land_g *= shade
    land_b *= shade

    lk_shore = np.exp(-dist_lake / 6.0)
    lk_r, lk_g, lk_b = 14.0 + 28.0 * lk_shore, 54.0 + 62.0 * lk_shore, 88.0 + 74.0 * lk_shore

    is_l = eff_land > 0
    is_k = (land_mask > 0) & (lake_mask > 0)
    rgb = np.stack([
        np.clip(np.where(is_l, land_r, np.where(is_k, lk_r, sea_r)), 0, 255).astype(np.uint8),
        np.clip(np.where(is_l, land_g, np.where(is_k, lk_g, sea_g)), 0, 255).astype(np.uint8),
        np.clip(np.where(is_l, land_b, np.where(is_k, lk_b, sea_b)), 0, 255).astype(np.uint8),
    ], axis=-1)

    # 海岸線エッジ・河川・奈落の壁／ふんばり剣溝のシャープな描き込み
    contours, _ = cv2.findContours(land_mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    cv2.drawContours(rgb, contours, -1, (124, 172, 140), 2, lineType=cv2.LINE_AA)

    for rv in spec["rivers"]:
        pts = np.array([[p[0] * sx, p[1] * sy] for p in catmull_open(rv["pts"], subdiv=8)], dtype=np.int32)
        cv2.polylines(rgb, [pts], False, (22, 82, 128), max(3, int(rv["width"] * 2.2)), lineType=cv2.LINE_AA)
        cv2.polylines(rgb, [pts], False, (72, 192, 248), max(2, int(rv["width"] * 1.2)), lineType=cv2.LINE_AA)

    for tr in spec["trenches"]:
        pts = np.array([[p[0] * sx, p[1] * sy] for p in catmull_open(tr["pts"], subdiv=8)], dtype=np.int32)
        if "壁" in tr["name"]:
            cv2.polylines(rgb, [pts], False, (220, 75, 75), 9, lineType=cv2.LINE_AA)
            cv2.polylines(rgb, [pts], False, (245, 248, 252), 4, lineType=cv2.LINE_AA)
        else:
            cv2.polylines(rgb, [pts], False, (28, 20, 16), 6, lineType=cv2.LINE_AA)
            cv2.polylines(rgb, [pts], False, (186, 146, 88), 2, lineType=cv2.LINE_AA)

    # ドーデン横断鉄道やデモンズライン鉄道の象徴軌条描画
    if spec["atlasId"] == "regional_dorden":
        rail_pts = np.array([[p[0] * sx, p[1] * sy] for p in catmull_open([(408, 634), (505, 595), (602, 568), (748, 592), (896, 618)], subdiv=8)], dtype=np.int32)
        cv2.polylines(rgb, [rail_pts], False, (42, 30, 14), 5, lineType=cv2.LINE_AA)
        cv2.polylines(rgb, [rail_pts], False, (245, 168, 28), 2, lineType=cv2.LINE_AA)

    return rgb


# =============================================================================
# 2. 主要5大都市（グランゼール・キングスフォール・ユーシズ・ヴァイスシティ・ハーヴェス）美麗街区ベースマップ生成
# =============================================================================
def draw_city_blocks(img, rng, cx, cy, rx, ry, count, roof_palette, angle_bias=0.0):
    h, w, _ = img.shape
    for _ in range(count):
        ang = rng.uniform(0, 2 * math.pi)
        rad = math.sqrt(rng.uniform(0.05, 1.0))
        bx = cx + math.cos(ang) * rx * rad
        by = cy + math.sin(ang) * ry * rad
        if bx < 24 or bx > w - 24 or by < 24 or by > h - 24:
            continue
        bw = rng.integers(10, 24)
        bh = rng.integers(8, 19)
        rot = rng.uniform(-18, 18) + angle_bias
        rect = ((float(bx), float(by)), (float(bw), float(bh)), float(rot))
        box = np.int32(cv2.boxPoints(rect))
        col = roof_palette[int(rng.integers(0, len(roof_palette)))]
        shadow = box + np.array([2, 3], dtype=np.int32)
        cv2.fillPoly(img, [shadow], (10, 14, 22), lineType=cv2.LINE_AA)
        cv2.fillPoly(img, [box], col, lineType=cv2.LINE_AA)
        cv2.polylines(img, [box], True, (24, 32, 46), 1, lineType=cv2.LINE_AA)


def render_city_granzale(w=1200, h=960):
    """『冒険の国グランゼール』全9街区・北の大迷宮門＆王城・東西河港・〈守りの剣〉8本結界（オーガストリート圏外）"""
    rng = np.random.default_rng(7001)
    n = fbm_2d(h, w, octaves=5, base_gx=12, base_gy=10, seed=7001)
    img = np.zeros((h, w, 3), dtype=np.uint8)
    img[:, :, 0] = np.clip(22 + 18 * n, 0, 255)
    img[:, :, 1] = np.clip(38 + 24 * n, 0, 255)
    img[:, :, 2] = np.clip(28 + 16 * n, 0, 255)

    # 西側のウォルタ支流・西港湾 ＆ 東側の東港運河湾
    west_water = np.array([[0, int(h * 0.28)], [int(w * 0.13), int(h * 0.42)], [int(w * 0.15), int(h * 0.72)], [int(w * 0.08), h], [0, h]], dtype=np.int32)
    east_water = np.array([[w, int(h * 0.34)], [int(w * 0.87), int(h * 0.46)], [int(w * 0.86), int(h * 0.68)], [int(w * 0.92), h], [w, h]], dtype=np.int32)
    for wp in (west_water, east_water):
        cv2.fillPoly(img, [wp], (16, 56, 92), lineType=cv2.LINE_AA)
        cv2.polylines(img, [wp], False, (76, 178, 232), 3, lineType=cv2.LINE_AA)
    # 桟橋
    for py in (0.48, 0.56, 0.64):
        cv2.line(img, (int(w * 0.10), int(h * py)), (int(w * 0.16), int(h * py)), (132, 106, 76), 6)
        cv2.line(img, (int(w * 0.84), int(h * py)), (int(w * 0.90), int(h * py)), (132, 106, 76), 6)

    # 城壁内市街地ペイブメント
    city_poly = np.array([
        [int(w * 0.22), int(h * 0.14)], [int(w * 0.50), int(h * 0.08)], [int(w * 0.78), int(h * 0.14)],
        [int(w * 0.86), int(h * 0.45)], [int(w * 0.85), int(h * 0.84)], [int(w * 0.50), int(h * 0.91)],
        [int(w * 0.15), int(h * 0.84)], [int(w * 0.14), int(h * 0.45)]
    ], dtype=np.int32)
    cv2.fillPoly(img, [city_poly], (34, 38, 50), lineType=cv2.LINE_AA)

    # 北端：魔剣の迷宮「大迷宮門」魔力渦 ＆ グランゼール王城
    for rad, col in [(86, (52, 26, 92)), (62, (82, 38, 142)), (36, (138, 72, 216))]:
        cv2.circle(img, (int(w * 0.50), int(h * 0.15)), rad, col, -1, lineType=cv2.LINE_AA)
    cv2.circle(img, (int(w * 0.50), int(h * 0.15)), 88, (192, 132, 252), 2, lineType=cv2.LINE_AA)

    # 9街区の屋根群（街区ごとの色彩個性）
    slate_roofs = [(64, 76, 98), (78, 88, 112), (56, 68, 88)]
    warm_roofs = [(108, 74, 58), (124, 86, 64), (92, 66, 54)]
    lux_roofs = [(74, 68, 116), (96, 84, 136), (118, 98, 68)]
    slum_roofs = [(58, 52, 48), (72, 60, 52), (48, 44, 42)]

    draw_city_blocks(img, rng, w * 0.50, h * 0.25, 110, 52, 38, lux_roofs)     # 王城・女神街区
    draw_city_blocks(img, rng, w * 0.30, h * 0.36, 95, 65, 42, slate_roofs)    # 裁き街区
    draw_city_blocks(img, rng, w * 0.72, h * 0.36, 95, 65, 42, lux_roofs)      # 成功者街区
    draw_city_blocks(img, rng, w * 0.23, h * 0.56, 78, 78, 40, warm_roofs)     # 西港街区
    draw_city_blocks(img, rng, w * 0.50, h * 0.52, 115, 78, 55, warm_roofs)    # 冒険道具街区
    draw_city_blocks(img, rng, w * 0.77, h * 0.56, 78, 78, 40, slate_roofs)    # 東港街区
    draw_city_blocks(img, rng, w * 0.44, h * 0.77, 130, 65, 52, warm_roofs)    # 入門街区（南門）
    draw_city_blocks(img, rng, w * 0.77, h * 0.78, 82, 62, 44, slum_roofs)     # 下町・オーガストリート

    # 放射＆環状石畳大通り
    roads = [
        [(w * 0.50, h * 0.18), (w * 0.50, h * 0.91)],
        [(w * 0.15, h * 0.54), (w * 0.85, h * 0.54)],
        [(w * 0.28, h * 0.34), (w * 0.72, h * 0.34)],
        [(w * 0.30, h * 0.36), (w * 0.50, h * 0.54), (w * 0.46, h * 0.86)],
        [(w * 0.72, h * 0.36), (w * 0.50, h * 0.54), (w * 0.76, h * 0.78)],
    ]
    for rd in roads:
        pts = np.array([[int(x), int(y)] for x, y in rd], dtype=np.int32)
        cv2.polylines(img, [pts], False, (20, 24, 34), 13, lineType=cv2.LINE_AA)
        cv2.polylines(img, [pts], False, (118, 126, 142), 7, lineType=cv2.LINE_AA)

    # 〈守りの剣〉8本の淡い黄金守護サークル（南東オーガストリートのみわずかに外れる！）
    sword_spots = [
        (0.50, 0.24), (0.31, 0.36), (0.69, 0.36), (0.24, 0.56),
        (0.50, 0.52), (0.74, 0.55), (0.36, 0.76), (0.56, 0.76)
    ]
    overlay = img.copy()
    for sx_n, sy_n in sword_spots:
        cv2.circle(overlay, (int(w * sx_n), int(h * sy_n)), 142, (234, 198, 92), 2, lineType=cv2.LINE_AA)
    img = cv2.addWeighted(img, 0.82, overlay, 0.18, 0)

    # 堅牢な外周城壁と城門塔
    cv2.polylines(img, [city_poly], True, (156, 166, 184), 6, lineType=cv2.LINE_AA)
    for vx, vy in city_poly:
        cv2.circle(img, (int(vx), int(vy)), 10, (182, 192, 208), -1, lineType=cv2.LINE_AA)
        cv2.circle(img, (int(vx), int(vy)), 10, (32, 40, 54), 2, lineType=cv2.LINE_AA)

    return img


def render_city_kingsfall(w=1200, h=960):
    """『鉄道の都キングスフォール』八角大城壁・環城線ループ＆東西本線・東部高炉工業街・南部グロッソ港"""
    rng = np.random.default_rng(7002)
    n = fbm_2d(h, w, octaves=5, base_gx=12, base_gy=10, seed=7002)
    img = np.zeros((h, w, 3), dtype=np.uint8)
    img[:, :, 0] = np.clip(24 + 16 * n, 0, 255)
    img[:, :, 1] = np.clip(36 + 20 * n, 0, 255)
    img[:, :, 2] = np.clip(30 + 16 * n, 0, 255)

    # 南端グロッソ港（スィーク海湾岸＆防波堤）
    harbor = np.array([[0, int(h * 0.84)], [int(w * 0.35), int(h * 0.82)], [int(w * 0.65), int(h * 0.82)], [w, int(h * 0.85)], [w, h], [0, h]], dtype=np.int32)
    cv2.fillPoly(img, [harbor], (14, 54, 92), lineType=cv2.LINE_AA)
    cv2.polylines(img, [harbor[:4]], False, (88, 188, 242), 3, lineType=cv2.LINE_AA)
    for px in (0.34, 0.45, 0.56, 0.66):
        cv2.rectangle(img, (int(w * px) - 10, int(h * 0.80)), (int(w * px) + 10, int(h * 0.89)), (128, 136, 148), -1)

    # 八角形大城壁
    cx, cy = w * 0.50, h * 0.46
    rx, ry = w * 0.41, h * 0.37
    oct_pts = []
    for k in range(8):
        ang = math.radians(22.5 + k * 45.0)
        oct_pts.append([int(cx + math.cos(ang) * rx), int(cy + math.sin(ang) * ry)])
    oct_poly = np.array(oct_pts, dtype=np.int32)
    cv2.fillPoly(img, [oct_poly], (32, 38, 48), lineType=cv2.LINE_AA)

    # 東部・高炉工業街の赤熱グロー
    foundry_glow = img.copy()
    cv2.circle(foundry_glow, (int(w * 0.78), int(h * 0.45)), 135, (196, 82, 28), -1, lineType=cv2.LINE_AA)
    img = cv2.addWeighted(img, 0.76, cv2.GaussianBlur(foundry_glow, (0, 0), 38), 0.24, 0)

    # 各駅区の建物群
    steel_roofs = [(66, 78, 94), (82, 94, 112), (54, 64, 78)]
    foundry_roofs = [(98, 62, 48), (118, 72, 52), (76, 54, 48)]
    fashion_roofs = [(78, 68, 108), (96, 82, 124), (112, 86, 96)]

    draw_city_blocks(img, rng, w * 0.52, h * 0.20, 115, 52, 42, steel_roofs)   # アウンガルテン学究区
    draw_city_blocks(img, rng, w * 0.32, h * 0.28, 95, 55, 38, steel_roofs)    # 中央政庁・総裁府区
    draw_city_blocks(img, rng, w * 0.50, h * 0.48, 115, 68, 52, steel_roofs)   # グランドターミナル中央区
    draw_city_blocks(img, rng, w * 0.77, h * 0.46, 95, 95, 52, foundry_roofs)  # 高炉工業街
    draw_city_blocks(img, rng, w * 0.22, h * 0.56, 88, 88, 46, fashion_roofs)  # トライネヤ街区
    draw_city_blocks(img, rng, w * 0.50, h * 0.72, 140, 52, 48, foundry_roofs) # グロッソ港商業街

    # 東西横断鉄道本線 ＆ 南北港湾連絡線
    cv2.line(img, (0, int(h * 0.48)), (w, int(h * 0.48)), (22, 24, 30), 14, lineType=cv2.LINE_AA)
    cv2.line(img, (0, int(h * 0.48)), (w, int(h * 0.48)), (245, 168, 32), 4, lineType=cv2.LINE_AA)
    cv2.line(img, (int(w * 0.50), int(h * 0.14)), (int(w * 0.50), int(h * 0.84)), (22, 24, 30), 11, lineType=cv2.LINE_AA)
    cv2.line(img, (int(w * 0.50), int(h * 0.14)), (int(w * 0.50), int(h * 0.84)), (142, 154, 172), 4, lineType=cv2.LINE_AA)

    # 城壁環状線（環城線ループ）の輝く軌条
    ring_rx, ring_ry = int(rx * 0.74), int(ry * 0.74)
    cv2.ellipse(img, (int(cx), int(cy)), (ring_rx, ring_ry), 0, 0, 360, (24, 22, 18), 13, lineType=cv2.LINE_AA)
    cv2.ellipse(img, (int(cx), int(cy)), (ring_rx, ring_ry), 0, 0, 360, (251, 191, 36), 4, lineType=cv2.LINE_AA)
    for deg in range(0, 360, 45):
        rad = math.radians(deg)
        sx_p = int(cx + math.cos(rad) * ring_rx)
        sy_p = int(cy + math.sin(rad) * ring_ry)
        cv2.circle(img, (sx_p, sy_p), 9, (251, 191, 36), -1, lineType=cv2.LINE_AA)
        cv2.circle(img, (sx_p, sy_p), 9, (15, 23, 42), 2, lineType=cv2.LINE_AA)

    # 八角城壁本体
    cv2.polylines(img, [oct_poly], True, (164, 176, 192), 7, lineType=cv2.LINE_AA)
    for vx, vy in oct_poly:
        cv2.rectangle(img, (vx - 9, vy - 9), (vx + 9, vy + 9), (192, 204, 218), -1)

    return img


def render_city_yushiz(w=1200, h=960):
    """『魔導の学府ユーシズ』五角環状マナ運河・中央区『七色のマナ』魔法学園・東西南北5区画＆魔導森"""
    rng = np.random.default_rng(7003)
    n = fbm_2d(h, w, octaves=5, base_gx=12, base_gy=10, seed=7003)
    img = np.zeros((h, w, 3), dtype=np.uint8)
    img[:, :, 0] = np.clip(18 + 16 * n, 0, 255)
    img[:, :, 1] = np.clip(44 + 28 * n, 0, 255)
    img[:, :, 2] = np.clip(36 + 22 * n, 0, 255)

    cx, cy = w * 0.50, h * 0.50
    outer_r = min(w, h) * 0.43
    inner_r = min(w, h) * 0.19

    def pent_poly(radius):
        pts = []
        for k in range(5):
            ang = -math.pi / 2 + k * (2 * math.pi / 5)
            pts.append([int(cx + math.cos(ang) * radius), int(cy + math.sin(ang) * radius)])
        return np.array(pts, dtype=np.int32)

    p_out = pent_poly(outer_r)
    p_mid = pent_poly(outer_r * 0.72)
    p_in = pent_poly(inner_r)

    cv2.fillPoly(img, [p_out], (28, 34, 54), lineType=cv2.LINE_AA)

    # 五区画の学舎・街並み
    mana_roofs = [(64, 72, 124), (82, 88, 146), (56, 86, 128), (94, 74, 138)]
    for k in range(5):
        ang = -math.pi / 2 + k * (2 * math.pi / 5)
        wx = cx + math.cos(ang) * (outer_r * 0.58)
        wy = cy + math.sin(ang) * (outer_r * 0.58)
        draw_city_blocks(img, rng, wx, wy, 105, 85, 44, mana_roofs)

    # 五角マナ運河＆放射水路
    cv2.polylines(img, [p_mid], True, (38, 156, 224), 10, lineType=cv2.LINE_AA)
    cv2.polylines(img, [p_mid], True, (125, 218, 255), 3, lineType=cv2.LINE_AA)
    for vx, vy in p_out:
        cv2.line(img, (int(cx), int(cy)), (int(vx), int(vy)), (96, 108, 148), 9, lineType=cv2.LINE_AA)

    # 中央区：魔法学園『七色のマナ』虹彩魔力陣ドーム
    cv2.fillPoly(img, [p_in], (38, 32, 78), lineType=cv2.LINE_AA)
    seven_cols = [(239, 68, 68), (249, 115, 22), (234, 179, 8), (34, 197, 94), (56, 189, 248), (99, 102, 241), (217, 70, 239)]
    for idx, sc in enumerate(seven_cols):
        ang = -math.pi / 2 + idx * (2 * math.pi / 7)
        px = int(cx + math.cos(ang) * (inner_r * 0.62))
        py = int(cy + math.sin(ang) * (inner_r * 0.62))
        cv2.circle(img, (px, py), 16, sc, -1, lineType=cv2.LINE_AA)
        cv2.circle(img, (px, py), 16, (255, 255, 255), 1, lineType=cv2.LINE_AA)
    cv2.polylines(img, [p_in], True, (165, 180, 252), 4, lineType=cv2.LINE_AA)
    cv2.polylines(img, [p_out], True, (148, 163, 214), 6, lineType=cv2.LINE_AA)

    return img


def render_city_vice_city(w=1200, h=960):
    """『ヴァイスシティ』南〜西の大河ビスクーネ＆渡河桟橋・新旧市街分断運河・北西モルガナンシン城塞・旧市街常夜紅城"""
    rng = np.random.default_rng(7004)
    n = fbm_2d(h, w, octaves=5, base_gx=12, base_gy=10, seed=7004)
    img = np.zeros((h, w, 3), dtype=np.uint8)
    img[:, :, 0] = np.clip(24 + 14 * n, 0, 255)
    img[:, :, 1] = np.clip(26 + 16 * n, 0, 255)
    img[:, :, 2] = np.clip(34 + 18 * n, 0, 255)

    # 南〜西を流れる大河ビスクーネ
    river_poly = np.array([
        [0, int(h * 0.56)], [int(w * 0.16), int(h * 0.68)], [int(w * 0.36), int(h * 0.82)],
        [w, int(h * 0.86)], [w, h], [0, h]
    ], dtype=np.int32)
    cv2.fillPoly(img, [river_poly], (12, 44, 78), lineType=cv2.LINE_AA)
    cv2.polylines(img, [river_poly[:4]], False, (56, 168, 224), 3, lineType=cv2.LINE_AA)

    # 新市街と旧市街（東側）を分断する中央縦断運河
    canal_pts = np.array([[int(w * 0.58), 0], [int(w * 0.56), int(h * 0.42)], [int(w * 0.60), int(h * 0.84)]], dtype=np.int32)
    cv2.polylines(img, [canal_pts], False, (14, 52, 88), 26, lineType=cv2.LINE_AA)
    cv2.polylines(img, [canal_pts], False, (64, 152, 206), 2, lineType=cv2.LINE_AA)
    # 運河に架かる石橋
    for by in (0.28, 0.54):
        cv2.rectangle(img, (int(w * 0.54), int(h * by) - 8), (int(w * 0.61), int(h * by) + 8), (118, 124, 138), -1)

    # 旧市街（右側）の妖しい紅灯グロー
    crimson = img.copy()
    cv2.circle(crimson, (int(w * 0.78), int(h * 0.48)), 175, (148, 28, 68), -1, lineType=cv2.LINE_AA)
    img = cv2.addWeighted(img, 0.78, cv2.GaussianBlur(crimson, (0, 0), 45), 0.22, 0)

    # 北西[A-4] 旧モルガナンシン城塞
    fort = np.array([[int(w * 0.10), int(h * 0.10)], [int(w * 0.34), int(h * 0.10)], [int(w * 0.36), int(h * 0.30)], [int(w * 0.12), int(h * 0.32)]], dtype=np.int32)
    cv2.fillPoly(img, [fort], (44, 48, 62), lineType=cv2.LINE_AA)
    cv2.polylines(img, [fort], True, (142, 152, 172), 5, lineType=cv2.LINE_AA)

    new_roofs = [(62, 70, 88), (76, 84, 104), (52, 60, 76)]
    old_roofs = [(88, 46, 58), (72, 42, 52), (104, 52, 62)]
    draw_city_blocks(img, rng, w * 0.24, h * 0.50, 110, 95, 48, new_roofs)  # 西街区（チェザーリ邸・河港）
    draw_city_blocks(img, rng, w * 0.44, h * 0.48, 105, 165, 65, new_roofs) # 新市街大通り
    draw_city_blocks(img, rng, w * 0.78, h * 0.46, 145, 195, 82, old_roofs) # 東部・旧市街

    # ゴンドラ渡河検問桟橋
    cv2.rectangle(img, (int(w * 0.24), int(h * 0.72)), (int(w * 0.28), int(h * 0.82)), (138, 108, 74), -1)

    return img


def render_city_harves(w=1200, h=960):
    """『“導きの港”ハーヴェス王国』ウォルタ大河デルタ運河・青空市場・白亜の大灯台埠頭・大聖堂"""
    rng = np.random.default_rng(7005)
    n = fbm_2d(h, w, octaves=5, base_gx=12, base_gy=10, seed=7005)
    img = np.zeros((h, w, 3), dtype=np.uint8)
    img[:, :, 0] = np.clip(26 + 18 * n, 0, 255)
    img[:, :, 1] = np.clip(48 + 24 * n, 0, 255)
    img[:, :, 2] = np.clip(36 + 16 * n, 0, 255)

    # 南側：オーランドレック海＆ハーヴェス大湾
    bay = np.array([
        [0, int(h * 0.78)], [int(w * 0.28), int(h * 0.74)], [int(w * 0.52), int(h * 0.78)],
        [int(w * 0.76), int(h * 0.73)], [w, int(h * 0.77)], [w, h], [0, h]
    ], dtype=np.int32)
    cv2.fillPoly(img, [bay], (14, 64, 108), lineType=cv2.LINE_AA)
    cv2.polylines(img, [bay[:5]], False, (96, 204, 252), 3, lineType=cv2.LINE_AA)

    # ウォルタ大河本流＆市街縦横運河
    canals = [
        ([(w * 0.48, 0), (w * 0.49, h * 0.42), (w * 0.50, h * 0.79)], 32),
        ([(w * 0.49, h * 0.36), (w * 0.26, h * 0.52), (w * 0.22, h * 0.76)], 20),
        ([(w * 0.49, h * 0.40), (w * 0.74, h * 0.54), (w * 0.78, h * 0.75)], 20),
        ([(w * 0.14, h * 0.48), (w * 0.86, h * 0.48)], 16)
    ]
    for pts_f, th in canals:
        pts = np.array([[int(x), int(y)] for x, y in pts_f], dtype=np.int32)
        cv2.polylines(img, [pts], False, (18, 76, 124), th, lineType=cv2.LINE_AA)
        cv2.polylines(img, [pts], False, (88, 192, 242), 2, lineType=cv2.LINE_AA)

    port_roofs = [(128, 78, 56), (144, 92, 64), (72, 92, 118), (92, 112, 138)]
    draw_city_blocks(img, rng, w * 0.32, h * 0.26, 125, 85, 48, port_roofs)
    draw_city_blocks(img, rng, w * 0.68, h * 0.26, 125, 85, 48, port_roofs)
    draw_city_blocks(img, rng, w * 0.34, h * 0.60, 115, 85, 52, port_roofs)
    draw_city_blocks(img, rng, w * 0.66, h * 0.60, 115, 85, 52, port_roofs)

    # 太鼓橋と防波堤・導きの大灯台
    for bx, by in [(0.49, 0.26), (0.49, 0.48), (0.49, 0.64), (0.32, 0.48), (0.66, 0.48)]:
        cv2.rectangle(img, (int(w * bx) - 14, int(h * by) - 8), (int(w * bx) + 14, int(h * by) + 8), (156, 148, 136), -1)

    # 埠頭＆大灯台光輪
    for px in (0.28, 0.42, 0.58, 0.72):
        cv2.rectangle(img, (int(w * px) - 9, int(h * 0.73)), (int(w * px) + 9, int(h * 0.85)), (142, 122, 92), -1)
    cv2.circle(img, (int(w * 0.56), int(h * 0.85)), 24, (253, 224, 71), 2, lineType=cv2.LINE_AA)
    cv2.circle(img, (int(w * 0.56), int(h * 0.85)), 8, (255, 250, 220), -1, lineType=cv2.LINE_AA)

    return img


def main():
    MAP_ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    reg_specs = build_regional_atlas_specs()

    # 1. 地方詳細WebP全5枚の生成
    rendered_previews = []
    out_reg_json = []
    for sp in reg_specs:
        rgb = render_regional_webp(sp, w=1440, h=1080)
        out_file = ASSETS_DIR / sp["assetPath"]
        Image.fromarray(rgb, "RGB").save(str(out_file), format="WEBP", quality=83, method=6)
        print(f"Saved regional map: {out_file.name} ({out_file.stat().st_size:,} bytes)")
        rendered_previews.append((sp["title"], rgb))

        out_reg_json.append({
            "atlasId": sp["atlasId"],
            "title": sp["title"],
            "subtitle": sp["subtitle"],
            "macroRegionIds": sp["macroRegionIds"],
            "assetPath": sp["assetPath"],
            "seaLabels": sp["seaLabels"],
            "terrainLabels": (
                [{"text": "▲" + m["name"], "x": m["pts"][len(m["pts"]) // 2][0], "y": m["pts"][len(m["pts"]) // 2][1], "kind": "mountain"} for m in sp["mountains"] if m["name"]]
                + [{"text": b["name"], "x": b["center"][0], "y": b["center"][1], "kind": b["kind"]} for b in sp["biomes"] if b["name"]]
                + [{"text": r["name"], "x": r["pos"][0], "y": r["pos"][1], "kind": "river"} for r in sp["rivers"] if r["name"]]
                + [{"text": l["name"], "x": l["pos"][0], "y": l["pos"][1], "kind": "lake"} for l in sp["lakes"] if l["name"]]
                + [{"text": t["name"], "x": t["pts"][len(t["pts"]) // 2][0], "y": t["pts"][len(t["pts"]) // 2][1], "kind": "trench"} for t in sp["trenches"] if t["name"]]
            ),
            "nodePositions": sp["nodePositions"]
        })

    # 2. 主要5大都市の街区詳細WebP生成
    city_builders = [
        ("bullight_granzale", "map/city_granzale_hires.webp", "王都グランゼール 9街区＆大迷宮門詳細図", render_city_granzale),
        ("dorden_kingsfall", "map/city_kingsfall_hires.webp", "首都キングスフォール 八角城壁＆環城線詳細図", render_city_kingsfall),
        ("bullight_yushiz", "map/city_yushiz_hires.webp", "魔導公国ユーシズ 五角運河＆『七色のマナ』詳細図", render_city_yushiz),
        ("kolgana_vice_city", "map/city_vice_city_hires.webp", "悪徳の都ヴァイスシティ 新旧街区＆ビスクーネ河詳細図", render_city_vice_city),
        ("bullight_harves", "map/city_harves_hires.webp", "導きの港ハーヴェス ウォルタ運河＆大灯台港湾詳細図", render_city_harves),
    ]
    out_city_json = {}
    for region_id, rel_path, title, fn in city_builders:
        c_rgb = fn(w=1200, h=960)
        c_file = ASSETS_DIR / rel_path
        Image.fromarray(c_rgb, "RGB").save(str(c_file), format="WEBP", quality=83, method=6)
        print(f"Saved city map: {c_file.name} ({c_file.stat().st_size:,} bytes)")
        rendered_previews.append((title, c_rgb))
        out_city_json[region_id] = {
            "assetPath": rel_path,
            "title": title,
            "width": 1200,
            "height": 960
        }

    # 3. 統合カタログJSON保存
    catalog = {
        "schemaVersion": 1,
        "regionalAtlases": out_reg_json,
        "cityBasemaps": out_city_json
    }
    cat_path = MAP_ASSETS_DIR / "regional_and_city_atlases_v1.json"
    cat_path.write_text(json.dumps(catalog, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"Saved catalog: {cat_path.name} ({cat_path.stat().st_size:,} bytes)")

    # 4. 視覚検品用コンタクトシート出力 (5×2 グリッド)
    pv_dir = Path("/working_dir/c_766a74651553ca41/artifacts/file_generation/ttl=63d/intermediate")
    if pv_dir.exists():
        cell_w, cell_h = 480, 360
        sheet = Image.new("RGB", (cell_w * 2, cell_h * 5), (11, 17, 32))
        for idx, (_, arr) in enumerate(rendered_previews[:10]):
            thumb = Image.fromarray(arr, "RGB").resize((cell_w - 8, cell_h - 8), Image.Resampling.LANCZOS)
            gx = (idx % 2) * cell_w + 4
            gy = (idx // 2) * cell_h + 4
            sheet.paste(thumb, (gx, gy))
        sheet_out = pv_dir / "regional_and_city_maps_contact_sheet.png"
        sheet.save(str(sheet_out), format="PNG")
        print(f"Saved contact sheet: {sheet_out}")


if __name__ == "__main__":
    main()
