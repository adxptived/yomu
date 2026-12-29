#!/usr/bin/env python3
"""Verify Android string resources and Fastlane metadata across all supported locales."""

import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter

PLACEHOLDER_RE = re.compile(r'%(?:\d+\$)?[-#+0,(]*(?:\d+)?(?:\.\d+)?[bBhHsScCdoxXeEfgGaAtTn]')
BARE_PERCENT_RE = re.compile(r'%(?!%)(?!\d+\$[-#+0,(]*\d*(?:\.\d+)?[bBhHsScCdoxXeEfgGaAtTn])(?![-#+0,(]*\d*(?:\.\d+)?[bBhHsScCdoxXeEfgGaAtTn])')
UNESCAPED_APOS_RE = re.compile(r"(?<!\\)'")
BAD_ESCAPE_RE = re.compile(r'\\(?![\'\"nrt\\u@?])')

ROOTS = ['app', 'modules/core', 'modules/data', 'modules/feature', 'modules/compat']
DEFAULT_LOCALES = ['ru', 'de', 'fr', 'es']
FASTLANE_LOCALES = ['en-US', 'ru-RU', 'de-DE', 'fr-FR', 'es-ES']


def get_source_files():
    files = []
    for root_dir in ROOTS:
        if not os.path.isdir(root_dir):
            continue
        for dirpath, dirnames, filenames in os.walk(root_dir):
            if 'build' in dirnames:
                dirnames.remove('build')
            if dirpath.endswith(os.path.join('res', 'values')):
                for fn in sorted(filenames):
                    if fn.startswith('strings') and fn.endswith('.xml'):
                        files.append(os.path.join(dirpath, fn))
    return sorted(files)


def raw_text(el):
    parts = [el.text or '']
    for child in el:
        parts.append(ET.tostring(child, encoding='unicode'))
    return ''.join(parts)


def parse_xml(path):
    tree = ET.parse(path)
    root = tree.getroot()
    strings = {}
    plurals = {}
    arrays = {}
    untranslatable = set()
    duplicates = []

    for el in root:
        name = el.attrib.get('name')
        if not name:
            continue
        if el.attrib.get('translatable') == 'false':
            untranslatable.add(name)
            continue
        if el.tag == 'string':
            if name in strings:
                duplicates.append(('string', name))
            strings[name] = (raw_text(el), el.attrib.get('formatted', 'true'))
        elif el.tag == 'plurals':
            if name in plurals:
                duplicates.append(('plurals', name))
            items = {}
            for item in el:
                if item.tag == 'item':
                    q = item.attrib.get('quantity')
                    if q in items:
                        duplicates.append(('plural-item', f'{name}[{q}]'))
                    items[q] = raw_text(item)
            plurals[name] = items
        elif el.tag == 'string-array':
            if name in arrays:
                duplicates.append(('string-array', name))
            arrays[name] = [raw_text(item) for item in el if item.tag == 'item']
    return strings, plurals, arrays, untranslatable, duplicates


def placeholders(text):
    return Counter(PLACEHOLDER_RE.findall(text))


def check_text(dst, kind, key, txt, src_txt, formatted='true', alt_src_txt=None):
    errors = []
    if src_txt.strip() and not txt.strip():
        errors.append(f'{dst}: empty {kind} {key}')

    stripped = txt.strip()
    is_quoted = len(stripped) >= 2 and stripped.startswith('"') and stripped.endswith('"')
    if not is_quoted and UNESCAPED_APOS_RE.search(txt):
        errors.append(f'{dst}: unescaped apostrophe in {kind} {key}: {stripped[:80]}')

    m = BAD_ESCAPE_RE.search(txt)
    if m:
        errors.append(f'{dst}: bad escape {m.group(0)!r} in {kind} {key}')

    if formatted != 'false':
        sph = placeholders(src_txt)
        dph = placeholders(txt)
        if sph != dph:
            alt_ok = alt_src_txt is not None and placeholders(alt_src_txt) == dph
            if not alt_ok:
                errors.append(f'{dst}: placeholder mismatch in {kind} {key}: src={dict(sph)} dst={dict(dph)}')
        if sph:
            cleaned = txt.replace('%%', '')
            bare = BARE_PERCENT_RE.findall(cleaned)
            if bare:
                errors.append(f'{dst}: bare % in formatted {kind} {key}: {stripped[:80]}')

    return errors


