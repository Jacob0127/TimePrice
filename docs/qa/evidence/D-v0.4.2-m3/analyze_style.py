from pathlib import Path
from collections import Counter
import json
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[4]
EV042 = ROOT / "docs/qa/evidence/D-v0.4.2-m3"
EV041 = ROOT / "docs/qa/evidence/D-v0.4.1-m3"
EV040 = ROOT / "docs/qa/evidence/D-v0.4.0-m3"
CROP = (520, 330, 738, 430)
CASES = [
    ("normal680", EV040 / "18-normal680-side-note.png", EV042 / "08-normal680-inplace.png"),
    ("low100", EV041 / "09-low100-t1.png", EV042 / "10-low100-inplace.png"),
]

def metrics(image, crop):
    a = np.asarray(image.convert("RGB")).astype(np.int32)
    x0, y0, x1, y1 = crop
    c = a[y0:y1, x0:x1]
    colors = Counter(map(tuple, c.reshape(-1, 3).tolist()))
    bg = np.array(colors.most_common(1)[0][0], dtype=np.int32)
    dist = np.sqrt(((c - bg) ** 2).sum(axis=2))
    mask = dist > 30
    yy, xx = np.where(mask)
    box = [int(xx.min()+x0), int(yy.min()+y0), int(xx.max()+x0), int(yy.max()+y0)]
    darkness = 765 - c.sum(axis=2)
    max_dark = int(darkness.max())
    core = c[darkness >= max_dark * 0.82]
    return {
        "background_most_common": bg.tolist(),
        "top_colors": [[list(k), v] for k, v in colors.most_common(8)],
        "bbox_edge30": box,
        "height": box[3]-box[1]+1,
        "width": box[2]-box[0]+1,
        "foreground_pixels": int(mask.sum()),
        "darkest_rgb": c.reshape(-1, 3)[int(darkness.argmax())].tolist(),
        "core_ink_pixels": int(len(core)),
        "core_ink_density": round(len(core) / ((box[3]-box[1]+1)*(box[2]-box[0]+1)), 4),
        "core_ink_top": [[list(k), v] for k, v in Counter(map(tuple, core.tolist())).most_common(6)],
    }

out={}
outdir=EV042/"style-crops"
outdir.mkdir(exist_ok=True)
for name, ref_path, over_path in CASES:
    ref, over = Image.open(ref_path), Image.open(over_path)
    cr, co = ref.crop(CROP), over.crop(CROP)
    cr.resize((cr.width*3,cr.height*3),Image.Resampling.NEAREST).save(outdir/f"{name}-original-3x.png")
    co.resize((co.width*3,co.height*3),Image.Resampling.NEAREST).save(outdir/f"{name}-v042-3x.png")
    out[name]={"reference":str(ref_path.relative_to(ROOT)),"v042":str(over_path.relative_to(ROOT)),"original":metrics(ref,CROP),"v042":metrics(over,CROP)}
(EV042/"style-metrics.json").write_text(json.dumps(out,ensure_ascii=False,indent=2),encoding="utf-8")
for n,d in out.items():
    print("===",n,"===")
    for side in ("original","v042"):
        x=d[side]
        print(side, json.dumps({k:x[k] for k in ("background_most_common","bbox_edge30","height","width","foreground_pixels","darkest_rgb","core_ink_pixels","core_ink_density","core_ink_top")},ensure_ascii=False))
