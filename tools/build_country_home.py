"""Build the Country Home-class drone battlecarrier for the campaign and test mission.

The user's own art (December 9, 2026). Run extract_supplied_ship_sprite.py
first. The hand-edited .ship defines the geometry. The Assault variant defines
the starting weapons and flux allocation for the recoverable Standard variant.

Usage: python -I tools/build_country_home.py
"""
from pathlib import Path
import csv, hashlib, io, json, re
import cv2
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / 'graphics/source/supplied_ship_20261209'
ID = 'chief_navigator_country_home'
VARIANT = ID + '_Standard'
COMMAND_DRIVER = ID + '_driver'
COMMAND_SLOTS = {'WS 011': COMMAND_DRIVER, 'WS 012': COMMAND_DRIVER}
DISPLAY_NAME = 'Country Home'
DESIGNATION = 'Drone Battlecarrier'
SPRITE = 'graphics/ships/chief_navigator_country_home.png'
MISSION = 'chief_navigator_country_home_test'

# The hand-edited hull and AI fit are authoritative.
def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + '\n', encoding='utf-8')


def upsert_row(path, key, fields):
    data = path.read_bytes() if path.exists() else b''
    lines = data.splitlines(keepends=True)
    newline = '\r\n' if b'\r\n' in data else '\n'
    buffer = io.StringIO(newline='')
    csv.writer(buffer, lineterminator=newline).writerow(fields)
    row = buffer.getvalue().encode('utf-8')
    matches = [i for i, line in enumerate(lines)
               if key in next(csv.reader([line.decode('utf-8-sig')]), [])[:2]]
    assert len(matches) <= 1, (path, key)
    if matches:
        lines[matches[0]] = row
        path.write_bytes(b''.join(lines))
    else:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data + (newline.encode() if data and not data.endswith(b'\n') else b'') + row)


