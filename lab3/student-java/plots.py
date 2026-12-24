import csv

import matplotlib.pyplot as plt


def load(name):
    with open(f"results/{name}.csv") as file:
        return list(csv.DictReader(file))


speedup = load("speedup")
for query in sorted({row["query"] for row in speedup}):
    plt.figure()
    max_threads = 1
    for version in ["threads", "fork-join"]:
        rows = [row for row in speedup if row["query"] == query and row["version"] == version]
        threads = [int(row["threads"]) for row in rows]
        speedups = [int(row["sequential_ms"]) / int(row["ms"]) for row in rows]
        plt.plot(threads, speedups, marker="o", label=version)
        max_threads = max(threads)
    plt.plot([1, max_threads], [1, max_threads], "k--", label="ideal")
    plt.xlabel("threads")
    plt.ylabel("speedup")
    plt.title(f"Speedup, {query}")
    plt.legend()
    plt.savefig(f"results/speedup-{query}.png")

threshold = load("threshold")
plt.figure()
plt.plot([int(row["threshold"]) for row in threshold], [int(row["ms"]) for row in threshold], marker="o")
plt.xscale("log", base=2)
plt.xlabel("threshold, first flights per task")
plt.ylabel("time, ms")
plt.title("Fork/Join time by threshold")
plt.savefig("results/threshold.png")

work = load("work")
figure, axes = plt.subplots(1, 2, figsize=(12, 4))
for ax, version in zip(axes, ["threads", "fork-join"]):
    rows = [row for row in work if row["version"] == version]
    rows.sort(key=lambda row: int(row["thread"].split("-")[-1]))
    ax.bar(range(len(rows)), [int(row["routes"]) / 1e6 for row in rows])
    ax.set_xlabel("thread")
    ax.set_ylabel("routes, millions")
    ax.set_title(f"Work per thread, {version}")
plt.savefig("results/work.png")


def load_sweep(name):
    rows = []
    with open(f"results/{name}.txt") as file:
        for line in file:
            parts = line.split()
            if parts and parts[0].isdigit():
                rows.append({"rate": int(parts[0]), "p99": float(parts[3]), "answered": float(parts[7]),
                             "holds": parts[-1] == "HOLDS"})
    return rows


sweep_versions = ["BlockingAggregator", "VirtualAggregator"]
for metric, label, limit in [("p99", "p99, ms", 300), ("answered", "answered, %", 98)]:
    plt.figure()
    for version in sweep_versions:
        rows = load_sweep(f"sweep-{version}")
        line, = plt.plot([row["rate"] for row in rows], [row[metric] for row in rows], marker="o", label=version)
        failed = [row for row in rows if not row["holds"]]
        if failed:
            plt.axvline(failed[0]["rate"], color=line.get_color(), linestyle=":")
    plt.axhline(limit, color="k", linestyle="--", label=f"limit {limit}")
    plt.xlabel("rate, searches/s")
    plt.ylabel(label)
    plt.title(f"Rate -> {metric}")
    plt.legend()
    plt.savefig(f"results/sweep-{metric}.png")

plt.figure()
for pool in [200, 400]:
    rows = load_sweep(f"pool-{pool}")
    line, = plt.plot([row["rate"] for row in rows], [row["answered"] for row in rows], marker="o", label=f"pool {pool}")
    failed = [row for row in rows if not row["holds"]]
    if failed:
        plt.axvline(failed[0]["rate"], color=line.get_color(), linestyle=":")
plt.axhline(98, color="k", linestyle="--", label="limit 98")
plt.xlabel("rate, searches/s")
plt.ylabel("answered, %")
plt.title("Blocking pool size -> answered")
plt.legend()
plt.savefig("results/pool.png")
