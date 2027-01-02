# PROJECT_STATUS — 113-HoonsorCalculator

## 版本歷程
| 版本 | 日期 | 內容 |
|---|---|---|
| v0.2.3 | 2027-01-02 | 小工具字沒置中、匯率頁「帶入計算機結果」被切（倬調整過大小）：字級改成依小工具實際大小計算，拉大縮小時重算；按鍵的字改成包在框裡置中。新增 WidgetFitTest 檢查六種尺寸。2027-01-02 倬同意合併 main、發 latest，並打正式版 tag v0.2.3 |
| v0.2.2 | 2026-12-29 | 小工具預覽圖：`widget_calc` 都補上 previewImage 與 previewLayout |
| v0.2.1 | 2026-12-28 | 共用模組 android-auto-backup 1.4.0：上一份備份檔不見時會重存（不再假成功）、備份資料夾被刪會重建、超過 7 天的舊備份自動刪但至少留最新 3 份（倬 2026-12-28 清空統一備份資料夾後按桌面一鍵備份，顯示 15 個完成但資料夾只有 5 個 App 有檔案：舊模組只比內容雜湊、不檢查上一份還在不在） |
| v0.2.0-dev | 2026-12-24 | 共用模組升級：android-auto-backup 1.3.0、android-logkit 1.2.0（kit-add -Force，原檔未改）。桌面「App 備份位置」可以一次把這個 App 的備份改到統一資料夾；App 沒在跑時被叫起來備份不再失敗；「傳給 Claude」的 Log 跟著寫進同一個子資料夾。原因：倬要從桌面統一管理各 App 的備份位置（108 號 v0.24.0） |
| v0.1.6-dev | 2026-12-21 | 小工具部分按鍵（C、送出、詳細、00）與店家字在 OPPO 上偏左、超出：系統字放大加上 autoSize 在 ColorOS 不可靠；小工具所有字改用 dp（不跟系統字型縮放）、按鍵與店家鈕拿掉 autoSize、加 textAlignment=center |
| v0.1.5-dev | 2026-12-21 | 匯率頁「帶入計算機結果」在 OPPO 上左邊被切掉：autoSize 在實機沒縮字；改成固定 12sp、三行「帶入／計算機／結果」置中，不用 autoSize；按鈕字也在 bindFx 用程式設定（桌面更新 APP 後常沿用舊版面，XML 改字不會出現） |
| v0.1.4-dev | 2026-12-20 | APP 帳本頁有時顯示「發生錯誤：LeftCompositionCancellationException」：讀取中重整（tick／換頁）時舊的讀取被取消，catch (Exception) 把取消當錯誤顯示，且晚於新讀取的 error=null；改成取消直接拋出、成功時清掉錯誤；網路錯誤改白話、其他錯誤記 HLog |
| v0.1.3-dev | 2026-12-20 | 小工具切到紀錄頁後再切其他頁慢約 3 秒（倬實機影片）：原因是切紀錄頁時把 goAsync 的 pending 留到網路抓完，同一個 receiver 的廣播排隊等它；改成先顯示快取、背景抓、不擋按鍵，一分鐘內不重抓、同時只抓一次（匯率背景更新同改） |
| v0.1.2-dev | 2026-12-20 | 匯率頁「取計算」改名「帶入計算機結果」（兩行小字）；APP 帳本頁新增「＋ 倬匯入」（倬 → 姬匯入／姬 → 倬還款，寫成 43 號 kind=transfer、item「倬匯款給姬」、category「轉帳」，與網站語音解析一致）；修改既有匯款時顯示方向而不是付款／分攤；小工具紀錄的匯款只標「倬匯給姬」 |
| v0.1.1-dev | 2026-12-19 | 倬實機回報修正：M+／M− 先把算式算完、下一個數字重新開始（原本會接在後面造成算錯）；MR 後輸入數字取代 MR 值；新增記憶紀錄（小工具點顯示區展開取代數字鍵、APP 計算頁可收合，最多 50 筆、MC 清空）；APP 更新後小工具自動重畫（原本更新後變成沒接按鍵的空版面） |
| v0.1.0-dev | 2026-12-19 | 第一版程式：小工具 4 頁、APP 計算／帳本／設定、語音動作 8 個、備份與 Log。已合併 main（d47d3ae，tag pre-merge-v0.1.0），CI latest 已出（共用簽章，憑證 SHA-256 514ec00e…與語音總控相同）；等實機確認後再打 v0.1.0 tag |
| v0.0.1 | 2026-12-18 | 具體化想法、比對相似專案，寫 docs/PLAN.md |
| v0.0.0 | 2026-12-18 | 語音總控建立專案骨架（規劃中） |

