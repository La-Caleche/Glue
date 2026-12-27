package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceFeatures;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.DeviceLimits;
import com.mojang.renderpearl.api.device.DeviceType;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.device.HintsAndWorkarounds;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Set;

/**
 * The game's own shader frontend without a window: it translates a pipeline's GLSL and checks it against the
 * pipeline's vertex format, uniforms and samplers, as in the game. Only the driver's part is missing.
 */
public final class HeadlessShaderCompiler {

    private static final DeviceInfo INFO = new DeviceInfo("headless", "none", "none", false, "OpenGL", 1.0f,
            new DeviceLimits(1, 256, 16384, 1L << 30, 1, 8, 1),
            new DeviceFeatures(true, false, false, false, false, false, false, false),
            Set.of(), new HintsAndWorkarounds(false, false, false, false), DeviceType.OTHER);

    private static final PipelineBuilder FRONTEND = new PipelineBuilder(backend());

    private HeadlessShaderCompiler() {
    }

    /** Whether {@code pipeline} gets as far as the driver; the test's output says why when it does not. */
    public static boolean compiles(RenderPipeline pipeline, ShaderSource source) {
        CompiledRenderPipeline.Pending pending = FRONTEND.compilePipeline(pipeline, source, Runnable::run).join();
        pending.finishCompile();
        return pending != CompiledRenderPipeline.Pending.NULL;
    }

    private static GpuDeviceBackend backend() {
        GpuDevice device = (GpuDevice) Proxy.newProxyInstance(HeadlessShaderCompiler.class.getClassLoader(),
                new Class<?>[]{GpuDevice.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("getDeviceInfo")) return INFO;
                    throw new UnsupportedOperationException(method.getName());
                });
        try {
            Field field = RenderSystem.class.getDeclaredField("DEVICE");
            field.setAccessible(true);
            field.set(null, device);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return (GpuDeviceBackend) Proxy.newProxyInstance(HeadlessShaderCompiler.class.getClassLoader(),
                new Class<?>[]{GpuDeviceBackend.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getDeviceInfo" -> INFO;
                    case "compilePipeline" -> (BackendRenderPipeline.Pending) () -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
