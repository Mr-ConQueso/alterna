"""Compare complete live block states and quart biomes across fresh 5x5 runs. Requires NumPy."""
import argparse
import gzip
from itertools import combinations
from pathlib import Path
from statistics import median

import numpy as np


def timings(folder):
    lines = (folder / 'trial.log').read_text().splitlines()
    if 'RIFT BENCHMARK COMPLETE' not in lines or not any(s.startswith('BUILD SUCCESSFUL') for s in lines):
        raise ValueError(f'Incomplete trial {folder}')
    batch = None
    calls = {}
    for line in lines:
        if line.startswith(('ENV ', 'SEARCH ', 'TIME ')):
            print(folder.name, line)
        if line.startswith('BATCH '):
            batch = line.split()[1]
        elif line.startswith('METRIC ') and batch:
            _, feature, ns = line.split()
            calls.setdefault((batch, feature), []).append(int(ns) / 1e6)
        elif line.startswith('TIME '):
            batch = None
    for (batch, feature), times in calls.items():
        print(folder.name, batch, feature, len(times), round(median(times), 3), 'ms')


def snapshot(folder, name, codes):
    path = folder / 'run' / name
    palette = path.with_suffix('.txt').read_text().splitlines()
    mapping = np.array([codes.setdefault(state, len(codes)) for state in palette], dtype=np.uint16)
    size = 4 if name.endswith('-biomes') else 16
    with gzip.open(path.with_suffix('.gz')) as data:
        raw = np.frombuffer(data.read(), dtype='>u2')
    return mapping[raw].reshape(64, 25, size, size, size)


def compare(folders):
    for folder in folders:
        timings(folder)
    for name in ['core', 'outer', 'core-biomes', 'outer-biomes']:
        codes = {}
        snapshots = {f: snapshot(f, name, codes) for f in folders}
        labels = list(codes)
        for a, b in combinations(folders, 2):
            first, second = snapshots[a], snapshots[b]
            different = first != second
            size = first.shape[-1]
            y = np.arange(-704, 320, 16 // size).reshape(64, 1, size, 1, 1)
            print(name, a.name, b.name, 'total', different.sum(), 'below -64',
                  (different & (y < -64)).sum(), 'below -350', (different & (y < -350)).sum())
            if different.any():
                pairs, counts = np.unique(np.stack((first[different], second[different]), axis=1),
                                          axis=0, return_counts=True)
                for i in np.argsort(counts)[-3:][::-1]:
                    old, new = pairs[i]
                    print('   ', counts[i], labels[old], '->', labels[new])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folders', type=Path, nargs='+')
    compare(parser.parse_args().folders)
