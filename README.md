# 权限与传感器全量探测器（Android）

一个把 Android 各类**运行时权限、传感器、媒体库、文件系统、硬件能力**都实际跑一遍的演示 App。
纯 Kotlin + 原生 View 代码构建，**零第三方依赖**，方便用 GitHub Actions 一键打包。

## 功能清单

| 卡片 | 覆盖内容 |
|---|---|
| ① 权限中心 | 一次性申请全部运行时权限，逐条显示已授予 / 未授予 / 已拒绝 |
| ② 传感器全量扫描 | 枚举 `Sensor TYPE_ALL` 全部传感器（加速度、陀螺仪、磁场、光线、距离、气压、心率、计步等），逐个注册监听并实时刷新数值 |
| ③ 图片库 | MediaStore 查询图片数量，展示分辨率、大小、时间与缩略图 |
| ④ 视频库 | MediaStore 查询视频数量、时长、分辨率 |
| ⑤ 音乐库 | MediaStore 查询音乐数量、艺术家、时长 |
| ⑥ 文件夹与文件 | SAF 目录授权后列出子项；选文件后读取文本内容 |
| ⑦ 相机拍照 | 用 MediaStore 建输出 URI，调系统相机拍照后回读并显示 |
| ⑧ 麦克风录音 | MediaRecorder 录 4 秒 → MediaPlayer 回放 |
| ⑨ 定位 | 各 Provider 缓存位置 + 一次实时定位请求 |
| ⑩ 通讯录 | 读取前 10 条联系人（号码打码显示） |
| ⑪ 日历 | 读取最近的事件 |
| ⑫ 通知 | 创建渠道并发一条测试通知 |
| ⑬ 设备与硬件 | 型号、系统版本、ABI、屏幕、电池、运营商、SIM 状态、硬件特性检测、振动 |
| ⑭ 网络与蓝牙 | 传输类型、计费状态、IPv4/IPv6、接口名、蓝牙开关与名称 |

## 版本适配

- `minSdk 24` / `targetSdk 35` / `compileSdk 35`
- Android 13+ 使用 `READ_MEDIA_IMAGES/VIDEO/AUDIO` 细分媒体权限
- Android 12 及以下自动回退到 `READ_EXTERNAL_STORAGE`
- `BODY_SENSORS` 用于心率类传感器，`ACTIVITY_RECOGNITION` 用于计步类
- Android 12+ 蓝牙使用 `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`

## 构建

### GitHub Actions（推荐）
推送到 `main` 或在 Actions 页面手动 `Run workflow`，构建完成后在 **Artifacts** 下载 `permission-probe-debug`。

### 本地
用 Android Studio 打开根目录即可（首次会自动生成 Gradle Wrapper），或命令行：

```bash
gradle :app:assembleDebug
```

## 说明

- 首次进入请先点「申请全部权限」，再往下逐项体验；部分卡片会随权限状态自动刷新。
- 所有探测均使用系统公开 API，不上传任何数据、不申请网络写权限、无第三方 SDK。
- 「读文件夹」用的是 SAF，因此**不需要**存储权限，Android 11 的分区存储限制也不受影响。
