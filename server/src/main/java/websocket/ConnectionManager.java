package websocket;

import io.javalin.websocket.WsContext;
import websocket.messages.ServerMessage;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.eclipse.jetty.websocket.api.Session;

public class ConnectionManager {
    public record Connection(
            WsContext context,
            String username,
            int gameID,
            String color) {

    }

    private final Map<Session, Connection> connections =
            new ConcurrentHashMap<>();

    private final Gson gson = new Gson();

    public void add(
            WsContext context,
            String username,
            int gameID,
            String color) {
        connections.put(context.session,
                new Connection(context, username, gameID, color));
        System.out.println("[ServerDebug] Connected: " + username + gameID + connections.size());
    }

    public Connection get(WsContext context) {
        return connections.get(context.session);
    }

    public void remove(WsContext context) {
        Connection removed = connections.remove(context.session);
        if (removed != null) {
            System.out.println("[ServerDebug] Disconnected: " + removed.username() + "Remaining: " + connections.size());
        }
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
            System.err.println("[ServerError] Websocket send failed");
            e.printStackTrace();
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

            if (excluded != null && connection.context().session == excluded.session) {
                continue;
            }
            System.out.println("[ServerDebug] Sending " + message.getServerMessageType() + " to "
            + connection.username() + " Game: " + connection.gameID());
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