## 任務
- [x] 具體化想法、比對相似專案，寫 docs/PLAN.md
- [x] 倬定案形式與核心：Android 原生；桌面小工具 4 頁（計算機含 M+／M−／MR、匯率、記帳連倬姬帳本、最近紀錄）（2026-12-19）
- [x] 倬確認小工具版面設計稿（2026-12-19「版面確認，可以開始動工了」）
- [x] 倬回答：4×5、浮動計算機備案、Email 驗證碼登入、紀錄 10 筆可捲、台銀即期賣出、語音算式／紙帶／人事試算先不做（2026-12-19）
- [x] 倬確認 docs/FEATURES.md：F12～F15 全做；匯率外幣換台幣改用即期買入（2026-12-19）
- [x] 倬確認設計稿第五版（匯率右上角「臺銀 12/19 即期賣出／買入」）
- [x] 寫 docs/DESIGN.md、docs/AGENT_API.md、docs/MODULE_PLAN.md，建 Android 骨架
- [x] v0.1.0 程式：計算核心（BigDecimal）、臺銀匯率（FinMind）、帳本連線＋離線佇列、小工具 4 頁、APP 三分頁、Agent API 8 個動作、備份四件套＋每日自動備份、Log、健康檢查、API 測試台
- [x] 語音總控說明書新增「Hoonsor 計算機」一章（D:\dev\APK-VoiceHub，本機 commit，尚未 push）
- [ ] 倬執行 setup-hoonsor-signing.ps1（清單已加 hoonsor/APK-Calculator），讓 CI 用共用簽章
- [ ] 合併 feat/v0.1.0 進 main（先打 tag pre-merge-v0.1.0）→ CI 產生 latest；之後 push 語音總控說明書
- [ ] 倬實機確認（勾選清單見下方「待實機驗證」）
- [ ] F11 浮動計算機（小工具按鍵若在 OPPO 上明顯延遲才做）

## 待實機驗證（OPPO Reno 14F／ColorOS）
- [ ] 小工具 4×5 放上桌面後，按鍵字沒被切、按下去 0.1 秒內有反應
- [ ] 帳本 Email 驗證碼登入；關掉 APP 重開仍是登入（Keystore）
- [ ] 小工具送出一筆 → 倬姬帳本網站看得到、金額與分攤正確；餘額與網站一致
- [ ] 飛航模式送出 → 紀錄頁顯示「待送出」→ 開網路後自動補送、不重複
- [ ] 「其他」店名小視窗在 ColorOS 桌面能正常跳出鍵盤
- [ ] 語音總控說「一萬台幣換多少日圓」「帳本誰欠誰」能回答（需 ColorOS 關聯啟動）
- [ ] 每日自動備份出現在 Documents/HoonsorBackup/Calculator/
- [x] 資料夾改名為 113-HoonsorCalculator；PLAN.md／AGENTS.md 程式碼位置改成本資料夾

## 下一步
- [x] 倬實機：更新到 v0.2.3 後依序切「匯率 → 計算 → 記帳」，再拉大縮小小工具，看字是否都置中、右下角按鈕完整（2027-01-02 倬在手機確認：字都置中、按鈕完整）
- [ ] （小問題，未處理）小工具縮到最矮 300dp 時，右側分頁「計算」的底色上緣會被切一點，字不受影響
- [ ] 倬實機：更新到 v0.2.2 → 倬的桌面 → 新增小工具，看到小工具的樣子（不是 APP 圖示）就算成功
- 倬裝 latest 正式版（https://github.com/hoonsor/APK-Calculator/releases/tag/latest 的 Calculator-latest.apk）依「待實機驗證」逐項確認
- 補 README.md 使用說明（安裝、放小工具、登入帳本、語音例句、備份還原）
- 第一個正式 Release 是 v0.2.3（2027-01-02；App Updater 讀的是 latest，不是正式 Release）；依回報調整；F11 浮動計算機視延遲決定

## ♻️ 可回收候選
- 中文口語算式解析（「三千五乘以一點零五」→ 算式）：實作後評估回收進 44 號

