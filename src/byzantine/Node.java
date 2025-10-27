package byzantine;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Node implements NodeService {
    private int nodeId;
    private int numNodes;
    private final boolean isCommander;
    private boolean isByzantine;
    private int maxByzantine;
    private Map<Integer, NodeService> peers;
    private Map<String, String> receivedOrders;
    private String finalDecision;

    public Node(int nodeId, int numNodes, boolean isCommander, boolean isByzantine, int maxByzantine) {
        this.nodeId = nodeId;
        this.numNodes = numNodes;
        this.isCommander = isCommander;
        this.isByzantine = isByzantine;
        this.maxByzantine = maxByzantine;
        this.peers = new ConcurrentHashMap<>();
        this.receivedOrders = new ConcurrentHashMap<>();
        this.finalDecision = null;
    }

    @Override
    public boolean isByzantine() throws RemoteException {
        return isByzantine;
    }

    @Override
    public String getFinalDecision() throws RemoteException {
        return finalDecision;
    }

    @Override
    public void receiveOrder(int senderId, String order, int round, String path) throws RemoteException {
        System.out.printf("[Node %d] Received order '%s' from Node %d (Round %d, Path: %s)%n",
                nodeId, order, senderId, round, path);

        receivedOrders.put(path, order);

        if (round <= maxByzantine) {
            relayOrder(senderId, order, round + 1, path);
        }
    }

    /**
     * Relay order to other lieutenants (except those already in path)
     */
    private void relayOrder(int originalSender, String order, int nextRound, String path) {
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        for (Map.Entry<Integer, NodeService> entry : peers.entrySet()) {
            int peerId = entry.getKey();

            if (isInPath(peerId, path) || peerId == originalSender) {
                continue;
            }

            try {
                String newPath = path + "->" + nodeId;
                String orderToSend = order;

                if (isByzantine) {
                    orderToSend = getConflictingOrder(peerId);
                    System.out.printf("[Node %d - BYZANTINE] Sending '%s' to Node %d [Path: %s]%n",
                            nodeId, orderToSend, peerId, newPath);
                } else {
                    System.out.printf("[Node %d] Relaying '%s' to Node %d (Round %d) [Path: %s]%n",
                            nodeId, orderToSend, peerId, nextRound, newPath);
                }

                entry.getValue().receiveOrder(nodeId, orderToSend, nextRound, newPath);

            } catch (Exception e) {
                System.err.printf("[Node %d] Error relaying to Node %d: %s%n",
                        nodeId, peerId, e.getMessage());
            }
        }
    }

    private boolean isInPath(int nodeId, String path) {
        String[] nodes = path.split("->");
        for (String node : nodes) {
            try {
                if (Integer.parseInt(node.trim()) == nodeId) return true;
            } catch (Exception ignore) {}
        }
        return false;
    }

    private String getConflictingOrder(int targetNodeId) {
        return (targetNodeId % 2 == 0) ? "ATTACK" : "RETREAT";
    }

    private synchronized void computeFinalDecision() {
        if (finalDecision != null)
            return;

        System.out.printf("\n[Node %d] ===== COMPUTING FINAL DECISION =====%n", nodeId);
        System.out.printf("[Node %d] Received orders:%n", nodeId);
        receivedOrders.forEach((p, o) -> System.out.println("  " + p + " -> " + o));

        Map<String, Integer> votes = new HashMap<>();
        for (String order : receivedOrders.values())
            votes.put(order, votes.getOrDefault(order, 0) + 1);

        String decision = "RETREAT";
        int maxVotes = 0;

        for (Map.Entry<String, Integer> entry : votes.entrySet()) {
            if (entry.getValue() > maxVotes) {
                maxVotes = entry.getValue();
                decision = entry.getKey();
            }
        }

        finalDecision = decision;

        System.out.printf("[Node %d] Vote counts: %s%n", nodeId, votes);
        System.out.printf("[Node %d] ✓ FINAL DECISION: %s (with %d votes)%n",
                nodeId, finalDecision, maxVotes);
    }

    public void initiateAsCommander(String initialOrder) {
        if (!isCommander) {
            System.err.println("[Node " + nodeId + "] Not commander!");
            return;
        }

        System.out.printf("\n[Node %d - COMMANDER] Order %s%n", nodeId, initialOrder);

        for (Map.Entry<Integer, NodeService> entry : peers.entrySet()) {
            int lieutenantId = entry.getKey();
            String orderToSend = isByzantine ? getConflictingOrder(lieutenantId) : initialOrder;
            System.out.printf("[Node %d] Sending '%s' to %d%n",
                    nodeId, orderToSend, lieutenantId);

            try {
                entry.getValue().receiveOrder(nodeId, orderToSend, 1, String.valueOf(nodeId));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void connectToPeers(int basePort) {
        for (int i = 0; i < numNodes; i++) {
            if (i == nodeId) continue;

            try {
                Registry registry = LocateRegistry.getRegistry("localhost", basePort + i);
                NodeService peer = (NodeService) registry.lookup("Node" + i);
                peers.put(i, peer);
                System.out.println("[Node " + nodeId + "] Connected to Node " + i);
            } catch (Exception ignore) {}
        }
    }

    public void startServer(int port) {
        try {
            NodeService stub = (NodeService) UnicastRemoteObject.exportObject(this, 0);
            Registry registry;
            try {
                registry = LocateRegistry.getRegistry("localhost", port);
                registry.list();
            } catch (Exception e) {
                registry = LocateRegistry.createRegistry(port);
            }
            registry.rebind("Node" + nodeId, stub);
            System.out.println("[Node " + nodeId + "] Server started on port " + port);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        int nodeId = Integer.parseInt(args[0]);
        int numNodes = Integer.parseInt(args[1]);
        boolean isCommander = Boolean.parseBoolean(args[2]);
        boolean isByzantine = Boolean.parseBoolean(args[3]);
        int maxByzantine = Integer.parseInt(args[4]);
        int basePort = 6005;

        Node node = new Node(nodeId, numNodes, isCommander, isByzantine, maxByzantine);
        node.startServer(basePort + nodeId);

        try { Thread.sleep(4000); } catch (Exception ignore) {}
        node.connectToPeers(basePort);
        try { Thread.sleep(2000); } catch (Exception ignore) {}

        if (isCommander) {
            node.initiateAsCommander("ATTACK");
        }

        try { Thread.sleep((maxByzantine + 1) * 3000); } catch (Exception ignore) {}

        if (!isCommander) node.computeFinalDecision();

        try {
            System.out.println("[Node " + nodeId + "] Final Decision: " + node.getFinalDecision());
        } catch (Exception ignore) {}
    }
}