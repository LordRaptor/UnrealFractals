# Export measurements

Measured on 2026-12-23: Intel Core i7-7700 (4 cores, 8 threads, 3.6 GHz), JDK 25, Windows 10, SSD. A 60x40 cm print at
300 DPI, 7087x4724 pixels with 2x2 samples, 8 roots of 1, A = 1, limit 500, default view: 134 million samples, calculated
and exported by 7 threads at low priority. Reproduce with `gradlew :core:exportSpeed`, which takes about a minute and needs
0.6 GB in `core/build/export-speed`. Measured once, on a desktop in normal use.

| Step | Time | Result |
|---|---|---|
| Calculating and writing all tiles | 33 s | 432 MB, 3.2 bytes per sample (2.0 GB and 15 bytes before compression) |
| Checking all tiles, as when continuing | 4 s | |
| Exporting By root | 3.5 s | 16.0 MB |
| Exporting Classic Periodic | 7.5 s | 24.7 MB |
| Exporting Classic Smooth | 4.9 s | 21.7 MB |
| Exporting Grayscale | 3.1 s | 14.7 MB |

**Memory:** with the default limit of 8 GB, the heap grew to at most 480 MB, most of it garbage that was not collected
yet. Checking and exporting also work with a heap of 96 MB (`-PexportHeap=96m`), where By root took 4.3 s and the classic
models 17 to 18 s, because there are fewer threads and more garbage collections.

## Tile compression

30 of the 532 tiles of the same render, one thread. "Transposed" puts the lowest bytes of all values first, then the second
ones, and so on; "differences" then replaces each byte by its difference from the one before.

| Deflate level | Plain | Transposed | Transposed, differences |
|---|---|---|---|
| 1 | 5.97 bytes, 55 ms | 4.03 bytes, 39 ms | 3.64 bytes, 37 ms |
| **2** | 5.88 bytes, 55 ms | 3.95 bytes, 39 ms | **3.56 bytes, 37 ms** |
| 4 | 5.82 bytes, 72 ms | 3.80 bytes, 52 ms | 3.37 bytes, 51 ms |
| 6 | 5.72 bytes, 102 ms | 3.68 bytes, 85 ms | 3.25 bytes, 87 ms |
| 9 | 5.66 bytes, 419 ms | 3.63 bytes, 483 ms | not recorded |

Bytes are per sample, times per tile of 512x512 samples. Unpacking takes 7 to 10 ms in all cases. Transposing with
differences saves 40% and is even faster, because Deflate has less to do. Level 2 is used: higher levels save at most
another 9% but more than double the time.

## PNG compression

By root / Classic Periodic, the whole print, one thread, compressed in strips of about 1 MB:

| Filter | Level 4 | Level 6 |
|---|---|---|
| None | 17.0 / 29.6 MB | 16.8 / 28.1 MB |
| Up | 16.3 / 25.7 MB | 15.8 / 24.7 MB |
| Paeth | 16.5 / 25.8 MB | 16.0 / 24.7 MB |
| Best for each row | 16.5 / 26.1 MB | 16.0 / 24.7 MB |

Filtering by the best for each row takes 0.7 to 0.9 s and level 6 another 2 to 3 s, which the threads share. It is used
with level 6, because it is close to the best single filter here and does not depend on the kind of picture. Level 9 saves
1 to 3% and takes 10 to 14 s.
