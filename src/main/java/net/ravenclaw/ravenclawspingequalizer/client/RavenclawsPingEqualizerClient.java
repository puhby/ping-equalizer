package net.ravenclaw.ravenclawspingequalizer.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.ravenclaw.ravenclawspingequalizer.PingEqualizerState;
import net.ravenclaw.ravenclawspingequalizer.net.PingEqualizerControlPayload;
import net.ravenclaw.ravenclawspingequalizer.net.PingEqualizerStateQueryPayload;
import net.ravenclaw.ravenclawspingequalizer.net.PingEqualizerStateResponsePayload;

public class RavenclawsPingEqualizerClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playS2C().register(PingEqualizerControlPayload.ID, PingEqualizerControlPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PingEqualizerStateQueryPayload.ID, PingEqualizerStateQueryPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PingEqualizerStateResponsePayload.ID, PingEqualizerStateResponsePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(PingEqualizerControlPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                PingEqualizerState state = PingEqualizerState.getInstance();
                state.setServerEnabled(payload.enabled());
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(PingEqualizerStateQueryPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                PingEqualizerState state = PingEqualizerState.getInstance();
                ClientPlayNetworking.send(new PingEqualizerStateResponsePayload(
                        payload.requestId(),
                        state.isServerEnabled(),
                        state.getMode().name().toLowerCase(),
                        state.getCurrentDelayMs(),
                        state.getBasePing(),
                        state.getTotalPing()
                ));
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> PingEqualizerState.getInstance().tick(client));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            PingEqualizerState.getInstance().resetServerControl();
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            PingEqualizerState.getInstance().resetServerControl();
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            LiteralCommandNode<FabricClientCommandSource> rootNode = dispatcher.register(
                    ClientCommandManager.literal("pingequalizer")
                            .then(ClientCommandManager.literal("add")
                                    .then(ClientCommandManager.argument("amount", IntegerArgumentType.integer(0))
                                            .executes(ctx -> {
                                                if (!ensureServerEnabled()) {
                                                    return 0;
                                                }
                                                int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                                PingEqualizerState state = PingEqualizerState.getInstance();
                                                if (amount == 0) {
                                                    state.setOff();
                                                } else {
                                                    state.setAddPing(amount);
                                                }
                                                return 1;
                                            })
                                    )
                            )
                            .then(ClientCommandManager.literal("total")
                                    .then(ClientCommandManager.argument("amount", IntegerArgumentType.integer(0))
                                            .executes(ctx -> {
                                                if (!ensureServerEnabled()) {
                                                    return 0;
                                                }
                                                int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                                PingEqualizerState state = PingEqualizerState.getInstance();
                                                if (amount == 0) {
                                                    state.setOff();
                                                } else {
                                                    state.setTotalPing(amount);
                                                }
                                                return 1;
                                            })
                                    )
                            )
                            .then(ClientCommandManager.literal("status")
                                    .executes(ctx -> {
                                        return 1;
                                    })
                            )
                            .then(ClientCommandManager.literal("off")
                                    .executes(ctx -> {
                                        if (!ensureServerEnabled()) {
                                            return 0;
                                        }
                                        PingEqualizerState state = PingEqualizerState.getInstance();
                                        state.setOff();
                                        return 1;
                                    })
                            )
            );

            dispatcher.register(ClientCommandManager.literal("pe").redirect(rootNode));
        });
    }

    private boolean ensureServerEnabled() {
        return PingEqualizerState.getInstance().isServerEnabled();
    }
}
