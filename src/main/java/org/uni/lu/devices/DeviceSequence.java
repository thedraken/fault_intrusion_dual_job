package org.uni.lu.devices;

public class DeviceSequence {

    private final AbstractSender sender;
    private Long sequenceNumber = 0L;

    public DeviceSequence(AbstractSender sender) {
        this.sender = sender;
    }

    public Long getSequenceNumber() {
        return sequenceNumber;
    }

    public AbstractSender getSender() {
        return sender;
    }

    public Long increaseSequence() {
        return ++sequenceNumber;
    }
}
