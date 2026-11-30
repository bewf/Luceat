package me.bewf.luceat.client.shader;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;

import me.bewf.luceat.Luceat;
import me.bewf.luceat.client.compat.IrisCompat;
import me.bewf.luceat.client.config.LuceatConfig;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class EndPortalPipelines {
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("luceat", "core/end_portal");
	private static final Map<Integer, RenderPipeline> PIPELINES = new HashMap<>();
	private static final Set<Integer> TRIED = new HashSet<>();

	private EndPortalPipelines() {
	}

	public static RenderPipeline choose(RenderPipeline vanilla) {
		boolean portal = vanilla == RenderPipelines.END_PORTAL;
		if (!portal && vanilla != RenderPipelines.END_GATEWAY) {
			return vanilla;
		}
		LuceatConfig config = LuceatConfig.get();
		int steps = Math.round(config.portalDepth * 10.0F);
		if (!config.enabled || steps <= 0 || IrisCompat.packOn()) {
			return vanilla;
		}
		RenderPipeline custom = pipeline(steps * 2 + (portal ? 0 : 1), steps, portal);
		return custom != null ? custom : vanilla;
	}

	public static void reload() {
		PIPELINES.clear();
		TRIED.clear();
	}

	private static RenderPipeline pipeline(int key, int steps, boolean portal) {
		if (!TRIED.add(key)) {
			return PIPELINES.get(key);
		}
		RenderPipeline pipeline = null;
		try {
			RenderPipeline built = RenderPipeline.builder(RenderPipelines.END_PORTAL_SNIPPET)
					.withLocation("pipeline/luceat_end_portal_" + key)
					.withVertexShader(SHADER)
					.withFragmentShader(SHADER)
					.withShaderDefine("PORTAL_LAYERS", portal ? 15 : 16)
					.withShaderDefine("LUCEAT_DEPTH", steps / 10.0F)
					.build();
			CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(built);
			pipeline = compiled.isValid() ? built : null;
			if (pipeline == null) {
				Luceat.LOGGER.warn("Luceat portals: the End portal shader did not compile, using vanilla");
			} else {
				Luceat.LOGGER.info("Luceat portals: End portal pipeline ready (depth {})", steps / 10.0F);
			}
		} catch (RuntimeException | LinkageError error) {
			Luceat.LOGGER.warn("Luceat portals: could not build the End portal pipeline, using vanilla", error);
		}
		if (pipeline != null) {
			PIPELINES.put(key, pipeline);
		}
		return pipeline;
	}
}
