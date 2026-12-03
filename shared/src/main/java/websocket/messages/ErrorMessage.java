package websocket.messages;

public class ErrorMessage extends ServerMessage {
    private final String errorMessage;

    public ErrorMessage(String errorMessage) {
        super(ServerMessageType.ERROR);

        if (errorMessage == null || errorMessage.isBlank()) {
            this.errorMessage = "Error: Unknown error";
        } else if (errorMessage.toLowerCase().contains("error")) {
            this.errorMessage = errorMessage;
        } else {
            this.errorMessage = "Error: " + errorMessage;
        }
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
