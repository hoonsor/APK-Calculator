# 113-HoonsorCalculator

> 由語音總控建立（2026-12-18），2026-12-19 定案方向。原始想法 `docs/IDEA.md`、早期規劃 `docs/PLAN.md`（第 3 節多數功能已決定先不做，以 `docs/FEATURES.md` 為準）。

## 這是什麼
Android 桌面小工具為主的計算機（2026-12-19 倬定案）：4×5 小工具四頁「計算（含 M+／M−／MR）／匯率（台銀即期賣出）／記帳（寫進 43 號倬姬帳本）／紀錄（最近 10 筆）」。功能見 `docs/FEATURES.md`，設計稿見 `docs/design/`。語音算式、計算紙帶、人事試算先不做。

## 技術棧
- Android 原生，Kotlin＋Compose＋M3＋Room，照 `hoonsor-android-app` 骨架；程式碼直接放在本資料夾（`D:\01-Project\113-HoonsorCalculator`）

## 相關專案
- 25-自建高中人事業務作業系統：民國年、年資試算邏輯
- 44-共用模組庫：`roc-date-amount-parser`、`voice-input`、`android-auto-backup`、`android-logkit`、`pwa-shell`
- 43-語音記帳網站：口語金額、分攤
- 42-語音總控制APP、108-HoonsorLauncher：入口

## 規則
- Always：依 AI-PROFILE 與 PROJECT_STATUS.md 交接；金額運算用十進位精確運算，不用浮點數
- Ask：對外動作、無法回滾的動作、建立 GitHub repo
- Never：force push、把個資或公務原文送到不允許的雲端服務
