package org.uni.lu.devices;

import org.uni.lu.Cluster;
import org.uni.lu.Network;
import org.uni.lu.SenderType;
import org.uni.lu.messages.AbstractMessage;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public abstract class AbstractSender {

    private final Long id;
    private final SenderType senderType;
    private final Network network;
    private final Set<AbstractMessage> messagesSent;
    /**
     * Client: the request timestamp t. Primary drone: the next PBFT sequence number n.
     */
    private final DeviceSequence deviceSequence;
    /**
     * Unique per sender, so (senderId, messageId) identifies a message
     */
    private Long currentMessageId = 0L;

    public AbstractSender(Long id, SenderType senderType, Network network) {
        this.id = id;
        this.senderType = senderType;
        this.network = network;
        this.deviceSequence = new DeviceSequence(this);
        this.messagesSent = new HashSet<>();
    }

    public Long getId() {
        return id;
    }

    public SenderType getSenderType() {
        return senderType;
    }

    public abstract void receive(AbstractMessage message);

    /**
     * Sends a message to one device through the network and records it as sent
     */
    public void send(AbstractSender to, AbstractMessage message) {
        messagesSent.add(message);
        network.send(this, to, message);
    }

    /**
     * Broadcasts a message to every drone in the cluster through the network and records it as sent
     */
    public void broadcast(Cluster cluster, AbstractMessage message) {
        messagesSent.add(message);
        network.broadcast(this, cluster, message);
    }

    public void tick(long round) {
    }

    public Long getSequenceNumber() {
        return deviceSequence.getSequenceNumber();
    }

    public Long incrementSequenceNumber() {
        return deviceSequence.increaseSequence();
    }

    public Long getCurrentMessageId() {
        return currentMessageId;
    }

    public Long getNextMessageId() {
        return ++currentMessageId;
    }

    public Set<AbstractMessage> getMessagesSent() {
        return new HashSet<>(messagesSent);
    }

    protected Network getNetwork() {
        return network;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        AbstractSender that = (AbstractSender) o;
        return Objects.equals(getId(), that.getId()) && getSenderType() == that.getSenderType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(getId(), getSenderType());
    }
}
