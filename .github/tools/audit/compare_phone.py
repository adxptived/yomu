"""Summarize fresh AndroidX JSON from performance_phone.py without pooling device runs."""
import csv
import json
import math
import statistics
import sys
from pathlib import Path


def flatten(values):
    for value in values:
        if isinstance(value, list):
            yield from flatten(value)
        elif isinstance(value, (float, int)) and math.isfinite(value):
            yield value


def metrics(row):
    for key in ("timeToInitialDisplayMs", "timeToFullDisplayMs"):
        values = list(flatten(row.get("metrics", {}).get(key, {}).get("runs", [])))
        if values:
            yield key, statistics.median(values)
    frames = sorted(flatten(row.get("sampledMetrics", {}).get("frameOverrunMs", {}).get("runs", [])))
    if frames:
        yield "frames", len(frames)
        yield "latePct", 100 * sum(frame > 0 for frame in frames) / len(frames)
        for pct in (95, 99):
            rank = (len(frames) - 1) * pct / 100
            lo, hi = math.floor(rank), math.ceil(rank)
            yield f"p{pct}Ms", frames[lo] + (frames[hi] - frames[lo]) * (rank - lo)


def compare(root):
    rows = {}
    for path in sorted(root.glob("*x-*-*/*/*.json")):
        scale, pair, variant = path.parent.parent.name.split("-")
        method = path.parent.name
        for row in json.loads(path.read_text(encoding="utf8")).get("benchmarks", []):
            if row["name"].split("[")[0] != method:
                continue
            for metric, value in metrics(row):
                group = rows.setdefault((scale, method, metric), {}).setdefault(pair, {})
                if variant in group:
                    raise ValueError(f"Duplicate {method} {metric} in {path}")
                group[variant] = value
    if not rows:
        raise ValueError("No raw AndroidX measurements found")
    out = csv.writer(sys.stdout, lineterminator="\n")
    out.writerow(("speed", "method", "metric", "pairs", "baseline_median", "candidate_median",
                  "median_paired_delta", "baseline_range"))
    for (scale, method, metric), pairs in sorted(rows.items()):
        paired = [(v["base"], v["candidate"]) for v in pairs.values() if "base" in v and "candidate" in v]
        if not paired:
            print("Unpaired", scale, method, metric, file=sys.stderr)
            continue
        base, candidate = zip(*paired)
        stats = (statistics.median(base), statistics.median(candidate),
                 statistics.median(b - a for a, b in paired), max(base) - min(base))
        out.writerow((scale, method, metric, len(paired), *(round(item, 3) for item in stats)))


if __name__ == "__main__":
    compare(Path(sys.argv[1]))