## 交接紀錄
### 2027-01-02／電腦 A（v0.2.3 小工具字置中與按鈕被切，36 號轉送）
- 原因：字級是固定的，小工具壓矮後按鍵比字矮。①「帶入計算機結果」三行要 56dp，按鍵只有 41dp，第三行被切；2026-12-21 只把字固定成 12dp，沒有考慮按鍵高度。② 數字 33dp、運算子 36dp 也比計算頁按鍵（37dp）高；Android 的 TextView 放不下時，會在頁面藏著、寬度還是 0 的時候把字捲到最左（bringTextIntoView），所以偏左。匯率頁按鍵較高放得下，才會兩頁不一致。12-21 那次「偏左」多半也是同一原因，不是 autoSize 的錯（推論，未回頭驗證）。
- 完成：WidgetFit.kt（依大小算字級）、CalcWidget.onAppWidgetOptionsChanged、按鍵改 FrameLayout＋wrap_content 文字、版面檔改名 widget_board。
- 決定＋原因：版面檔改名是為了讓桌面重新載入（同一個 layout id 會沿用舊畫面）；放棄 autoSize（之前在倬手機上不可靠）、放棄只縮小 12dp（換個尺寸又會壞）。
- 驗證：用 Robolectric 跑真正的 TextView 排版，修正前 169 個問題（含重現被切、藏著時捲到最左），修正後 0。對照圖在 docs/design/widget-fit/。沒開模擬器：電腦 A 只剩約 0.5GB 記憶體，唯一一台是別的對話的。發布後倬已在手機（ColorOS）確認正常。
- 環境：測試新增 Robolectric 4.14.1，第一次跑會下載約 300MB 到 ~/.m2；很慢時用 curl -4 先抓。
### 2026-12-29／電腦 A（v0.2.2 小工具預覽圖，由 42 號語音總控對話處理）
- 完成：`widget_calc` 補上預覽圖；debug 專用產圖器、`WidgetPreviewImageTest`；真的小工具放上桌面按 7×8＝56、切匯率頁都正常；原本 previewLayout 指向空的版面，改成顯示預覽圖。
- 決定：小工具自己用虛構資料畫圖，不另外手刻版面，外觀才會和真的一樣；為此只把畫面函式拆出來，行為沒改。
- 放棄：直接用軟體畫布畫（圓角不會裁切、清單是空的）→ 改用透明視窗＋`AppWidgetHostView` 截圖。
- 驗證：單元測試 109 個全過；模擬器上「倬的桌面」0.22.1 的「新增小工具」頁看得到預覽圖。還沒在倬的手機上看。
- 下一步：倬更新後看一眼（見「下一步」）。

### 2026/12/28／電腦 A（v0.2.1 備份模組 1.4.0）
- 完成：共用模組 android-auto-backup 1.4.0：上一份備份檔不見時會重存（不再假成功）、備份資料夾被刪會重建、超過 7 天的舊備份自動刪但至少留最新 3 份。
- 原因：倬 2026-12-28 清空統一備份資料夾後按桌面一鍵備份，顯示 15 個完成但資料夾只有 5 個 App 有檔案：舊模組只比內容雜湊、不檢查上一份還在不在。
- 決定：清除規則是倬選的「超過 7 天就刪，至少留最新 3 份」（上限仍是 7 份）；不全刪是因為很少改資料的 App 會一份都不剩。
- 驗證：模擬器（桌面 debug 版）重現舊版假成功，1.4.0 在「資料夾清空／子資料夾被刪／選的資料夾整個被刪」都會重存，過期清除只動自己的檔；單元測試與編譯由 CI 跑。未驗證：OPPO 實機。
- 下一步：倬更新後在桌面按一次一鍵備份，確認每個 App 的子資料夾都有檔案。

### 2026-12-24／電腦 A（v0.2.0 共用模組升級，由 108 號桌面對話處理）
- 完成：共用模組升級：android-auto-backup 1.3.0、android-logkit 1.2.0（kit-add -Force，原檔未改）。桌面「App 備份位置」可以一次把這個 App 的備份改到統一資料夾；App 沒在跑時被叫起來備份不再失敗；「傳給 Claude」的 Log 跟著寫進同一個子資料夾
- 決定＋原因：次版本號＋1，沿用上次升模組的做法
- 驗證：本機單元測試 108 項全過、正式版編譯通過（版號調整前跑的，版號改後由 CI 再跑）；桌面叫它換位置的流程用待辦在模擬器驗過，這個 App 本身沒個別實測
- 未完成／下一步：實機確認：桌面設定 › App 備份位置，選統一資料夾、勾選這個 App、按「改到統一資料夾」，這一列變成 ✓
- 環境：用工作樹從 origin/main 開 kit/backup-1.3.0 分支合併，沒動到其他分支；合併前標籤 pre-merge-v0.2.0

