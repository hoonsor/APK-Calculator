# MODULE_PLAN：Hoonsor 計算機

> 依 44 號 `docs/MODULE_PLAN-範本.md` 與 `hoonsor-android-app` 第 3.5 階段。2026-12-19。

| 功能 | 優先 | 來源 | 做法 | 預定模組化 |
|---|---|---|---|---|
| 問題排查紀錄（Log） | P1 | 44 號 `android-logkit` 1.1.0 | `kit-add.ps1` 安裝，不改 | 已是模組 |
| 每日自動備份 | P1 | 44 號 `android-auto-backup` 1.2.0 | `kit-add.ps1` 安裝，不改 | 已是模組 |
| Agent API | P2 | 語音總控 `HoonsorAgent.kt`（SDK 1） | 整份複製、不修改 | 由語音總控維護 |
| BigDecimal 算式求值＋記憶鍵（`core/Calc.kt`） | P0 | 自己寫 | 純 Kotlin、不 import 業務程式 | 是：「kotlin-decimal-calc」，介面穩定後回收（模組庫第一批 Kotlin 模組） |
| 臺銀匯率（FinMind）解析與換算（`core/Fx.kt`） | P1 | 自己寫 | 純 Kotlin | 是：「kotlin-twbank-fx」，其他 APP（旅遊）可用 |
| 倬姬帳本 API 客戶端＋Cookie 保存＋離線佇列（`data/Ledger*.kt`、`CookieVault.kt`） | P0 | 自己寫，依 43 號 `docs/api-contract.md` | 跟 43 號綁定 | 部分：「Supabase SSR cookie 的 Android 客戶端＋Keystore 保存」與「離線佇列」可通用，穩定後記成候選 |
| 桌面小工具（RemoteViews 四頁） | P0 | 參考 79 號天氣小工具的切換做法 | 自己寫 | 否（版面專屬）；「RemoteViews 分頁切換」做法寫進 AGENTS.md |

外部依賴：OkHttp 4.12（既有）、WorkManager（既有）、org.json。匯率來源 FinMind 公開 API（免金鑰，資料來自臺灣銀行）；臺銀官網有防機器人驗證，不用、不繞過。

## 實際結果

（收工時填）
