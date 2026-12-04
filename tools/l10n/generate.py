#!/usr/bin/env python3
"""
Writes app/src/main/res/values*/strings.xml for the 16 translated locales. English goes to the
default values/ folder, so any language outside the 17 falls back to English (as on the web);
The Korean strings in values-ko/ supply the dictionary keys. Each policy follows the matching web locale.

- Rows marked 그대로 in the Figma handoff (node 311-3097) are copied from the web dictionaries at
  the matching web checkout (elpalaiso/tokipin, locales/demo and locales/site). The web
  dictionaries are keyed by the Korean source sentence, so each resource is looked up by its own
  Korean text in values-ko (never by position: reordering a JSON file changes nothing). The TP ids
  below document the handoff row.
- Rows marked 조정 / 별도 come from tools/l10n/app_strings.py.
- Native-only resource labels in XML_ONLY stay in each locale’s strings.xml. Scene packs are copied unchanged.
- Development-only strings without explicit translations, the brand name and pure number formats are excluded.

Usage: python3 tools/l10n/generate.py <path to a checkout of the web repo's locales directory>
"""
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from xml.sax.saxutils import escape

from app_strings import APP, LANGS

WEB = {  # resource id -> (domain, TP number)
    "cd_close": ("demo", 3), "cd_search": ("demo", 55), "cd_new_record": ("demo", 74), "cd_view_menu": ("demo", 75),
    "view_menu_title": ("demo", 75), "cancel": ("demo", 80), "undo": ("demo", 84), "loading": ("site", 160),
    "settings": ("demo", 2), "settings_haptics": ("demo", 4), "settings_haptics_body": ("demo", 5),
    "settings_export": ("demo", 6), "settings_storage_title": ("demo", 8), "editor_cancel": ("demo", 80),
    "cd_delete": ("demo", 81), "item_delete": ("demo", 81), "kind_word": ("demo", 92), "kind_emoji": ("demo", 93),
    "kind_place": ("demo", 94), "kind_time": ("demo", 95), "editor_invalid_time": ("demo", 98),
    "editor_invalid_emoji": ("demo", 99), "cd_select_items": ("demo", 119),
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
    # Shared story, settings and theme rows added after the original handoff.
    "onboarding_story": ("demo", None), "onboarding_theme_hint": ("demo", None),
    "settings_export_short": ("demo", None), "settings_import_short": ("demo", None),
    "settings_import_stories": ("demo", None), "settings_theme": ("demo", None),
    "story_name": ("demo", None), "story_write": ("demo", None), "story_placeholder": ("demo", None),
    "cd_story_back": ("demo", None), "cd_save_story": ("demo", None),
    "delete_day_with_story": ("demo", None), "delete_last_with_story": ("demo", None),
    "deleted_with_story": ("demo", None), "day_deleted_with_story": ("demo", None),
    "theme_cocoa": ("demo", None), "theme_moon": ("demo", None),
    "theme_sage": ("demo", None), "theme_ink": ("demo", None),
}

