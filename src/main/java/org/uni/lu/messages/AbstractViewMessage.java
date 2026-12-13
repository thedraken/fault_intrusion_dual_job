package org.uni.lu.messages;

import org.uni.lu.SenderType;

import java.util.Objects;

public abstract class AbstractViewMessage extends AbstractMessage {

    private final Long viewId;
    private final String digest;

    public AbstractViewMessage(Long messageId, Long senderId, SenderType senderType, Long viewId, String digest, Long sequenceNumber) {
        super(messageId, senderId, senderType, sequenceNumber);
        this.viewId = viewId;
        this.digest = digest;
    }

    public Long getViewId() {
        return viewId;
    }

    public String getDigest() {
        return digest;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        AbstractViewMessage that = (AbstractViewMessage) o;
        return Objects.equals(getViewId(), that.getViewId()) && Objects.equals(getDigest(), that.getDigest());
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), getViewId(), getDigest());
    }
}
