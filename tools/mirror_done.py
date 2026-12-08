"""بعد النشر: يسجّل الإصدارات التي نُسخت بنجاح حتى لا تُعاد."""
import json, os
state_path = "store/mirror-state.json"
state = json.load(open(state_path)) if os.path.exists(state_path) else {}
pending = json.load(open("/tmp/mirror_pending.json"))
failed_names = set(open("/tmp/batch_failed").read().split("\n")) if os.path.exists("/tmp/batch_failed") else set()
items = json.load(open("incoming/batch.json", encoding="utf-8"))
names = {it["url"]: it["meta"].get("name") for it in items}
for (pkg, vc), it in zip(pending.items(), items):
    if it["meta"].get("name") not in failed_names:
        state[pkg] = vc
json.dump(state, open(state_path, "w"), indent=1, sort_keys=True)
