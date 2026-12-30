# 「多槌协同」智能空气鼓（AirDrum）

本项目为《「多槌协同」智能空气鼓》课程大作业完整代码仓库，涵盖 **基本要求（B1–B9）** 以及专项选题 **方向 A（空间架子鼓——8 鼓位零漂移识别）** 与 **方向 C（自研鼓 APP——双槌蓝牙管理与低延迟混音输出）**。

## 1. 仓库结构

```text
air_drum/
├── firmware/                 # ESP32-S3 MicroPython 鼓槌固件
│   ├── Mark-L/main.py        # 左手鼓槌（吊镲 0x17 / 高通 0x14 / 踩镲 0x12 / 军鼓 0x11）
│   └── Mark-R/main.py        # 右手鼓槌（中通 0x15 / 叮叮镲 0x18 / 底鼓 0x10 / 落地鼓 0x16）
├── android_app/              # Android 自研鼓 APP（Kotlin + Jetpack Compose + BLE + 低延迟音频合成）
├── scripts/
│   └── evaluate_b8.py        # B8 验收日志转换与 B2–B6 指标自动计算脚本
├── logs/                     # 实测串口日志与 B8 格式样例日志
├── docs/
│   ├── BLE_PROTOCOL.md       # BLE GATT 与 BLE-MIDI 双协议说明
│   ├── EXPERIMENTAL_REPORT.md# 实验报告与成员分工表
│   └── 创意空气鼓设计方案（第六组）.docx
└── README.md
```

## 2. 硬件接线与固件烧录（B9 可复现指南）

### 2.1 硬件清单与引脚接线（每根鼓槌 1 套）
- 主控：**ESP32-S3**（MicroPython 固件 `ESP32_GENERIC_S3-20260824-v1.29.0.bin`）
- 传感器：**MPU6050** 六轴 IMU（I2C 地址 `0x68`）
- 接线方式：
  - `MPU6050 SDA` → `ESP32-S3 GPIO 8`
  - `MPU6050 SCL` → `ESP32-S3 GPIO 9`
  - `VCC` → `3V3`
  - `GND` → `GND`

### 2.2 刷入 MicroPython 与烧录脚本
1. 安装烧录工具：
   ```bash
   pip install esptool mpremote
   ```
2. 若开发板尚未刷入 MicroPython 固件（如出厂固件），先擦除并刷入 `ESP32_GENERIC_S3-20260824-v1.29.0.bin`：
   ```bash
   python -m esptool --chip esp32s3 --port COM5 erase-flash
   python -m esptool --chip esp32s3 --port COM5 --baud 460800 write-flash -z 0x0 ESP32_GENERIC_S3-20260824-v1.29.0.bin
   ```
3. 分别烧录左右手鼓槌代码（假设左手接 `COM10`、右手接 `COM5`）：
   ```bash
   # 烧录左手鼓槌 Mark-L
   python -m mpremote connect COM10 fs cp firmware/Mark-L/main.py :main.py + reset

   # 烧录右手鼓槌 Mark-R
   python -m mpremote connect COM5 fs cp firmware/Mark-R/main.py :main.py + reset
   ```
4. 上电后保持鼓槌静止 1 秒完成陀螺仪零漂校准，串口输出 `BLE 广播中: Mark-L` / `Mark-R` 即进入待连接状态。

## 3. Android 自研鼓 APP（方向 C）

1. 使用 Android Studio 打开 `android_app/` 目录（JDK 17+，Android Gradle Plugin 8+）。
2. 连接 Android 平板或手机（开启蓝牙与定位权限），点击 **Run** 编译安装。
3. 打开 APP 后同时连接 **`Mark-L`** 与 **`Mark-R`**，即可实时展示双槌连接状态并进行 8 鼓混音演奏。

## 4. 验收指标自动计算（B8）

`scripts/evaluate_b8.py` 支持解析标准格式日志 `HIT,<槌编号>,<毫秒时间戳>,<velocity 0-127>,<音区/音色名>` 并计算 B2–B6 指标：

```bash
# 将 ESP32 串口日志转换为标准 B8 日志
python scripts/evaluate_b8.py --convert-serial logs/left_hit_log.txt Mark-L logs/left_b8_sample.log

# 自动计算 B2–B6 指标
python scripts/evaluate_b8.py \
  --b2 logs/b2.log --b2-stick Mark-L \
  --b3 logs/b3.log \
  --b4-light logs/b4_l.log --b4-mid logs/b4_m.log --b4-heavy logs/b4_h.log \
  --b5 logs/b5.log --b5-stick Mark-R \
  --b6 logs/b6.log
```

## 5. 小组成员与分工

| 成员 | 负责模块 | 工作量占比 |
| :--- | :--- | :---: |
| **王彬沣** | 系统总体架构、ESP32-S3 固件算法与实测标定、Android 端 BLE 与音频引擎核心开发、实验报告撰写 | **55%** |
| **韦程昱** | Android UI 界面与交互设计、双槌联调测试与数据采集 | **25%** |
| **樊敬渊** | 硬件焊接组装、B8 验收测试、文档整理与演示视频录制 | **20%** |
