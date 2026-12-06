# 碧蓝档案 模型查看器 · Android 原生版

Blue Archive 学生模型浏览与动作互换工具，**原生 Android 应用**（Kotlin + OpenGL ES 3.0），
不是网页套壳：GLB 解析、骨骼蒙皮、动画采样、动作互换、着色与描边全部由本项目的原生渲染管线完成。

本项目是 [kotonbu/ba-motion-swap](https://github.com/kotonbu/ba-motion-swap)（网页版）的 Android 原生移植。
网页版源码仍保留在仓库根目录（`index.html` / `app.js` 等），本应用的工程在 [`android/`](android/)。

- **下载**：前往 [Releases](https://github.com/qwe123535/ba-motion-swap/releases) 下载 `app-release.apk`
- **当前版本**：2.3（versionCode 14）
- **系统要求**：Android 8.0（API 26）及以上，需要 OpenGL ES 3.0

## 功能

| 功能 | 说明 |
| --- | --- |
| 模型浏览 | 334 个学生 / NPC / 载具模型，内置图标、中文名、收藏与最近使用 |
| 原生渲染 | 自研 GLB 解析器 + GLES3 骨骼蒙皮（最多 4 骨影响/顶点）、形变目标（嘴型）、卡通着色、描边 |
| 动画播放 | 播放 / 暂停 / 拖动时间轴 / 变速 / 循环 / 逐帧步进 |
| 动作互换 | 任选一个模型作为「动作来源」，其动画按世界空间旋转逐帧转移到当前模型，身高按比例缩放 |
| 骨骼微调 | 选骨头拖滑块调姿态，可存成自定义动作 |
| 显示开关 | 光环 / 头饰 / 道具 / 嘴型动画 / 描边 / 卡通着色 |
| 360° 背景 | 从相册导入等距柱状全景图作为场景背景 |
| 主题 | 深色 / 浅色 / 跟随系统 |
| 导出 | PNG 静帧、GIF、APNG、WebM（VP9），支持透明背景与自定义尺寸 |
| 链接分组 | 多条链接归组、可合并/重命名/删除，勾选后才下载 |
| 自定义导入 | 本地多选导入模型 / 动作，或从 https 直链导入；支持 GLB / glTF / OBJ / STL / PLY |
| 互动场景 | 家具互动 249 个、胜利动作 19 组，多角色同台按时间轴播放 |
| 分享链接 | 复制 `bamotionswap://view?model=...&motion=...&anim=...` 深链 |
| 本地缓存 | 模型下载一次后缓存在本机，断点续传、3GB 上限自动 LRU 清理 |
| 诊断 | 崩溃与运行日志写入「下载/BA-MotionSwap/」，便于反馈问题 |

## 模型资源

模型从 [kotonbu/BlueArchiveModels](https://github.com/kotonbu/BlueArchiveModels) 拉取，
版本固定为 `models.json` 中记录的 commit（`bfd8d00e082f9b026d6736557b9ee68c70cb7a5d`），
文件通过 `raw.githubusercontent.com` 按需下载。

考虑到部分网络环境无法直连，下载时会依次尝试多个镜像（jsDelivr、ghproxy、gh-proxy、ghfast、
gitmirror、moeyy 等），任意一个成功即缓存到本地。

模型与素材版权归 Nexon Games / Yostar 所有，本项目仅用于浏览公开仓库中的文件。

## 使用说明

完整操作说明见 [docs/USAGE.md](docs/USAGE.md)。

## 构建

构建全部在 GitHub Actions 云端完成（`.github/workflows/android.yml`），不需要本地安装 Android SDK：

- 推送到 `main` 自动构建 Release APK，并发布到 `latest-build` 这个滚动 Release
- 构建失败时会把 Gradle 日志发布到 `build-log` Release，方便排查

本地构建（需要 JDK 17 + Android SDK）：

```sh
cd android
./gradlew :app:assembleRelease
```

APK 使用仓库内自带的签名密钥（`android/app/keystore/release.jks`）签名，因此后续版本可直接覆盖安装升级。

## 目录结构

```
android/            Android 原生应用工程
  app/src/main/java/com/qwe123535/bamotionswap/
    gltf/           GLB / glTF 2.0 解析
    engine/         场景图、骨骼、动画采样、模型装配
    render/         GLES3 渲染器、着色器、相机、离屏捕获
    swap/           动作互换（世界空间旋转转移）
    export/         GIF / APNG / WebM 编码器
    data/           模型清单、下载与缓存、设置
    ui/             Jetpack Compose 中文界面
index.html app.js   原网页版（保留）
models.json         模型清单（与网页版共用）
```

## 已知限制

- MX 着色器为近似实现：卡通分段 + 彩色描边 + 距离自适应描边宽度 + 发丝高光，未做网页版完整的 `MX_C-*` 多 pass。
- 动作互换时动作者的武器/道具会作为独立 actor 显示（已实现）。

## 贡献者

见 [CONTRIBUTORS.md](CONTRIBUTORS.md)。

## 许可

MIT，见 [LICENSE](LICENSE)。