def main():
    # Current art: the user's teal recolor, already cut out and cropped in GIMP
    # (December 9, 2026). The earlier cream cutout (ship_keyed.png, from
    # extract_supplied_ship_sprite.py) is kept as source history.
    image = Image.open(ART / 'supplied_v3_teal.png').convert('RGBA')
    width, height = image.size
    assert (width, height) == (739, 348), image.size
    pixels = np.array(image)
    sprite = ROOT / SPRITE
    sprite.parent.mkdir(parents=True, exist_ok=True)
    image.save(sprite)
    assert np.array_equal(np.array(Image.open(sprite).convert('RGBA')), pixels)

    hull = json.loads(re.sub(r'#[^\n]*', '', (ROOT / f'data/hulls/{ID}.ship').read_text('utf-8-sig')))
    assert [width, height] == [hull['width'], hull['height']]
    assert hull['builtInWeapons'] == COMMAND_SLOTS
    center = hull['center']
    origin = [center[0], height - center[1]]
    radius = hull['collisionRadius']
    slots, engines = hull['weaponSlots'], hull['engineSlots']
    def pixel(x, y):
        return (round(origin[0] - y), round(origin[1] - x))
    placements = [(*pixel(*s['locations']), s['size'], s['id']) for s in slots]
    outline = np.array([pixel(*pair) for pair in zip(*[iter(hull['bounds'])] * 2)])
    mask = (pixels[:, :, 3] >= 96).astype(np.uint8)
    count, labels, stats, _ = cv2.connectedComponentsWithStats(mask, 8)
    component = (labels == 1 + np.argmax(stats[1:, cv2.CC_STAT_AREA])).astype(np.uint8)

    variant = json.loads((ROOT / f'data/variants/{ID}_Assault.variant').read_text('utf-8-sig'))
    variant.update(displayName='Standard', variantId=VARIANT)
    fitted = {k: w for group in variant['weaponGroups'] for k, w in group['weapons'].items()}
    assert set(fitted) == {s['id'] for s in slots}
    assert COMMAND_SLOTS.items() <= fitted.items()
    write_json(ROOT / f'data/variants/{VARIANT}.variant', variant)

    csvpath = ROOT / 'data/hulls/ship_data.csv'
    header = next(csv.reader(io.StringIO(csvpath.read_text(encoding='utf-8-sig'))))
    values = {'name': DISPLAY_NAME, 'id': ID, 'designation': DESIGNATION, 'tech/manufacturer': 'Domain',
              'system id': 'chief_navigator_command_arc', 'fleet pts': 120, 'hitpoints': 50000, 'armor rating': 2300,
              'max flux': 40000, '8/6/5/4%': 30000, 'flux dissipation': 2000, 'ordnance points': 425,
              'fighter bays': len(variant['wings']), 'max speed': 30, 'acceleration': 10, 'deceleration': 8,
              'max turn rate': 6, 'turn acceleration': 4, 'mass': 12000, 'shield type': 'FRONT',
              'shield arc': 300, 'shield upkeep': 1, 'shield efficiency': 0.8,
              'min crew': 0, 'max crew': 0, 'cargo': 400, 'fuel': 800, 'fuel/ly': 12, 'range': 40,
              'max burn': 7, 'base value': 900000, 'CR to deploy': 20, 'peak CR sec': 900,
              'CR loss/sec': 0.25, 'supplies/rec': 80, 'supplies/mo': 80,
              'hints': 'HIDE_IN_CODEX',
              'tags': 'threat, no_auto_penalty, restricted, no_sell, no_dealer, no_bp_drop, no_autofit, hide_in_codex, no_derelict',
              'rarity': 0, 'breakProb': 0.5, 'minPieces': 3, 'maxPieces': 5}
    assert set(values) <= set(header), set(values) - set(header)
    upsert_row(csvpath, ID, [values.get(k, '') for k in header])
    upsert_row(ROOT / 'data/strings/descriptions.csv', ID, [ID, 'SHIP',
        'A battlecarrier built around a captive swarm of Threat fragments. Its swept wings carry a broad gun line, and its command swarms turn hostile swarms to its side.',
        '', '', '', '', 'Swarm battlecarrier.'])

    mission = ROOT / 'data/missions' / MISSION
    mission.mkdir(parents=True, exist_ok=True)
    icon = image.copy()
    icon.thumbnail((256, 256))
    icon.save(mission / 'icon.png')
    write_json(mission / 'descriptor.json', {'title': DISPLAY_NAME + ' Test', 'difficulty': 'HARD',
        'icon': 'icon.png', 'background': 'graphics/backgrounds/background4.jpg'})
    (mission / 'mission_text.txt').write_text(
        f'Command an Onslaught, an Astral, an Eagle and two Hammerheads against the {DISPLAY_NAME}-class drone battlecarrier.\n\n'
        'It surrounds itself with a Defense Swarm and sends command swarms at your ships from two launchers.\n',
        encoding='utf-8')
    upsert_row(ROOT / 'data/missions/mission_list.csv', MISSION, [MISSION, ''])

    overlay = Image.new('RGBA', image.size, (40, 40, 40, 255))
    overlay.alpha_composite(image)
    draw = ImageDraw.Draw(overlay)
    draw.line([tuple(map(int, p)) for p in outline] + [tuple(map(int, outline[0]))], fill=(70, 255, 110, 255))
    for px, py, size, sid in placements:
        r = {'LARGE': 9, 'MEDIUM': 6, 'SMALL': 4}[size]
        color = {'LARGE': '#ffb65c', 'MEDIUM': '#e179ff', 'SMALL': '#5dc9ff'}[size]
        draw.ellipse((px - r, py - r, px + r, py + r), outline=color, width=2)
    for e in engines:
        lx, ly = e['location']
        px, py = origin[0] - ly, origin[1] - lx
        draw.rectangle((px - e['width'] / 2, py, px + e['width'] / 2, py + 4), fill='#ff6969')
    overlay.resize((width * 2, height * 2), Image.NEAREST).save(ART / 'collision_and_mounts.png')

    polymask = np.zeros_like(mask)
    cv2.fillPoly(polymask, [outline.astype(np.int32)], 1)
    coverage = float(np.count_nonzero(polymask & component)) / np.count_nonzero(component)
    assert coverage > 0.99, coverage
    write_json(ART / 'geometry_audit.json', {
        'source_sha256': hashlib.sha256((ART / 'supplied_v3_teal.png').read_bytes()).hexdigest(),
        'runtime_sha256': hashlib.sha256(sprite.read_bytes()).hexdigest(), 'size': [width, height],
        'center_bottom_left': center, 'collision_radius': radius, 'bounds_vertices': len(outline),
        'silhouette_coverage': coverage, 'weapon_slots': len(placements),
        'launch_bays': 0, 'engines': len(engines), 'provisional_balance': True})
    print(f'Built {DISPLAY_NAME}: {width}x{height}, radius {radius}, {len(outline)} bounds vertices, '
          f'{coverage:.2%} coverage, {len(placements)} turrets, {len(engines)} engines, 0 bays.')


if __name__ == '__main__':
    main()
