#!/usr/bin/env python3
"""
「多槌协同」智能空气鼓 B8 验收指标自动计算脚本
支持解析标准 B8 日志格式:
    HIT,<槌编号>,<毫秒时间戳>,<velocity 0-127>,<音区/音色名>
自动计算统一测试协议规定的 B2 / B3 / B4 / B5 / B6 指标，并支持从串口日志转换。
"""

import argparse
import re
from dataclasses import dataclass
from typing import List, Tuple


@dataclass
class HitRecord:
    stick_id: str
    ts_ms: int
    velocity: int
    drum_name: str


def parse_hit_log(path: str) -> List[HitRecord]:
    records: List[HitRecord] = []
    with open(path, "r", encoding="utf-8") as f:
        for raw in f:
            line = raw.strip()
            if not line.startswith("HIT,"):
                continue
            parts = [p.strip() for p in line.split(",")]
            if len(parts) < 5:
                continue
            records.append(
                HitRecord(
                    stick_id=parts[1],
                    ts_ms=int(parts[2]),
                    velocity=int(parts[3]),
                    drum_name=parts[4],
                )
            )
    records.sort(key=lambda r: r.ts_ms)
    return records


def convert_serial_log_to_b8(serial_path: str, stick_id: str, out_path: str) -> List[HitRecord]:
    """将 ESP32 串口日志 ([+ 12.3s] 敲击 [吊镲/大镲] (0x17) | 力度: 2, 峰值: 3.17g | ...) 转为标准 B8 日志"""
    pat = re.compile(
        r"\[\+\s*([\d.]+)s\]\s*敲击\s*\[([^\]]+)\].*?力度:\s*(\d+),\s*峰值:\s*([\d.]+)g"
    )
    records: List[HitRecord] = []
    with open(serial_path, "r", encoding="utf-8") as f:
        for line in f:
            m = pat.search(line)
            if not m:
                continue
            ts_ms = int(round(float(m.group(1)) * 1000))
            drum_name = m.group(2)
            peak_g = float(m.group(4))
            velocity = max(1, min(127, int(round(peak_g / 8.0 * 127))))
            records.append(HitRecord(stick_id, ts_ms, velocity, drum_name))

    with open(out_path, "w", encoding="utf-8") as out:
        for r in records:
            out.write(f"HIT,{r.stick_id},{r.ts_ms},{r.velocity},{r.drum_name}\n")
    return records


def eval_b2_detection_rate(records: List[HitRecord], stick_id: str, total_beats: int = 50) -> Tuple[float, int, int]:
    """B2 敲击检出率：60 BPM (1000ms 节拍)，漏击按 round(Δt/1000)-1 累加，Δt<300ms 记重复触发"""
    hits = [r for r in records if r.stick_id == stick_id]
    missed = 0
    repeats = 0
    for i in range(1, len(hits)):
        dt = hits[i].ts_ms - hits[i - 1].ts_ms
        if dt < 300:
            repeats += 1
        elif dt >= 1500:
            missed += max(1, round(dt / 1000.0) - 1)
    rate = max(0.0, (total_beats - missed) / total_beats)
    return rate, missed, repeats


def eval_b3_false_triggers(records: List[HitRecord]) -> int:
    """B3 误触发：60 秒无敲击意图日志中每一行 HIT 都算误触发"""
    return len(records)


def eval_b4_velocity_mean(records: List[HitRecord]) -> float:
    """B4 力度分级：返回该档位日志的 velocity 均值"""
    if not records:
        return 0.0
    return sum(r.velocity for r in records) / len(records)


def eval_b5_roll_speed(records: List[HitRecord], stick_id: str) -> float:
    """B5 滚奏最高速度：速度 = (N - 1) / (t_末 - t_首) * 1000"""
    hits = [r for r in records if r.stick_id == stick_id]
    if len(hits) < 2:
        return 0.0
    span_ms = hits[-1].ts_ms - hits[0].ts_ms
    if span_ms <= 0:
        return 0.0
    return (len(hits) - 1) / span_ms * 1000.0


