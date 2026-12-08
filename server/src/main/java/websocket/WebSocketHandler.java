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

public class WebSocketHandler {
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
            GameData game = games.getGame(command.getGameID());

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

        String description;

        if (color.equals("OBSERVER")) {
            description = auth.username() + " joined as an observer";
        } else {
            description = auth.username() + " joined as " + color;
        }

        connections.broadcastExcept(game.gameID(), new NotificationMessage(description), ctx);
    }

    private void makeMove(WsContext ctx, AuthData auth, GameData game, JsonObject data)
        throws DataAccessException, InvalidMoveException {
        ConnectionManager.Connection connection = requireConnection(ctx, auth, game);

        if (connection.color().equals("OBSERVER")) {
            throw new IllegalArgumentException("Observers cannot move pieces");
        }

        ChessGame chessGame = game.game();

        if (chessGame.isInCheckmate(chessGame.getTeamTurn()) || chessGame.isInStalemate(chessGame.getTeamTurn())) {
            throw new IllegalArgumentException("Game has already finished");
        }

        ChessGame.TeamColor turn = chessGame.getTeamTurn();

        if (!connection.color().equals(turn.name())) {
            throw new IllegalArgumentException("It ain't your turn...");
        }

        if (!data.has("move") || data.get("move").isJsonNull()) {
            throw new IllegalArgumentException("Missing chess move");
        }

        ChessMove move = gson.fromJson(data.get("move"), ChessMove.class);

        if (move == null || move.getStartPosition() == null || move.getEndPosition() == null) {
            throw new IllegalArgumentException("Invalid chess move");
        }

        ChessPiece piece = chessGame.getBoard().getPiece(move.getStartPosition());

        if (piece == null) {
            throw new IllegalArgumentException("No piece at starting position");
        }

        chessGame.makeMove(move);
        games.updateGame(new GameData(game.gameID(), game.whiteUsername(), game.blackUsername(), game.gameName(), chessGame));
        connections.broadcast(game.gameID(), new LoadGameMessage(chessGame));

        String description = auth.username() +
                " moved " +
                piece.getPieceType() +
                " from " +
                positionName(move.getStartPosition()) +
                " to " +
                positionName(move.getEndPosition());

        connections.broadcastExcept(game.gameID(), new NotificationMessage(description), ctx);
        announceGameStatus(game, chessGame);
    }

    private void announceGameStatus(GameData game, ChessGame chessGame) {
        ChessGame.TeamColor next = chessGame.getTeamTurn();
        String username = next == ChessGame.TeamColor.WHITE ? game.whiteUsername()
                : game.blackUsername();
        if (username == null) {
            username = next.name();
        }

        String message = null;

        if (chessGame.isInCheckmate(next)) {
            message = username + "is in checkmate! Good game";
        } else if (chessGame.isInStalemate(next)) {
            message = "Game ended in a stalemate";
        } else if (chessGame.isInCheck(next)) {
            message = username + "is in check";
        }

        if (message != null) {
            connections.broadcast(game.gameID(), new NotificationMessage(message));
        }
    }

    private void leave(WsContext ctx, AuthData auth, GameData game)
        throws DataAccessException {
        ConnectionManager.Connection connection = requireConnection(ctx, auth, game);
        String white = game.whiteUsername();
        String black = game.blackUsername();

        if (connection.color().equals("WHITE")) {
            white = null;
        } else if (connection.color().equals("BLACK")) {
            black = null;
        }

        if (!connection.color().equals("OBSERVER")) {
            games.updateGame(new GameData(game.gameID(),
                    white,
                    black,
                    game.gameName(),
                    game.game()));
        }
        connections.remove(ctx);
        connections.broadcastExcept(game.gameID(), new NotificationMessage(auth.username() + " left the game"), ctx);
    }

    private void resign(WsContext ctx, AuthData auth, GameData game) throws DataAccessException {
        ConnectionManager.Connection connection = requireConnection(ctx, auth, game);
        if (connection.color().equals("OBSERVER")) {
            throw new IllegalArgumentException("You aren't even playing...");
        }

        //Game completion to be added here later on

        connections.broadcast(game.gameID(), new NotificationMessage(auth.username() + " resigned"));
    }

    private ConnectionManager.Connection requireConnection(WsContext ctx, AuthData auth, GameData game) {
        ConnectionManager.Connection connection = connections.get(ctx);
        if (connection == null || connection.gameID() != game.gameID() ||
        !Objects.equals(connection.username(), auth.username())) {
            throw new IllegalArgumentException("You are not connected to this game");
        }

        return connection;
    }

    private String getColor(String username, GameData game) {
        if (username.equals(game.whiteUsername())) {
            return "WHITE";
        }
        if (username.equals(game.blackUsername())) {
            return "BLACK";
        }

        return "OBSERVER";
    }

    private String positionName(chess.ChessPosition position) {
        char column = (char) ('a' + position.getColumn() - 1);
        return "" + column + position.getRow();
    }
}