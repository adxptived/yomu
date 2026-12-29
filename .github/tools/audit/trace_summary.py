"""Summarize AndroidX traces offline. Requires the perfetto Python package."""
import sys
from pathlib import Path

from perfetto.trace_processor import TraceProcessor


def rows(tp, sql):
    return [tuple(vars(row).values()) for row in tp.query(sql)]


def analyze(trace):
    print(trace, flush=True)
    with TraceProcessor(trace=str(trace)) as tp:
        rows(tp, """create view ui as select s.*,t.name th,t.tid=p.pid main from slice s join thread_track tt on s.track_id=tt.id join thread t using(utid) join process p using(upid) where p.name='app.yomu.reader.audit19r8'""")
        for row in rows(tp, """select jank_type,count(*) from actual_frame_timeline_slice join process using(upid) where process.name='app.yomu.reader.audit19r8' group by 1"""):
            print("FrameTimeline", *row)
        for row in rows(tp, """
            SELECT th,name,count(*),round(sum(dur)/1e6,2),round(max(dur)/1e6,2) FROM ui
            WHERE dur>=0 AND (name IN ('AndroidOwner:measureAndLayout','Compose:recompose',
                'compose:lazy:prefetch:compose','postAndWait','waitForBufferRelease','flush commands',
                'HazeEffectNode-updateEffect','getAllUncoveredSemanticsNodesToIntObjectMap')
                OR name GLOB '*concurrent copying*' OR name GLOB '*SuspendAll*'
                OR name GLOB '*mark compact*' OR name GLOB '*GC:*')
            GROUP BY 1,2 ORDER BY 4 DESC LIMIT 18
        """):
            print("count/sum_ms/max_ms", *row)
        for row in rows(tp, """SELECT name,count(*),round(avg(dur)/1e6,2),round(max(dur)/1e6,2)
            FROM slice WHERE name GLOB 'Yomu.*' AND dur>=0 GROUP BY name"""):
            print("count/avg_ms/max_ms", *row)
        if trace.name.startswith("import-"):
            for row in rows(tp, """
                SELECT gesture.name, op.name, count(*), round(avg(op.dur)/1e6, 2)
                FROM slice gesture JOIN slice op
                  ON op.ts >= gesture.ts AND op.ts < gesture.ts + gesture.dur
                WHERE gesture.name GLOB 'Yomu.import.*' AND op.name GLOB 'Yomu.paging.*'
                  AND op.dur >= 0
                GROUP BY 1, 2
            """):
                print("gesture/op/count/avg_ms", *row)
        if '_tabSwitches_' not in trace.name:
            return
        # The recorded journey taps Catalog, Settings, Library ten times. Start at DOWN
        # because the dock prepares a tab before UP. Never assign an incomplete run.
        taps = rows(tp, """SELECT ts FROM ui WHERE main AND name GLOB 'dispatchInputEvent MotionEvent DOWN*' ORDER BY ts""")
        if len(taps) != 30:
            print("unclassified taps", len(taps))
            return
        frames = rows(tp, """SELECT ts,dur/1e6 FROM ui WHERE main AND name GLOB 'Choreographer#doFrame [0-9]*' AND dur>0 ORDER BY ts""")
        for i, target in enumerate(('catalog', 'settings', 'library')):
            peaks = []
            for j in range(i, 30, 3):
                begin = taps[j][0]
                end = taps[j+1][0] if j < 29 else float('inf')
                peaks.append(round(max((d for ts,d in frames if begin <= ts < end), default=0), 2))
            print(target, "peak doFrame ms per visit", peaks)


if __name__ == '__main__':
    for directory in sys.argv[1:]:
        for path in sorted(Path(directory).rglob('*.perfetto-trace')):
            if any(key in path.name for key in ('tabSwitches', 'libraryScroll', 'firstCatalog', 'warmCatalog',
                                                'Startup_iter000', 'memory.perfetto', 'import-', 'profiledCatalog')):
                analyze(path)
