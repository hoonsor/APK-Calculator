# 113-HoonsorCalculator

> 規劃中：由語音總控建立（2026-12-18）。原始想法見 `docs/IDEA.md`，具體化與相似專案比對見 `docs/PLAN.md`。**等倬回答 PLAN.md 第 7 節的問題後才定案、開始實作。**

## 這是什麼（暫定）
用說的也能算、算過的都留得住（可修改的計算紙帶）、人事常用試算一鍵完成的手機計算機，並開放動作給語音總控（42 號）。

## 技術棧
尚未決定（PLAN.md 第 5 節）：
- 方案 A（建議）：Android 原生，Kotlin＋Compose＋M3＋Room，照 `hoonsor-android-app` 骨架；程式碼放 `D:\dev\APK-Calculator`（尚未建立）
- 方案 B：PWA，React 19＋TypeScript＋Tailwind＋Zustand，44 號 `pwa-shell`

## 相關專案
- 25-自建高中人事業務作業系統：民國年、年資試算邏輯
- 44-共用模組庫：`roc-date-amount-parser`、`voice-input`、`android-auto-backup`、`android-logkit`、`pwa-shell`
- 43-語音記帳網站：口語金額、分攤
- 42-語音總控制APP、108-HoonsorLauncher：入口

## 規則
- Always：依 AI-PROFILE 與 PROJECT_STATUS.md 交接；金額運算用十進位精確運算，不用浮點數
- Ask：對外動作、無法回滾的動作、建立 GitHub repo 或 `D:\dev\APK-Calculator`
- Never：force push、把個資或公務原文送到不允許的雲端服務