def check_strings(locales):
    src_files = get_source_files()
    all_errors = []

    for loc in locales:
        loc_errors = []
        expected_q = {'one', 'few', 'many', 'other'} if loc == 'ru' else {'one', 'other'}

        for src in src_files:
            dst = src.replace(os.path.join('res', 'values'), os.path.join('res', f'values-{loc}'))
            if not os.path.exists(dst):
                loc_errors.append(f'missing file: {dst}')
                continue

            s_str, s_pl, s_arr, s_untr, _ = parse_xml(src)
            try:
                d_str, d_pl, d_arr, _, d_dup = parse_xml(dst)
            except ET.ParseError as exc:
                loc_errors.append(f'XML parse error in {dst}: {exc}')
                continue

            for kind, name in d_dup:
                loc_errors.append(f'{dst}: duplicate {kind} {name}')

            accidental = (set(d_str) | set(d_pl) | set(d_arr)) & s_untr
            if accidental:
                loc_errors.append(f'{dst}: translatable="false" entries copied: {sorted(accidental)}')

            for k in sorted(set(s_str) - set(d_str)):
                loc_errors.append(f'{dst}: missing string {k}')
            for k in sorted(set(d_str) - set(s_str) - s_untr):
                loc_errors.append(f'{dst}: extra string {k}')

            for k in sorted(set(s_pl) - set(d_pl)):
                loc_errors.append(f'{dst}: missing plural {k}')
            for k in sorted(set(d_pl) - set(s_pl) - s_untr):
                loc_errors.append(f'{dst}: extra plural {k}')

            for k in sorted(set(s_arr) - set(d_arr)):
                loc_errors.append(f'{dst}: missing string-array {k}')
            for k in sorted(set(d_arr) - set(s_arr) - s_untr):
                loc_errors.append(f'{dst}: extra string-array {k}')

            for k in sorted(set(s_str) & set(d_str)):
                stxt, sfmt = s_str[k]
                dtxt, _ = d_str[k]
                loc_errors.extend(check_text(dst, 'string', k, dtxt, stxt, sfmt))

            for k in sorted(set(s_pl) & set(d_pl)):
                dq = set(d_pl[k].keys())
                if not expected_q.issubset(dq):
                    loc_errors.append(f'{dst}: plural {k} missing quantities {sorted(expected_q - dq)}')
                other_src = s_pl[k].get('other', '')
                for q, dtxt in d_pl[k].items():
                    stxt = s_pl[k].get(q, other_src)
                    loc_errors.extend(check_text(dst, 'plurals', f'{k}[{q}]', dtxt, stxt, alt_src_txt=other_src))

            for k in sorted(set(s_arr) & set(d_arr)):
                if len(s_arr[k]) != len(d_arr[k]):
                    loc_errors.append(f'{dst}: array {k} length mismatch: src={len(s_arr[k])} dst={len(d_arr[k])}')
                else:
                    for idx, (stxt, dtxt) in enumerate(zip(s_arr[k], d_arr[k])):
                        loc_errors.extend(check_text(dst, 'string-array', f'{k}[{idx}]', dtxt, stxt))

        print(f'Locale {loc}: {len(loc_errors)} issue(s)')
        for err in loc_errors[:30]:
            print(f'  - {err}')
        if len(loc_errors) > 30:
            print(f'  ... and {len(loc_errors) - 30} more')
        all_errors.extend(loc_errors)

    return all_errors


def check_fastlane():
    base = os.path.join('fastlane', 'metadata', 'android')
    if not os.path.isdir(base):
        return []
    errors = []
    for loc in FASTLANE_LOCALES:
        d = os.path.join(base, loc)
        if not os.path.isdir(d):
            errors.append(f'fastlane: missing locale directory {d}')
            continue
        for req in ('title.txt', 'short_description.txt', 'full_description.txt'):
            p = os.path.join(d, req)
            if not os.path.isfile(p):
                errors.append(f'fastlane: missing {p}')
                continue
            text = open(p, encoding='utf-8').read().strip()
            if not text:
                errors.append(f'fastlane: empty {p}')
            if req == 'short_description.txt' and len(text) > 80:
                errors.append(f'fastlane: {p} exceeds 80 chars ({len(text)})')
        cl_dir = os.path.join(d, 'changelogs')
        if os.path.isdir(cl_dir):
            txts = [
                (int(fn[:-4]), fn)
                for fn in os.listdir(cl_dir)
                if fn.endswith('.txt') and fn[:-4].isdigit()
            ]
            if txts:
                _, latest_fn = max(txts)
                p = os.path.join(cl_dir, latest_fn)
                text = open(p, encoding='utf-8').read().strip()
                if len(text) > 500:
                    errors.append(f'fastlane: {p} exceeds 500 chars ({len(text)})')
    print(f'Fastlane metadata: {len(errors)} issue(s)')
    for err in errors:
        print(f'  - {err}')
    return errors


def main():
    locales = sys.argv[1:] if len(sys.argv) > 1 else DEFAULT_LOCALES
    errors = check_strings(locales) + check_fastlane()
    if errors:
        sys.exit(1)
    print('All localization checks passed.')


if __name__ == '__main__':
    main()
