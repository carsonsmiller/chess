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

    }
}