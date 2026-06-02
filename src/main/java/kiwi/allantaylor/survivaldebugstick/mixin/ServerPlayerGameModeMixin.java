package kiwi.allantaylor.survivaldebugstick.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mixin(ServerPlayerGameMode.class)
public class ServerPlayerGameModeMixin {

    @Shadow @Final protected ServerPlayer player;

    // A unique server-side cache tracking the last game tick a player used the stick
    @Unique
    private static final Map<UUID, Long> survivalDebugStick$cooldownMap = new HashMap<>();

    // Change the delay target here (8 ticks = 400ms, matching vanilla creative throttle)
    @Unique
    private static final int COOLDOWN_TICKS = 8;

    @Inject(
            method = "handleBlockBreakAction",
            at = @At("HEAD"),
            cancellable = true
    )
    private void throttleSurvivalLeftClick(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction direction, int maxBuildHeight, int sequence, CallbackInfo ci) {
        if (this.player.gameMode.isSurvival() && this.player.getMainHandItem().is(Items.DEBUG_STICK)) {

            // We capture both START (initial click) and ABORT/STOP (if they jitter click)
            if (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
                long currentTick = this.player.level().getGameTime();
                UUID playerUuid = this.player.getUUID();

                long lastActionTick = survivalDebugStick$cooldownMap.getOrDefault(playerUuid, 0L);

                // Enforce the 8-tick creative delay window
                if (currentTick - lastActionTick >= COOLDOWN_TICKS) {

                    // Update the cooldown timestamp
                    survivalDebugStick$cooldownMap.put(playerUuid, currentTick);

                    // Manually execute the property switch code
                    this.player.getMainHandItem().getItem().canDestroyBlock(
                            this.player.getMainHandItem(),
                            this.player.level().getBlockState(pos),
                            this.player.level(),
                            pos,
                            this.player
                    );
                }

                // CRITICAL: Always cancel the method so the continuous survival mining loop
                // and the annoying block-cracking animations are killed instantly on the server.
                ci.cancel();
            }
        }
    }
}