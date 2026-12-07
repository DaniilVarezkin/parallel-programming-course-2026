#!/usr/bin/env python3
"""Графики для этапа 2 (агрегатор авиабилетов).

Источник данных:
  * по умолчанию — встроенный набор замеров (наши прогоны);
  * если есть файлы bench/stage2/*.txt с выводом harness — читаем их.

Строит графики в bench/graphs-stage2/:
  rate -> p99, rate -> answered% (fails помечены крестиком),
  rate -> late%, сравнение размеров блокирующего пула.
Запуск: python bench/plot_stage2.py
"""
import re
from pathlib import Path

import matplotlib
matplotlib.use("Agg")  # без окна — просто сохраняем PNG
import matplotlib.pyplot as plt

BASE = Path(__file__).resolve().parent
DATA = BASE / "stage2"          # сюда класть сырые выводы ./run.sh
GRAPHS = BASE / "graphs-stage2"
GRAPHS.mkdir(exist_ok=True)


# --------------------------------------------------------------- встроенные данные
def _points(rows):
    """rows: (rate, p50, p99, late%, partial%, answered%, verdict)."""
    keys = ("rate", "p50", "p99", "late", "partial", "answered", "verdict")
    return [dict(zip(keys, r)) for r in rows]


EMBEDDED = [
    {"name": "блокирующая, пул 256", "group": "blocking", "points": _points([
        (25, 226.1, 295.1, 0.00, 20.00, 99.26, "HOLDS"),
        (50, 241.6, 295.4, 0.00, 26.25, 99.05, "HOLDS"),
        (100, 288.7, 296.5, 0.00, 100.00, 68.45, "fails"),
        (200, 290.1, 297.7, 0.00, 100.00, 12.19, "fails"),
        (400, 290.9, 299.5, 0.44, 100.00, 1.54, "fails"),
    ])},
    {"name": "блокирующая, пул 1024", "group": "blocking", "points": _points([
        (25, 243.5, 295.4, 0.00, 28.00, 99.07, "HOLDS"),
        (50, 235.9, 295.2, 0.00, 27.25, 99.10, "HOLDS"),
        (100, 240.8, 295.5, 0.00, 29.50, 99.00, "HOLDS"),
        (200, 236.4, 295.4, 0.00, 25.00, 99.09, "HOLDS"),
        (400, 288.5, 296.4, 0.00, 99.94, 71.48, "fails"),
    ])},
    {"name": "виртуальные потоки", "group": "virtual", "points": _points([
        (25, 234.7, 295.5, 0.00, 25.00, 99.15, "HOLDS"),
        (50, 238.1, 294.7, 0.00, 27.75, 99.07, "HOLDS"),
        (100, 235.9, 295.1, 0.00, 27.88, 98.98, "HOLDS"),
        (200, 234.0, 295.3, 0.00, 24.44, 99.06, "HOLDS"),
        (400, 285.8, 296.0, 0.00, 74.38, 95.15, "fails"),
    ])},
]


# --------------------------------------------------------------- разбор вывода harness
def parse_output(path):
    """Один файл с выводом harness -> run-dict. Строки вида:
      25  200  ...  HOLDS/fails    (строки 'W = ...' и 'first problems' игнорируются)."""
    opts, points = {}, []
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        s = line.strip()
        m = re.search(r"options \{([^}]*)\}", s)
        if m:
            for kv in m.group(1).split(","):
                if "=" in kv:
                    k, v = kv.split("=", 1)
                    opts[k.strip()] = v.strip()
        toks = s.split()
        if len(toks) >= 15 and toks[-1] in ("HOLDS", "fails"):
            try:
                rate = float(toks[0])
            except ValueError:
                continue
            points.append({"rate": rate, "p50": float(toks[2]), "p99": float(toks[3]),
                           "late": float(toks[5]), "partial": float(toks[6]),
                           "answered": float(toks[7]), "verdict": toks[-1]})
    name = path.stem
    if opts:
        name += " (" + ", ".join(f"{k}={v}" for k, v in sorted(opts.items())) + ")"
    return {"name": name, "group": "file", "points": points}


def load_runs():
    files = sorted(DATA.glob("*.txt")) if DATA.exists() else []
    runs = [parse_output(f) for f in files]
    runs = [r for r in runs if r["points"]]
    if runs:
        print(f"читаю {len(runs)} файл(ов) из {DATA}")
        return runs
    print("в bench/stage2/*.txt данных нет — беру встроенный набор замеров")
    return EMBEDDED


# --------------------------------------------------------------- рисование
def plot_metric(runs, key, ylabel, title, fname, threshold=None, threshold_label=None,
                ylim=None, annotate=False):
    """Одна метрика от частоты: линия на каждый прогон; fails помечаем крестиком."""
    plt.figure(figsize=(8, 5))
    xs_all = set()
    for run in runs:
        pts = sorted(run["points"], key=lambda p: p["rate"])
        xs = [p["rate"] for p in pts]
        ys = [p[key] for p in pts]
        xs_all |= set(xs)
        line, = plt.plot(xs, ys, marker="o", label=run["name"])
        fx = [p["rate"] for p in pts if p["verdict"] != "HOLDS"]
        fy = [p[key] for p in pts if p["verdict"] != "HOLDS"]
        if fx:
            plt.plot(fx, fy, "x", color=line.get_color(), ms=11, mew=2)
        if annotate:
            for x, y in zip(xs, ys):
                plt.annotate(f"{y:.0f}", (x, y), textcoords="offset points",
                             xytext=(0, 7), ha="center", fontsize=7, color=line.get_color())
    if threshold is not None:
        plt.axhline(threshold, color="red", ls="--", alpha=0.6,
                    label=threshold_label or f"порог {threshold}")
    plt.xscale("log")
    xs_all = sorted(xs_all)
    plt.xticks(xs_all, [str(int(x)) for x in xs_all])
    plt.xlabel("частота поисков, поисков/с")
    plt.ylabel(ylabel)
    plt.title(title)
    if ylim:
        plt.ylim(*ylim)
    plt.grid(True, which="both", alpha=0.3)
    plt.legend(fontsize=8)
    plt.savefig(GRAPHS / fname, dpi=120, bbox_inches="tight")
    plt.close()
    print("  ->", fname)


def main():
    runs = load_runs()
    plot_metric(runs, "p99", "p99 времени ответа, мс",
                "Задержка (p99) от частоты — этап 2", "p99_vs_rate.png",
                threshold=300, threshold_label="дедлайн 300 мс")
    plot_metric(runs, "answered", "answered, %",
                "Доля отвеченных ключей от частоты — этап 2", "answered_vs_rate.png",
                threshold=98, threshold_label="порог 98%", ylim=(0, 105))
    plot_metric(runs, "late", "late, %",
                "Доля опоздавших поисков от частоты — этап 2", "late_vs_rate.png",
                threshold=1, threshold_label="порог 1%", ylim=(-1, 5))
    blocks = [r for r in runs if r.get("group") == "blocking" or "pool=" in r["name"]]
    if len(blocks) >= 2:
        plot_metric(blocks, "answered", "answered, %",
                    "Сравнение размеров блокирующего пула — этап 2", "pool_comparison.png",
                    threshold=98, threshold_label="порог 98%", ylim=(0, 105), annotate=True)
    print(f"Готово: {GRAPHS}")


if __name__ == "__main__":
    main()