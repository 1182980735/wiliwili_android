# wiliwili Android 0.52

## 版本

- versionName：**0.52**
- versionCode：**52**
- 基线：0.51（`25e3d96`）

---

## 一、转发动态的原配图不渲染

转发类动态的引用块里一直只有作者与文字，原动态的配图从来没有显示过。

数据层其实早就通了：`DynamicArticleCard.forwardImages` 从 `orig` 的
`opus.pics` / `draw.items` / `archive.cover` 正常解析，只是引用块仅绑定了
`forwardAuthor` 与 `forwardText`，从未把图片接上界面。

修复：

- `item_dynamic_article.xml` 引用块内新增 `ll_forward_images` 容器
- `DynamicArticleAdapter` 新增 `bindRowImages()`，最多 3 张等宽横排渲染
- 详情弹窗的转发配图由 `ImageUrl.original` 改为 `cover`：
  原图动辄数 MB（实测某条 3.4MB），解码失败会显示成黑块

---

## 二、发布说明脱敏

`RELEASE-0.48` 头部信息卡示例中的真实账号昵称替换为占位符 `test up name`，
GitHub 与 Gitee 上对应版本的 Release 说明同步替换。

---

## 验证

- `:app:testDebugUnitTest`、`:app:checkThemeTokens`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- MuMu 模拟器实测：PlayStation 转发「@异环」的卡片正常显示原动态配图

## 产物

| 类型 | 路径 | 体积 | SHA-256 |
|---|---|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | 34,052,250 B | f29ac984051383f265775c0d7bf2bbb247fb634d39278fcd0251954d11957842 |
| release | `app/build/outputs/apk/release/app-release.apk` | 22,904,195 B | c9621c8d4f002a33b4cd9499d2170b37c0fbfd178da36b548771256923c75876 |
