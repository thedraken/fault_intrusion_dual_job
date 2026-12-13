package org.uni.lu;

import org.uni.lu.devices.AbstractSender;
import org.uni.lu.devices.Behaviour.BehaviourType;
import org.uni.lu.devices.CompletedRequest;
import org.uni.lu.devices.Drone;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

final class ScenarioSupport {

    static final ClusterSetup HONEST_DS1 = ClusterSetup.honest("DS1", 1);
    static final ClusterSetup HONEST_DS2 = ClusterSetup.honest("DS2", 1);

    private ScenarioSupport() {
    }

    static Simulation simulation(long seed, ClusterSetup first, ClusterSetup second) {
        return new Simulation(seed, first, second, 0.5, Timeouts.defaults());
    }

    static void submitRequests(Simulation simulation, int count) {
        for (int i = 0; i < count; i++) {
            simulation.submit(new DualFunction(new Function(Function.FUNCTION_TYPE.ADD, i + 1, i + 2),
                    i % 2 == 0 ? Function.FUNCTION_TYPE.SUBTRACT : Function.FUNCTION_TYPE.ADD, i * 3));
        }
    }

    static void assertAllCorrect(Simulation simulation, int expectedCount) {
        List<CompletedRequest> completed = simulation.getClient().getCompleted();
        assertEquals(expectedCount, completed.size());
        completed.forEach(request -> assertTrue("wrong result accepted: " + request, request.isCorrect()));
    }

    static void assertNoWrongResultAccepted(Simulation simulation) {
        simulation.getClient().getCompleted()
                .forEach(request -> assertTrue("wrong result accepted: " + request, request.isCorrect()));
    }

    static List<Drone> honestDrones(Simulation simulation, Cluster cluster) {
        return simulation.getDrones(cluster).stream()
                .filter(drone -> drone.getBehaviour().getBehaviourType() == BehaviourType.HONEST)
                .toList();
    }

    static boolean betweenClusters(AbstractSender from, AbstractSender to) {
        return from instanceof Drone a && to instanceof Drone b && a.getCluster() != b.getCluster();
    }

    static boolean touches(AbstractSender from, AbstractSender to, Drone drone) {
        return from == drone || to == drone;
    }
}
