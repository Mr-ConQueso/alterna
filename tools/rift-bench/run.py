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


def prepare(dest, rev, legacy):
    files = ['gradle', 'gradle.properties', 'gradlew', 'settings.gradle', 'build.gradle', 'src/main']
    archive = subprocess.check_output(['git', 'archive', '--format=tar', rev, '--', *files], cwd=ROOT)
    with tarfile.open(fileobj=io.BytesIO(archive)) as tar:
        tar.extractall(dest, filter='data')
    build = dest / 'build.gradle'
    replace(build, 'Level.DEBUG', 'Level.INFO')
    replace(build, 'type = "gameTestServer"', '''type = "gameTestServer"
            jvmArgument "-Xmx3700m"
            jvmArgument "-XX:ActiveProcessorCount=6"''')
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
    args = parser.parse_args()
    args.dest.mkdir(parents=True, exist_ok=False)
    prepare(args.dest, args.revision, args.legacy)
    log = args.dest / 'trial.log'
    with log.open('w') as stream:
        subprocess.run(['bash', './gradlew', '--offline', '--max-workers=3', 'runGameTestServer'],
                       cwd=args.dest, stdout=stream, stderr=subprocess.STDOUT, check=True)
    lines = log.read_text().splitlines()
    if 'RIFT BENCHMARK COMPLETE' not in lines:
        raise RuntimeError(f'Missing benchmark in {log}')
    for line in lines:
        if line.startswith(('TIME ', 'SEARCH ', 'ENV ')):
            print(line)


if __name__ == '__main__':
    main()