### 2026-12-21／電腦 A（v0.1.6 按鍵字置中）
- 完成：`tools/gen_widget_layout.py` 所有 textSize／autoSize 單位改 dp；按鍵、店家鈕拿掉 autoSize、加 textAlignment=center；店家鈕字 12dp。
- 決定＋原因：小工具格子是固定 dp，字用 sp 會跟著系統字放大而超出格子；ColorOS 上 autoSize 不縮反而偏左。改 dp 後在任何字型大小下版面都一樣。代價：小工具不跟系統字型大小變化（APP 畫面仍跟）。
- 驗證：模擬器 font_scale 1.3 重現店家字「大全…」「涮金鍋」超出，修正後 1.3 與 1.0 下計算／匯率／記帳三頁全部置中、完整（截圖確認）；單元測試通過。驗完已把模擬器 font_scale 改回 1.0。
- 待實機：倬 OPPO 上看記帳頁 C、送出、詳細、00、店家鈕是否置中。

### 2026-12-21／電腦 A（v0.1.5 帶入計算機結果按鈕字）
- 完成：按鈕改固定字級三行置中（`tools/gen_widget_layout.py` 專門分支）；`CalcWidget.bindFx` 每次設定按鈕字。
- 決定＋原因：不靠 autoSize（倬手機上沒生效、字被切）；字從程式設，因為 launcher 重用同一 layout id 的舊 View，只改 XML 的文字更新後看不到。
- 驗證：單元測試通過；模擬器 LAB 版截圖三行完整置中。注意：模擬器桌面上的小工具是 **LAB 版**（tw.hoonsor.calculator.lab），驗小工具要裝 labDebug。
- 待實機：倬 OPPO 上看按鈕字是否完整。

