"""ينشر مجموعة تطبيقات من روابط مباشرة (incoming/batch.json) في خطوة واحدة."""
import json, os, shutil, subprocess, sys

MAIN = sys.argv[1]
items = json.load(open("incoming/batch.json", encoding="utf-8"))
ok, failed = [], []
for i, it in enumerate(items):
    d = f"/tmp/batch/{i}"
    shutil.rmtree(d, ignore_errors=True)
    os.makedirs(d)
    print(f"::group::[{i+1}/{len(items)}] {it['meta'].get('name')}", flush=True)
    try:
        subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", f"{d}/part-0000", it["url"]], check=True)
        json.dump(it["meta"], open(f"{d}/meta.json", "w", encoding="utf-8"), ensure_ascii=False)
        for f in ("/tmp/old_tag", "/tmp/summary"):
            if os.path.exists(f):
                os.remove(f)
        subprocess.run([sys.executable, "tools/process_upload.py", MAIN], check=True, env={**os.environ, "INC": d})
        if os.path.exists("/tmp/old_tag"):
            subprocess.run(["gh", "release", "delete", open("/tmp/old_tag").read().strip(), "-y", "--cleanup-tag"])
        ok.append(it["meta"].get("name"))
    except Exception as e:
        print("FAILED:", e, flush=True)
        failed.append(it["meta"].get("name"))
    finally:
        shutil.rmtree(d, ignore_errors=True)
        print("::endgroup::", flush=True)

open("/tmp/summary", "w").write(f"{len(ok)} apps")
print("OK:", ok)
print("FAILED:", failed)
open("/tmp/batch_failed", "w").write("\n".join(failed))
