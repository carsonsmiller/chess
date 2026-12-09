package client;

import chess.ChessGame;
import model.AuthData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;

import websocket.messages.ServerMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.ErrorMessage;
import websocket.messages.NotificationMessage;
import java.util.Collection;

public class ChessClient implements ServerMessageObserver {
    private final ServerFacade server;
    private final Scanner input;
    private final ChessBoardPrinter boardPrinter;
    private AuthData currentUser;
    private List<ServerFacade.GameInfo> displayedGames = new ArrayList<>();
    private boolean running = true;
    private volatile ChessGame activeGame;
    private WebSocketCommunicator communicator;
    private ChessGame.TeamColor perspective = ChessGame.TeamColor.WHITE;
    private final Object gameLock = new Object();
    private volatile boolean inGame = false;


    public ChessClient(ServerFacade server, Scanner input) {
        this.server = server;
        this.input = input;
        this.boardPrinter = new ChessBoardPrinter();
    }

    public void run() {
        System.out.println("Welcome to the Chess Client");
        while (running) {
            if (currentUser == null) { preloginLoop(); }
            else { postloginLoop(); }
        }
        System.out.println("See ya next time!");
    }

    private void preloginLoop() {
        System.out.print("[prelogin] >>> ");
        String command = readLine();
        if (command == null) { running = false; return; }
        switch (command.trim().toLowerCase(Locale.ROOT)) {
            case "help" -> printPreloginHelp();
            case "quit", "exit" -> running = false;
            case "login" -> login();
            case "register" -> register();
            case "" -> { }
            default -> System.out.println("Don't know that command bud. Type help to see available commands.");
        }
    }

    private void postloginLoop() {
        System.out.print("[" + currentUser.username() + "] [postLogin] >>> ");
        String command = readLine();
        if (command == null) { running = false; return; }
        switch (command.trim().toLowerCase(Locale.ROOT)) {
            case "help" -> printPostloginHelp();
            case "logout" -> logout();
            case "create", "create game" -> createGame();
            case "list", "list games" -> listGames();
            case "play", "play game", "join", "join game" -> playGame();
            case "observe", "observe game" -> observeGame();
            case "quit", "exit" -> running = false;
            case "" -> { }
            default -> System.out.println("I don't know that command. Type help to see available commands");
        }
    }

    private void login() {
        String username = prompt("Username: ");
        String password = prompt("Password: ");
        if (username == null || password == null) { running = false; return; }
        try {
            currentUser = server.login(username, password);
            System.out.println("Welcome back, " + currentUser.username());
        } catch (ServerFacadeException | IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
        }
    }

    private void logout() {
        try {
            server.logout(currentUser.authToken());
            currentUser = null;
            displayedGames.clear();
            System.out.println("You're logged out.");
        } catch (ServerFacadeException ex) {
            System.out.println(ex.getMessage());
            currentUser = null;
        }
    }

    private void register() {
        String username = prompt("Username: ");
        String password = prompt("Password: ");
        String email = prompt("Email: ");
        if (username == null || password == null || email == null) { running = false; return; }
        try {
            currentUser = server.register(username, password, email);
            System.out.println("Account created. Welcome, " + currentUser.username());
        } catch (ServerFacadeException | IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
        }
    }

    private void createGame() {
        String gameName = prompt("Game name: ");
        if (gameName == null) { running = false; return; }
        try {
            server.createGame(currentUser.authToken(), gameName);
            System.out.println("Game created. Use 'list' to see it and choose whether to play or observe.");
        } catch (ServerFacadeException | IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
        }
    }

    private void listGames() {
        try {
            displayedGames = server.listGames(currentUser.authToken());
            if (displayedGames.isEmpty()) {
                System.out.println("There are no games yet. Use 'create' to make one.");
                return;
            }
            System.out.println("Games:");
            for (int i = 0; i < displayedGames.size(); i++) {
                ServerFacade.GameInfo game = displayedGames.get(i);
                String white = game.whiteUsername() == null ? "(open)" : game.whiteUsername();
                String black = game.blackUsername() == null ? "(open)" : game.blackUsername();
                System.out.printf("%d. %s | White: %s | Black: %s%n", i + 1, game.gameName(), white, black);
            }
        } catch (ServerFacadeException ex) {
            displayedGames.clear();
            System.out.println(ex.getMessage());
        }
    }

