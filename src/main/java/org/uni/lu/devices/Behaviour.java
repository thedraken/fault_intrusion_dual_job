package org.uni.lu.devices;

import org.uni.lu.Function;
import org.uni.lu.Network;
import org.uni.lu.RandomChecker;
import org.uni.lu.messages.*;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class Behaviour {

    public static final int COLLUDING_OFFSET = 1000;

    private final RandomChecker randomChecker;
    private double faultyChance;
    private final double globalFaultyChance;
    private BehaviourType behaviourType;

    public Behaviour(BehaviourType behaviourType, RandomChecker randomChecker, double globalFaultyChance) {
        this.randomChecker = randomChecker;
        this.globalFaultyChance = globalFaultyChance;
        this.setBehaviourType(behaviourType);
    }

    public BehaviourType getBehaviourType() {
        return behaviourType;
    }

    public void setBehaviourType(BehaviourType behaviourType) {
        this.behaviourType = behaviourType;
        if (Objects.requireNonNull(behaviourType) == BehaviourType.WRONG_RESULT || behaviourType == BehaviourType.DROPPING) {
            this.faultyChance = globalFaultyChance;
        } else {
            this.faultyChance = 0;
        }
    }

    public Optional<AbstractMessage> apply(Network network, AbstractSender to, AbstractMessage message) {
        switch (this.behaviourType) {
            case SILENT -> {
                return Optional.empty();
            }
            case DROPPING -> {
                if (randomChecker.randomValue() < faultyChance) {
                    return Optional.empty();
                }
            }
            case COLLUDING -> {
                if (message instanceof ReplyMessage replyMessage) {
                    return Optional.of(new ReplyMessage(replyMessage.getMessageId(),
                            replyMessage.getSenderId(),
                            replyMessage.getSenderType(),
                            replyMessage.getViewId(),
                            replyMessage.getDigest(),
                            replyMessage.getClientId(),
                            replyMessage.getReplicaId(),
                            replyMessage.getResult() + COLLUDING_OFFSET,
                            replyMessage.getSequenceNumber()));
                } else if (message instanceof ForwardedRequestMessage forwarded) {
                    Function original = forwarded.getFunction();
                    return Optional.of(new ForwardedRequestMessage(forwarded.getMessageId(),
                            forwarded.getSenderId(),
                            forwarded.getClientId(),
                            new Function(original.getFunctionType(), original.getValueOne() + COLLUDING_OFFSET, original.getValueTwo()),
                            forwarded.getOriginDigest(),
                            forwarded.getSequenceNumber()));
                }
            }
            case WRONG_RESULT -> {
                if (message instanceof ReplyMessage replyMessage) {
                    if (randomChecker.randomValue() < faultyChance) {
                        return Optional.of(new ReplyMessage(replyMessage.getMessageId(),
                                replyMessage.getSenderId(),
                                replyMessage.getSenderType(),
                                replyMessage.getViewId(),
                                replyMessage.getDigest(),
                                replyMessage.getClientId(),
                                replyMessage.getReplicaId(),
                                //Always differs from the real result, so the fault is never accidentally correct
                                replyMessage.getResult() + 1 + randomChecker.randomIntValue(10),
                                replyMessage.getSequenceNumber()
                        ));
                    }
                } else if (message instanceof ForwardedRequestMessage forwarded) {
                    if (randomChecker.randomValue() < faultyChance) {
                        Function original = forwarded.getFunction();
                        Function tampered = new Function(original.getFunctionType(),
                                original.getValueOne() + 1 + randomChecker.randomIntValue(10),
                                original.getValueTwo());
                        return Optional.of(new ForwardedRequestMessage(forwarded.getMessageId(),
                                forwarded.getSenderId(),
                                forwarded.getClientId(),
                                tampered,
                                forwarded.getOriginDigest(),
                                forwarded.getSequenceNumber()));
                    }
                }
            }
            case EQUIVOCATING -> {
                if (message instanceof PrePrepareMessage prePrepare && to.getId() % 2 != 0) {
                    return Optional.of(new PrePrepareMessage(prePrepare.getMessageId(),
                            prePrepare.getSenderId(),
                            prePrepare.getSenderType(),
                            prePrepare.getViewId(),
                            PrePrepareMessage.NULL_DIGEST,
                            null,
                            List.of(),
                            prePrepare.getSequenceNumber()));
                }
            }
            case RANDOM_VOTES -> {
                if (message instanceof PrepareMessage prepareMessage) {
                    return Optional.of(new PrepareMessage(prepareMessage.getMessageId(),
                            prepareMessage.getSenderId(),
                            prepareMessage.getSenderType(),
                            prepareMessage.getViewId(),
                            "",
                            prepareMessage.getReplicaId(),
                            prepareMessage.getSequenceNumber()));
                } else if (message instanceof CommitMessage commitMessage) {
                    return Optional.of(new CommitMessage(commitMessage.getMessageId(),
                            commitMessage.getSenderId(),
                            commitMessage.getSenderType(),
                            commitMessage.getViewId(),
                            "",
                            commitMessage.getReplicaId(),
                            commitMessage.getSequenceNumber()));
                }
            }
        }
        return Optional.of(message);
    }

    public enum BehaviourType {
        HONEST,
        SILENT,
        WRONG_RESULT,
        //a primary that sends different PrePrepareMessage to different backups
        EQUIVOCATING,
        RANDOM_VOTES,
        DROPPING,
        COLLUDING
    }
}