def eval_b6_dual_sync(records: List[HitRecord], window_ms: int = 50) -> int:
    """B6 双槌同步敲击：按时间排序，不同槌编号且时间差 <= 50ms 配成一对（每行只配一次）"""
    ordered = sorted(records, key=lambda r: r.ts_ms)
    used = [False] * len(ordered)
    pairs = 0
    for i in range(len(ordered)):
        if used[i]:
            continue
        for j in range(i + 1, len(ordered)):
            if used[j]:
                continue
            if ordered[j].ts_ms - ordered[i].ts_ms > window_ms:
                break
            if ordered[j].stick_id != ordered[i].stick_id:
                used[i] = True
                used[j] = True
                pairs += 1
                break
    return pairs


def main():
    parser = argparse.ArgumentParser(description="AirDrum B8 验收指标自动计算工具")
    parser.add_argument("--b2", help="B2 60BPM 敲击日志路径")
    parser.add_argument("--b2-stick", default="Mark-L", help="B2 被测槌编号")
    parser.add_argument("--b2-total", type=int, default=50, help="B2 总节拍数 (默认 50)")
    parser.add_argument("--b3", help="B3 60秒静止/干扰无敲击日志路径")
    parser.add_argument("--b4-light", help="B4 轻敲日志路径")
    parser.add_argument("--b4-mid", help="B4 中敲日志路径")
    parser.add_argument("--b4-heavy", help="B4 重敲日志路径")
    parser.add_argument("--b5", help="B5 滚奏快敲日志路径")
    parser.add_argument("--b5-stick", default="Mark-R", help="B5 被测槌编号")
    parser.add_argument("--b6", help="B6 双槌同步敲击日志路径")
    parser.add_argument("--convert-serial", nargs=3, metavar=("SERIAL_LOG", "STICK_ID", "OUT_B8"),
                        help="将串口调试日志转换为标准 B8 HIT 日志")
    args = parser.parse_args()

    if args.convert_serial:
        recs = convert_serial_log_to_b8(*args.convert_serial)
        print(f"[转换完成] 共提取 {len(recs)} 条 HIT 记录 -> {args.convert_serial[2]}")

    if args.b2:
        recs = parse_hit_log(args.b2)
        rate, missed, repeats = eval_b2_detection_rate(recs, args.b2_stick, args.b2_total)
        print(f"[B2 检出率] 检出率={rate*100:.1f}% (漏击={missed}, 重复触发={repeats}) -> {'达标' if rate >= 0.9 else '未达标'}")

    if args.b3:
        recs = parse_hit_log(args.b3)
        cnt = eval_b3_false_triggers(recs)
        print(f"[B3 误触发] 60s 误触发={cnt} 次 -> {'达标' if cnt <= 3 else '未达标'}")

    if args.b4_light and args.b4_mid and args.b4_heavy:
        v_l = eval_b4_velocity_mean(parse_hit_log(args.b4_light))
        v_m = eval_b4_velocity_mean(parse_hit_log(args.b4_mid))
        v_h = eval_b4_velocity_mean(parse_hit_log(args.b4_heavy))
        ok = v_l < v_m < v_h
        print(f"[B4 力度分级] 均值 轻={v_l:.1f} < 中={v_m:.1f} < 重={v_h:.1f} -> {'达标' if ok else '未达标'}")

    if args.b5:
        recs = parse_hit_log(args.b5)
        spd = eval_b5_roll_speed(recs, args.b5_stick)
        print(f"[B5 滚奏速度] {spd:.2f} 次/秒 -> {'达标' if spd >= 4.0 else '未达标'}")

    if args.b6:
        recs = parse_hit_log(args.b6)
        pairs = eval_b6_dual_sync(recs)
        print(f"[B6 双槌同步] 成功配对={pairs} 对 (<=50ms) -> {'达标' if pairs >= 8 else '未达标'}")


if __name__ == "__main__":
    main()
