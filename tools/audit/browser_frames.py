"""Inspect captured local fixture videos, using the yellow header as a fixed marker."""
import csv
import sys
from pathlib import Path

import cv2
import numpy as np


def examine(path):
    video = cv2.VideoCapture(str(path))
    if not video.isOpened():
        raise ValueError(path)
    rows = []
    with path.with_suffix(".csv").open("w", newline="") as stream:
        output = csv.writer(stream)
        output.writerow(["frame", "ms", "marker_y_px", "body_stddev"])
        while True:
            ok, frame = video.read()
            if not ok:
                break
            height, width = frame.shape[:2]
            # Avoid the delayed image in the right corner and the status bar clock.
            b, g, r = cv2.split(frame[:, width // 4:width // 2])
            mask = (r > 225) & (g > 165) & (g < 230) & (b < 105)
            marker = np.flatnonzero(mask.mean(axis=1) > 0.8)
            y = int(marker[0]) if marker.size else None
            body = frame[height // 3:height * 3 // 4, :, 1]
            row = (len(rows), round(video.get(cv2.CAP_PROP_POS_MSEC), 2), y, round(body.std(), 2))
            output.writerow(row)
            rows.append(row)
    video.release()
    marked = [row for row in rows if row[2] is not None]
    print(path.name, len(rows), "frames,", len(marked), "with marker")
    if marked:
        interval = rows[marked[0][0]:marked[-1][0] + 1]
        print("marker range", min(r[2] for r in marked), max(r[2] for r in marked),
              "missing inside interval", len(interval) - len(marked),
              "flat body frames", sum(r[3] < 1 for r in interval))


if __name__ == "__main__":
    for arg in sys.argv[1:]:
        examine(Path(arg))
