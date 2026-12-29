# SW2.5 統合アシスタント（Android）

ソード・ワールド2.5 用のフローティング威力計算・キャラクター作成管理・基本戦闘シミュレーターアプリです。

## プロジェクト構造
- `app/src/main/assets/sw25_master.db` — 単一SQLiteマスタDB（威力表・種族・技能・特技・武器・防具・アイテム・騎獣・魔法・練技・魔物401体）
- `data/` — 2層SQLite管理（`Sw25Database.kt`）・共通モデル（`Sw25Models.kt`）・追加データパック読込（`DataPackImporter.kt`）
- `calc/` — 威力表計算エンジン（`RatingCalculator.kt`）・6枠プリセット（`CalcModels.kt`）・フローティング電卓（`FloatingCalcService.kt`）
- `character/` — キャラシートモデル・ゆとシートⅡ互換JSON変換・キャラ作成管理画面
- `combat/` — 基本戦闘ルール（3エリア制）エンジン・文字ベースコマンド式RPG戦闘画面

## データの追加方法
アプリ内の「拡張データパック管理」から `docs/expansion_pack_template.json` 形式のJSONを読み込むことで、APKを再ビルドせずに武器・防具・魔物を追加できます。
