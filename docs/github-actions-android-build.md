# GitHub Actions Android 打包（團隊共用模板說明）

本專案的 APK 打包由 `.github/workflows/build-apk.yml` 負責；同一套寫法可複製到團隊其他 Android 專案，只需調整文末「套用到其他專案」列的項目。

## 觸發方式

| 方式 | 結果 |
|---|---|
| Actions 頁手動執行（workflow_dispatch）選 `debug` | 建 debug APK，不需要任何 Secrets，先驗證流水線 |
| Actions 頁手動執行選 `release` | 建正式簽章 APK，上傳為 artifact |
| 推送 tag `v*`（例 `v0.9.25`） | 自動建正式簽章 APK，建立或更新該 tag 的 GitHub Release 並附上 APK |

沒有 `pull_request` 觸發，PR／fork 拿不到簽章 Secrets，也不會建簽章版。

## 環境（依本專案查證）

- Runner：`ubuntu-latest`
- JDK 17（Temurin）：AGP 9.1.1＋Gradle wrapper 9.3.1 的最低需求；`app/build.gradle.kts` 的 Java 11 是編譯語言層級，不是跑 Gradle 的 JDK
- Android SDK：`android-actions/setup-android@v4`（`packages: platform-tools` 明確指定）＋ `sdkmanager "platforms;android-36.1" "build-tools;36.0.0"`（compileSdk 36 minor 1）
- 注意：不要用 setup-android v3 預設值——v3 的 `packages` 預設含已被 Google 從 SDK repository 移除的舊 `tools` 套件，首跑會在 Set up Android SDK 步驟以 `Failed to find package 'tools'` 失敗（2026-12-28 run #1 實測）；v4 已移除該預設，模板再明確 pin `packages: platform-tools` 防預設漂移
- 注意：建置前先 `chmod +x gradlew`——`gradlew` 在 repo 內是 mode 100644（Windows 提交遺失執行位元），Linux runner 直接 `./gradlew` 會 `Permission denied` exit 126（2026-12-28 debug 重跑實測，SDK 步驟已通過後卡 Build APK）；模板在 Build APK 前加 Make gradlew executable 步驟
- Gradle 快取：`actions/setup-java` 的 `cache: gradle`
- 版號讀根目錄 `version.properties` 的 `versionName`，APK 命名 `Line-bubble-<version>.apk`（debug 為 `Line-bubble-<version>-debug.apk`）
- 權限只有 `permissions: contents: write`（建 Release 用）

## 簽章與 Secrets

release 簽章沿用 `app/build.gradle.kts` 既有設定：alias 固定 `upload`，讀環境變數 `KEYSTORE_PATH`／`STORE_PASSWORD`／`KEY_PASSWORD`。workflow 從 repo Secrets 解碼 keystore 到 runner 暫存並設定這三個變數，密碼不印在 log（GitHub 也會自動遮罩）。

repo Secrets（由專案負責人自行填，團隊不接觸值）：

| Secret 名稱 | 內容 |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | 正式 keystore（.jks）檔案的 base64 字串 |
| `ANDROID_STORE_PASSWORD` | keystore 密碼 |
| `ANDROID_KEY_PASSWORD` | alias `upload` 的 key 密碼 |

debug 版不需要 Secrets：`app/build.gradle.kts` 指向 repo 根目錄 `debug.keystore`（已被 .gitignore 排除、不在 repo 內），workflow 會在 runner 產生標準 debug keystore。debug 簽章與正式版不同，不能覆蓋安裝正式版，只用來驗證流水線與功能測試。

## 填 Secrets 步驟（專案負責人）

1. 在本機把正式 keystore 轉成 base64（Windows PowerShell）：
   `[Convert]::ToBase64String([IO.File]::ReadAllBytes("路徑\upload.jks")) | Set-Clipboard`
   （macOS／Linux：`base64 -i upload.jks | pbcopy` 或 `base64 -w0 upload.jks`）
2. GitHub repo → Settings → Secrets and variables → Actions → New repository secret，依上表建三個 Secret，值貼上後儲存（儲存後無法再查看內容，只能更新）。
3. Actions → Build APK → Run workflow，先選 `debug` 驗證流水線；通過後選 `release`，在該次執行頁下載 artifact `Line-bubble-<version>.apk`，安裝確認可覆蓋正式版。
4. 正式發布：把版號 commit 推上 main 後打 tag（例 `git tag v0.9.25 && git push origin v0.9.25`），workflow 自動建 Release 附 APK；Release 已存在時會更新同名 APK。

注意：Secrets 只填在正式 repo；fork 不會繼承 Secrets。keystore 原檔與密碼請另外備份，遺失將無法再產出可覆蓋安裝的更新。

## 套用到其他 Android 專案

複製 `.github/workflows/build-apk.yml` 後調整：JDK 版本（依該專案 AGP／Gradle 查證）、SDK platform 與 build-tools 版本（依 compileSdk）、版號來源、APK 命名、簽章 alias 與環境變數名稱（依該專案 `build.gradle`）。Secrets 名稱維持團隊固定三個：`ANDROID_KEYSTORE_BASE64`／`ANDROID_STORE_PASSWORD`／`ANDROID_KEY_PASSWORD`。
