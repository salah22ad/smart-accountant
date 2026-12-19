#!/usr/bin/env python3
import glob
import os
import sys

INPUT_FILE = sys.argv[1] if len(sys.argv) > 1 else "audit_5items.txt"
MAX_KB = int(sys.argv[2]) if len(sys.argv) > 2 else 150
MAX_BYTES = MAX_KB * 1000  # ضمان ألا يتجاوز 150 KB وفق الحساب العشري والثنائي
OUTPUT_DIR = "audit_parts"

if not os.path.isfile(INPUT_FILE):
    sys.exit(f"الملف غير موجود: {INPUT_FILE}")

source_name = os.path.basename(INPUT_FILE)
if len(source_name.encode("utf-8")) > 100:
    source_name = source_name[:30] + "..."

sample_header = (
    f"===== AUDIT PART 9999/9999 | SOURCE: {source_name} | "
    f"LINES: 99999999-99999999 =====\n"
).encode("utf-8")
HEADER_RESERVE = len(sample_header)
PAYLOAD_LIMIT = MAX_BYTES - HEADER_RESERVE

if PAYLOAD_LIMIT <= 1024:
    sys.exit("الحجم الأقصى المطلوب صغير جداً.")

os.makedirs(OUTPUT_DIR, exist_ok=True)
for old in glob.glob(os.path.join(OUTPUT_DIR, "audit_part_*.txt")):
    os.remove(old)

parts = []  # (path, start_line, end_line)
part_idx = 0
current_bytes = 0
current_lines = 0
start_line = 1
line_num = 0
out = None
current_path = None


def open_next_part(first_line):
    global part_idx, current_bytes, current_lines, start_line
    part_idx += 1
    start_line = first_line
    current_bytes = 0
    current_lines = 0
    path = os.path.join(OUTPUT_DIR, f"audit_part_{part_idx:03d}.txt")
    return path, open(path, "wb")


def close_current_part(fh, path, end_line):
    if fh is not None:
        fh.close()
        if current_lines > 0:
            parts.append((path, start_line, end_line))
        else:
            os.remove(path)


def split_long_line_utf8(raw_bytes, limit):
    chunks = []
    pos = 0
    n = len(raw_bytes)
    while pos < n:
        end = min(pos + limit, n)
        if end < n:
            while end > pos and (raw_bytes[end] & 0xC0) == 0x80:
                end -= 1
            if end == pos:
                end = min(pos + limit, n)
        chunks.append(raw_bytes[pos:end])
        pos = end
    return chunks


with open(INPUT_FILE, "r", encoding="utf-8", errors="replace", newline="") as src:
    for line in src:
        line_num += 1
        raw = line.encode("utf-8")

        if len(raw) > PAYLOAD_LIMIT:
            close_current_part(out, current_path, line_num - 1)
            out = None
            for chunk in split_long_line_utf8(raw, PAYLOAD_LIMIT):
                current_path, out = open_next_part(line_num)
                out.write(chunk)
                current_bytes = len(chunk)
                current_lines = 1
                close_current_part(out, current_path, line_num)
                out = None
            continue

        if out is None or (current_bytes + len(raw) > PAYLOAD_LIMIT and current_lines > 0):
            close_current_part(out, current_path, line_num - 1)
            current_path, out = open_next_part(line_num)

        out.write(raw)
        current_bytes += len(raw)
        current_lines += 1

close_current_part(out, current_path, line_num)

total = len(parts)
if total == 0:
    sys.exit("الملف فارغ.")

print(f"تم تقسيم {INPUT_FILE} إلى {total} ملفات داخل: {OUTPUT_DIR}/\n")
for idx, (path, s_line, e_line) in enumerate(parts, 1):
    header = (
        f"===== AUDIT PART {idx:03d}/{total:03d} | SOURCE: {source_name} | "
        f"LINES: {s_line}-{e_line} =====\n"
    ).encode("utf-8")
    with open(path, "rb") as fh:
        body = fh.read()
    final_data = header + body
    with open(path, "wb") as fh:
        fh.write(final_data)
    print(f"  {os.path.basename(path)} -> {len(final_data)/1000:.1f} KB (lines {s_line}-{e_line})")
