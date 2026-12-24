import csv
import glob
import os
import re
import statistics
import subprocess

WARMUP = 1
REPEAT = WARMUP + 5
QUERIES = ["Q1", "Q2", "Q6", "Q11"]
HEAVY_QUERY = "Q6"
THRESHOLDS = [1, 2, 4, 8, 16, 32, 64]
P = os.cpu_count()
THREAD_COUNTS = [t for t in [1, 2, 4, 8, 16, 32, 64] if t < P] + [P, 2 * P]


def run(*args):
    command = ["java", "-Xmx3g", "-cp", "out", "lab3.FirstStage", "--data", "../data",
               "--repeat", str(REPEAT), *args]
    print(" ".join(command))
    output = subprocess.run(command, capture_output=True, text=True, check=True).stdout
    samples = {}
    works = {}
    query = None
    for line in output.splitlines():
        match = re.match(r"(Q\d+) .* ms=(\d+)", line)
        if match:
            query = match.group(1)
            samples.setdefault(query, []).append(int(match.group(2)))
        if line.startswith("  work {"):
            works[query] = re.findall(r"(\S+)=(\d+)", line)
    times = {query: statistics.median(ms[WARMUP:]) for query, ms in samples.items()}
    return times, works


def save(name, header, rows):
    os.makedirs("results", exist_ok=True)
    with open(f"results/{name}.csv", "w", newline="") as file:
        writer = csv.writer(file)
        writer.writerow(header)
        writer.writerows(rows)


subprocess.run(["javac", "--release", "21", "-d", "out", *glob.glob("src/lab3/*.java")], check=True)

sequential, _ = run("--mode", "sequential")
speedup_rows = []
for version in ["threads", "fork-join"]:
    for threads in THREAD_COUNTS:
        times, _ = run("--mode", version, "--threads", str(threads))
        for query in QUERIES:
            speedup_rows.append([query, version, threads, sequential[query], times[query]])
save("speedup", ["query", "version", "threads", "sequential_ms", "ms"], speedup_rows)

threshold_rows = []
for threshold in THRESHOLDS:
    times, _ = run("--mode", "fork-join", "--threads", str(P), "--threshold", str(threshold))
    threshold_rows.append([threshold, times[HEAVY_QUERY]])
save("threshold", ["threshold", "ms"], threshold_rows)

work_rows = []
for version in ["threads", "fork-join"]:
    _, works = run("--mode", version, "--threads", str(P), "--work", "true")
    for thread, work in works[HEAVY_QUERY]:
        work_rows.append([version, thread, work])
save("work", ["version", "thread", "routes"], work_rows)

print(f"P = {P}, results in results/")
