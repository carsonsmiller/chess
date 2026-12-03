package websocket;

import io.javalin.websocket.WsContext;
import websocket.messages.ServerMessage;
imoprt com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;


public class ConnectionManager {
    public record Connection(
            WsContext context,
            String username,
            int gameID,
            String color) {

    }

    private final Map<WsContext, Connection> connections =
            new ConcurrentHashMap<>();

    private final Gson gson = new Gson();

    public void add(
            WsContext context,
            String username,
            int gameID,
            String color) {
        connections.put(context,
                new Connection(context, username, gameID, color));
    }

    public Connection get(WsContext context) {
        return connections.get(context);
    }

    public void remove(WsContext context) {
        connections.remove(context);
    }

    public void send(
            WsContext context,
            ServerMessage message) {
        if (!context.session.isOpen()) {
            remove(context);
            return;
        }

        try {
            context.send(gson.toJson(message));
        } catch (Exception e) {
            remove(context);
        }
    }

    public void broadcast(
            int gameID,
            ServerMessage message) {
        broadcastExcept(gameID, message, null);
    }

    public void broadcastExcept(
            int gameID,
            ServerMessage message,
            WsContext excluded) {
        for (Connection connection :
                new ArrayList<>(connections.values())) {
            if (connection.gameID() != gameID) {
                continue;
            }

            if (connection.context() == excluded) {
                continue;
            }

            send(connection.context(), message);
        }
    }

    public void removeGame(int gameID) {
        for (Connection connection :
                new ArrayList<>(connections.values())) {
            if (connection.gameID() == gameID) {
                remove(connection.context());
            }
        }
    }
}
