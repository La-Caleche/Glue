package fr.lacaleche.glue.testmod;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import fr.lacaleche.glue.client.shader.effect.PostEffects;
import fr.lacaleche.glue.testmod.render.ShowcasePostEffects;
import fr.lacaleche.glue.testmod.scene.SceneDemos;
import fr.lacaleche.glue.testmod.ui.ShowcaseMenu;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** Client-thread controls for post effects and scene previews; {@code /showcase} alone opens the menu. */
final class ShowcaseCommands {

    private ShowcaseCommands() {
    }

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                literal("showcase")
                        .executes(context -> {
                            Minecraft.getInstance().schedule(ShowcaseMenu::open);
                            return 1;
                        })
                        .then(literal("scene")
                                .then(scene("orbit", SceneDemos::openOrbit))
                                .then(scene("fps", SceneDemos::openFps))
                                .then(scene("gizmo", SceneDemos::openGizmo))
                                .then(scene("world-gizmo", SceneDemos::openWorldGizmo)))
                        .then(literal("effects")
                                .then(toggle("blur", ShowcasePostEffects.BLUR))
                                .then(toggle("grayscale", ShowcasePostEffects.GRAYSCALE))
                                .then(action("chromatic", () -> PostEffects.play(ShowcasePostEffects.CHROMATIC)))
                                .then(action("shattered", () -> PostEffects.play(ShowcasePostEffects.SHATTERED)))
                                .then(action("impact", () -> PostEffects.play(ShowcasePostEffects.IMPACT)))
                                .then(action("vortex", () -> PostEffects.play(ShowcasePostEffects.DEPARTURE_VORTEX)))
                                .then(action("pulse", () -> PostEffects.play(ShowcasePostEffects.DENIAL_PULSE))))));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> action(String name, Runnable action) {
        return literal(name).executes(context -> {
            action.run();
            return 1;
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> toggle(String name, Identifier postEffect) {
        return action(name, () -> {
            if (!PostEffects.remove(postEffect)) PostEffects.add(postEffect);
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> scene(String name, Runnable open) {
        // Chat closes after command dispatch; open the scene on the next client task instead.
        return action(name, () -> Minecraft.getInstance().schedule(open));
    }
}
