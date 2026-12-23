import csv
import re
import statistics
import subprocess
import sys
import time

REPEAT = 3
PARTITIONS = [1, 2, 4, 8, 16]
SHUFFLE_LEVELS = [1, 2, 4]


def run(level, partitions):
    command = [sys.executable, "-X", "utf8", "../harness.py", "--level", str(level),
               "--partitions", str(partitions), "--cmd", "java", "-cp", "out", "Main"]
    start = time.perf_counter()
    output = subprocess.run(command, capture_output=True, encoding="utf-8", check=True).stdout
    return (time.perf_counter() - start) * 1000, output


def save(name, header, rows):
    with open(f"results/{name}.csv", "w", newline="") as file:
        writer = csv.writer(file, lineterminator="\n")
        writer.writerow(header)
        writer.writerows(rows)


run(1, 4)
samples = {}
logs = {}
for _ in range(REPEAT):
    for partitions in PARTITIONS:
        for level in [0, 1, 2]:
            ms, output = run(level, partitions)
            samples.setdefault((level, partitions), []).append(ms)
            match = re.search(r"по партициям=\[(.*?)\]", output)
            if match:
                logs[level, partitions] = match.group(1)

save("time", ["level", "partitions", "mean_ms", "samples_ms", "log_sizes"],
     [[level, partitions, round(statistics.mean(ms)), " ".join(str(round(value)) for value in ms),
       logs.get((level, partitions), "")] for (level, partitions), ms in sorted(samples.items())])

shuffle_rows = []
for level in SHUFFLE_LEVELS:
    _, output = run(level, 4)
    shuffle_rows.append([level, re.search(r"shuffle=(\d+)", output).group(1)])
save("shuffle", ["level", "records"], shuffle_rows)
