"""Offline checks only. No device or subprocess is used."""
import io
import json
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest.mock import patch

import performance_phone as phone
from compare_phone import compare, metrics


class PhoneTest(unittest.TestCase):
    def test_raw_frames_not_percentile_estimates(self):
        stats = dict(metrics({"sampledMetrics": {"frameOverrunMs": {"runs": [[-3, 0, 4], [8]]}}}))
        self.assertEqual(stats["latePct"], 50)
        self.assertAlmostEqual(stats["p95Ms"], 7.4)
        self.assertNotIn("latePct", dict(metrics({"sampledMetrics": {"frameOverrunMs": {"p95": 4}}})))

    def test_capture_and_compare(self):
        trace = "ReaderBenchmark_libraryScroll_iter000_2026.perfetto-trace"
        json_file = "app.yomu.benchmark-benchmarkData.json"
        files = {}
        pulls = []

        def mock_adb(*args):
            if args[0] == "pull":
                path = Path(args[-1])
                pulls.append(path.name)
                runs = [-1, 2] if "base" in str(path.parent.parent.name) else [-1, -1]
                row = {"name": "libraryScroll", "sampledMetrics": {"frameOverrunMs": {"runs": [runs]}}}
                path.write_text(json.dumps({"benchmarks": [row]}))
            elif "instrument" in args:
                files[trace] = files[json_file] = str(len(pulls))
                return "OK (1 test)"
            elif args[1].startswith("cd "):
                return "\n".join(f"{k} {v}" for k, v in files.items())
            return ""

        with tempfile.TemporaryDirectory() as directory, patch.object(phone, "adb", mock_adb):
            root = Path(directory)
            for variant in ["base", "candidate"]:
                folder = root / ("1.0x-1-" + variant)
                folder.mkdir()
                phone.measure(folder / "libraryScroll", "libraryScroll")
            self.assertEqual(pulls, [trace, json_file] * 2)
            summary = io.StringIO()
            with redirect_stdout(summary):
                compare(root)
            self.assertIn("latePct,1,50.0,0.0,-50.0", summary.getvalue())

    def test_restore_after_failure(self):
        current = dict(zip(phone.SCALES, ["null", "1.5", "0.0"]))
        original = current.copy()

        def mock_adb(*args):
            if "path" in args:
                return "package:example"
            if args[1] == "settings":
                op, key = args[2], args[4]
                if op == "get":
                    return current[key]
                current[key] = "null" if op == "delete" else args[5]
            return ""

        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            argv = ["test", str(root / "out")]
            for label in ("base", "candidate", "suite"):
                apk = root / label
                apk.write_text(label)
                argv.extend(["--" + label, str(apk)])
            with patch("sys.argv", argv), patch.object(phone, "adb", mock_adb), patch("subprocess.run"), \
                    patch("time.sleep"), patch.object(phone, "measure", side_effect=RuntimeError("failed run")):
                with self.assertRaisesRegex(RuntimeError, "failed run"):
                    phone.main()
            self.assertEqual(current, original)


if __name__ == "__main__":
    unittest.main()
