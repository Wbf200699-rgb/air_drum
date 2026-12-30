import bluetooth
import struct
import time
import math
from machine import Pin, I2C
from micropython import const

# ==========================================
# 1. 硬件引脚与参数配置（左手鼓槌 Mark-L）
# ==========================================
DEVICE_NAME = "Mark-L"

I2C_SDA_PIN = 8
I2C_SCL_PIN = 9
MPU6050_ADDR = 0x68         # AD0 悬空或接地时默认地址为 0x68

# 采样与动作检测参数
DT = 0.005                  # 采样周期 (s)
SAMPLE_PERIOD_US = 5000     # 200Hz -> 5ms
COMP_ALPHA = 0.96           # 互补滤波陀螺仪权重
ALPHA = 0.985               # 一阶低通滤波重力估计系数
GYRO_DEADZONE = 1.2         # 陀螺仪静止死区 (°/s)，抑制漂移
CALIB_SAMPLES = 200         # 开机静止 1 秒零漂校准采样数 (200 * 5ms = 1s)
YAW_LIMIT_DEG = 75.0        # 偏航角限幅，防止长时间演奏积分发散

MOTION_GATE = 0.45          # 运动门限 (g)
HIT_THRESHOLD = 1.8         # 敲击触发最小峰值 (g)，过滤抬手预备动作
MED_THRESHOLD = 2.8         # 中敲阈值 (g)
STRONG_THRESHOLD = 5.0      # 重敲阈值 (g)
CONFIRM_WINDOW_MS = 12      # 峰值确认窗口 (ms)
COOLDOWN_MS = 240           # 冷却防连击时间 (ms)，防止回弹连击

# 空间 4 象限划分阈值 (°)：基于 Pitch + Roll（重力向量解算，1分钟零漂移）
PITCH_SPLIT_DEG = 10.0      # 上/下分界俯仰角（上区>=+42°, 下区<=+1.6°）
ROLL_UP_SPLIT_DEG = 5.5     # 上区左/右分界滚转角（左上<=+5.5°, 右上>+5.5°）
ROLL_DN_SPLIT_DEG = -10.0   # 下区左/右分界滚转角（左下>=-10°, 右下<-10°）

# 鼓件 ID 定义（对应 APP 端 8 鼓协议）
DRUM_KICK        = 0x10     # 底鼓 / 中国大鼓
DRUM_SNARE       = 0x11     # 小军鼓 / 小堂鼓
DRUM_CLOSED_HH   = 0x12     # 踩镲 / 鼓边
DRUM_OPEN_HH     = 0x13     # 开踩镲 / 小铜镲
DRUM_HIGH_TOM    = 0x14     # 高通鼓
DRUM_MID_TOM     = 0x15     # 中通鼓
DRUM_FLOOR_TOM   = 0x16     # 落地通鼓 / 木鱼
DRUM_CRASH       = 0x17     # 吊镲 / 大镲
DRUM_RIDE        = 0x18     # 叮叮镲 / 大锣

DRUM_NAMES = {
    DRUM_KICK: "底鼓/中国大鼓",
    DRUM_SNARE: "小军鼓/小堂鼓",
    DRUM_CLOSED_HH: "踩镲/鼓边",
    DRUM_OPEN_HH: "开踩镲/小铜镲",
    DRUM_HIGH_TOM: "高通鼓",
    DRUM_MID_TOM: "中通鼓",
    DRUM_FLOOR_TOM: "落地通鼓/木鱼",
    DRUM_CRASH: "吊镲/大镲",
    DRUM_RIDE: "叮叮镲/大锣",
}

