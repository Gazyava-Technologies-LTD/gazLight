package dev.gazyava.gazlight

import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext
import net.minecraft.core.registries.Registries
import net.minecraft.world.clock.WorldClocks
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import kotlin.math.abs
import kotlin.random.Random

/** A contrasting, fully in-game backdrop in the disposable flat test world. No changes to search data. */
internal fun TestServerContext.prepareDuskScene() = runOnServer<Exception> { server ->
    val player = server.playerList.players.single()
    val level = server.overworld()
    val origin = player.blockPosition()
    val clock = level.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD)
    level.clockManager().setTotalTicks(clock, 12800)
    level.clockManager().setPaused(clock, true)
    val random = Random(31)

    fun put(right: Int, up: Int, forward: Int, block: Block) {
        val state = block.defaultBlockState().trySetValue(BlockStateProperties.PERSISTENT, true)
        level.setBlock(origin.offset(-forward, up, -right), state, Block.UPDATE_CLIENTS or Block.UPDATE_KNOWN_SHAPE)
    }

    for (z in 2..29) for (x in -30..30) {
        if (x * x + (z - 14) * (z - 14) < 225 && (z >= 5 || abs(x) < z - 1)) {
            put(x, -1, z, Blocks.WATER)
            if (random.nextInt(20) == 0) put(x, 0, z, Blocks.LILY_PAD)
        }
    }

    fun tree(x: Int, z: Int, height: Int, leaves: Block) {
        for (dy in 0 until height) put(x, dy, z, Blocks.SPRUCE_LOG)
        for (dy in -3..1) {
            val radius = if (dy < 0) 3 else 2
            for (dx in -radius..radius) for (dz in -radius..radius) {
                if (dx * dx + dz * dz > radius * radius + random.nextInt(3)) continue
                if (dy < 0 && dx == 0 && dz == 0) continue
                put(x + dx, height + dy, z + dz, leaves)
            }
        }
    }
    for (x in -34..34 step 4) {
        tree(x, random.nextInt(30, 36), random.nextInt(6, 14), Blocks.SPRUCE_LEAVES)
        if (abs(x) > 14) tree(x, random.nextInt(17, 26), random.nextInt(7, 12), Blocks.OAK_LEAVES)
    }
    tree(-10, 13, 8, Blocks.CHERRY_LEAVES)
    tree(-9, 7, 6, Blocks.OAK_LEAVES)
    tree(14, 9, 10, Blocks.CHERRY_LEAVES)
    for (z in 2..12) for (side in listOf(-1, 1)) {
        val x = side * (z + random.nextInt(2))
        put(x, -1, z, Blocks.GRASS_BLOCK)
        put(x, 0, z, if (z % 2 == 0) Blocks.PINK_TULIP else Blocks.FLOWERING_AZALEA)
    }

    // A timber cottage with lit windows and a stepped gable across the water.
    for (z in 12..21) for (x in 9..19) {
        for (y in -1..0) put(x, y, z, Blocks.COBBLESTONE)
        for (y in 1..5) {
            val wall = when {
                y == 5 || x in listOf(9, 14, 19) -> Blocks.DARK_OAK_LOG
                y in 2..4 && (x == 11 || x == 12 || x == 16 || x == 17) -> Blocks.GLASS
                else -> Blocks.SPRUCE_PLANKS
            }
            if (z == 12 || z == 21 || x == 9 || x == 19) put(x, y, z, wall)
            else if (z == 13 && y in 2..4) put(x, y, z, Blocks.SHROOMLIGHT)
        }
    }
    for (y in 0..6) for (x in 8 + y..20 - y) {
        put(x, y + 6, 12, Blocks.DARK_OAK_PLANKS)
        if (x == 8 + y || x == 20 - y) {
            for (z in 11..22) put(x, y + 6, z, Blocks.DEEPSLATE_TILES)
        } else if (y in 1..3 && x in 13..15) put(x, y + 6, 12, Blocks.SHROOMLIGHT)
    }
    for (x in listOf(9, 14, 19)) {
        put(x, 1, 11, Blocks.SPRUCE_PLANKS)
        put(x, 2, 11, Blocks.LANTERN)
    }
    for (x in listOf(-3, 5)) {
        val z = if (x < 0) 3 else 6
        put(x, -1, z, Blocks.GRASS_BLOCK)
        put(x, 0, z, Blocks.DARK_OAK_LOG)
        put(x, 1, z, Blocks.LANTERN)
    }
    put(-2, 0, 2, Blocks.PINK_TULIP)
    put(2, 0, 2, Blocks.POPPY)
    check(player.teleportTo(level, player.x, player.y, player.z, emptySet(), 90f, -4f, false))
}
