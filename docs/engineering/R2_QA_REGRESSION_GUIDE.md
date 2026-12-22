# v0.1.2 R2 独立回归补充指引

固定被测包：artifacts/TimePrice-v0.1.2-debug.apk；哈希/源码提交见 R2_APK_HASH.txt。仅针对本轮新增/修改行为补充建议，不替代独立测试自己的计划、报告或证据。

## 1. 自身前台不读取、不 OCR（真实设备重点）

建议在可正常授权 MediaProjection 的设备上，以全新安装或清除自有测试包数据后的状态开始：

1. 完成最低必填设置，保持应用首页在前台，按既有流程完成悬浮窗/通知/系统截屏同意。服务启动后仍停留在时价首页，保持至少 5 个识别间隔（例如 10 秒）。
2. 预期：服务/通知仍在运行，overlay_attached=true，但 active_price/active_minutes/active_product 为空，recognition_status 可保持 RUNNING，message 应说明“时价在前台，已暂停识别；打开购物或测试页面后自动开始”；悬浮卡显示“打开购物或测试页面后开始识别”。历史不得新增 12000、8、时价首页任何数字。可用 run-as 只读查看 shared_prefs 与 sqlite。
3. 将独立夹具场景 A（680）切到前台并保持：离开时价后应自动恢复扫描，两次一致确认后 active_price=680.0、active_product 应为“静音保温杯”（而非“到手价:”）；按当前工资设置核对工时。不得要求重新点开始或重新授权。
4. 切回时价首页/设置页/从通知打开应用：应立即清除旧 active_price/工时，悬浮卡回到等待其他页面文案，不再读取自身界面。再切回夹具应重新确认并恢复。通知、前台服务、投影会话保持有效。
5. 不授予“使用情况访问”时重复 1–4：自身保护必须仍有效，因为主机制是 Activity 生命周期；UsageStats 只作补充。授权 UsageStats 后也可重复，当前台包明确是 com.timeprice.app 时同样跳过。
6. 可选：手动静音/暂停时切回自身或切换应用、隐藏后显示卡片，检查不会绕过自身保护；暂停期间识别仍应保持暂停，恢复后按前台页面决定等待或扫描。

建议证据：时间戳、前台 Activity/包名、prefs、logcat 无自身价格确认、悬浮窗截图/UI 树。不要将工程师 JVM 的 OwnAppVisibilityTest 当作真机通过证据。

## 2. 场景 D 会员价并列

使用真实夹具场景 D（同屏活动价￥199、会员价￥168、原价￥299），保持页面稳定至少两个确认周期：

- 预期：两个当前价候选同权/近分，PriceParser 返回 UNCERTAIN，active_price 为空，悬浮卡“暂未识别到价格”，不出现 199 或 168 的错误工时，不写历史。原价299不参与竞争。
- 对照：场景 A 680仍正价；单独会员价168的受控夹具应可正价；原价+到手价仅应选到手价；活动价699单候选（含逗号包邮）仍为699。

## 3. 商品名清洗

- 夹具 A/C 等真实 OCR：价格正确，历史/active_product 应取“商品名称：静音保温杯”的“静音保温杯”，不能是“到手价:”“活动价：”“会员价：”等标签。
- 无可信商品名/只有标签、价格、货币或控件文字的页面：productName 为空，价格识别仍按各自规则工作；不得为填充字段猜测名称。
- 领域补充见 PriceParserRegressionR2Test 中 realFixtureOcrLayoutSelectsExplicitProductNameAndKeeps680、promoLabelsCurrencyFragmentsAndUiWordsNeverBecomeProductNames、explicitProductNameWinsOverNearerNoiseAndGenericTitleStillWorksWithoutLabel。

## 4. R2 解析边界快速复核

独立 QA RegressionProbeR2 原样复跑最终 clean 编译类结果为 80/80（工程师副本 R2_REGRESSION_PROBE_OUTPUT.txt）。可重点手算复核：

- 优惠了680元、优惠金额680元、减免680元、原价只需680元等不得为正价；优惠价/券后价/活动价/到手价仍正价。
- 到手价¥680, 运费¥12、活动价¥699, 包邮、¥680, 优惠券¥50 保留680/699/680；¥1,23、¥12,34元等仍拒绝；¥1,234.56保持合法。
- 独立测试仍应维护自己的源/预期/证据，工程师文件仅作定位线索。

## 5. 构建可追溯性复核

按 R2_REPRODUCIBILITY.txt 从提交 42613522dde7cbb1046667652d7f763a27b6aca6 的 git archive 在全新空目录 clean 构建；固定 JDK/SDK/Gradle/debug keystore 下预期得到与 artifacts/TimePrice-v0.1.2-debug.apk 相同的 57,055,987 字节和 SHA-256。不要从当前工作区增量 app/build 输出直接取包作为发布物。
