# AGENT_API：Hoonsor 計算機

> 協定本身（呼叫方式、錯誤碼、risk、data 約定）以語音總控 `hoonsor/APK-VoiceHub` 的 `docs/AGENT_PROTOCOL.md` 為準，這裡只列本 APP 的動作。
> 動作清單的程式來源：`app/src/main/java/tw/hoonsor/calculator/agent/CalcAgentCatalog.kt`；`docs/agent-manifest.json` 由 `ManifestTest` 比對一致（改動作後設 `UPDATE_MANIFEST=1` 跑一次測試重寫）。
> 套件 `tw.hoonsor.calculator`（LAB 版 `tw.hoonsor.calculator.lab`）。狀態：v0.1.0 實作中。

| 動作 | 用途 | risk | 參數 | summary 範例 |
|---|---|---|---|---|
| `calc_evaluate` | 算算式 | read | `expression`（必填，`3500*1.05-200`，也接受 × ÷ −） | 「3,500 乘 1.05 減 200，等於 3,475。」 |
| `fx_convert` | 臺銀即期匯率換算 | read | `amount`（必填）、`from`、`to`（預設 TWD，其一必須是 TWD） | 「一萬台幣用臺銀 12/19 即期賣出 0.2105，大約可以換 47,506 日圓。」 |
| `fx_rate` | 唸某幣別即期買入／賣出 | read | `currency`（必填） | 「日圓 12/19 臺銀即期買入 0.2065、賣出 0.2105。」 |
| `ledger_recent` | 唸最近幾筆記帳 | read | `count`（1～10，預設 3） | 「最近 3 筆：12/19 全家 85 元，姬付平分；…」 |
| `ledger_balance` | 唸倬預付餘額 | read | — | 「目前倬多付了 1,230 元。」 |
| `backup_export` | 備份到下載資料夾 | reversible | — | 「計算機設定已經備份到下載資料夾，檔名 …。」 |
| `backup_import` | 開檔案選擇畫面還原 | destructive | `mode`（replace／merge） | 先回 needs_confirmation，確認後回 NEEDS_UI 開 APP |
| `log_upload` | Log 存到備份資料夾 | reversible | — | 「已經把計算機的 Log 傳上去了。」 |

## 錯誤

| 情況 | code | message（會被唸出） |
|---|---|---|
| 算式看不懂、除以 0 | INVALID_PARAMS | 「這個算式我算不出來，可以再說一次嗎？」 |
| 幣別不支援、兩邊都不是台幣 | INVALID_PARAMS | 「目前只能台幣跟外幣互換，例如日圓換台幣。」 |
| 從沒抓到過匯率且沒網路 | INTERNAL | 「匯率現在抓不到，可能是網路不穩，等一下再問我。」 |
| 帳本沒登入 | PERMISSION_DENIED | 「計算機還沒登入倬姬帳本，請打開計算機 APP 登入。」 |

## 不做

- 用語音記帳：倬姬帳本（43 號）本來就有語音記帳，避免兩個入口規則不一致。
- 改、刪帳：在 APP 或網站操作。
