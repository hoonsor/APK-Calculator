# PROJECT_STATUS — 113-HoonsorCalculator

## 版本歷程
| 版本 | 日期 | 內容 |
|---|---|---|
| v0.0.1 | 2026-12-18 | 具體化想法、比對相似專案，寫 docs/PLAN.md |
| v0.0.0 | 2026-12-18 | 語音總控建立專案骨架（規劃中） |

## 任務
- [x] 具體化想法、比對相似專案，寫 docs/PLAN.md
- [x] 倬定案形式與核心：Android 原生；桌面小工具 4 頁（計算機含 M+／M−／MR、匯率、記帳連倬姬帳本、最近紀錄）（2026-12-19）
- [ ] 倬確認小工具版面設計稿（docs/design/，claude.ai artifact 6RceAUjCN3FoBYNAmMpVz5）
- [x] 倬回答：4×5、浮動計算機備案、Email 驗證碼登入、紀錄 10 筆可捲、台銀即期賣出、語音算式／紙帶／人事試算先不做（2026-12-19）
- [x] 倬確認 docs/FEATURES.md：F12～F15 全做；匯率外幣換台幣改用即期買入（2026-12-19）
- [ ] 倬確認設計稿第五版（匯率右上角「臺銀 12/19 即期賣出／買入」）
- [ ] 寫 docs/DESIGN.md、docs/AGENT_API.md，建 Android 骨架
- [x] 資料夾改名為 113-HoonsorCalculator；PLAN.md／AGENTS.md 程式碼位置改成本資料夾

## 下一步
- 等倬確認設計稿第五版；確認後寫 DESIGN.md、AGENT_API.md，建骨架（Gradle JDK 固定 jbr-21，見開工包第 3 節）
- 查 43 號網站正式網址與 API 給 APP 用的方式

## ♻️ 可回收候選
- 中文口語算式解析（「三千五乘以一點零五」→ 算式）：實作後評估回收進 44 號

## 交接紀錄
### 2026-12-19／電腦 A（小工具版面）
- 完成：Claude Design 畫出 4×5 桌面小工具 4 頁互動設計稿，原始檔備份在 docs/design/
- 決定＋原因：倬指定 Android 原生、桌面小工具、右側直排分頁（仿 79 號天氣小工具）；記帳頁沿用 43 號資料模型（payer 倬/姬、split 平分/倬請/姬請、ledger_stores 店家）；色票沿用天氣 APP 深色 HSL，讓 Hoonsor 系列一致
- 未完成：版面確認、FEATURES.md、登入方式與離線暫存待定
- 環境注意：無

### 2026-12-18／電腦 A（規劃）
- 完成：依 hoonsor-project-planning 第 2、3 步寫 docs/PLAN.md（17 項功能：必做 7、建議 10；技術棧兩案；比對前 3 名 25、44、43 號）
- 決定＋原因：沒有核心目的相同的專案，不移到 _trash；差異化方向定為語音算式＋計算紙帶＋人事試算，因為單純四則運算跟手機內建重複
- 放棄＋原因：本輪不派工單、不啟動 Remote Control、不推 Telegram、不建 GitHub repo（倬指示）
- 未完成：Q1～Q4 待倬決定
- 環境注意：無新增環境變數或套件

### 2026-12-18／電腦 A
- 由語音總控「專案規劃」直接建立（語音總機 /projects/open），原始想法在 docs/IDEA.md；資料夾名稱是依想法暫定的

### 2026-12-18／電腦 A（改名）
- 資料夾由 `113-計算機APP` 改名為 `113-HoonsorCalculator`（倬決定：開發 APP 時資料夾一律英文並加上 Hoonsor）。
- 程式碼直接放在這個資料夾，不再分 D:\dev；GitHub repo 名稱照 hoonsor-android-app 技能。
- 原本的 Remote Control 對話已停止，改在新資料夾重開一個對話接手（規劃內容都在 docs/PLAN.md）。
