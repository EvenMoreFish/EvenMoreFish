package com.oheers.fish.messages;

import com.oheers.fish.FishUtils;
import com.oheers.fish.messages.abstracted.EMFMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.OfflinePlayer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import uk.firedev.daisylib.messages.message.ListMessage;
import uk.firedev.daisylib.messages.message.Message;
import uk.firedev.daisylib.messages.message.SingleMessage;

import java.util.List;
import java.util.Optional;

public class EMFSingleMessage extends EMFMessage {

    private SingleMessage underlying;

    protected EMFSingleMessage(@NonNull SingleMessage message) {
        super();
        this.underlying = message;
    }

    @Override
    public EMFSingleMessage createCopy() {
        EMFSingleMessage newMessage = new EMFSingleMessage(underlying.createCopy());
        newMessage.perPlayer = this.perPlayer;
        return newMessage;
    }

    @Override
    public @NonNull SingleMessage getUnderlying() {
        return underlying;
    }

    @Override
    public void setUnderlying(@NonNull Message<?, ?> message) {
        if (message instanceof ListMessage listMessage) {
            this.underlying = listMessage.toSingleMessage();
        } else if (message instanceof SingleMessage singleMessage) {
            this.underlying = singleMessage;
        } else {
            // Should never happen.
            return;
        }
    }

    @Override
    public SingleMessage processPlaceholders(@Nullable OfflinePlayer player) {
        SingleMessage message = underlying;
        OfflinePlayer relevant = Optional.ofNullable(player).orElse(relevantPlayer);
        if (relevant != null) {
            String name = FishUtils.getPlayerNameOrDefault(relevant, "N/A");
            message = message.replace("{player}", name);
        }
        return message.parsePlaceholderAPI(relevant);
    }

    // Factory methods

    public static EMFSingleMessage empty() {
        return new EMFSingleMessage(
            Message.message(Component.empty())
        );
    }

    public static EMFSingleMessage ofUnderlying(@NonNull SingleMessage underlying) {
        return new EMFSingleMessage(underlying);
    }

    public static EMFSingleMessage of(@NonNull Component component) {
        return new EMFSingleMessage(
            Message.message(component)
        );
    }

    public static EMFSingleMessage ofList(@NonNull List<Component> components) {
        return new EMFSingleMessage(
            Message.message(components).toSingleMessage()
        );
    }

    public static EMFSingleMessage fromString(@NonNull String string) {
        return new EMFSingleMessage(
            Message.message(string)
        );
    }

    public static EMFSingleMessage fromStringList(@NonNull List<String> strings) {
        return new EMFSingleMessage(
            Message.message(strings).toSingleMessage()
        );
    }

    // Class methods

    /**
     * @return The stored component.
     */
    public @NonNull Component getRawMessage() {
        return underlying.get();
    }

    @Override
    public @NonNull Component getMessage(@Nullable OfflinePlayer player) {
        return processPlaceholders(player).get();
    }

    @Override
    public @NonNull List<Component> getListMessage(@Nullable OfflinePlayer player) {
        return List.of(getMessage(player));
    }

    @Override
    public @NonNull String getLegacyMessage(@Nullable OfflinePlayer player) {
        return processPlaceholders(player).getLegacy();
    }

    @Override
    public @NonNull List<String> getLegacyListMessage(@Nullable OfflinePlayer player) {
        return List.of(getLegacyMessage(player));
    }

    @Override
    public @NonNull String getPlainTextMessage(@Nullable OfflinePlayer player) {
        return processPlaceholders(player).getPlainText();
    }

    @Override
    public @NonNull List<String> getPlainTextListMessage(@Nullable OfflinePlayer player) {
        return List.of(getPlainTextMessage(player));
    }

    @Override
    public void formatPlaceholderAPI() {
        this.underlying = this.underlying.parsePlaceholderAPI(relevantPlayer);
    }

    public void setMessage(@NonNull String message) {
        this.underlying = Message.message(message).messageType(underlying.messageType());
    }

    public void setMessage(@NonNull Component message) {
        this.underlying = Message.message(message).messageType(underlying.messageType());
    }

    public void setMessage(@NonNull EMFSingleMessage message) {
        this.underlying = message.underlying;
    }

    public void trim() {
        Component newComponent = MiniMessage.miniMessage().deserialize(
            MiniMessage.miniMessage().serialize(underlying.get()).stripTrailing()
        );
        this.underlying = Message.message(newComponent, underlying.messageType());
    }

    @Override
    public boolean containsString(@NonNull String string) {
        return underlying.contains(string);
    }

}