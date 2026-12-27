package fr.lacaleche.glue.client.render.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class AbstractSceneRendererTest {

    /** Any other failure of a redirected scene is logged, and a missing pass would only show as nothing drawn. */
    @Test
    void aRedirectedSceneWithoutAPassIsAnErrorOfItsCaller() {
        AbstractSceneRenderer scene = new EmptyScene();

        assertThrows(NullPointerException.class, () -> scene.renderRedirected(null, 16, 16, null));
    }

    private static final class EmptyScene extends AbstractSceneRenderer {

        @Override
        protected void renderScene(Minecraft client, PoseStack matrices) {
        }

        @Override
        protected Matrix4f buildViewMatrix() {
            return new Matrix4f();
        }

        @Override
        protected float getScale() {
            return 1.0f;
        }
    }
}
