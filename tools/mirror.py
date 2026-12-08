"""مزامنة تلقائية مع متجر آخر: ينسخ التطبيقات الجديدة والتحديثات إلى Zinou Store.
الإعدادات في store/mirror.json (المصدر + التطبيقات المستثناة)."""
import json, os, sys, urllib.request

cfg = json.load(open("store/mirror.json", encoding="utf-8"))
state_path = "store/mirror-state.json"
state = json.load(open(state_path, encoding="utf-8")) if os.path.exists(state_path) else {}

with urllib.request.urlopen(cfg["catalog"], timeout=60) as r:
    data = json.load(r)
src = data if isinstance(data, list) else next(v for v in data.values() if isinstance(v, list))

exclude = set(cfg.get("exclude", []))
items = []
for a in src:
    pkg = a.get("packageName")
    if not pkg or pkg in exclude or not a.get("apkUrl"):
        continue
    vc = int(a.get("versionCode") or 0)
    if state.get(pkg, -1) >= vc:
        continue
    meta = {"name": a.get("name", "")}
    if a.get("description"):
        meta["description_fr"] = a["description"]
    items.append({"url": a["apkUrl"], "meta": meta, "pkg": pkg, "vc": vc})

print(f"source: {len(src)} apps — to publish: {len(items)}")
for it in items:
    print(" -", it["meta"]["name"], it["pkg"], it["vc"])

os.makedirs("incoming", exist_ok=True)
json.dump([{"url": i["url"], "meta": i["meta"]} for i in items], open("incoming/batch.json", "w", encoding="utf-8"), ensure_ascii=False)
json.dump({i["pkg"]: i["vc"] for i in items}, open("/tmp/mirror_pending.json", "w"))
with open(os.environ.get("GITHUB_OUTPUT", "/dev/null"), "a") as f:
    f.write(f"count={len(items)}\n")