# Native resource wording and format arguments are maintained in each locale's strings.xml.
# The web has separate add/edit actions; the native editor uses the IME's Done action.
XML_ONLY = {
    "cd_confirm_item", "cd_story", "cd_story_count", "story_count", "settings_import_done_stories",
    "settings_section_general", "settings_section_records", "settings_section_help",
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


def resources(res, folder):
    root = ET.parse(Path(res) / folder / "strings.xml").getroot()
    return {node.attrib["name"]: node for node in root if node.tag in ("string", "plurals")}


def source_names(res):
    return [name for name, node in resources(res, "values-ko").items()
            if node.get("translatable") != "false" and (not name.startswith("debug_") or name in APP)]


def plain(text):
    return re.sub(r"\\(.)", lambda m: "\n" if m[1] == "n" else m[1], text)


def string_texts(res, folder):
    return {name: plain(node.text or "") for name, node in resources(res, folder).items() if node.tag == "string"}


QUANTITIES = ("zero", "one", "two", "few", "many", "other")


def web_value(rid, source, domain, tp, dictionary, lang):
    plural = source.tag == "plurals"
    key = plain(source.findtext("item[@quantity='other']") if plural else source.text).replace("%1$d", "{count}")
    if key not in dictionary:
        row = f" (TP-{tp:04d})" if tp is not None else ""
        raise SystemExit(f"{rid}{row}: {key!r} is not a key of locales/{domain}/{lang}.json")
    value = dictionary[key]
    forms = value if isinstance(value, dict) else {"other": value}
    if (isinstance(value, dict) and not plural) or "other" not in forms or forms.keys() - set(QUANTITIES):
        raise SystemExit(f"{lang}/{rid}: invalid plural forms {value!r}")
    converted = {}
    for quantity, text in forms.items():
        if not isinstance(text, str) or not text or text.count("{count}") != key.count("{count}"):
            raise SystemExit(f"{lang}/{rid}: invalid text or count in {text!r}")
        converted[quantity] = text.replace("{count}", "%1$d")
        if "{" in converted[quantity] or "}" in converted[quantity]:
            raise SystemExit(f"{lang}/{rid}: unexpected placeholder in {text!r}")
    return converted if plural else converted["other"]


def render(rid, value):
    if isinstance(value, str):
        return f'<string name="{rid}">{android(value)}</string>'
    items = [f'        <item quantity="{q}">{android(value[q])}</item>' for q in QUANTITIES if q in value]
    return "\n".join([f'<plurals name="{rid}">', *items, "    </plurals>"])


def translated_xml(path, translations):
    template = path.read_text(encoding="utf-8")
    parser = ET.XMLParser(target=ET.TreeBuilder(insert_comments=True))
    root = ET.fromstring(template, parser=parser)
    rows = {}
    for index, node in enumerate(root):
        if node.tag not in ("string", "plurals"):
            continue
        name = node.attrib["name"]
        if name in rows:
            raise SystemExit(f"{path}: duplicate resource {name}")
        rows[name] = (index, node)
    for rid in XML_ONLY:
        if rid not in rows or not (rows[rid][1].text or "").strip():
            raise SystemExit(f"{path}: missing native translation for {rid}")

    changed = False
    for rid, value in translations.items():
        if rid in rows:
            index, node = rows[rid]
            if node.tag == "plurals":
                current = {item.attrib["quantity"]: plain(item.text or "") for item in node}
            else:
                current = plain(node.text or "")
            if current == value:
                continue
            replacement = ET.fromstring(render(rid, value))
            replacement.tail = node.tail
            root[index] = replacement
        else:
            root[-1].tail = "\n    "
            addition = ET.fromstring(render(rid, value))
            addition.tail = "\n"
            root.append(addition)
        changed = True
    if not changed:
        return template
    # ElementTree preserves whitespace and comments inside the root. Keep the file header and final newline too.
    start = template.index("<resources")
    end = template.rindex("</resources>") + len("</resources>")
    return template[:start] + ET.tostring(root, encoding="unicode") + template[end:]


def main(locales, res):
    locales, res = Path(locales), Path(res)
    expected = set(source_names(res))
    produced = set(WEB) | set(APP) | XML_ONLY
    missing, extra = sorted(expected - produced), sorted(produced - expected)
    if missing or extra:
        raise SystemExit(f"Korean source and translations differ.\n  missing translations: {missing}\n  not in the source: {extra}")
    for rid, values in APP.items():
        if len(values) != len(LANGS):
            raise SystemExit(f"{rid}: {len(values)} values for {len(LANGS)} languages")
    korean = resources(res, "values-ko")
    # Stage every language before writing so a missing translation never partially updates resources.
    outputs = {}
    for i, lang in enumerate(LANGS):
        dicts = {d: json.loads((locales / d / f"{lang}.json").read_text(encoding="utf-8")) for d in ("demo", "site")}
        translations = {rid: web_value(rid, korean[rid], domain, tp, dicts[domain], lang)
                        for rid, (domain, tp) in WEB.items()}
        translations.update({rid: values[i] for rid, values in APP.items()})
        path = res / FOLDER[lang] / "strings.xml"
        outputs[path] = translated_xml(path, translations).encode("utf-8")

    # The sample loader consumes the web's complete scene pack, including stories and example inputs.
    reference = json.loads((locales / "samples" / "en.json").read_bytes())
    for tag, folder in {**FOLDER, "ko": "values-ko"}.items():
        data = (locales / "samples" / f"{tag}.json").read_bytes()
        pack = json.loads(data)
        if (not pack.get("firstWord") or not pack.get("searchPlace")
                or set(pack["scenes"]) != set(reference["scenes"])
                or set(pack["stories"]) != set(reference["stories"])):
            raise SystemExit(f"Incomplete sample scene pack for {tag}")
        outputs[res / folder.replace("values", "raw", 1) / "sample_scenes.json"] = data
    for path, data in outputs.items():
        if not path.is_file() or path.read_bytes() != data:
            path.parent.mkdir(exist_ok=True, parents=True)
            path.write_bytes(data)


if __name__ == "__main__":
    main(sys.argv[1], Path(__file__).resolve().parents[2] / "app/src/main/res")
