#!/usr/bin/env python3
"""QA-only local OCR for emulator/device screenshots. Never runs on user data."""
import argparse
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from rapidocr_onnxruntime import RapidOCR


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    parser.add_argument("images", nargs="+")
    parser.add_argument("--scale", type=float, default=1.0)
    parser.add_argument("--json-out", default="")
    args = parser.parse_args()
    engine = RapidOCR()
    all_rows = []
    for image_path in args.images:
        with Image.open(image_path) as original:
            image = original.convert("RGB")
            if args.scale != 1.0:
                image = image.resize((round(image.width * args.scale), round(image.height * args.scale)))
            arr = np.array(image)
        result, _elapsed = engine(arr)
        rows = []
        for entry in result or []:
            box, text, score = entry[0], entry[1], float(entry[2])
            xs = [float(point[0]) / args.scale for point in box]
            ys = [float(point[1]) / args.scale for point in box]
            rows.append({
                "text": text,
                "score": round(score, 4),
                "left": round(min(xs)),
                "top": round(min(ys)),
                "right": round(max(xs)),
                "bottom": round(max(ys)),
                "cx": round(sum(xs) / len(xs)),
                "cy": round(sum(ys) / len(ys)),
            })
        rows.sort(key=lambda r: (r["top"], r["left"]))
        print(f"=== {Path(image_path).name} ===")
        for r in rows:
            print(f"[{r['left']:>4},{r['top']:>4}][{r['right']:>4},{r['bottom']:>4}] c=({r['cx']:>4},{r['cy']:>4}) s={r['score']:.3f} {r['text']}")
        all_rows.append({"image": str(image_path), "rows": rows})
    if args.json_out:
        Path(args.json_out).write_text(json.dumps(all_rows, ensure_ascii=False, indent=2), encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

