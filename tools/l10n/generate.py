#!/usr/bin/env python3
"""
Writes app/src/main/res/values*/strings.xml for the 16 translated locales. English goes to the
default values/ folder, so any language outside the 17 falls back to English (as on the web);
The Korean strings in values-ko/ supply the dictionary keys. Policy translations follow the English web copy.

- Rows marked 그대로 in the Figma handoff (node 311-3097) are copied from the web dictionaries at
  the matching web checkout (elpalaiso/tokipin, locales/demo and locales/site). The web
  dictionaries are keyed by the Korean source sentence, so each resource is looked up by its own
  Korean text in values-ko (never by position: reordering a JSON file changes nothing). The TP ids
  below document the handoff row.
- Rows marked 조정 / 별도 come from tools/l10n/app_strings.py.
- Development-only strings without explicit translations, the brand name and pure number formats are excluded.

Usage: python3 tools/l10n/generate.py <path to a checkout of the web repo's locales directory>
"""
import json, os, re, sys
from xml.sax.saxutils import escape

sys.path.insert(0, os.path.dirname(__file__))
from app_strings import APP, LANGS  # noqa: E402

WEB = {  # resource id -> (domain, TP number)
    "cd_close": ("demo", 3), "cd_search": ("demo", 55), "cd_new_record": ("demo", 74), "cd_view_menu": ("demo", 75),
    "view_menu_title": ("demo", 75), "cancel": ("demo", 80), "undo": ("demo", 84), "loading": ("site", 160),
    "settings": ("demo", 2), "settings_haptics": ("demo", 4), "settings_haptics_body": ("demo", 5),
    "settings_export": ("demo", 6), "settings_storage_title": ("demo", 8), "editor_cancel": ("demo", 80),
    "cd_delete": ("demo", 81), "item_delete": ("demo", 81), "kind_word": ("demo", 92), "kind_emoji": ("demo", 93),
    "kind_place": ("demo", 94), "kind_time": ("demo", 95), "editor_invalid_time": ("demo", 98),
    "editor_invalid_emoji": ("demo", 99), "cd_confirm_item": ("demo", 112), "cd_select_items": ("demo", 119),
    "cd_save_record": ("demo", 120), "move_up": ("demo", 124), "move_down": ("demo", 125),
    "editor_item_deleted": ("demo", 136), "editor_retry": ("site", 169), "today": ("demo", 72),
    "time_picker_cancel": ("demo", 80), "cd_add_time": ("demo", 133), "view_daily": ("demo", 47),
    "day_empty": ("demo", 69), "view_records": ("demo", 48), "view_month": ("demo", 49), "search_none": ("demo", 86),
    "search_hint": ("demo", 89), "cd_close_search": ("demo", 91), "privacy_policy": ("demo", 10), "terms": ("demo", 11),
    "policy_revision": ("site", 175), "privacy_lead": ("site", 176), "privacy_h1": ("site", 177),
    "privacy_b1": ("site", 178), "privacy_h2": ("site", 179), "privacy_b2": ("site", 180), "privacy_h3": ("site", 181),
    "privacy_b3": ("site", 182), "privacy_h4": ("site", 183), "privacy_b4": ("site", 184), "privacy_h5": ("site", 185),
    "terms_lead": ("site", 188), "terms_h1": ("site", 189), "terms_b1": ("site", 190), "terms_h2": ("site", 191),
    "terms_b2": ("site", 192), "terms_h3": ("site", 193), "terms_b3": ("site", 194), "terms_h4": ("site", 195),
    "usage_label": ("demo", 348), "usage_prompt": ("demo", 349), "usage_body": ("demo", 350),
    "usage_share": ("demo", 351), "usage_later": ("demo", 352),
    "privacy_usage_body": ("site", 353), "privacy_usage_title": ("site", 354),
    # Revised policy copy published on the website. These rows have no original handoff number.
    "privacy_b5": ("site", None), "terms_b4": ("site", None),
    "privacy_usage_choice": ("site", None), "privacy_usage_transfer": ("site", None),
    "privacy_google_info": ("site", None), "privacy_google_retention": ("site", None),
    "privacy_google_contact": ("site", None), "privacy_web_title": ("site", None),
    "privacy_web_body": ("site", None), "privacy_support_title": ("site", None),
    "privacy_support_body": ("site", None), "terms_practice_title": ("site", None),
    "terms_practice_body": ("site", None),
    "usage_later_hint": ("demo", 356),
    "onboarding_day_swipe": ("demo", 59),
    "onboarding_day_zoom": ("demo", 60),
    "onboarding_records_swipe": ("demo", 61),
    "onboarding_records_zoom": ("demo", 62),
    "onboarding_month_scroll": ("demo", 63),
    "onboarding_month_zoom": ("demo", 64),
    "onboarding_year_open": ("demo", 65),
    "onboarding_open_day": ("demo", 66),
    "onboarding_run_action": ("demo", 67),
    "onboarding_dismiss_guide": ("demo", 68),
    "onboarding_replay_editor": ("demo", 97),
    "onboarding_first_save": ("demo", 102),
    "onboarding_record_saved": ("demo", 103),
    "onboarding_record_cleared": ("demo", 104),
    "onboarding_write_place": ("demo", 113),
    "onboarding_write_word": ("demo", 114),
    "onboarding_save_guide": ("demo", 115),
    "onboarding_dismiss_editor": ("demo", 127),
    "onboarding_emoji_tool": ("demo", 129),
    "onboarding_add_time": ("demo", 134),
    "onboarding_replay_explore": ("demo", 135),

    "settings_import": ("demo", 367),
    "settings_import_body": ("demo", 368),
    "settings_import_summary": ("demo", 369),
    "settings_import_new": ("demo", 370),
    "settings_import_existing": ("demo", 371),
    "settings_import_drafts": ("demo", 372),
    "settings_import_confirm": ("demo", 373),
    "settings_import_done": ("demo", 374),
    "settings_import_none": ("demo", 375),
    "settings_import_invalid": ("demo", 376),

    # TP-0198 is split per tool on Android so each uses the web's own phrase (TP-0108…0111).
    "cd_tool_word": ("demo", 108), "cd_tool_emoji": ("demo", 109), "cd_tool_place": ("demo", 110), "cd_tool_time": ("demo", 111),
}

