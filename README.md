# 权限与传感器全量探测器（Android）

把 Android 的**运行时权限、传感器、媒体库、文件系统、硬件能力**逐项实跑一遍的演示 App。
纯 Kotlin + 原生 View，**零第三方依赖**，用 GitHub Actions 一键打包。

当前版本：**v1.1**

## 功能清单

| 卡片 | 覆盖内容 |
|---|---|
| ① 权限中心 | 一次性申请全部运行时权限，三态显示：已授予 / 已拒绝 / 待申请 |
| ② 传感器全量扫描 | 枚举 `Sensor TYPE_ALL` 全部传感器（加速度、陀螺仪、磁场、光线、距离、气压、心率、计步等），逐个注册监听并实时刷新数值 |
| ③ 图片库 | MediaStore 查询图片数量，展示分辨率、大小、时间与缩略图 |
| ④ 视频库 | MediaStore 查询视频数量、时长、分辨率 |
| ⑤ 音乐库 | MediaStore 查询音乐数量、艺术家、时长 |
| ⑥ 文件夹与文件 | SAF 目录授权后列出子项；选文件后读取文本 |
| ⑦ 相机拍照 | 建 MediaStore 输出 URI，调系统相机拍照后回读显示 |
| ⑧ 麦克风录音 | MediaRecorder 录 4 秒 → MediaPlayer 回放 |
| ⑨ 定位 | 各 Provider 缓存位置 + 一次实时定位请求 |
| ⑩ 通讯录 | 读取前 10 条联系人（号码打码） |
| ⑪ 日历 | 读取最近事件 |
| ⑫ 通知 | 创建渠道并发测试通知 |
| ⑬ 设备与硬件 | 型号、系统版本、ABI、屏幕、内部存储占用、电池、运营商、SIM、15 项硬件特性、振动 |
| ⑭ 网络与蓝牙 | 传输类型、计费、IPv4/IPv6、接口名、蓝牙开关与名称 |

## v1.1 优化点

- **查询全部移出主线程**：新增 `Bg` 执行器，MediaStore 扫描、缩略图解码、目录枚举、联系人/日历读取都走后台线程，主线程只渲染。图库几千张也不会卡启动。
- **传感器刷新节流**：回调里只记录最新值 + 打脏标记，统一按 150ms 批量刷新，避免 30+ 传感器每次回调都触发 `setText` 布局风暴。
- **权限指纹机制**：记住上次授权状态，只有真正变化时才重新扫描；不再每次权限回调就重刷全部 14 张卡片。
- **三态权限显示**：用 SharedPreferences 记录「是否弹过申请框」，区分「待申请」与「已拒绝」，修掉首次进入全标「已拒绝」的误导。
- **修 Android 7~9 相机拍照失败**：该区间保存照片仍需 `WRITE_EXTERNAL_STORAGE`，现在会按 SDK 版本补进运行时申请列表并前置检查。
- **目录计数修正**：全量统计子目录/文件数量，只对展示做 60 条截断，不再把「前 60 项」的数字当作总数。
- **应用图标**：矢量图标（放大镜 + 权限点），状态栏/导航栏与界面同色。
- **启动即渲染**：卡片结构一次性构建，各面板按需异步填充。

## 版本适配

- `minSdk 24` / `targetSdk 35` / `compileSdk 35`
- Android 13+ 使用 `READ_MEDIA_IMAGES/VIDEO/AUDIO` 细分媒体权限
- Android 6~12 回退到 `READ_EXTERNAL_STORAGE`，Android 7~9 额外补 `WRITE_EXTERNAL_STORAGE`
- `BODY_SENSORS` 用于心率类传感器，`ACTIVITY_RECOGNITION` 用于计步类
- Android 12+ 蓝牙使用 `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`

## 构建

### GitHub Actions（推荐）
推送到 `main` 或在 Actions 页面手动 `Run workflow`，完成后在 **Artifacts** 下载 `permission-probe-debug`。

### 本地
用 Android Studio 打开根目录即可（首次会自动生成 Gradle Wrapper），或：

```bash
gradle :app:assembleDebug
```

## 说明

- 首次进入请先点「申请全部权限」，再逐项体验；卡片会随权限状态自动更新。
- 全部使用系统公开 API，不上传数据、无第三方 SDK、无广告 ID 采集。
- 「读文件夹」走 SAF，因此不需要存储权限，也不受 Android 11 分区存储限制。
