# 交接说明：战簿 UI 三图列表布局改造

日期：2026-11-19
工作目录：E:/projects/coc-tool-next
用途：本轮上下文接近上限且压缩异常，先停止开发；新会话按本说明继续。

## 当前结论

三处列表布局改造的代码已经写完，最后一次编译、单元测试、assembleDebug 均通过。
尚未完成的是 MuMu 实机截图验收，以及设计规范 v3.2 的文档同步。

## 用户本轮需求

「统计-战报情况」列表按图1重做；「统计-成员数据」按图2重做；「战报详情页」成员列表按图3重做。

- 图1：顶行「01 120 星」左、日期右；下方四等宽列：三星次数、使用进攻、三星率、进攻率；标签和数字左对齐，不显示战报名。
- 图2：表头「昵称」左、「职位」右；下方三等宽列：出刀/参战、场均星、三星率。
- 图3：表头「序号 昵称」左、「职位」右；左侧竖排两刀：第一次进攻 100% 和关系箭头、第二次进攻 100% 和关系箭头；右侧大号总星数加一颗星。

## 已完成代码

### 1. 统计-战报情况

文件：app/src/main/java/com/cocwar/next/feature/stats/StatsOverviewView.kt

- 整体重写。
- 保留 Hero 卡。
- OverviewEventRow 顶行：编号 + totalStars + 单颗 StarRating(maxStars=1) + 日期。
- 下方四个 StatsMetricCell 等宽左对齐：三星次数、使用进攻、三星率、进攻率。
- 不显示战报名；整行 clickable，带 onClickLabel。

### 2. 统计-成员数据

文件：app/src/main/java/com/cocwar/next/feature/stats/StatsMembersView.kt

- 整体重写。
- 签名改为 StatsMembersView(data: MemberDataView)，删除 eventCount。
- app/src/main/java/com/cocwar/next/feature/stats/StatsScreen.kt 已删除 eventCount 传参。
- 新增 MemberListHeader：昵称在左、职位在右，下接 SectionDivider。
- MemberRow：姓名和职位一行，下方三格等宽指标：出刀/参战、场均星、三星率。
- 未参战不再显示胶囊，三格值显示「—」。

### 3. 统计指标格

文件：app/src/main/java/com/cocwar/next/feature/stats/StatsMetricCell.kt

- 改为左对齐。
- 标签 bodySmall / textSecondary，值 CocWarNumericStyles.title / textPrimary。
- 保留「标签：值」的无障碍语义。

### 4. 战报详情-成员表

文件：app/src/main/java/com/cocwar/next/feature/eventdetail/EventDetailMemberTable.kt

- 表头改为：序号 + 昵称 + 职位。
- 成员行第一行：序号 + 昵称（可带待确认标记）+ 职位，整行可点击成员操作。
- 第二块：左侧两刀竖排，右侧大号总星数 + 单颗星。
- 新增 AttackLine：第一次进攻 / 第二次进攻 / 第 N 次进攻，摧毁率 + 关系箭头；48dp 点击区；空刀显示「空刀」。
- 注意：文件第 20 行 import 曾损坏为 contentDescriptionimport ... semantics，已修复成两行；当前文件头部已验证正常。

### 5. Token 与文案

- app/src/main/java/com/cocwar/next/core/ui/theme/Dimens.kt 新增 attackLabelWidth = 72.dp、attackPercentWidth = 48.dp。
- strings_stats.xml 新增：stats_members_attacked_participated、stats_members_column_name、stats_members_column_role、stats_overview_open_event_detail。
- strings_eventdetail.xml 新增/修改：eventdetail_column_rank=序号、eventdetail_column_name=昵称、eventdetail_column_role=职位、eventdetail_attack_first/second/order、eventdetail_member_no_attacks、eventdetail_member_stars_content_description；旧 eventdetail_column_stars 已删除。

### 6. 测试

文件：app/src/test/java/com/cocwar/next/feature/stats/StatsContentTest.kt

- 总览断言从「第 1 场 / 第 2 场」改为「01 / 02」。
- 成员数据断言从「未参战」chip 改为 onNodeWithContentDescription(「出刀/参战：—」)。

## 验证结果

- :app:testDebugUnitTest 最后一次 BUILD SUCCESSFUL in 58s（1334 tests，1 skipped）。
- :app:assembleDebug BUILD SUCCESSFUL in 21s。
- APK：app/build/outputs/apk/debug/app-debug.apk。
- 未完成：MuMu 安装最新 APK 失败，报 device not found；此前 ADB 地址 192.168.76.210:5555 可用，最后掉线。
- 尚未取得三处新布局的实机截图。

## 新会话继续顺序

1. 确认代码仍绿：运行 :app:compileDebugKotlin 与 :app:testDebugUnitTest。
2. 重连 MuMu：检查 MuMu 是否运行；管理工具 E:/app/MuMuPlayer/nx_main/MuMuManager.exe；先看 info -v 0；桥接地址一般用 192.168.76.210:5555，若 IP 变化以 MuMu 面板「MuMu 出口 IP」为准。
3. 安装 APK：adb -s 地址 install -r app/build/outputs/apk/debug/app-debug.apk。
4. 截图三页验收：统计总览、统计成员数据、战报详情成员；重点看 320dp 和 200% 字号是否溢出。
5. 微调重点：AttackLine 的 72dp 标签列、右侧星数与两刀垂直居中、四列在窄屏是否过挤。
6. 更新规范到 v3.2：UI-DESIGN-SPEC 的统计总览、统计成员、详情成员表；同步 UI-优化方案 记录。
7. 最终跑 :app:testDebugUnitTest :app:assembleDebug。

## 重要约束

- 工作区原本有大量未提交改动，包含 cloud/OCR 文件删除和既有 UI 改造，不要回退。
- 不新增依赖；UI 只用 token；feature 不得硬编码颜色、字号、圆角；单文件不超过 400 行。
- 设计方向：暖砂 #F4F3EE、白卡 #FFFFFF、墨玉 #0E6B5B；深色 #0D100E 与浅玉 #6FD6C0。
- 主按钮已是 secondary/onSecondary；顶栏底栏与页面底同色；战报列表独立圆角白卡。
- 现有设计文档：docs/UI-DESIGN-SPEC.md v3.1、docs/UI-优化方案-v3.0-暖砂墨玉.md、docs/设计规范-索引.md。
