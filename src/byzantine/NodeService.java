package byzantine;

import java.rmi.Remote;
import java.rmi.RemoteException;

public interface NodeService extends Remote {

    void receiveOrder(int senderId, String order, int round, String path) throws RemoteException;

    boolean isByzantine() throws RemoteException;

    String getFinalDecision() throws RemoteException;
}