FOLDER = {  # English is the default (fallback) folder; Korean lives in values-ko
    "en": "values", "ja": "values-ja", "de": "values-de", "fr": "values-fr", "id": "values-in", "vi": "values-vi",
    "tr": "values-tr", "ru": "values-ru", "hi": "values-hi", "th": "values-th", "pt-BR": "values-pt-rBR",
    "es-ES": "values-es-rES", "es-419": "values-b+es+419", "zh-Hans": "values-b+zh+Hans",
    "zh-Hant-TW": "values-b+zh+Hant+TW", "zh-Hant-HK": "values-b+zh+Hant+HK",
}


def android(text: str) -> str:
    s = escape(text).replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    if s.startswith("@") or s.startswith("?"):
        s = "\\" + s
    return s


def source_names(res: str):
    """Every user-facing name in the Korean source (values-ko); debug_* without explicit translations and untranslatable strings excluded."""
    text = open(os.path.join(res, "values-ko", "strings.xml"), encoding="utf-8").read()
    names = re.findall(r'<(?:string|plurals) name="([^"]+)"(?![^>]*translatable="false")', text)
    return [n for n in names if not n.startswith("debug_") or n in APP]


def string_texts(res: str, folder: str):
    """Plain string resources, unescaped to the text used in web dictionaries."""
    text = open(os.path.join(res, folder, "strings.xml"), encoding="utf-8").read()
    out = {}
    for name, value in re.findall(r'<string name="([^"]+)"[^>]*>(.*?)</string>', text, re.S):
        out[name] = value.replace("\\n", "\n").replace("\\'", "'").replace('\\"', '"').replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    return out


def main(locales: str, res: str):
    expected = set(source_names(res))
    produced = set(WEB) | set(APP)
    missing, extra = sorted(expected - produced), sorted(produced - expected)
    if missing or extra:
        raise SystemExit(f"Korean source and translations differ.\n  missing translations: {missing}\n  not in the source: {extra}")
    for rid, values in APP.items():
        if len(values) != len(LANGS):
            raise SystemExit(f"{rid}: {len(values)} values for {len(LANGS)} languages")
    korean = string_texts(res, "values-ko")
    # Every language is checked and prepared first; files are written only when all of them pass,
    # so a missing key in one language never leaves the others half regenerated.
    outputs = {}
    for i, lang in enumerate(LANGS):
        dicts = {d: json.load(open(os.path.join(locales, d, f"{lang}.json"), encoding="utf-8")) for d in ("demo", "site")}
        out = ['<?xml version="1.0" encoding="utf-8"?>',
               f"<!-- Generated by tools/l10n/generate.py ({lang}). Edit app_strings.py or the web dictionaries, not this file. -->",
               "<resources>"]
        for rid, (domain, tp) in WEB.items():
            key = korean[rid].replace("%1$d", "{count}")
            if key not in dicts[domain]:
                row = f" (TP-{tp:04d})" if tp is not None else ""
                raise SystemExit(f"{rid}{row}: {key!r} is not a key of locales/{domain}/{lang}.json")
            value = dicts[domain][key]
            if "{count}" in key:
                if not isinstance(value, str) or value.count("{count}") != 1:
                    raise SystemExit(f"{rid}: expected one {{count}} in {value!r}")
                value = value.replace("{count}", "%1$d")
            if not isinstance(value, str) or "{" in value:
                raise SystemExit(f"{rid}: web value is not a plain string: {value!r}")
            out.append(f'    <string name="{rid}">{android(value)}</string>')
        for rid, values in APP.items():
            value = values[i]
            if isinstance(value, dict):
                out.append(f'    <plurals name="{rid}">')
                for q in ("zero", "one", "two", "few", "many", "other"):
                    if q in value:
                        out.append(f'        <item quantity="{q}">{android(value[q])}</item>')
                out.append("    </plurals>")
            else:
                out.append(f'    <string name="{rid}">{android(value)}</string>')
        out.append("</resources>\n")
        outputs[os.path.join(res, FOLDER[lang], "strings.xml")] = "\n".join(out)
    # Keep all sample vocabulary offline using Android's normal locale selection for raw resources.
    tokens = set(json.load(open(os.path.join(locales, "samples", "en.json"), encoding="utf-8")))
    for tag, folder in {**FOLDER, "ko": "values-ko"}.items():
        text = open(os.path.join(locales, "samples", f"{tag}.json"), encoding="utf-8").read()
        words = json.loads(text)
        if set(words) != tokens or any(not isinstance(v, str) or not v for v in words.values()):
            raise SystemExit(f"Incomplete sample vocabulary for {tag}")
        outputs[os.path.join(res, folder.replace("values", "raw", 1), "sample_words.json")] = (
            json.dumps(words, ensure_ascii=False, sort_keys=True, indent=2) + "\n"
        )
    for path, text in outputs.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        open(path, "w", encoding="utf-8").write(text)


if __name__ == "__main__":
    main(sys.argv[1], os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "res"))
