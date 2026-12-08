package client;
import chess.ChessBoard;
import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import ui.EscapeSequences;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

public class ChessBoardPrinter {
    private static final String LIGHT = EscapeSequences.SET_BG_COLOR_WHITE;
    private static final String DARK = EscapeSequences.SET_BG_COLOR_DARK_GREEN;
    private static final String HIGHLIGHT = EscapeSequences.SET_BG_COLOR_YELLOW;
    private static final String SELECTED = EscapeSequences.SET_BG_COLOR_GREEN;
    private static final String RESET = EscapeSequences.RESET_BG_COLOR;

    public void print(ChessGame game, ChessGame.TeamColor perspective) {
        print(game, perspective, null, null);
    }

    public void print(ChessGame game, ChessGame.TeamColor perspective,
                      ChessPosition selected, Collection<ChessMove> legalMoves) {
        if (game == null || perspective == null) {
            throw new IllegalArgumentException("A game and pesrpective are required");
        }
        Set<ChessPosition> destinations = new HashSet<>();
        if (legalMoves != null) {
            for (ChessMove move : legalMoves) {
                destinations.add(move.getEndPosition());
            }
        }
        ChessBoard board = game.getBoard();
        boolean black = perspective == ChessGame.TeamColor.BLACK;
        System.out.println();
        printColumns(black);
        for (int displayRow = 0; displayRow < 8; displayRow++) {
            int row = black ? displayRow + 1 : 8 - displayRow;
            System.out.print("   " + row + " ");
            for (int displayCol = 0; displayCol < 8; displayCol++) {
                int col = black ? 8 - displayCol : displayCol + 1;
                ChessPosition position = new ChessPosition(row, col);
                ChessPiece piece = board.getPiece(position);
                String background;
                if (position.equals(selected)) {
                    background = SELECTED;
                } else if (destinations.contains(position)) {
                    background = HIGHLIGHT;
                } else {
                    background = (row + col) % 2 == 1 ? LIGHT : DARK;
                }
                System.out.print(background + pieceSymbol(piece) + RESET);
            }
            System.out.println(" " + row);
        }
        printColumns(black);
        System.out.println();
    }

    private void printColumns(boolean black) {
        System.out.println(black
                ? "      h  g  f  e  d  c  b  a"
                : "      a  b  c  d  e  f  g  h");
    }

    private String pieceSymbol(ChessPiece piece) {
        if (piece == null) {
            return "   ";
        }

        String foreground = piece.getTeamColor() == ChessGame.TeamColor.WHITE
                ? EscapeSequences.SET_TEXT_COLOR_RED
                : EscapeSequences.SET_TEXT_COLOR_BLUE;

        String symbol = switch (piece.getTeamColor()) {
            case WHITE -> switch (piece.getPieceType()) {
                case KING -> EscapeSequences.WHITE_KING;
                case QUEEN -> EscapeSequences.WHITE_QUEEN;
                case BISHOP -> EscapeSequences.WHITE_BISHOP;
                case KNIGHT -> EscapeSequences.WHITE_KNIGHT;
                case ROOK -> EscapeSequences.WHITE_ROOK;
                case PAWN -> EscapeSequences.WHITE_PAWN;
            };
            case BLACK -> switch (piece.getPieceType()) {
                case KING -> EscapeSequences.BLACK_KING;
                case QUEEN -> EscapeSequences.BLACK_QUEEN;
                case BISHOP -> EscapeSequences.BLACK_BISHOP;
                case KNIGHT -> EscapeSequences.BLACK_KNIGHT;
                case ROOK -> EscapeSequences.BLACK_ROOK;
                case PAWN -> EscapeSequences.BLACK_PAWN;
            };
        };
        return foreground + " " + symbol + " " + EscapeSequences.RESET_TEXT_COLOR;
    }
}