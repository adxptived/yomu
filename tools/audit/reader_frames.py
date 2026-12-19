"""Detect the first chapter flashing during resume using two aligned reference images.

Supply a recording starting in the library and ending on the restored page.
References must show the book in the same viewport, with different chapter headings.
"""
import argparse
from pathlib import Path

import cv2
import numpy as np


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("recording", type=Path)
    parser.add_argument("first", type=Path)
    parser.add_argument("restored", type=Path)
    args = parser.parse_args()
    video = cv2.VideoCapture(str(args.recording))
    if not video.isOpened():
        parser.error("Cannot read video")
    width = int(video.get(cv2.CAP_PROP_FRAME_WIDTH))
    height = int(video.get(cv2.CAP_PROP_FRAME_HEIGHT))

    def heading(image):
        if image is None or abs(image.shape[1] / image.shape[0] - width / height) > 0.01:
            parser.error("References must match the video aspect ratio")
        frame = cv2.resize(image, (width, height), interpolation=cv2.INTER_AREA)
        return cv2.cvtColor(frame, cv2.COLOR_BGR2GRAY)[
            height // 20:height // 4, width // 10:9 * width // 10
        ].astype(np.float32)

    first = heading(cv2.imread(str(args.first)))
    restored = heading(cv2.imread(str(args.restored)))
    mask = np.abs(first - restored) > 80
    if mask.sum() < 40:
        parser.error("Chapter headings are indistinguishable")
    counts = {"first": 0, "restored": 0, "other": 0}
    last = None
    while True:
        ok, frame = video.read()
        if not ok:
            break
        crop = heading(frame)
        label = "other"
        for key, ref in (("first", first), ("restored", restored)):
            error = np.abs(crop - ref)
            if error.mean() < 14 and error[mask].mean() < 40:
                label = key
                break
        if label != last:
            print(round(video.get(cv2.CAP_PROP_POS_MSEC)), "ms", label)
        counts[label] += 1
        last = label
    video.release()
    print(counts)
    return int(counts["first"] > 0 or counts["restored"] == 0 or last != "restored")


if __name__ == "__main__":
    raise SystemExit(main())
