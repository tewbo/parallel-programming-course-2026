import csv

import matplotlib.pyplot as plt

COLORS = {1: "#2a78d6", 2: "#eb6834"}
LABELS = {1: "Level 1, без Combiner", 2: "Level 2, с Combiner"}

plt.rcParams.update({"axes.spines.top": False, "axes.spines.right": False, "axes.axisbelow": True,
                     "axes.grid": True, "axes.grid.axis": "y", "grid.color": "#e5e4e0"})


def load(name):
    with open(f"results/{name}.csv") as file:
        return list(csv.DictReader(file))


times = load("time")
plt.figure(figsize=(8, 4.5))
for level, color in COLORS.items():
    rows = [row for row in times if int(row["level"]) == level]
    values = [int(row["mean_ms"]) for row in rows]
    plt.plot(range(len(rows)), values, marker="o", markersize=8, linewidth=2, color=color, label=LABELS[level])
    for key, value in enumerate(values):
        plt.annotate(value, (key, value), xytext=(0, 9), textcoords="offset points", ha="center")
startup = [int(row["mean_ms"]) for row in times if row["level"] == "0"]
plt.axhline(sum(startup) / len(startup), color="#77756f", linestyle="--", linewidth=1,
            label="Level 0, только запуск")
plt.xticks(range(len(rows)), [row["partitions"] for row in rows])
plt.ylim(bottom=0)
plt.margins(y=0.15)
plt.xlabel("число партиций P")
plt.ylabel("время, мс")
plt.title("Время выполнения от числа партиций")
plt.legend(loc="upper center", bbox_to_anchor=(0.5, -0.15), ncol=3, frameon=False)
plt.savefig("results/time.png", dpi=130, bbox_inches="tight")

shuffle = load("shuffle")
plt.figure(figsize=(6, 4))
bars = plt.bar([f"Level {row['level']}" for row in shuffle], [int(row["records"]) for row in shuffle],
               width=0.5, color=COLORS[1])
plt.bar_label(bars, padding=3)
plt.ylabel("записей в shuffle")
plt.title("Записи в журнале shuffle, P = 4")
plt.savefig("results/shuffle.png", dpi=130, bbox_inches="tight")
