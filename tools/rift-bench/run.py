"""Run one 26.1.2 trial in a new directory. No changes to the checkout or existing worlds."""
import argparse
import json
from pathlib import Path
import shutil
import subprocess
import tarfile
import io
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]


def replace(path, before, after):
    source = path.read_text()
    if source.count(before) != 1:
        raise ValueError(f"Unknown source layout in {path} at {before}")
    path.write_text(source.replace(before, after))


def prepare(dest, rev, legacy, serial, ledges):
    files = ['gradle', 'gradle.properties', 'gradlew', 'settings.gradle', 'build.gradle', 'src/main']
    archive = subprocess.check_output(['git', 'archive', '--format=tar', rev, '--', *files], cwd=ROOT)
    with tarfile.open(fileobj=io.BytesIO(archive)) as tar:
        tar.extractall(dest, filter='data')
    build = dest / 'build.gradle'
    replace(build, 'Level.DEBUG', 'Level.INFO')
    workers = '\n            jvmArgument "-Dmax.bg.threads=1"' if serial else ''
    if ledges:
        workers += '\n            jvmArgument "-Drift.ledges=true"'
    replace(build, 'type = "gameTestServer"', '''type = "gameTestServer"
            jvmArgument "-Xmx3700m"
            jvmArgument "-XX:ActiveProcessorCount=6"''' + workers)
    java = dest / 'src/main/java/com/huwng/alterna'
    worldgen = java / 'worldgen'
    shutil.copy(HERE / 'RiftBenchmark.java', worldgen)
    replace(java / 'Alterna.java', 'public void onServerStarting(ServerStartingEvent event) {',
            '''public void onServerStarting(ServerStartingEvent event) {
        com.huwng.alterna.worldgen.RiftBenchmark.run(event.getServer().overworld());''')
    for feature in ['GiantCrack', 'GobletTree', 'GiantVine']:
        path = worldgen / (feature + 'Feature.java')
        replace(path, 'WorldGenLevel level = context.level();',
                'long start = System.nanoTime();\n        WorldGenLevel level = context.level();')
        result = 'carvedAnything' if feature == 'GiantCrack' else 'placedAnything'
        replace(path, f'return {result};',
                f'System.out.println("METRIC {feature} " + (System.nanoTime() - start));\n        return {result};')
    # The GameTest server always requests FLAT, even for an ordinary worldgen test.
    presets = Path('data/minecraft/worldgen/world_preset')
    folder = dest / 'src/main/resources' / presets
    folder.mkdir(exist_ok=True, parents=True)
    normal = folder / 'normal.json'
    if normal.exists():
        preset = json.loads(normal.read_text())
    else:
        jar = next((ROOT / 'build/moddev/artifacts').glob('minecraft-patched-*-merged.jar'))
        with zipfile.ZipFile(jar) as resources:
            preset = json.loads(resources.read(str(presets / 'normal.json')))
    if legacy:
        preset['dimensions']['minecraft:overworld']['type'] = 'minecraft:overworld'
    (folder / 'flat.json').write_text(json.dumps(preset))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('revision')
    parser.add_argument('dest', type=Path)
    parser.add_argument('--legacy', action='store_true')
    parser.add_argument('--serial', action='store_true', help='Limit the Minecraft background pool to one worker for parity checks')
    parser.add_argument('--ledges', action='store_true', help='Sample Lichen Savanna and Rootshroom Forest only')
    parser.add_argument('--verify-saves', nargs=2, type=Path, metavar=('BASELINE', 'COMPACT'),
                        help='Only decode persisted settings from two completed trial directories')
    args = parser.parse_args()
    args.dest.mkdir(parents=True, exist_ok=False)
    prepare(args.dest, args.revision, args.legacy, args.serial, args.ledges)
    if args.verify_saves:
        run = args.dest / 'run'
        run.mkdir(exist_ok=True)
        for folder, name in zip(args.verify_saves, ['legacy', 'compact']):
            settings = folder / 'run/gametestserver/gametestworld/data/minecraft/world_gen_settings.dat'
            shutil.copy(settings, run / (name + '.dat'))
    log = args.dest / 'trial.log'
    with log.open('w') as stream:
        subprocess.run(['bash', './gradlew', '--offline', '--max-workers=3', 'runGameTestServer'],
                       cwd=args.dest, stdout=stream, stderr=subprocess.STDOUT, check=True)
    lines = log.read_text().splitlines()
    if 'RIFT BENCHMARK COMPLETE' not in lines:
        raise RuntimeError(f'Missing benchmark in {log}')
    for line in lines:
        if line.startswith(('TIME ', 'SEARCH ', 'ENV ', 'SAVE ')):
            print(line)


if __name__ == '__main__':
    main()