# ==========================================
# 2. MPU6050 六轴驱动（200Hz, ±16g, ±2000°/s）
# ==========================================
class MPU6050:
    PWR_MGMT_1   = 0x6B
    SMPLRT_DIV   = 0x19
    CONFIG       = 0x1A
    GYRO_CONFIG  = 0x1B
    ACCEL_CONFIG = 0x1C
    ACCEL_XOUT_H = 0x3B
    WHO_AM_I     = 0x75

    def __init__(self, i2c, addr=MPU6050_ADDR):
        self.i2c = i2c
        self.addr = addr
        self.buf14 = bytearray(14)
        self.gyro_bias = [0.0, 0.0, 0.0]
        self._init_sensor()

    def _init_sensor(self):
        self.i2c.writeto_mem(self.addr, self.PWR_MGMT_1, bytes([0x00]))
        time.sleep_ms(50)

        who = self.i2c.readfrom_mem(self.addr, self.WHO_AM_I, 1)[0]
        print("MPU6050 初始化成功! WHO_AM_I = 0x{:02X}".format(who))

        self.i2c.writeto_mem(self.addr, self.CONFIG, bytes([0x03]))
        self.i2c.writeto_mem(self.addr, self.SMPLRT_DIV, bytes([0x04]))
        self.i2c.writeto_mem(self.addr, self.GYRO_CONFIG, bytes([0x18]))
        self.i2c.writeto_mem(self.addr, self.ACCEL_CONFIG, bytes([0x18]))

    def read_6axis_raw(self):
        """读取原始物理量（未扣零漂）"""
        self.i2c.readfrom_mem_into(self.addr, self.ACCEL_XOUT_H, self.buf14)
        ax_r, ay_r, az_r, _, gx_r, gy_r, gz_r = struct.unpack('>hhhhhhh', self.buf14)
        return (
            ax_r / 2048.0,
            ay_r / 2048.0,
            az_r / 2048.0,
            gx_r / 16.4,
            gy_r / 16.4,
            gz_r / 16.4,
        )

    def read_6axis(self):
        """同步读取三轴加速度(g)与三轴角速度(°/s，已扣除零漂)"""
        ax, ay, az, gx_raw, gy_raw, gz_raw = self.read_6axis_raw()
        return (
            ax, ay, az,
            gx_raw - self.gyro_bias[0],
            gy_raw - self.gyro_bias[1],
            gz_raw - self.gyro_bias[2],
            gx_raw, gy_raw, gz_raw,
        )

    def calibrate_gyro(self, samples=CALIB_SAMPLES):
        """开机静止 1 秒自动采集陀螺仪零漂"""
        print("请保持鼓槌静止 1 秒，正在校准陀螺仪零漂...")
        sx = sy = sz = 0.0
        for _ in range(samples):
            _, _, _, gx_r, gy_r, gz_r = self.read_6axis_raw()
            sx += gx_r
            sy += gy_r
            sz += gz_r
            time.sleep_ms(5)
        self.gyro_bias = [sx / samples, sy / samples, sz / samples]
        print("陀螺仪零漂校准完成: ({:.2f}, {:.2f}, {:.2f}) °/s".format(
            self.gyro_bias[0], self.gyro_bias[1], self.gyro_bias[2]
        ))

# ==========================================
# 3. BLE GATT 服务
# ==========================================
_IRQ_CENTRAL_CONNECT    = const(1)
_IRQ_CENTRAL_DISCONNECT = const(2)
_IRQ_GATTS_WRITE        = const(3)

_DRUM_SERVICE_UUID = bluetooth.UUID("12345678-1234-5678-1234-56789abcdef0")
_DRUM_EVENT_UUID   = bluetooth.UUID("12345678-1234-5678-1234-56789abcdef1")
_BAT_LEVEL_UUID    = bluetooth.UUID("12345678-1234-5678-1234-56789abcdef2")
_CONFIG_UUID       = bluetooth.UUID("12345678-1234-5678-1234-56789abcdef3")

_DRUM_SERVICE = (
    _DRUM_SERVICE_UUID,
    (
        (_DRUM_EVENT_UUID, bluetooth.FLAG_NOTIFY),
        (_BAT_LEVEL_UUID,  bluetooth.FLAG_READ | bluetooth.FLAG_NOTIFY),
        (_CONFIG_UUID,     bluetooth.FLAG_WRITE),
    ),
)

class AirDrumBLE:
    def __init__(self, name=DEVICE_NAME):
        self._ble = bluetooth.BLE()
        self._ble.active(True)
        self._ble.config(gap_name=name)
        self._ble.irq(self._irq)
        ((self._handle_event, self._handle_bat, self._handle_cfg),) = (
            self._ble.gatts_register_services((_DRUM_SERVICE,))
        )
        self._connections = set()
        self._seq_num = 0
        self._sensitivity_scale = 1.0
        self._payload = self._build_adv_payload(name)
        self._advertise()

    def _build_adv_payload(self, name):
        payload = bytearray()
        payload += struct.pack("BBB", 2, 0x01, 0x06)
        name_bytes = name.encode()
        payload += struct.pack("BB", len(name_bytes) + 1, 0x09) + name_bytes
        return payload

    def _advertise(self, interval_us=100000):
        print("BLE 广播中:", DEVICE_NAME)
        self._ble.gap_advertise(interval_us, adv_data=self._payload)

    def _irq(self, event, data):
        if event == _IRQ_CENTRAL_CONNECT:
            conn_handle, _, _ = data
            self._connections.add(conn_handle)
            print("BLE 已连接!")
        elif event == _IRQ_CENTRAL_DISCONNECT:
            conn_handle, _, _ = data
            self._connections.discard(conn_handle)
            print("BLE 已断开，重新广播...")
            self._advertise()
        elif event == _IRQ_GATTS_WRITE:
            conn_handle, value_handle = data
            if value_handle == self._handle_cfg:
                cfg_data = self._ble.gatts_read(self._handle_cfg)
                if len(cfg_data) >= 1:
                    level = cfg_data[0]
                    if level == 1:
                        self._sensitivity_scale = 1.25
                    elif level == 3:
                        self._sensitivity_scale = 0.75
                    else:
                        self._sensitivity_scale = 1.0
                    print("收到 APP 灵敏度设置:", level)

    def send_drum_event(self, drum_id, intensity, peak_g):
        """发送 6 字节敲击事件数据包"""
        peak_mg = min(65535, int(peak_g * 1000))
        packet = struct.pack('<BBBHB', 0x01, drum_id, intensity, peak_mg, self._seq_num)
        self._seq_num = (self._seq_num + 1) & 0xFF

        for conn_handle in self._connections:
            try:
                self._ble.gatts_notify(conn_handle, self._handle_event, packet)
            except Exception as e:
                print("BLE 发送失败:", e)

