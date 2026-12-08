package websocket;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.InvalidMoveException;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dataaccess.DataAccessException;
import dataaccess.GameDAO;

import io.javalin.websocket.WsConfig;
import io.javalin.websocket.WsContext;

import model.AuthData;
import model.GameData;

import service.ServiceException;
import service.UserService;

import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

import java.util.Objects;
import java.util.function.Consumer;

public class WebsocketHandler {
    private final Gson gson = new Gson();
    private final ConnectionManager connections =
            new ConnectionManager();

    private final GameDAO games;
    private final UserService users;

    public WebSocketHandler(
            GameDAO games,
            UserService users) {
        this.games = games;
        this.users = users;
    }

    public void configure(WsConfig ws) {
        ws.onMessage(ctx -> handleMessage(ctx, ctx.message()));

        ws.onClose(ctx -> connections.remove(ctx));

        ws.onError(ctx -> {connections.remove(ctx);});
    }

    private void handleMessage(WsContext ctx, String json) {
        try {
            JsonObject data = JsonParser.parseString(json).getAsJsonObject();

            UserGameCommand command = gson.fromJson(data, UserGameCommand.class);

            if (command == null || command.getCommandType() == null ||
            command.getGameID() == null || command.getGameID() <= 0) {
                throw new IllegalArgumentException("Invalid command");
            }

            AuthData auth = users.requireAuth(command.getAuthToken());
            GameData gamme = games.getGame(command.getGameID());

            if (game == null) {
                throw new IllegalArgumentException("Game does not exist");
            }

            switch (command.getCommandType()) {
                case CONNECT -> connect(ctx, auth, game);
                case MAKE_MOVE -> makeMove(ctx, auth, game, data);
                case LEAVE -> leave(ctx, auth, game);
                case RESIGN -> resign(ctx, auth, game);
            }
        } catch (Exception e) {
            String detail = e.getMessage();

            if (detail == null || detail.isBlank()) {
                detail = "Invalid gameplay command";
            }

            connections.send(ctx, new ErrorMessage(detail));
        }
    }

    private void connect(WsContext ctx, AuthData auth, GameData game) {
        ConnectionManager.Connection existing = connections.get(ctx);

        if (existing != null) {
            throw new IllegalArgumentException("Connection already registered");
        }

        String color = getColor(auth.username(), game);
        connections.add(ctx, auth.username(), game.gameID(), color);
        connections.send(ctx, new LoadGameMessage(game.game()));
    }
}