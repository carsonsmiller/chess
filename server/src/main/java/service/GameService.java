package service;

import dataaccess.*;
import model.*;
import java.util.List;
import chess.ChessGame;
import chess.ChessMove;
import chess.InvalidMoveException;

public class GameService {
    private final GameDAO games; private final UserService users;
    public GameService(GameDAO games, UserService users) {this.games=games; this.users=users;}
    public List<GameData> listGames(String token) throws DataAccessException, ServiceException { users.requireAuth(token); return games.listGames();}
    public int createGame(String token, String gameName) throws DataAccessException, ServiceException {
        users.requireAuth(token); if (gameName == null || gameName.isBlank()) {
            throw new ServiceException(400, "Error: bad request");
        }
        return games.createGame(gameName).gameID();
    }
    public void joinGame(String token, String color, int gameID) throws DataAccessException, ServiceException {
        AuthData auth=users.requireAuth(token);
        if (color == null || !(color.equals("WHITE") || color.equals("BLACK")) || gameID <= 0) {
            throw new ServiceException(400, "Error: bad request");
        }
        GameData game = games.getGame(gameID);

        if (game == null) {
            throw new ServiceException(400, "Error: bad request");
        }

        if (color.equals("WHITE")) {
            if (game.whiteUsername() != null) {
                throw new ServiceException(403, "Error: already taken");
            }
            games.updateGame(new GameData(
                    game.gameID(),
                    auth.username(),
                    game.blackUsername(),
                    game.gameName(),
                    game.game()
            ));
        } else {
            if (game.blackUsername() != null) {
                throw new ServiceException(403, "Error: already taken");
            }
            games.updateGame(new GameData(game.gameID(),
                    game.whiteUsername(),
                    auth.username(),
                    game.gameName(),
                    game.game()
            ));
        }
    }

    public GameData getGame(String authToken, int gameID) throws DataAccessException, ServiceException {
        users.requireAuth(authToken);
        GameData game = games.getGame(gameID);
        if (game == null) {
            throw new ServiceException(400, "Error: Game does not exist");
        }

        return game;
    }

    public synchronized GameData makeMove(String authToken, int gameID, ChessMove move)
        throws DataAccessException, ServiceException, InvalidMoveException {
        AuthData auth = users.requireAuth(authToken);
        GameData game = games.getGame(gameID);

        if (game == null) {
            throw new ServiceException(
                    400, "Error: game does not exist");
        }

        ChessGame chessGame = game.game();

        if (chessGame.isGameOver()) {
            throw new ServiceException(400, "Error: Game is already over");
        }

        ChessGame.TeamColor turn = chessGame.getTeamTurn();
        String currentPlayer = turn == ChessGame.TeamColor.WHITE
                ? game.whiteUsername()
                : game.blackUsername();
        if (!auth.username().equals(currentPlayer)) {
            throw new ServiceException(403, "Error: It is not your turn");
        }

        if (move == null) {
            throw new ServiceException(400, "Error: Move is required");
        }

        chessGame.makeMove(move);

        GameData updated = new GameData(
                game.gameID(),
                game.whiteUsername(),
                game.blackUsername(),
                game.gameName(),
                chessGame
        );

        games.updateGame(updated);

        return updated;
    }

    public synchronized GameData resignGame(String authToken, int gameID)
        throws DataAccessException, ServiceException {
        AuthData auth = users.requireAuth(authToken);
        GameData game = games.getGame(gameID);

        if (game == null) {
            throw new ServiceException(400, "Error: Game does not exist");
        }

        boolean isPlayer = auth.username().equals(game.whiteUsername())
                || auth.username().equals(game.blackUsername());

        if (!isPlayer) {
            throw new ServiceException(403, "You aren't even playing");
        }

        ChessGame chessGame = game.game();

        if (chessGame.isGameOver()) {
            throw new ServiceException(400, "Error: Game is already over");
        }

        chessGame.resign();
        GameData updated = new GameData(
                game.gameID(),
                game.whiteUsername(),
                game.blackUsername(),
                game.gameName(),
                chessGame
        );
        games.updateGame(updated);
        return updated;
    }

    public synchronized GameData leaveGame(String authToken, int gameID)
        throws DataAccessException, ServiceException {
        AuthData auth = users.requireAuth(authToken);
        GameData game = games.getGame(gameID);

        if (game == null) {
            throw new ServiceException(400, "Error: Game does not exist");
        }
        String white = game.whiteUsername();
        String black = game.blackUsername();
        if (auth.username().equals(white)) {
            white = null;
        }
        if (auth.username().equals(black)) {
            black = null;
        }
        GameData updated = new GameData(
                game.gameID(),
                white,
                black,
                game.gameName(),
                game.game()
        );
        games.updateGame(updated);
        return updated;
    }
}