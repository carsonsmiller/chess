package client;
import websocket.messages.ServerMessage;

@FunctionalInterface
public interface ServerMessageObserver {
    void notify(ServerMessage message);
}