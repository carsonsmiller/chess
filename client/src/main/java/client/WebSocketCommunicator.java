package client;
import chess.ChessMove;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public class WebSocketCommunicator implements WebSocket.Listener, AutoCloseable {
    private final Gson gson = new Gson();
    private final ServerMessageObserver observer;

    private final String authToken;
    private final int gameID;

    private final StringBuilder incoming = new StringBuilder();

    private WebSocket socket;

    public WebSocketCommunicator(
            String serverUrl,
            String authToken,
            int gameID,
            ServerMessageObserver observer) {
        this.authToken = authToken;
        this.gameID = gameID;
        this.observer = observer;

        String wsUrl = serverUrl.replaceFirst("^http://", "ws://")
                .replaceFirst("^https://", "wss://");
        if (!wsUrl.endsWith("/")) {
            wsUrl += "/";
        }
        URI uri = URI.create(wsUrl + "ws");
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        socket = client.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .buildAsync(uri, this)
                .join();
        connect();
    }

    public void connect() {
        send(new UserGameCommand(
                UserGameCommand.CommandType.CONNECT,
                authToken,
                gameID
        ));
    }

    public void makeMove(ChessMove move) {
        if (move == null) {
            throw new IllegalArgumentException("Move cannot be null");
        }
        send (new MakeMoveCommand(authToken, gameID, move));
    }

    public void leave() {
        send (new UserGameCommand(UserGameCommand.CommandType.LEAVE,
                authToken,
                gameID));
    }

    public void resign() {
        send(new UserGameCommand(UserGameCommand.CommandType.RESIGN,
                authToken,
                gameID));
    }

    private void send(UserGameCommand command) {
        if (socket == null || socket.isInputClosed() || socket.isOutputClosed()) {
            throw new IllegalStateException("Websocket is not connected");
        }
        socket.sendText(gson.toJson(command), true).join();
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(
            WebSocket webSocket,
            CharSequence data,
            boolean last) {
        synchronized (incoming) {
            incoming.append(data);

            if (last) {
                String json = incoming.toString();
                incoming.setLength(0);

                try {
                    handleMessage(json);
                } catch (RuntimeException ex) {
                    observer.notify(new ErrorMessage(
                            "Error: Invalid server message"
                    ));
                }
            }
        }
        webSocket.request(1);

        return CompletableFuture.completedFuture(null);
    }

    private void handleMessage(String json)
}
