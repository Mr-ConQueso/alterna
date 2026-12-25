"""Compile the checkout's actual rift geometry and terrain pass against 1.21.1.

Only the benchmark copy is adapted. Exclude gameplay decorations that depend
on Alterna's 26.x registries. Keep their geometry construction for RNG parity.
"""
from pathlib import Path
import re

HERE = Path(__file__).resolve().parent
PACKAGE = Path('com/huwng/alterna/worldgen')
SOURCE = HERE.parents[2] / 'src/main/java' / PACKAGE


def cut(text, start, end, substitute=''):
    if text.count(start) != 1 or text.count(end) != 1:
        raise ValueError(f'Check benchmark adapter at {start!r} to {end!r}')
    first, last = text.index(start), text.index(end)
    if first >= last:
        raise ValueError('Unexpected order of kernel methods')
    return text[:first] + substitute + text[last:]


def params(text):
    text = text.replace('VoidFallHandler.VOID_START_Y', '(-64)')
    text = cut(text, '    private void placeLedgeHouseStructures(', '    private static GiantVine[] buildGiantVines(')
    text = cut(text, '    private static void placeVines(', '    private void carveSegment(')
    text = cut(text, '    private static boolean isSturdySolidRock(', '    private static boolean isCarveReplaceable(')
    text = cut(text, '                || b instanceof MossyCarpetBlock', '                || b instanceof SnowLayerBlock')
    text = cut(text, '                || b == ModBlocks.WILD_HANGING_MOSS.get()',
               '                || b == ModBlocks.ROOTSHROOM_FUNGUS.get()) {')
    text = text.replace('                || b == ModBlocks.ROOTSHROOM_FUNGUS.get()) {', '                ) {')
    # Preserve the three hit tests and their iteration order. Supply one vanilla
    # material for solid ledges and bridges, omitting ponds, plants and houses.
    solid = '                level.setBlock(blockPos, Blocks.STONE.defaultBlockState(), 2);\n                return true;\n'
    text = cut(text, '                boolean isTopSurface = !RiftLedge.isInsideLedge(',
               '            for (RiftGiantLedge gl : seg.decorations.at(y).giants()) {',
               solid + '            }\n        }\n        if (y <= -100) {\n')
    text = cut(text, '                    if (gl.variant == RiftLedge.Variant.HOLLOW && RiftGiantLedge.isInsideHollowBasin(',
               '    private static boolean placeBridgeBlock(',
               solid + '                }\n            }\n        }\n        return false;\n    }\n')
    text = cut(text, '                if (br.variant == RiftLedge.Variant.HOLLOW && RiftBridge.isInsideHollowBasin(',
               '    private static final class LayerShape {',
               solid + '            }\n        }\n        return false;\n    }\n')
    for block, vanilla in dict(TRENCH_STONE='DEEPSLATE', TRENCH_SAND='SAND', GNEISS='ANDESITE',
                               MARBLE='DIORITE', SERPENTINITE='GRANITE').items():
        text = text.replace('ModBlocks.' + block + '.get()', 'Blocks.' + vanilla)
    # A cube feature owns only its sixteen layers. The four-block guard is
    # relative to the real world boundary, never to the edge of a cube.
    text = text.replace('void carveChunk(WorldGenLevel level, ChunkPos chunkPos)',
                        'void carveChunk(WorldGenLevel level, ChunkPos chunkPos, int low, int high)')
    for seg in ['main', 'branch']:
        text = text.replace(f'carveSegment(level, {seg}, chunkPos);', f'carveSegment(level, {seg}, chunkPos, low, high);')
    text = text.replace('void carveSegment(WorldGenLevel level, Segment seg, ChunkPos chunkPos)',
                        'void carveSegment(WorldGenLevel level, Segment seg, ChunkPos chunkPos, int low, int high)')
    text = text.replace('level.getMinY() + 4', 'Math.max(low, -704 + 4)')
    text = text.replace('(level.getMaxY() - 4)', 'Math.min(high, 319 - 4)')
    text = text.replace('level.getMaxY()', '(level.getMaxBuildHeight() - 1)')
    return text


def prepare(dest):
    folder = dest / PACKAGE
    folder.mkdir(parents=True, exist_ok=True)
    for name in ['GiantCrackParams', 'RiftSeabed', 'RiftDecorationIndex', 'RiftLedge', 'RiftGiantLedge',
                 'RiftBridge', 'GobletTree', 'RootConnector', 'GiantVine', 'GiantCrackFeature']:
        filename = name + '.java'
        text = (SOURCE / filename).read_text()
        text = re.sub(r'^import (?:com.huwng.alterna\.|net.minecraft.resources.Identifier;).*\n', '', text, flags=re.M)
        text = text.replace('.x()', '.x').replace('.z()', '.z')
        if name == 'GobletTree':
            text = cut(text, '    void place(WorldGenLevel', '    private static final double SAPLING_MAX_EXTENT')
            text = cut(text, '    private void placeSaplings(', '    private static double clamp(')
        if name in ['RootConnector', 'GiantVine']:
            text = text[:text.index(' void place(WorldGenLevel')].rsplit('\n', 1)[0] + '\n}\n'
        if name == 'GiantCrackParams':
            text = params(text)
        if name == 'GiantCrackFeature':
            text = text.replace('params.carveChunk(level, chunkPos);', '''int min = context.origin().getY() & ~15;
                    if (benchmark.RiftTrial.CUBIC) params.carveChunk(level, chunkPos, min, min + 15);
                    else params.carveChunk(level, chunkPos, -704, 319);''')
        (folder / filename).write_text(text)
    capture = (HERE.parent / 'RiftBenchmark.java').read_text()
    capture = capture[:capture.index('    public static void run(')] + '}\n'
    capture = re.sub(r'^import net.minecraft.(?:nbt|world.level.(?:dimension|levelgen))\..*\n', '', capture, flags=re.M)
    capture = capture.replace('private static void snapshot(', 'public static void snapshot(')
    (folder / 'RiftBenchmark.java').write_text(capture.replace('.identifier()', '.location()'))
