package byzantine;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.ArrayList;
import java.util.List;

/**
 * Simulator for Byzantine Agreement Protocol
 * Manages multiple nodes and demonstrates consensus
 */
public class ByzantineSimulator {

    public static void main(String[] args) {
        int numNodes = 4;
        int numByzantine = 1;
        int maxByzantine = 1;
        String commanderOrder = "ATTACK";

        if (args.length > 0) numNodes = Integer.parseInt(args[0]);
        if (args.length > 1) numByzantine = Integer.parseInt(args[1]);
        if (args.length > 2) maxByzantine = Integer.parseInt(args[2]);

        System.out.println("===========================================");
        System.out.println("Byzantine Agreement Protocol Simulation");
        System.out.println("===========================================");
        System.out.println("Total Nodes: " + numNodes);
        System.out.println("Byzantine Nodes: " + numByzantine);
        System.out.println("Max Byzantine Tolerated (m): " + maxByzantine);
        System.out.println("Commander's Order: " + commanderOrder);
        System.out.println("Required: n >= 3m + 1 => " + numNodes + " >= " + (3 * maxByzantine + 1));
        System.out.println("===========================================\n");

        if (numNodes < 3 * maxByzantine + 1) {
            System.err.println("ERROR: Need at least " + (3 * maxByzantine + 1) +
                    " nodes to tolerate " + maxByzantine + " Byzantine faults!");
            return;
        }

        cleanupPorts();

        System.out.println("Starting nodes...\n");
        runSimulation(numNodes, numByzantine, maxByzantine, commanderOrder);
    }

    /**
     * Run the Byzantine Agreement simulation
     */
    private static void runSimulation(int numNodes, int numByzantine, int maxByzantine, String commanderOrder) {
        List<Thread> threads = new ArrayList<>();

        List<Integer> byzantineNodes = new ArrayList<>();
        for (int i = 0; i < numByzantine && i < numNodes; i++) {
            byzantineNodes.add(i);
        }

        System.out.println("Byzantine Nodes: " + byzantineNodes + "\n");

        for (int i = 0; i < numNodes; i++) {
            final int nodeId = i;
            final boolean isCommander = (i == 0);
            final boolean isByzantine = byzantineNodes.contains(i);

            Thread thread = new Thread(() -> {
                Node.main(new String[]{
                        String.valueOf(nodeId),
                        String.valueOf(numNodes),
                        String.valueOf(isCommander),
                        String.valueOf(isByzantine),
                        String.valueOf(maxByzantine)
                });
            });

            thread.setName("Node-" + i);
            threads.add(thread);
            thread.start();

            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }

        System.out.println("All nodes started!\n");

        for (Thread thread : threads) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }

        System.out.println("\n===========================================");
        System.out.println("Simulation completed!");
        System.out.println("===========================================");

        verifyConsensus(numNodes);
    }

    /**
     * Verify that all loyal nodes reached consensus
     */
    private static void verifyConsensus(int numNodes) {
        System.out.println("\n===========================================");
        System.out.println("VERIFYING CONSENSUS");
        System.out.println("===========================================\n");

        int basePort = 6005;
        List<String> loyalDecisions = new ArrayList<>();
        List<Integer> loyalNodeIds = new ArrayList<>();

        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        for (int i = 0; i < numNodes; i++) {
            try {
                Registry registry = LocateRegistry.getRegistry("localhost", basePort + i);
                NodeService node = (NodeService) registry.lookup("Node" + i);

                boolean isByzantine = node.isByzantine();
                String decision = node.getFinalDecision();

                String status = isByzantine ? "BYZANTINE" : "LOYAL     ";
                String decisionStr = decision != null ? decision : "NO DECISION";

                System.out.println(String.format("Node %d [%s]: %s", i, status, decisionStr));

                if (!isByzantine && decision != null) {
                    loyalDecisions.add(decision);
                    loyalNodeIds.add(i);
                }
            } catch (Exception e) {
                System.err.println("Node " + i + ": ERROR - " + e.getMessage());
            }
        }

        System.out.println("\n-------------------------------------------");

        if (loyalDecisions.isEmpty()) {
            System.out.println("❌ FAILED: No loyal nodes made decisions");
        } else {
            boolean consensus = loyalDecisions.stream().allMatch(d -> d.equals(loyalDecisions.get(0)));
            if (consensus) {
                System.out.println("✅ SUCCESS: CONSENSUS REACHED!");
                System.out.printf("   All %d loyal nodes agreed on: %s%n",
                        loyalDecisions.size(), loyalDecisions.get(0));
                System.out.println("   Loyal nodes: " + loyalNodeIds);
            } else {
                System.out.println("❌ FAILED: NO CONSENSUS");
                System.out.println("   Loyal nodes have different decisions:");
                for (int i = 0; i < loyalNodeIds.size(); i++) {
                    System.out.printf("   Node %d: %s%n", loyalNodeIds.get(i), loyalDecisions.get(i));
                }
            }
        }
        System.out.println("===========================================\n");
    }

    /**
     * Cleanup ports from previous runs
     */
    private static void cleanupPorts() {
        int basePort = 6005;
        for (int i = 0; i < 10; i++) {
            try {
                Registry registry = LocateRegistry.getRegistry("localhost", basePort + i);
                String[] names = registry.list();
                for (String name : names) {
                    try {
                        registry.unbind(name);
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
        }

        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }
}