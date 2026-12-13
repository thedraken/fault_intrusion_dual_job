package org.uni.lu.messages;

import org.uni.lu.SenderType;

import java.util.Objects;

public abstract class AbstractReplicaViewMessage extends AbstractViewMessage {
    protected final Long replicaId;

    public AbstractReplicaViewMessage(Long messageId, Long senderId, SenderType senderType, Long viewId, String digest, Long replicaId, Long sequenceNumber) {
        super(messageId, senderId, senderType, viewId, digest, sequenceNumber);
        this.replicaId = replicaId;
    }

    public Long getReplicaId() {
        return replicaId;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        AbstractReplicaViewMessage that = (AbstractReplicaViewMessage) o;
        return Objects.equals(getReplicaId(), that.getReplicaId());
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), getReplicaId());
    }
}
