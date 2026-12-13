package org.uni.lu;

import org.junit.Test;
import org.uni.lu.devices.Behaviour.BehaviourType;
import org.uni.lu.devices.CompletedRequest;
import org.uni.lu.devices.Drone;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DualClusterTest {

    private static final long SEED = 7L;
    private static final long MAX_ROUNDS = 50000;
    private static final int REQUESTS = 4;

    private Simulation runScenario(ClusterSetup first, ClusterSetup second) {
        Simulation simulation = new Simulation(SEED, first, second, 1.0, Timeouts.defaults());
        for (int i = 0; i < REQUESTS; i++) {
            simulation.submit(new DualFunction(new Function(Function.FUNCTION_TYPE.ADD, i + 1, i + 2),
                    i % 2 == 0 ? Function.FUNCTION_TYPE.SUBTRACT : Function.FUNCTION_TYPE.ADD, i * 3));
        }
        assertTrue("client did not finish within " + MAX_ROUNDS + " rounds", simulation.run(MAX_ROUNDS));

        List<CompletedRequest> completed = simulation.getClient().getCompleted();
        assertEquals(REQUESTS, completed.size());
        completed.forEach(request -> assertTrue("wrong result for " + request, request.isCorrect()));
        return simulation;
    }

    private List<Drone> honestDrones(Simulation simulation, Cluster cluster) {
        return simulation.getDrones(cluster).stream()
                .filter(drone -> drone.getBehaviour().getBehaviourType() == BehaviourType.HONEST)
                .toList();
    }

    private void assertHonestDronesAgree(Simulation simulation, Cluster cluster) {
        List<Drone> honest = honestDrones(simulation, cluster);
        long distinctStates = honest.stream().map(Drone::getStateDigest).distinct().count();
        assertEquals("honest drones in " + cluster + " disagree on state", 1, distinctStates);
        honest.forEach(drone -> assertTrue(cluster + " drone " + drone.getId() + " has no stable checkpoint",
                drone.getStableSequence() > 0));
    }

    @Test
    public void allHonestCompletesEveryRequestWithoutViewChange() {
        Simulation simulation = runScenario(ClusterSetup.honest("DS1", 1), ClusterSetup.honest("DS2", 1));
        simulation.getDrones().forEach(drone -> {
            assertEquals(0, drone.getView());
            assertEquals(REQUESTS, drone.getStableSequence());
        });
    }

    @Test
    public void silentFirstClusterPrimaryIsReplaced() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1).withFault(0, BehaviourType.SILENT),
                ClusterSetup.honest("DS2", 1));
        honestDrones(simulation, simulation.getFirstCluster()).forEach(drone -> assertTrue(drone.getView() >= 1));
        assertHonestDronesAgree(simulation, simulation.getFirstCluster());
    }

    @Test
    public void silentSecondClusterPrimaryIsReplaced() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1),
                ClusterSetup.honest("DS2", 1).withFault(0, BehaviourType.SILENT));
        honestDrones(simulation, simulation.getSecondCluster()).forEach(drone -> assertTrue(drone.getView() >= 1));
        assertHonestDronesAgree(simulation, simulation.getSecondCluster());
    }

    @Test
    public void silentPrimariesInBothClusters() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1).withFault(0, BehaviourType.SILENT),
                ClusterSetup.honest("DS2", 1).withFault(0, BehaviourType.SILENT));
        assertHonestDronesAgree(simulation, simulation.getFirstCluster());
        assertHonestDronesAgree(simulation, simulation.getSecondCluster());
    }

    @Test
    public void wrongResultInFirstClusterCannotCorruptForwardedFunctionOrReply() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1).withFault(2, BehaviourType.WRONG_RESULT),
                ClusterSetup.honest("DS2", 1));
        assertHonestDronesAgree(simulation, simulation.getFirstCluster());
    }

    @Test
    public void wrongResultInSecondClusterIsOutvoted() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1),
                ClusterSetup.honest("DS2", 1).withFault(1, BehaviourType.WRONG_RESULT));
        assertHonestDronesAgree(simulation, simulation.getSecondCluster());
    }

    @Test
    public void equivocatingPrimaryIsReplaced() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1).withFault(0, BehaviourType.EQUIVOCATING),
                ClusterSetup.honest("DS2", 1).withFault(0, BehaviourType.EQUIVOCATING));
        assertHonestDronesAgree(simulation, simulation.getFirstCluster());
        assertHonestDronesAgree(simulation, simulation.getSecondCluster());
    }

    @Test
    public void randomVotesAreTolerated() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1).withFault(3, BehaviourType.RANDOM_VOTES),
                ClusterSetup.honest("DS2", 1).withFault(2, BehaviourType.RANDOM_VOTES));
        assertHonestDronesAgree(simulation, simulation.getFirstCluster());
        assertHonestDronesAgree(simulation, simulation.getSecondCluster());
    }

    @Test
    public void largerClustersTolerateTwoFaultsEach() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 2)
                        .withFault(0, BehaviourType.SILENT)
                        .withFault(4, BehaviourType.WRONG_RESULT),
                ClusterSetup.honest("DS2", 2)
                        .withFault(1, BehaviourType.RANDOM_VOTES)
                        .withFault(5, BehaviourType.WRONG_RESULT));
        assertHonestDronesAgree(simulation, simulation.getFirstCluster());
        assertHonestDronesAgree(simulation, simulation.getSecondCluster());
    }

    @Test
    public void differentFaultToleranceInEachCluster() {
        Simulation simulation = runScenario(
                ClusterSetup.honest("DS1", 1).withFault(1, BehaviourType.SILENT),
                ClusterSetup.honest("DS2", 2)
                        .withFault(0, BehaviourType.SILENT)
                        .withFault(3, BehaviourType.WRONG_RESULT));
        assertEquals(4, simulation.getFirstCluster().size());
        assertEquals(7, simulation.getSecondCluster().size());
        assertHonestDronesAgree(simulation, simulation.getSecondCluster());
    }
}