### 2026-12-20／電腦 A（v0.1.4 帳本頁錯誤文字）
- 倬回報（截圖）：開 APP 帳本頁上方常出現橘紅色「發生錯誤：LeftCompositionCancellationException」，資料其實有載入
- 原因：LedgerScreen 的 LaunchedEffect(loggedIn, page, trash, tick) 在讀取中 key 改變（送出、修改後 changed()、換頁）時，Compose 用 LeftCompositionCancellationException 取消舊的 coroutine；catch (e: Exception) 接到後寫 error，時間晚於新讀取開頭的 error=null，所以錯誤文字留著
- 修正：catch CancellationException 直接 throw；成功時 error=null；所有 onFailure 忽略取消；msg() 網路錯誤改白話、未知錯誤寫 HLog
- 驗證：單元測試全過、模擬器快速切分頁沒閃退；模擬器沒登入帳本（401）跑不到讀取流程，實機要倬確認錯誤不再出現
- 教訓：Compose 的 LaunchedEffect／rememberCoroutineScope 裡 catch (Exception) 一定要先把 CancellationException 拋出去
### 2026-12-20／電腦 A（v0.1.3 切頁卡頓）
- 倬回報（附影片）：點到紀錄頁後再點其他頁變很慢；影片中 3.5 秒按記帳、6.5 秒才切過去
- 原因：CalcWidget.handle 切到紀錄頁時呼叫 refreshRecords(ctx, pending)，flush＋refreshRecent 兩次網路請求做完才 pending.finish()；manifest receiver 的廣播是一個一個處理，期間按的分頁都在排隊
- 修正：refreshRecords／refreshFx 不再拿 pending，立刻結束廣播、在 appScope 背景抓；有待送出才 flush；60 秒內抓過不重抓；AtomicBoolean 防重複；HLog 記「背景更新紀錄 N ms」方便實機看網路花多久
- 驗證：單元測試全過；模擬器快速連按紀錄→計算，背景抓還沒結束（709 ms）時 0.6 秒內已切到計算頁。模擬器沒登入、網路延遲模擬沒生效，無法重現實機的 3 秒，實機要倬確認
- 沒改：送出記帳仍等網路送完才結束廣播（寫入要可靠，程序被收掉會掉帳），送出後 1～3 秒內切頁可能仍會稍慢
### 2026-12-20／電腦 A（v0.1.2 倬匯入金額）
- 倬要求：「取計算」改「帶入計算機結果」字調小；APP 帳本要能新增「倬匯入金額」（小工具不放）；問初始 200、倬付 100 平分後餘額怎麼算
- 完成：Graph.ledgerTransfer（App.kt）；LedgerScreen「＋ 倬匯入」按鈕與 EntryDialog 匯款模式（方向兩顆、說明加或減全額）；rowLabel 讓匯款列只顯示「倬匯給姬」；版面產生器支援兩行小字鍵（最小 8sp）
- 驗證：單元測試全過（新增倬的例子：匯入 200＋倬付 100 平分＝250）；模擬器看過匯率鍵兩行字沒被切、匯入對話框、未登入送出進佇列並顯示「待送出・倬匯給姬」，佇列 JSON 與 43 號 ruleParser 產生的一致；測試用的待送出已刪除
- 決定＋原因：匯入沿用 43 號既有的 transfer（不在 43 號加新類型，不能改 43 號；網站與語音記的匯款也會算進同一個餘額）；小工具不放匯入（倬說不用）
- 未驗證：實際送進正式帳本、網站上顯示與餘額是否一致（要倬登入）
### 2026-12-19 深夜／電腦 A（v0.1.1 實機回報修正）
- 倬實機回報：按 M+ 後再輸入數字會接在後面（要像按 + 之後一樣重新開始）；想看 M 計算紀錄（字小沒關係、可折疊）；問匯率頁「取計算」是什麼
- 完成：Calc.kt 的 M+／M− 改成像 = 一樣先算完（6+7 M+ → 畫面 13、記憶 13，按數字重新開始、按運算子接著算）；新增 freshTail（MR 後下一個數字取代 MR 值）；CalcState.memLog（MemEntry：op、值、當下算式、之後的記憶值），Settings 存 calc_mlog／calc_fresh／calc_mopen；小工具點顯示區或紀錄區切換「記憶紀錄」面板（取代數字鍵區，最多顯示 10 行，超過提示到 APP 看）；APP 計算頁加可收合的記憶紀錄卡；receiver 加 MY_PACKAGE_REPLACED → renderAll
- 驗證：單元測試新增 9 個（共 107 個全過）；模擬器 VHTest 照倬的步驟 6+7 M+ → 8 顯示 8、M+ → 2×3 M−，記憶 15，展開紀錄三筆＋＝15，收合正常，APP 計算頁紀錄一致；重裝後 log 出現「APP 更新後重畫小工具 1 個」
- 決定＋原因：記憶紀錄在小工具上用「取代數字鍵區」的面板，不另開 ListView（RemoteViews 空間有限，紀錄要看時才看；MC/M± 列保留可繼續操作）；紀錄格式「M+ 13（6+7）」（原本「M+ 13　6+7」容易看成兩個數字）
- 取計算：把計算頁目前的結果（取絕對值）帶進匯率金額，倬問到才知道不直覺，名稱待倬決定是否改
- 未驗證：OPPO 實機上的展開／收合手感、更新後小工具是否自動重畫（ColorOS 桌面）
### 2026-12-19／電腦 A（v0.1.0 實作）
- 完成：v0.1.0 全部程式（見任務）；單元測試 98 個全過（計算 48、匯率 14、帳本 21、Manifest 2、HLog 13）；模擬器（API 37）實測：小工具放上桌面、計算 12+3×4=24、M+、匯率 TWD→JPY 用即期賣出 0.2075、⇄ 改即期買入 0.2035、其他店名小視窗、未登入送出進佇列、紀錄頁顯示待送出、點紀錄開 APP 修改、API 測試台 calc_evaluate／fx_convert 正確；按鍵重畫 <50 ms
- 決定＋原因：小工具用 RemoteViews＋partiallyUpdateAppWidget（Glance 每次重組整個版面，按鍵延遲高）；版面用 tools/gen_widget_layout.py 產生（55 個按鍵手寫容易錯）；匯率走 FinMind 公開 API（臺銀官網有防機器人驗證，不繞過）；KRW 臺銀沒有即期價，自動改用現金價並標示；未登入送出也先存手機、清空金額（避免按兩次重複記帳）；備份不含帳本登入（Keystore 金鑰換機解不開）
- 放棄＋原因：Glance（延遲）；直接抓臺銀 CSV（防機器人）；打包 Outfit 字型（RemoteViews 不能用）
- 子代理：計算／匯率核心、帳本連線各派一個，主線整合並重跑測試
- 未完成：README、實機驗證、F11
- 合併（同日晚）：倬第一次跑簽章腳本時清單沒有本 repo（我把加入清單的 commit 誤放在 36 號 docs/watchdog-overview 分支，已 cherry-pick 到 36 號 main f7f7702）；倬重跑後 4 個 SIGNING_ Secrets 就位 → tag pre-merge-v0.1.0、fast-forward 合併 main、CI 成功；68 號 apk-release-audit inspect --gate：high 0、medium 1（allowBackup 未關，刻意保留給系統自動備份）；語音總控說明書計算機章節已在 origin/main，manual_coverage_check --github 全過
- 環境注意：JAVA_HOME 用 `C:\Users\hoonsor\.jdks\jbr-21.0.11`；模擬器 VHTest；FinMind 免 token 一次只能查一個幣別，資料通常晚一天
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
