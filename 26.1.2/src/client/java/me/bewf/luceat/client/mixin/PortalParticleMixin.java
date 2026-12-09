package me.bewf.luceat.client.mixin;

import me.bewf.luceat.client.config.LuceatConfig;
import me.bewf.luceat.client.light.PortalMotes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.PortalParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PortalParticle.class)
public abstract class PortalParticleMixin extends SingleQuadParticle {
	@Unique
	private static final Identifier LUCEAT_MOTE = Identifier.fromNamespaceAndPath("luceat", "portal_mote");
	@Unique
	private static final double FACE = 0.13;
	@Unique
	private boolean luceat$mote;
	@Unique
	private boolean luceat$spark;
	@Unique
	private float luceat$phase;
	@Unique
	private boolean luceat$normalZ;
	@Unique
	private double luceat$plane;
	@Unique
	private double luceat$reach;
	@Unique
	private double luceat$sx;
	@Unique
	private double luceat$sy;
	@Unique
	private double luceat$sz;

	protected PortalParticleMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
		super(level, x, y, z, sprite);
	}

	@Inject(method = "<init>", at = @At("RETURN"), require = 0)
	private void luceat$asMote(CallbackInfo info) {
		LuceatConfig config = LuceatConfig.get();
		if (!config.enabled || config.portalDepth <= 0.0F) {
			return;
		}
		BlockState state = this.level.getBlockState(BlockPos.containing(this.x, this.y, this.z));
		if (state.is(Blocks.END_PORTAL)) {
			this.luceat$asSpark();
			return;
		}
		if (!state.is(Blocks.NETHER_PORTAL)) {
			return;
		}
		this.luceat$normalZ = state.getValue(NetherPortalBlock.AXIS) == Direction.Axis.X;
		this.luceat$sx = this.x;
		this.luceat$sy = this.y;
		this.luceat$sz = this.z;
		this.luceat$plane = Math.floor(this.luceat$normalZ ? this.z : this.x) + 0.5;
		double offset = (this.luceat$normalZ ? this.z : this.x) - this.luceat$plane;
		double speed = this.luceat$normalZ ? this.zd : this.xd;
		this.luceat$reach = offset + speed;
		AbstractTexture found = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
		if (found instanceof TextureAtlas atlas) {
			this.setSprite(atlas.getSprite(LUCEAT_MOTE));
		}
		float shade = this.random.nextFloat();
		this.rCol = 0.55F + 0.30F * shade;
		this.gCol = 0.33F + 0.17F * shade;
		this.bCol = 1.0F;
		this.quadSize *= 0.55F;
		this.alpha = 0.0F;
		this.luceat$mote = true;
	}

	@Unique
	private void luceat$asSpark() {
		this.luceat$sx = this.x;
		this.luceat$sz = this.z;
		this.luceat$sy = Math.floor(this.y) + 0.75;
		this.luceat$phase = this.random.nextFloat() * 6.2832F;
		AbstractTexture found = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
		if (found instanceof TextureAtlas atlas) {
			this.setSprite(atlas.getSprite(LUCEAT_MOTE));
		}
		float shade = this.random.nextFloat();
		this.rCol = 0.62F + 0.3F * shade;
		this.gCol = 0.92F + 0.08F * shade;
		this.bCol = 0.88F + 0.12F * (1.0F - shade);
		this.quadSize *= 0.5F + 0.5F * this.random.nextFloat();
		this.lifetime = 50 + this.random.nextInt(50);
		this.alpha = 0.0F;
		this.luceat$spark = true;
	}

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
	private void luceat$flowIn(CallbackInfo info) {
		if (this.luceat$spark) {
			info.cancel();
			this.xo = this.x;
			this.yo = this.y;
			this.zo = this.z;
			if (this.age++ >= this.lifetime) {
				this.remove();
				return;
			}
			double u = (double) this.age / (double) this.lifetime;
			double sway = 0.12 * Math.sin(this.age * 0.11 + this.luceat$phase);
			this.x = this.luceat$sx + sway;
			this.z = this.luceat$sz + 0.12 * Math.cos(this.age * 0.09 + this.luceat$phase * 1.7);
			this.y = this.luceat$sy + 0.05 + 1.9 * u * (0.55 + 0.45 * u);
			this.alpha = (float) (Math.sin(Math.PI * u) * 0.75);
			return;
		}
		if (!this.luceat$mote) {
			return;
		}
		info.cancel();
		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
		if (this.age++ >= this.lifetime) {
			this.remove();
			return;
		}
		double u = (double) this.age / (double) this.lifetime;
		double rest = 1.0 - u;
		double along = this.luceat$reach * (1.0 - 0.6 * u - 0.4 * u * u);
		double sideX = this.luceat$normalZ ? this.xd * rest : 0.0;
		double sideZ = this.luceat$normalZ ? 0.0 : this.zd * rest;
		double nowX = this.luceat$normalZ ? this.luceat$sx + sideX : this.luceat$plane + along;
		double nowZ = this.luceat$normalZ ? this.luceat$plane + along : this.luceat$sz + sideZ;
		this.x = nowX;
		this.y = this.luceat$sy + this.yd * rest + 0.5 * rest;
		this.z = nowZ;
		this.alpha = (float) Math.min(0.7, u * 6.0);
		if (Math.abs(along) <= FACE) {
			double seconds = this.lifetime / 20.0;
			double inward = -Math.signum(along) * Math.abs(this.luceat$reach) * (0.6 + 0.8 * u) / seconds;
			double driftX = this.luceat$normalZ ? -this.xd / seconds : inward;
			double driftZ = this.luceat$normalZ ? inward : -this.zd / seconds;
			double driftY = -(this.yd + 0.5) / seconds;
			PortalMotes.add(this.x, this.y, this.z, driftX, driftY, driftZ, this.quadSize, this.rCol, this.gCol, this.bCol);
			this.remove();
		}
	}

	@Inject(method = "getLayer", at = @At("RETURN"), cancellable = true, require = 0)
	private void luceat$soft(CallbackInfoReturnable<SingleQuadParticle.Layer> info) {
		if (this.luceat$mote || this.luceat$spark) {
			info.setReturnValue(SingleQuadParticle.Layer.TRANSLUCENT);
		}
	}

	@Inject(method = "getLightCoords", at = @At("RETURN"), cancellable = true, require = 0)
	private void luceat$glow(float partial, CallbackInfoReturnable<Integer> info) {
		if (this.luceat$mote || this.luceat$spark) {
			info.setReturnValue(15728880);
		}
	}

	@Inject(method = "getQuadSize", at = @At("RETURN"), cancellable = true, require = 0)
	private void luceat$steadySize(float partial, CallbackInfoReturnable<Float> info) {
		if (this.luceat$mote || this.luceat$spark) {
			info.setReturnValue(this.quadSize);
		}
	}
}
