"""Summarize local Perfetto traces from browser_device.py. Requires pip install perfetto."""
import math
import sys
from pathlib import Path

from perfetto.trace_processor import TraceProcessor


def analyze(path):
    with TraceProcessor(trace=str(path)) as tp:
        frames = """
            SELECT * FROM actual_frame_timeline_slice
            WHERE layer_name GLOB '*app.yomu.reader.audit19r8/app.yomu.*'
              AND dur > 0 AND present_type != 'Unspecified Present'
        """
        stats = next(iter(tp.query(f"""
            SELECT count(*) AS n, sum(jank_type LIKE '%App Deadline Missed%') AS misses,
                   sum(present_type = 'Late Present') AS late,
                   max(dur) / 1e6 AS longest_ms, (max(ts) - min(ts)) / 1e9 AS span
            FROM ({frames})
        """)))
        if not stats.n:
            raise ValueError("No QA surface frames")
        print(path, stats)
        loss = next(iter(tp.query("""
            SELECT coalesce(sum(value), 0) AS bytes FROM stats
            WHERE name = 'traced_buf_bytes_overwritten'
        """))).bytes
        # First frame started after dispatch and presented by SurfaceFlinger.
        # An unrelated animation may be presented before the actual scroll.
        times = list(tp.query(f"""
            WITH inputs AS (
              SELECT ts FROM slice WHERE name GLOB
                'publishMotionEvent(*app.yomu.reader.audit19r8/*action=DOWN,*'
            ), frames AS ({frames})
            SELECT i.ts, (min(d.ts + d.dur) - i.ts) / 1e6 AS ms
            FROM inputs i LEFT JOIN frames f ON f.ts BETWEEN i.ts AND i.ts + 1000000000
            LEFT JOIN actual_frame_timeline_slice d
              ON d.display_frame_token = f.display_frame_token AND d.layer_name IS NULL
              AND d.dur > 0 AND d.ts + d.dur > i.ts
            GROUP BY i.ts
        """))
        latencies = sorted(t.ms for t in times if t.ms is not None)
        print("overwritten bytes", loss, "DOWN events", len(times), "matched", len(latencies))
        if latencies:
            print("dispatch to next presentation p95 (proxy, ms)",
                  round(latencies[math.ceil(.95 * len(latencies)) - 1], 2))
        count = path.with_name("swipes.txt")
        if loss or not times or len(latencies) != len(times) or (
            count.exists() and int(count.read_text()) != len(times)
        ):
            print("INCOMPLETE: do not use for full-run latency comparisons")


if __name__ == "__main__":
    for arg in sys.argv[1:]:
        analyze(Path(arg))
