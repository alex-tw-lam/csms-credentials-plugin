# csms-credentials-plugin — Test Specification (Category Partition + Pairwise)

Scope of unit-level testing: `csms-core`（全部業務邏輯，WireMock 驅動）+ `plugin` 嘅 headless 邏輯（`CsmsCredentialFactory`）。Jenkins SPI 類（provider/store/descriptor）由容器觸發，屬整合測試範疇，唔喺本次單元 coverage 目標之內。

生成器：**[allpairspy](https://github.com/thombashi/allpairspy)**（`pip install allpairspy`），經 `tools/pairwise.py` 包一層（JSON factors 入 → named cases 出）。全部期望結果表如下。

---

## F1 `CsmsSecretReader.read(name, versionId)` — payload × versionId（3×2，pairwise=6）

| # | payload | versionId | 期望 |
|---|---|---|---|
| 1 | string | latest | `hasString`，`secretString`==stub 值，stages==[SYSCURRENT]，`versionId` 回傳 stub 版本 |
| 2 | binary | latest | `hasBinary`，`hasString`==false，`secretBinary`==base64 值 |
| 3 | neither | latest | `CsmsEmptySecretException`，訊息含 secret 名 |
| 4 | neither | v1 | 同上（URL path 用 `v1`）|
| 5 | binary | v1 | 同 case 2（path `v1`）|
| 6 | string | v1 | 同 case 1（path `v1`）|

另加單因素：HTTP 404 / 403 → `CsmsAccessException`，訊息含狀態碼（2 cases）。

## F2 `CsmsTagFilter.listMatching(pairs, limit)` — pairs × limit × response（3×4×3，full 36 → pairwise 12）

| # | pairs | limit | response | 期望 |
|---|---|---|---|---|
| 1 | none(null) | null | populated-tags | 請求 body 冇 tags/limit 欄；結果含 tags map |
| 2 | one | 1000 | populated-tags | body 有嗰個 tag pair + `limit="1000"`；tags map 正確 |
| 3 | two | 1001 | populated-tags | 兩個 AND 條件齊；limit 鉅到 1000 |
| 4 | two | zero | empty-resources | **非正數 limit 必須視為未設定（唔准 send `"0"` 俾 HCS）**；空 list |
| 5 | one | zero | null-resources | 同上邊界；回應冇 resources → 空 list |
| 6 | none | 1001 | null-resources | limit 鉅 1000；空 list |
| 7 | none | 1000 | empty-resources | `limit="1000"`；空 list |
| 8 | one | null | empty-resources | body 有 tag pair 冇 limit；空 list |
| 9 | two | null | null-resources | 兩 pair；空 list |
| 10 | two | 1000 | null-resources | 兩 pair + limit 1000；空 list |
| 11 | one | 1001 | empty-resources | limit 鉅 1000 |
| 12 | none | zero | populated-tags | limit 未設定；有 tags |

⚠️ Case 4/5/12 揭示清理項 **C1**：現有 `Math.min(limit, MAX_LIMIT)` 只鉅上限，`limit=0` 會 send `"limit":"0"`（HCS 範圍 1–1000 → 400）。清理：非正數 → 視為 null（唔 send）。

## F3 `CsmsSecretsListing.listAll()` — pages × next_marker × secrets（each-choice + 精選）

| # | pages | next_marker | secrets | 期望 |
|---|---|---|---|---|
| 1 | 1 | 空 | 2 items | 一次請求，2 個 summary，name/state/description 對 |
| 2 | 2 | page1 有值→page2 空 | 各 1 item | 兩次請求，marker 傳遞正確，共 2 個 |
| 3 | 3 | 逐頁有值 | 各 1 item | 三次請求，共 3 個 |
| 4 | 1 | next_marker 缺(null) | 空 secrets | 一次請求，空結果 |
| 5 | 1 | 空 | secrets 缺 | 空結果（NPE-safe）|
| 6 | 1 | — | — | HTTP 403 → `CsmsAccessException` 含 403 |
| 7 | 1 | 空 | 1 item 含 raw 欄位 | `listPage(null)` 直出 SDK response：`kms_key_id`/`create_time` 等 summary 未建模欄位可達（listPageRaw 替身，見「死碼覆核」）|

## F4 `CsmsClientFactory.get(config)` — changed-field（each-choice，8 cases）

| # | 改邊個欄 | 期望 |
|---|---|---|
| 1 | 無變 | `assertSame` 同一個 client |
| 2 | endpoint | 新 client |
| 3 | projectId | 新 client |
| 4 | ak | 新 client |
| 5 | sk | 新 client |
| 6 | ignoreSslVerification | 新 client |
| 7 | readTimeoutMs | 新 client |
| 8 | A→B→A 來回切換 | 單槽 cache：切走即逐出，切返 A 重建新 instance（唔係原本嗰個，`assertNotSame`）|

## F5 `CsmsClientConfig` ctor — blank-field（each-choice，4 cases）

blank endpoint / projectId / ak / sk → `IllegalArgumentException`；`toString` 永遠 `secretKey=***`；equals/hashCode 全欄位。

## F6 `NameTransformer`

| # | 輸入 | 期望 |
|---|---|---|
| 1 | identity("abc") | "abc" |
| 2 | removePrefix("jenkins/").apply("jenkins/x") | "x" |
| 3 | removePrefix("jenkins/").apply("other/x") | "other/x" |
| 4 | removePrefix("abc").apply("abc") | "" |
| 5 | removePrefixes(["a","a/b","a/b/c/"]).apply("a/b/c/x") | "x"（最長勝，`a/b/c/` 帶尾斜線先剝得成 "x"）|
| 6 | removePrefixes([]).apply("x") | "x" |

## F8 `CsmsSecretSummary.fromListing(ActionResources)` — detail × tags（3×2，full 6 = pairwise 6）

| # | detail | tags | 期望 |
|---|---|---|---|
| 1 | full | present | name/state/desc 來自 detail，tags map 齊 |
| 2 | null | present | name fallback `resourceName`，state/desc null |
| 3 | 冇 name | present | name fallback `resourceName` |
| 4 | 冇 name | absent | 同上 + 空 tags |
| 5 | null | absent | fallback + 空 tags |
| 6 | full | absent | detail 齊 + 空 tags |

## P1 `CsmsCredentialFactory.create(summary)` — state × type × username × prefix（3×4×2×2，full 48 → pairwise 12）

| # | state | type | username | prefix | 期望 |
|---|---|---|---|---|---|
| 1 | ENABLED | string | present | none | `CsmsStringCredentials`，id=name |
| 2 | DISABLED | usernamePassword | absent | none | empty |
| 3 | null | missing | absent | match | empty |
| 4 | null | unknown | present | none | empty |
| 5 | DISABLED | unknown | present | match | empty |
| 6 | ENABLED | missing | present | none | empty |
| 7 | ENABLED | usernamePassword | present | match | `CsmsUsernamePasswordCredentials`，id 剝 prefix，username 對 |
| 8 | ENABLED | unknown | absent | none | empty |
| 9 | DISABLED | string | absent | match | empty（DISABLED 唔可讀）|
| 10 | null | string | present | none | `CsmsStringCredentials`（state null 視為可讀）|
| 11 | null | usernamePassword | present | none | `CsmsUsernamePasswordCredentials` |
| 12 | DISABLED | missing | present | none | empty |

## 執行與 coverage

```bash
pip install --user --break-system-packages allpairspy
python3 tools/pairwise.py '<factors-json>'          # 重生成任何一個 array

JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 mvn -pl csms-core -am test jacoco:report
# 成個 repo 而家係單模組：mvn test jacoco:report（coverage 一次過睇晒 io.hcs 同 io.jenkins package）
# 報告：csms-core/target/site/jacoco/index.html、jacoco.csv
```

清理原則：csms-core 內 instruction coverage **0% 而且 production 冇任何 caller** 嘅 method/class → 刪；被 Jenkins SPI 觸發嘅 plugin 類唔算死碼。

## Coverage 驅動清理結果（2026-12-23）

第一輪全綠之後嘅 JaCoCo method 級對照（csms-core 83.9% 826/985；plugin 22.8%，0% class 全係 Jenkins SPI）：

| 發現 | 判定 | 動作 |
|---|---|---|
| `CsmsSecretsListing.listPageRaw` — 0%，全 repo 冇 caller | 死碼 | **刪除**（連 `Secret` import）|
| `CsmsTagFilter.listAll` — 0%，但 `CsmsCredentialsProvider` 有 caller | 活碼 coverage gap | 補測試 `listAllQueriesWithoutTagsAtMaxLimit`（single-factor addition）|
| `CsmsClientConfig.hashCode` — 0%，冇 direct caller | equals 嘅合約孖生，刪咗留地雷 | 補 contract test `equalConfigsHaveEqualHashCodes` |
| `ExpiringMemoizingSupplier.Impl.await` — 0%，`get()` 有 caller（single-flight fan-out）| 活碼 coverage gap | 補兩個 latch 控制併發測試（成功共享 + 失敗傳播）|
| `NameTransformer.removePrefixes` — 100%，production 冇 caller | 唔符合「0%」刪除條件 | 保留，標記 designed-for-future（日後 config 支援 prefix list）|

結果：csms-core instruction coverage **83.9% (826/985) → 92.6% (907/980)**，0% method 清零，61+18 tests 全綠；`listPageRaw` 刪除後 plugin/csms-cli 編譯不變。

## 死碼覆核 — AWS 原版意圖對照（2026-12-24）

清理時刪咗嘅 production code 淨係一個：`CsmsSecretsListing.listPageRaw(String)`（原 docstring：「Raw SDK entries of one page, for callers that need fields we do not model」）。對照 AWS Secrets Manager credentials provider 原版（`ListSecretsOperation.java`，見 `research-aws-credentials-plugins.md` §2.4）佢嘅實際意圖同 HCS 對應：

| AWS 原版意圖 | HCS 對應 | 現狀 |
|---|---|---|
| raw `SecretListEntry` 係 listing 主資料路徑（AWS 直接消費 SDK entry）| HCS plugin 主 listing 走 tag API（`resource_instances/action`）— 因為 HCS ListSecrets 帶唔到 tags，而 tags 正正係 credential type 嘅來源 | 已由 `CsmsTagFilter` + `CsmsSecretSummary` 承接（F2/P1 蓋住）|
| raw field `entry.deletedDate()` 做 client-side deleted-secret 過濾（AWS ListSecrets 連 soft-deleted entries 都會返）| HCS 冇 deletedDate 概念；刪除/停用由 `state` 表達，`state` 已建模入 summary，factory 跳 non-ENABLED | **P1 #2/5/9/12 已蓋**（DISABLED → empty）|
| raw fields 開放畀未來 caller（create_time/kms_key_id/secret_type…）| public `listPage()` 本身回傳完整 `ListSecretsResponse`；`listPageRaw` 只係 `listPage(marker).getSecrets()` 一行糖衣，冇增加任何存取能力 | **F3 #7 新增**，直接鎖住呢條逃生門 |

**判定：維持刪除，唔加返。** AWS 嘅兩個實際用途（raw 主路徑、deletedDate 過濾）喺 HCS 已有等價承接；「raw fields 逃生門」亦冇因為刪 `listPageRaw` 而消失——重建佢只會重造一個「0% coverage + 冇 caller」嘅 method，正正係 cleanup 要清走嘅嘢。兩個承接點而家各有 test 鎖住：P1（state 過濾）、F3 #7（raw 存取），未來 cleanup pass 唔會再誤判。

另一個同批次被 flag 嘅 AWS 血統成員：`NameTransformer.removePrefixes`（AWS 原版用 ListSecrets `name` filter 做 path-prefix 選擇；HCS 冇 filter → 變成 client-side transformer）。佢有 100% coverage、唔符合「0% 先刪」規則，維持保留做 designed-for-future——config 層將嚟想支援 prefix list 陣直接接上。
