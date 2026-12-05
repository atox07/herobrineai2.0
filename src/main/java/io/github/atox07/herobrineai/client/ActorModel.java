package io.github.atox07.herobrineai.client;

import io.github.atox07.herobrineai.Actor;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;

final class ActorModel extends ModelBiped {
    private final ModelBiped legacy = new ModelBiped(0);
    private final ModelRenderer[] modernBase;
    private final ModelRenderer[] legacyBase;
    private final ModelRenderer[] overlays;

    ActorModel() {
        super(0, 0, 64, 64);
        legacyBase = new ModelRenderer[] {legacy.bipedBody, legacy.bipedRightArm, legacy.bipedLeftArm,
                legacy.bipedRightLeg, legacy.bipedLeftLeg};
        modernBase = new ModelRenderer[] {
                box(16, 16, -4, 0, -2, 8, 12, 4, 0),
                box(40, 16, -3, -2, -2, 4, 12, 4, 0),
                box(32, 48, -1, -2, -2, 4, 12, 4, 0),
                box(0, 16, -2, 0, -2, 4, 12, 4, 0),
                box(16, 48, -2, 0, -2, 4, 12, 4, 0)
        };
        overlays = new ModelRenderer[] {
                box(16, 32, -4, 0, -2, 8, 12, 4, 0.25F),
                box(40, 32, -3, -2, -2, 4, 12, 4, 0.25F),
                box(48, 48, -1, -2, -2, 4, 12, 4, 0.25F),
                box(0, 32, -2, 0, -2, 4, 12, 4, 0.25F),
                box(0, 48, -2, 0, -2, 4, 12, 4, 0.25F)
        };
    }

    private ModelRenderer box(int u, int v, int x, int y, int z, int w, int h, int d, float inflate) {
        ModelRenderer model = new ModelRenderer(this, u, v);
        model.addBox(x, y, z, w, h, d, inflate);
        return model;
    }

    private static void copy(ModelRenderer source, ModelRenderer target) {
        target.setRotationPoint(source.rotationPointX, source.rotationPointY, source.rotationPointZ);
        target.rotateAngleX = source.rotateAngleX;
        target.rotateAngleY = source.rotateAngleY;
        target.rotateAngleZ = source.rotateAngleZ;
    }

    @Override
    public void render(Entity entity, float limb, float stride, float age, float yaw, float pitch, float scale) {
        Actor actor = (Actor) entity;
        boolean modern = ClientProxy.skin(actor.skinHash()).modern;
        ItemStack held = actor.getHeldItem();
        isSneak = actor.isSneaking();
        heldItemRight = held == null ? 0 : actor.usingItem() ? 3 : 1;
        aimedBow = actor.usingItem() && held != null && held.getItem() == Items.bow;
        setRotationAngles(limb, stride, age, yaw, pitch, scale, entity);
        if (modern) {
            bipedHead.render(scale);
        } else {
            copy(bipedHead, legacy.bipedHead);
            legacy.bipedHead.render(scale);
        }
        ModelRenderer[] pose = {bipedBody, bipedRightArm, bipedLeftArm, bipedRightLeg, bipedLeftLeg};
        ModelRenderer[] base = modern ? modernBase : legacyBase;
        for (int i = 0; i < pose.length; i++) {
            copy(pose[i], base[i]);
            base[i].render(scale);
        }
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        ModelRenderer hat = modern ? bipedHeadwear : legacy.bipedHeadwear;
        copy(bipedHead, hat);
        hat.render(scale);
        if (modern) {
            for (int i = 0; i < pose.length; i++) {
                copy(pose[i], overlays[i]);
                overlays[i].render(scale);
            }
        }
        GL11.glDisable(GL11.GL_BLEND);
    }
}
