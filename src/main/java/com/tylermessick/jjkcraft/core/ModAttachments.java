package com.tylermessick.jjkcraft.core;

import com.tylermessick.jjkcraft.JjkCraft;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class ModAttachments {
    private ModAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, JjkCraft.MOD_ID);

    public static final Supplier<AttachmentType<SorcererData>> SORCERER = TYPES.register("sorcerer",
            () -> AttachmentType.serializable(() -> new SorcererData()).copyOnDeath().build());
}