# ==========================================
# 4. 左手 4 象限鼓面判定（基于无漂移的 Pitch + Roll）
# ==========================================
def classify_drum(pitch, roll):
    """左手鼓槌控制左侧 4 个鼓：左上吊镲、右上高通鼓、左下踩镲、右下小军鼓"""
    if pitch > PITCH_SPLIT_DEG:
        return DRUM_CRASH if roll <= ROLL_UP_SPLIT_DEG else DRUM_HIGH_TOM
    else:
        return DRUM_SNARE if roll >= ROLL_DN_SPLIT_DEG else DRUM_CLOSED_HH

def accel_angles(ax, ay, az):
    """由三轴加速度计算俯仰角 Pitch 与滚转角 Roll (°)"""
    pitch = math.degrees(math.atan2(-ax, math.sqrt(ay * ay + az * az)))
    roll = math.degrees(math.atan2(ay, math.sqrt(ax * ax + az * az)))
    return pitch, roll

# ==========================================
# 5. 主程序：六轴融合 + 在线零漂补偿 + 象限切鼓
# ==========================================
def main():
    i2c = I2C(0, scl=Pin(I2C_SCL_PIN), sda=Pin(I2C_SDA_PIN), freq=400000)

    devices = i2c.scan()
    if MPU6050_ADDR not in devices:
        print("错误: 未扫描到 MPU6050，当前 I2C 设备:", [hex(d) for d in devices])
        print("请检查 SDA(GPIO8)、SCL(GPIO9)、3V3 和 GND 接线！")
        return

    sensor = MPU6050(i2c)
    sensor.calibrate_gyro()

    ble = AirDrumBLE(DEVICE_NAME)

    print("等待蓝牙连接...")
    while not ble._connections:
        time.sleep_ms(100)

    ax, ay, az, _, _, _, _, _, _ = sensor.read_6axis()
    grav_x, grav_y, grav_z = ax, ay, az
    pitch, roll = accel_angles(ax, ay, az)
    yaw = 0.0

    # 状态机：0=IDLE, 1=CANDIDATE, 2=COOLDOWN
    state = 0
    peak_mag = 0.0
    onset_pitch = pitch
    peak_pitch = pitch
    peak_roll = roll
    peak_yaw = yaw
    state_start_ms = 0
    still_count = 0

    print("蓝牙已就绪，左手 4 鼓模式已启动（左上吊镲 / 右上高通 / 左下踩镲 / 右下军鼓）！")

    while True:
        if not ble._connections:
            print("等待蓝牙重新连接...")
            while not ble._connections:
                time.sleep_ms(100)
            ax, ay, az, _, _, _, _, _, _ = sensor.read_6axis()
            grav_x, grav_y, grav_z = ax, ay, az
            pitch, roll = accel_angles(ax, ay, az)
            yaw = 0.0
            state = 0
            peak_mag = 0.0
            still_count = 0
            print("蓝牙已重连，基准姿态已重置。")

        loop_start_us = time.ticks_us()
        now_ms = time.ticks_ms()

        # 1. 同步读取六轴数据
        ax, ay, az, gx, gy, gz, gx_raw, gy_raw, gz_raw = sensor.read_6axis()

        # 2. 互补滤波解算 Pitch / Roll（仅在接近 1g 时融合加速度，避免冲击干扰）
        pitch_pred = pitch + gy * DT
        roll_pred = roll + gx * DT
        acc_norm = math.sqrt(ax * ax + ay * ay + az * az)
        if 0.75 < acc_norm < 1.25:
            acc_pitch, acc_roll = accel_angles(ax, ay, az)
            pitch = COMP_ALPHA * pitch_pred + (1.0 - COMP_ALPHA) * acc_pitch
            roll = COMP_ALPHA * roll_pred + (1.0 - COMP_ALPHA) * acc_roll
        else:
            pitch = pitch_pred
            roll = roll_pred

        # 3. 投影到世界垂直轴计算偏航角速度，消除倾斜挥动引起的交叉耦合漂移
        pr = math.radians(pitch)
        rr = math.radians(roll)
        sp, cp = math.sin(pr), math.cos(pr)
        sr, cr = math.sin(rr), math.cos(rr)
        yaw_rate = (-sp) * gx + (cp * sr) * gy + (cp * cr) * gz
        if abs(yaw_rate) > GYRO_DEADZONE:
            yaw += yaw_rate * DT
            if yaw > YAW_LIMIT_DEG:
                yaw = YAW_LIMIT_DEG
            elif yaw < -YAW_LIMIT_DEG:
                yaw = -YAW_LIMIT_DEG

        # 4. 一阶低通滤波估计重力，计算动态加速度模长
        grav_x = ALPHA * grav_x + (1.0 - ALPHA) * ax
        grav_y = ALPHA * grav_y + (1.0 - ALPHA) * ay
        grav_z = ALPHA * grav_z + (1.0 - ALPHA) * az

        dx = ax - grav_x
        dy = ay - grav_y
        dz = az - grav_z
        mag = math.sqrt(dx * dx + dy * dy + dz * dz)

        # 5. 静止在线零漂跟踪 (ZUPT)：连续静止 >100ms 时慢速更新陀螺仪零漂，保证 1 分钟不飘
        if mag < 0.12 and abs(gx) < 4.0 and abs(gy) < 4.0 and abs(gz) < 4.0:
            still_count += 1
            if still_count > 20:
                sensor.gyro_bias[0] = 0.99 * sensor.gyro_bias[0] + 0.01 * gx_raw
                sensor.gyro_bias[1] = 0.99 * sensor.gyro_bias[1] + 0.01 * gy_raw
                sensor.gyro_bias[2] = 0.99 * sensor.gyro_bias[2] + 0.01 * gz_raw
        else:
            still_count = 0

        scale = ble._sensitivity_scale
        hit_th = HIT_THRESHOLD * scale

        # 6. 急停事件状态机（锁存峰值时刻的姿态，并过滤向上抬手动作）
        if state == 0:  # IDLE
            if mag > MOTION_GATE:
                state = 1
                peak_mag = mag
                onset_pitch = pitch
                peak_pitch = pitch
                peak_roll = roll
                peak_yaw = yaw
                state_start_ms = now_ms

        elif state == 1:  # CANDIDATE
            if mag > peak_mag:
                peak_mag = mag
                peak_pitch = pitch
                peak_roll = roll
                peak_yaw = yaw

            if time.ticks_diff(now_ms, state_start_ms) >= CONFIRM_WINDOW_MS:
                if peak_mag >= hit_th and (peak_pitch - onset_pitch) < 8.0:
                    if peak_mag >= STRONG_THRESHOLD * scale:
                        intensity = 3
                    elif peak_mag >= MED_THRESHOLD * scale:
                        intensity = 2
                    else:
                        intensity = 1

                    drum_id = classify_drum(peak_pitch, peak_roll)
                    ble.send_drum_event(drum_id, intensity, peak_mag)
                    print("敲击 [{}] (0x{:02X}) | 力度: {}, 峰值: {:.2f}g | P:{:.1f} R:{:.1f} Y:{:.1f}".format(
                        DRUM_NAMES.get(drum_id, "未知"), drum_id, intensity, peak_mag, peak_pitch, peak_roll, peak_yaw
                    ))
                    state = 2
                    state_start_ms = now_ms
                else:
                    state = 0

        elif state == 2:  # COOLDOWN
            if time.ticks_diff(now_ms, state_start_ms) >= COOLDOWN_MS:
                state = 0

        # 7. 维持 200Hz (5ms) 采样周期
        elapsed_us = time.ticks_diff(time.ticks_us(), loop_start_us)
        remain_us = SAMPLE_PERIOD_US - elapsed_us
        if remain_us > 1500:
            time.sleep_ms((remain_us - 500) // 1000)
            elapsed_us = time.ticks_diff(time.ticks_us(), loop_start_us)
            remain_us = SAMPLE_PERIOD_US - elapsed_us
        if remain_us > 0:
            time.sleep_us(remain_us)

if __name__ == "__main__":
    main()
