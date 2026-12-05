package io.github.atox07.herobrineai.client;

import io.github.atox07.herobrineai.Actor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

final class ActorRenderer extends RenderBiped {
    ActorRenderer() {
        super(new ActorModel(), 0.4F);
    }

    @Override public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partialTick) {
        Actor actor = (Actor) entity;
        Minecraft game = Minecraft.getMinecraft();
        if (actor.hidden() || (game.thePlayer != null && actor.performerId() == game.thePlayer.getEntityId()
                && game.gameSettings.thirdPersonView == 0)) return;
        super.doRender(entity, x, y, z, yaw, partialTick);
    }

    @Override protected ResourceLocation getEntityTexture(Entity entity) {
        return ClientProxy.skin(((Actor) entity).skinHash()).location;
    }

    @Override protected void preRenderCallback(EntityLivingBase entity, float partialTick) {
        float scale = ((Actor) entity).actorScale();
        GL11.glScalef(scale, scale, scale);
    }

    @Override protected void passSpecialRender(EntityLivingBase entity, double x, double y, double z) {
        Actor actor = (Actor) entity;
        if (actor.showsName() && actor.getEntityId() != DirectorScreen.PREVIEW_ID
                && entity.getDistanceSqToEntity(renderManager.livingPlayer) < 1024) {
            func_147906_a(entity, actor.displayTitle(), x, y, z, 32);
        }
    }
}
