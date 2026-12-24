from pathlib import Path
from collections import Counter
import json
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[4]
EV041 = ROOT / "docs/qa/evidence/D-v0.4.1-m3"
EV040 = ROOT / "docs/qa/evidence/D-v0.4.0-m3"
CROP = (520, 330, 738, 430)  # original amount-token band below the preserved label

CASES = [
    ("normal680", EV040 / "18-normal680-side-note.png", EV041 / "11-back-to-680-inplace.png"),
    ("low100", EV041 / "09-low100-t1.png", EV041 / "13-low100-updated.png"),
]

def region_metrics(image, crop):
    a = np.asarray(image.convert("RGB")).astype(np.int32)
    x0, y0, x1, y1 = crop
    c = a[y0:y1, x0:x1]
    flat = c.reshape(-1, 3)
    colors = Counter(map(tuple, flat.tolist()))
    bg = np.array(colors.most_common(1)[0][0], dtype=np.int32)
    dist = np.sqrt(((c - bg) ** 2).sum(axis=2))
    mask = dist > 30
    yy, xx = np.where(mask)
    box = [int(xx.min()+x0), int(yy.min()+y0), int(xx.max()+x0), int(yy.max()+y0)] if len(xx) else None
    darkness = 765 - c.sum(axis=2)
    max_dark = int(darkness.max()) if darkness.size else 0
    core = c[darkness >= max_dark * 0.82] if max_dark else np.empty((0, 3), dtype=np.int32)
    core_colors = Counter(map(tuple, core.tolist())).most_common(8) if len(core) else []
    # core rows/cols count pixels strongly unlike background
    row_counts = mask.sum(axis=1)
    col_counts = mask.sum(axis=0)
    return {
        "background_most_common": bg.tolist(),
        "background_share": round(colors.most_common(1)[0][1] / flat.shape[0], 4),
        "top_colors": [[list(k), v] for k, v in colors.most_common(8)],
        "foreground_mask_pixels": int(mask.sum()),
        "distinct_foreground_pixels": int(mask.sum()),
        "bbox_strong_or_edge": box,
        "bbox_height_px": None if box is None else box[3] - box[1] + 1,
        "bbox_width_px": None if box is None else box[2] - box[0] + 1,
        "darkest_pixel_rgb": c.reshape(-1, 3)[int(darkness.argmax())].tolist() if max_dark else None,
        "core_ink_rgb_median": np.median(core, axis=0).round(1).tolist() if len(core) else None,
        "core_ink_top_colors": [[list(k), v] for k, v in core_colors],
        "active_rows": int((row_counts > 1).sum()),
        "active_cols": int((col_counts > 1).sum()),
    }

out = {}
outdir = EV041 / "style-crops"
outdir.mkdir(exist_ok=True)
for name, ref_path, after_path in CASES:
    ref, after = Image.open(ref_path), Image.open(after_path)
    c_ref, c_after = ref.crop(CROP), after.crop(CROP)
    c_ref.resize((c_ref.width*3, c_ref.height*3), Image.Resampling.NEAREST).save(outdir / f"{name}-original-3x.png")
    c_after.resize((c_after.width*3, c_after.height*3), Image.Resampling.NEAREST).save(outdir / f"{name}-inplace-3x.png")
    out[name] = {
        "reference": str(ref_path.relative_to(ROOT)),
        "inplace": str(after_path.relative_to(ROOT)),
        "crop_xyxy": CROP,
        "original": region_metrics(ref, CROP),
        "inplace": region_metrics(after, CROP),
    }

(EV041 / "style-metrics.json").write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding="utf-8")
for name, data in out.items():
    print(f"=== {name} ===")
    for side in ("original", "inplace"):
        d = data[side]
        print(side, json.dumps({k: d[k] for k in ("background_most_common","background_share","bbox_strong_or_edge","bbox_height_px","bbox_width_px","foreground_mask_pixels","darkest_pixel_rgb","core_ink_rgb_median","core_ink_top_colors")}, ensure_ascii=False))
