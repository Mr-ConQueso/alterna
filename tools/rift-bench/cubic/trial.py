"""Run the optimized terrain pass on NeoForge 1.21.1 with and without Better Cubic Chunks."""
import argparse
import json
from pathlib import Path
import shutil
import subprocess

import kernel

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('bcc', type=Path, help='Unmodified 1.21.1 NeoForge Better Cubic Chunks JAR')
    parser.add_argument('dest', type=Path)
    parser.add_argument('--cubic', action='store_true')
    parser.add_argument('--mouth-first', action='store_true', help='Request 17 surface sections before the full depth')
    parser.add_argument('--resolve', action='store_true', help='Allow Gradle to populate an empty 1.21.1 dependency cache')
    args = parser.parse_args()
    if args.mouth_first and not args.cubic:
        parser.error('--mouth-first requires --cubic')
    base = args.dest
    base.mkdir(parents=True, exist_ok=False)
    shutil.copytree(ROOT / 'gradle', base / 'gradle')
    for f in ['gradlew', 'settings.gradle']:
        shutil.copy(ROOT / f, base)
    shutil.copy(HERE / 'build.gradle', base)
    shutil.copy(args.bcc, base / 'bcc.jar')
    java = base / 'src/main/java/benchmark'
    java.mkdir(parents=True)
    for f in HERE.glob('*.java'):
        shutil.copy(f, java)
    kernel.prepare(java.parent)
    resources = base / 'src/main/resources'
    (resources / 'META-INF').mkdir(parents=True)
    (resources / 'META-INF/neoforge.mods.toml').write_text('''modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
[[mods]]
modId="riftbench"
version="1.0"
displayName="Rift benchmark"
''')

    def write(path, data):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(data))

    # Keep identical seed, dimension, noise, biomes and feature data in both engines.
    data = resources / 'data'
    preset = json.loads((ROOT / 'src/main/resources/data/minecraft/worldgen/world_preset/normal.json').read_text())
    preset['dimensions']['minecraft:overworld']['type'] = 'minecraft:overworld'
    write(data / 'minecraft/worldgen/world_preset/flat.json', preset)
    write(data / 'minecraft/dimension_type/overworld.json', dict(
        ambient_light=0.0, bed_works=True, coordinate_scale=1.0, effects='minecraft:overworld',
        has_ceiling=False, has_raids=True, has_skylight=True, height=1024, min_y=-704,
        infiniburn='#minecraft:infiniburn_overworld', logical_height=384, monster_spawn_block_light_limit=0,
        monster_spawn_light_level=dict(type='minecraft:uniform', max_inclusive=7, min_inclusive=0),
        natural=True, piglin_safe=False, respawn_anchor_works=False, ultrawarm=False))
    if args.cubic:
        write(data / 'bettercubicchunks/tags/dimension_type/cubic.json', dict(values=['minecraft:overworld']))
        write(base / 'run/config/bettercubicchunks.json', dict(positionPacking='VANILLA', depthBelowSurface=-1,
                                                              maxConcurrentCubeGeneration=5))
    write(data / 'riftbench/neoforge/biome_modifier/carve.json', dict(
        type='neoforge:add_features', biomes='#minecraft:is_overworld', features='riftbench:carve', step='raw_generation'))
    write(data / 'riftbench/worldgen/configured_feature/carve.json', dict(type='riftbench:carve', config={}))
    write(data / 'riftbench/worldgen/placed_feature/carve.json', dict(
        feature='riftbench:carve', placement=[dict(type='riftbench:slices')]))
    (base / 'run').mkdir(exist_ok=True)
    (base / 'run/server.properties').touch()
    command = ['bash', './gradlew', '--offline', '--max-workers=3', 'runGameTestServer']
    if args.resolve:
        command.remove('--offline')
    if args.cubic:
        command.append('-Pcubic')
    if args.mouth_first:
        command.append('-Pmouth')
    log = base / 'trial.log'
    with log.open('w') as stream:
        subprocess.run(command, cwd=base, stdout=stream, stderr=subprocess.STDOUT, check=True)
    lines = log.read_text().splitlines()
    for line in lines:
        if line.startswith(('ENGINE ', 'FULL ', 'TRIAL ', 'CARVED ', 'MOUTH ')):
            print(line)
    if ('CARVED 1325' not in lines or lines.count('FULL 1600') != (3 if args.cubic else 0)
            or sum(line.startswith('MOUTH ') for line in lines) != int(args.mouth_first)
            or not any(line.startswith(f'ENGINE cubic={str(args.cubic).lower()} seed=0 min=-704 maxExclusive=320 ')
                       for line in lines)):
        raise RuntimeError(f'Incomplete carve in {log}')


if __name__ == '__main__':
    main()
