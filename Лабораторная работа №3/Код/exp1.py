import mmap
import os
import time

PAGE = mmap.PAGESIZE
BLOCK = 256 * 1024 * 1024              # 256 MiB
PAGES = BLOCK // PAGE

def vm_status():
    vm_size = vm_rss = 0
    with open("/proc/self/status") as f:
        for line in f:
            if line.startswith("VmSize:"):
                vm_size = int(line.split()[1]) * 1024
            elif line.startswith("VmRSS:"):
                vm_rss = int(line.split()[1]) * 1024
    return vm_size, vm_rss

def minor_faults():
    with open("/proc/self/stat") as f:
        data = f.read()
    tail = data[data.rfind(")") + 2:].split()
    return int(tail[7])

def print_mem(stage):
    vs, rss = vm_status()
    print(f"{stage:<24} VmSize={vs/2**20:7.1f} MiB  RSS={rss/2**20:7.1f} MiB  "
          f"minorFaults={minor_faults()}")

print(f"PAGESIZE = {PAGE} байт")
print(f"Блок = {BLOCK} байт = {BLOCK//2**20} MiB, страниц: {PAGES}")

print_mem("Начало")

mm = mmap.mmap(-1, BLOCK)
print_mem("После выделения")

# --- Первое чтение ---
f0 = minor_faults()
t0 = time.perf_counter()
checksum = 0
for off in range(0, BLOCK, PAGE):
    checksum += mm[off]
t1 = time.perf_counter()
print(f"Контрольная сумма (чтение): {checksum}")
print_mem("После 1-го чтения")
print(f"  время чтения: {(t1-t0)*1000:.2f} мс, прирост minflt: {minor_faults()-f0}")

# --- Первая запись ---
f0 = minor_faults()
t0 = time.perf_counter()
for off in range(0, BLOCK, PAGE):
    mm[off] = 1
t1 = time.perf_counter()
print_mem("После 1-й записи")
print(f"  время записи: {(t1-t0)*1000:.2f} мс, прирост minflt: {minor_faults()-f0}")

# --- Повторная запись ---
f0 = minor_faults()
t0 = time.perf_counter()
for off in range(0, BLOCK, PAGE):
    mm[off] = 2
t1 = time.perf_counter()
print_mem("После 2-й записи")
print(f"  время записи: {(t1-t0)*1000:.2f} мс, прирост minflt: {minor_faults()-f0}")

# --- Проверка ---
print("Проверка записанных байт:", mm[0], mm[PAGE], mm[2*PAGE], mm[BLOCK-PAGE])

# --- Освобождение ---
mm.close()
print_mem("После освобождения")