    private void playGame() {
        ServerFacade.GameInfo game = chooseGame();
        if (game == null) {
            return;
        }

        String username = currentUser.username();
        String color;

        if (username.equals(game.whiteUsername())) {
            color = "WHITE";
            System.out.println("Reconnecting as White...");
        } else if  (username.equals(game.blackUsername())) {
            color = "BLACK";
            System.out.println("Reconnecting as Black...");
        } else {
            String colorInput = prompt("Play as White or Black? ");
            if (colorInput == null) {
                running = false;
                return;
            }

            color = colorInput.trim().toUpperCase(Locale.ROOT);
            if (!color.equals("WHITE") && !color.equals("BLACK")) {
                System.out.println("Choose White or Black.");
                return;
            }
            try {
                server.joinGame(currentUser.authToken(), color, game.gameID());
            } catch (ServerFacadeException | IllegalArgumentException ex) {
                System.out.println(ex.getMessage());
                return;
            }
        }
        perspective = ChessGame.TeamColor.valueOf(color);
        startGameplay(game);
    }

    private void observeGame() {
        ServerFacade.GameInfo game = chooseGame();
        if (game == null) {
            return;
        }
        perspective = ChessGame.TeamColor.WHITE;
        startGameplay(game);
    }

    private String prompt(String message) {
        System.out.print(message);
        return readLine();
    }

    private String readLine() {
        return input.hasNextLine() ? input.nextLine() : null;
    }

    private void printPreloginHelp() {
        System.out.println("Available commands:");
        System.out.println(" help     - Show this help menu");
        System.out.println(" register - Create an account");
        System.out.println(" login    - Log in to an existing account");
        System.out.println(" quit     - Exit the chess client");
    }

    private void printPostloginHelp() {
        System.out.println("Available commands:");
        System.out.println(" help     - Show this help menu");
        System.out.println(" create   - Create a game");
        System.out.println(" list     - list games and their players");
        System.out.println(" join     - Join a game as White or Black");
        System.out.println(" observe  - View a game's initial board");
        System.out.println(" logout   - Log out and return to start");
        System.out.println(" quit    - Exit the chess client");
    }

    private ServerFacade.GameInfo chooseGame() {
        if (displayedGames.isEmpty()) {
            System.out.println("Use 'list' first so you can choose a game by number");
            return null;
        }
        String selection = prompt("Game number: ");
        if (selection == null) { running = false; return null; }
        try {
            int number = Integer.parseInt(selection.trim());
            if (number < 1 || number > displayedGames.size()) {
                System.out.println("You must choose a number from 1 to " + displayedGames.size() + ".");
                return null;
            }
            return displayedGames.get(number - 1);
        } catch (NumberFormatException ex) {
            System.out.println("Please enter a whole number from the list");
            return null;
        }
    }

    private void startGameplay(ServerFacade.GameInfo game) {
        activeGame = null;
        inGame = true;

        try {
            System.out.println("[Debug] Connecting to game ID: " + game.gameID());
            communicator = new WebSocketCommunicator(
                    server.getServerUrl(),
                    currentUser.authToken(),
                    game.gameID(),
                    this
            );
            System.out.println("Connected to '" + game.gameName() + "'.");
            gameplayLoop();
        } catch (RuntimeException ex) {
            System.out.println("Could not connect to game: " + ex.getMessage());
        } finally {
            inGame = false;
            if (communicator != null) {
                try {
                    communicator.close();
                } catch (RuntimeException ignored) {
                }
                communicator = null;
            }
            activeGame = null;
        }
    }

    private void gameplayLoop() {
        printGameplayHelp();
        while (running && inGame) {
            System.out.print("[game] >>> ");
            String command = readLine();
            if (command == null) {
                running = false;
                return;
            }
            switch (command.trim().toLowerCase(Locale.ROOT)) {
                case "help" -> printGameplayHelp();
                case "redraw", "board" -> redrawBoard();
                case "move", "make move" -> makeMove();
                case "highlight", "legal" -> highlightMoves();
                case "resign" -> resignGame();
                case "leave" -> leaveGame();
                case "" -> {}
                default -> System.out.println("Unknown command. Type help.");
            }
        }
    }

    private void printGameplayHelp() {
        System.out.println("""
                Gameplay commands:
                help        Show available commands
                redraw      Redraw the current board
                move        Move a chess piece
                highlight   Highlight legal moves
                resign      Forfeit the game
                leave       Return to the game menu
                """);
    }

    private void redrawBoard() {
        synchronized (gameLock) {
            if (activeGame == null) {
                System.out.println("Waiting for the game board...");
                return;
            }
            boardPrinter.print(activeGame,perspective);
            System.out.println("Turn: " + activeGame.getTeamTurn());
        }
    }

