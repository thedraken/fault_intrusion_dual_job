package org.uni.lu;

import org.uni.lu.devices.Behaviour;

import java.util.HashMap;
import java.util.Map;

public record ClusterSetup(String name, long faultsTolerated, Map<Integer, Behaviour.BehaviourType> faultyMembers) {

    public ClusterSetup {
        faultyMembers = Map.copyOf(faultyMembers);
    }

    public static ClusterSetup honest(String name, long faultsTolerated) {
        return new ClusterSetup(name, faultsTolerated, Map.of());
    }

    public ClusterSetup withFault(int memberIndex, Behaviour.BehaviourType behaviourType) {
        Map<Integer, Behaviour.BehaviourType> faults = new HashMap<>(faultyMembers);
        faults.put(memberIndex, behaviourType);
        return new ClusterSetup(name, faultsTolerated, faults);
    }

    public Behaviour.BehaviourType behaviourFor(int memberIndex) {
        return faultyMembers.getOrDefault(memberIndex, Behaviour.BehaviourType.HONEST);
    }
}
