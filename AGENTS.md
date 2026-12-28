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

## 小工具預覽圖（2026-12-28 倬要求，必做）

每個桌面小工具（含之後新增的）都要有 `android:previewImage`（PNG，小工具真正的樣子、虛構資料），並保留或補上 `android:previewLayout`。倬的桌面只讀 `previewImage`，沒有就只顯示 APP 圖示。外觀改了要同一版重產。完整規則與做法：`D:\01-Project\36-Claude使用流程改善\skills\hoonsor-android-app\SKILL.md`「桌面小工具」。

重產預覽圖（只在 debug 版，會用虛構資料讓小工具自己畫，不動真實資料）：
```
gradlew :app:assembleProdDebug   # 裝到模擬器（API 31 以上）後：
adb shell am instrument -w tw.hoonsor.calculator/tw.hoonsor.calculator.dev.WidgetPreviewRenderer
adb pull /sdcard/Android/data/tw.hoonsor.calculator/files/<名稱>.png app/src/main/res/drawable-xxhdpi/
```
- 新增小工具：在 `app/src/debug/java/…/dev/WidgetPreviewRenderer.kt` 的 `shots()` 加一筆；`previewLayout` 用 `<圖名>_layout.xml`（直接顯示那張 PNG）。
- `WidgetPreviewImageTest` 會擋下沒有預覽圖的小工具。

## 編譯與發布：GitHub Actions 不能用時改用本機（2026-12-20）

- GitHub Actions 不能用（額度用完、CI 壞掉或被擋）時，不要乾等 CI，直接在本機編譯，也可以發布：
  ```powershell
  powershell -ExecutionPolicy Bypass -File "D:\01-Project\36-Claude使用流程改善\android-build\Build-HoonsorApk.ps1" -Repo <本 repo 或 worktree 路徑> [-Publish latest|release]
  ```
- 腳本讀本 repo 的 `.github/workflows/build.yml`，跑一樣的單元測試，產生一樣檔名的 APK，放在 `build\local-dist\`。
  - `-Publish latest`：發「最新版」，commit 要先進 origin/main。
  - `-Publish release`：發 HEAD 上 `vX.Y.Z` tag 的正式版。正式 tag 仍要先問倬。
- 簽章：倬每台電腦執行一次 `Set-HoonsorSigningPassword.ps1`，密碼會用 dotenvx 加密存在本機。沒設定時只能編 debug 版，腳本會拒絕發布。AI 不讀、不解密簽章密碼，也不碰金鑰。
- 說明、檢查項目與常見坑：`D:\01-Project\36-Claude使用流程改善\android-build\README.md`。
