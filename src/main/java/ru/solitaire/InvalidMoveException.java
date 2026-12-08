package ru.solitaire;

/** Ход, который невозможно выполнить по правилам или в текущей позиции. */
public final class InvalidMoveException extends IllegalArgumentException {
    /**
     * Создаёт исключение с причиной отклонения хода.
     * @param message причина отказа
     */
    InvalidMoveException(String message) {
        super(message);
    }
}
