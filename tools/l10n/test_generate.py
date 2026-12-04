#!/usr/bin/env python3
"""Check shipped translations, reproducibility and validation against a web checkout."""
import json
import random
import shutil
import sys
import tempfile
from pathlib import Path

from generate import FOLDER, main, string_texts

locales = Path(sys.argv[1])
res = Path(__file__).resolve().parents[2] / "app/src/main/res"


def snapshot(root):
    paths = [*root.glob("values*/strings.xml"), *root.glob("raw*/sample*.json")]
    return {p.relative_to(root): p.read_bytes() for p in paths}


def write_json(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")


# Check the packaged files before generating, including the English fallback.
korean = string_texts(res, "values-ko")
policy_keys = {rid: key for rid, key in korean.items() if rid == "terms" or rid.startswith(("privacy_", "terms_", "policy_"))}
for tag, folder in {**FOLDER, "ko": "values-ko"}.items():
    approved = json.loads((locales / "site" / f"{tag}.json").read_bytes())
    bundled = string_texts(res, folder)
    for rid, key in policy_keys.items():
        if bundled.get(rid) != approved[key]:
            raise SystemExit(f"{tag}: bundled {rid} differs from the web policy")
    raw = res / folder.replace("values", "raw", 1)
    if (raw / "sample_scenes.json").read_bytes() != (locales / "samples" / f"{tag}.json").read_bytes():
        raise SystemExit(f"{tag}: bundled sample scenes differ from the web")
    if (raw / "sample_words.json").exists():
        raise SystemExit(f"{tag}: obsolete sample_words.json still bundled")
print(f"ok: {len(policy_keys)} policy strings and the sample scenes match the web in every locale")

with tempfile.TemporaryDirectory() as tmp:
    fixture = Path(tmp)
    output = fixture / "res"
    shuffled = fixture / "locales"
    shutil.copytree(res, output)
    shutil.copytree(locales, shuffled)
    before = snapshot(output)
    main(locales, output)
    if snapshot(output) != before:
        raise SystemExit("bundled resources are out of date; run tools/l10n/generate.py with the web locales")

    rng = random.Random(7)
    for domain in ("demo", "site"):
        for path in (shuffled / domain).glob("*.json"):
            items = list(json.loads(path.read_bytes()).items())
            rng.shuffle(items)
            write_json(path, dict(items))
    main(shuffled, output)
    if snapshot(output) != before:
        raise SystemExit("shuffling the dictionaries changed bundled resources")
    print(f"ok: {len(before)} resource files unchanged across regeneration and shuffled dictionaries")

    # A web change and a stale generated Android label should be updated. A native-only row
    # in the same XML is authoritative and must survive. Exercise a changed plural as well.
    en = shuffled / "demo/en.json"
    data = json.loads(en.read_bytes())
    data["진동"] = "Vibration (changed)"
    data["조각 {count}개와 이야기 삭제"]["other"] = "Delete {count} moments (changed)"
    write_json(en, data)
    file = output / "values/strings.xml"
    shipped = file.read_text(encoding="utf-8")
    original = string_texts(output, "values")
    file.write_text(shipped.replace(original["cd_story_count"], "Native %1$s / %2$s")
                    .replace(original["editor_need_one"], "Stale Android value"), encoding="utf-8")
    main(shuffled, output)
    regenerated = string_texts(output, "values")
    if (regenerated["settings_haptics"] != "Vibration (changed)"
            or regenerated["cd_story_count"] != "Native %1$s / %2$s"
            or regenerated["editor_need_one"] != original["editor_need_one"]
            or 'quantity="other">Delete %1$d moments (changed)</item>' not in file.read_text(encoding="utf-8")):
        raise SystemExit("regeneration did not respect web, Android and native XML sources")
    changed = snapshot(output)
    main(shuffled, output)
    if snapshot(output) != changed:
        raise SystemExit("regenerating the same translations twice produced different output")
    print("ok: web strings and plurals update, Android translations regenerate, and native labels survive")

    # A missing later language must not partially commit a valid change in an earlier one.
    data["진동"] = "Another change"
    write_json(en, data)
    ja = shuffled / "demo/ja.json"
    japanese = json.loads(ja.read_bytes())
    del japanese["진동"]
    write_json(ja, japanese)
    try:
        main(shuffled, output)
    except SystemExit as failure:
        if "settings_haptics" not in str(failure) or "ja.json" not in str(failure):
            raise
    else:
        raise SystemExit("generation with a missing Japanese key should fail")
    if snapshot(output) != changed:
        raise SystemExit("a failed generation changed some files")
    print("ok: a missing key fails without touching any file")
