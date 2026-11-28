import numpy as np
import time

N = 8192
REPEAT = 3

print(f"N = {N}, размер массива = {N*N*4/2**20:.0f} MiB")
print(f"PAGESIZE = 4096 байт, элементов int32 в странице: {4096//4}")

a = np.arange(N * N, dtype=np.int32).reshape(N, N)

# Прогрев
_ = a[0, :].sum()
_ = a[:, 0].sum()

row_times, col_times = [], []
row_sum = col_sum = None

for _ in range(REPEAT):
    t0 = time.perf_counter()
    s = 0
    for i in range(N):
        s += int(a[i, :].sum())
    t1 = time.perf_counter()
    row_times.append(t1 - t0)
    row_sum = s

    t0 = time.perf_counter()
    s = 0
    for j in range(N):
        s += int(a[:, j].sum())
    t1 = time.perf_counter()
    col_times.append(t1 - t0)
    col_sum = s

avg_row = sum(row_times) / REPEAT * 1000
avg_col = sum(col_times) / REPEAT * 1000

print(f"Сумма по строкам:   {row_sum}")
print(f"Сумма по столбцам:  {col_sum}")
print(f"Суммы совпадают:    {row_sum == col_sum}")
print()
print(f"Обход по строкам:   {avg_row:.2f} мс (среднее)")
print(f"Обход по столбцам:  {avg_col:.2f} мс (среднее)")
print(f"Во сколько раз медленнее: {avg_col/avg_row:.2f}")