    private ChessPosition parsePosition(String text) {
        if (text == null) {
            throw new IllegalArgumentException("Position is required");
        }
        String value = text.trim().toLowerCase(Locale.ROOT);
        if (!value.matches("[a-h][1-8]")) {
            throw new IllegalArgumentException("Use a square such as e2 or g7");
        }

        int column = value.charAt(0) - 'a' + 1;
        int row = value.charAt(1) - '0';

        return new ChessPosition(row, column);
    }

    private ChessPiece.PieceType parsePromotion(String text) {
        return switch (text.trim().toLowerCase(Locale.ROOT)) {
            case "q", "queen" -> ChessPiece.PieceType.QUEEN;
            case "r", "rook" -> ChessPiece.PieceType.ROOK;
            case "b", "bishop" -> ChessPiece.PieceType.BISHOP;
            case "n", "knight" -> ChessPiece.PieceType.KNIGHT;
            default -> throw new IllegalArgumentException("Choose queen, rook, bishop, or knight");
        };
    }

    private void makeMove() {
        ChessGame game = activeGame;
        if (game == null) {
            System.out.println("Waiting for the game board...");
            return;
        }
        if (game.isGameOver()) {
            System.out.println("The game has already ended");
            return;
        }
        String startText = prompt("Move from: ");
        String endText = prompt("Move to: ");
        if (startText == null || endText == null) {
            running = false;
            return;
        }
        try {
            ChessPosition start = parsePosition(startText);
            ChessPosition end = parsePosition(endText);
            ChessPiece piece = game.getBoard().getPiece(start);
            if (piece == null) {
                System.out.println("There is no piece on that square");
                return;
            }
            ChessPiece.PieceType promotion = null;
            boolean isPawn = piece.getPieceType() == ChessPiece.PieceType.PAWN;
            boolean reachesEnd = (piece.getTeamColor() == ChessGame.TeamColor.WHITE &&
                    end.getRow() == 8 ||
                    piece.getTeamColor() == ChessGame.TeamColor.BLACK && end.getRow() == 1);
            if (isPawn && reachesEnd) {
                String choice = prompt("Promot to Queen, Rook, Bishop or Knight: ");
                if (choice == null) {
                    running = false;
                    return;
                }
                promotion = parsePromotion(choice);
            }

            ChessMove move = new ChessMove(start, end, promotion);
            communicator.makeMove(move);
            System.out.println("Move submitted. Waiting for server...");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            System.out.println("Invalid move: " + ex.getMessage());
        }
    }

    private void highlightMoves() {
        String square = prompt("Highlights moves for square: ");
        if (square == null) {
            running = false;
            return;
        }
        try {
            ChessPosition position = parsePosition(square);
            synchronized (gameLock) {
                if (activeGame == null) {
                    System.out.println("Waiting for the game board...");
                    return;
                }
                Collection<ChessMove> moves = activeGame.validMoves(position);
                if (moves == null || moves.isEmpty()) {
                    System.out.println("No legal moves for this square.");
                    return;
                }
                boardPrinter.print(activeGame, perspective, position, moves);
            }
        } catch (IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
        }
    }

    private void resignGame() {
        String confirmation = prompt("Resign this game? (yes/no): ");
        if (confirmation == null) {
            running = false;
            return;
        }
        if (!confirmation.trim().equalsIgnoreCase("yes")) {
            System.out.println("Resignation cancelled");
            return;
        }
        try {
            communicator.resign();
            System.out.println("Resignation submitted");
        } catch (RuntimeException ex) {
            System.out.println("Could not resign: " + ex.getMessage());
        }
    }

    private void leaveGame() {
        try {
            communicator.leave();
        } catch (RuntimeException ex) {
            System.out.println("Could not notify server: " + ex.getMessage());
        }
        inGame = false;
        System.out.println("Returning to the game menu.");
    }

    @Override
    public void notify(ServerMessage message) {
        if (!inGame) {
            return;
        }
        switch(message.getServerMessageType()) {
            case LOAD_GAME -> {
               LoadGameMessage load = (LoadGameMessage) message;
               synchronized (gameLock) {
                   activeGame = load.getGame();
                   System.out.println("\nGame board updated");
                   boardPrinter.print(activeGame, perspective);
                   System.out.println("Turn: " + activeGame.getTeamTurn());
               }
            }
            case NOTIFICATION -> {
                NotificationMessage notification = (NotificationMessage) message;
                System.out.println("\n[Game] " + notification.getMessage());
            }
            case ERROR -> {
                ErrorMessage error = (ErrorMessage) message;
                System.out.println("\n" + error.getErrorMessage());
            }
        }
    }
}
